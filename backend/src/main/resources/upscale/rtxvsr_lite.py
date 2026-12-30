"""Nâng video bằng NVIDIA RTX Video Super Resolution – chỉ cần Python + nvidia-vfx (không PyTorch / CuPy / numpy).

ffmpeg giải mã ra x2bgr10le (= R10G10B10A2 đóng gói 32 bit) -> chép lên card bằng cudart (kèm sẵn trong nvidia-vfx)
-> làm nét DEBLUR 1:1 -> VideoSuperRes phóng (ImageEncoding.RGB10A2, cả hai trên card) -> chép về -> ffmpeg NVENC H.264 (HEVC trình xem trong app / Chrome không phát được). Giải mã / nâng / nén chạy song song.
Bộ đệm RAM là bộ nhớ "pinned" cấp một lần rồi dùng vòng: chép card <-> RAM nhanh gấp ~2 lần bộ nhớ thường.
  python rtxvsr_lite.py in.mp4 out.mp4 --width 3840 --height 2160 --quality ULTRA
In ra "RTX VSR frame=n/total (x%); fps=f" để Studio Tool hiện tiến độ.
"""
import argparse
import ctypes
import os
import queue
import subprocess
import sys
import threading
import time

import nvvfx
from nvvfx import ImageEncoding
from nvvfx.effects import QualityLevel

# ---------- cudart (đi kèm nvidia-vfx) ----------
_libs = os.path.join(os.path.dirname(nvvfx.__file__), "libs")
cudart = ctypes.CDLL(os.path.join(_libs, "cudart64_12.dll"))
cudart.cudaMalloc.argtypes = [ctypes.POINTER(ctypes.c_void_p), ctypes.c_size_t]
cudart.cudaMemcpy.argtypes = [ctypes.c_void_p, ctypes.c_void_p, ctypes.c_size_t, ctypes.c_int]
cudart.cudaFree.argtypes = [ctypes.c_void_p]
cudart.cudaMallocHost.argtypes = [ctypes.POINTER(ctypes.c_void_p), ctypes.c_size_t]
cudart.cudaFreeHost.argtypes = [ctypes.c_void_p]
H2D, D2H = 1, 2


def ck(rc, what):
    if rc != 0:
        raise RuntimeError(f"CUDA {what} lỗi {rc}")


# ---------- DLPack tối thiểu ----------
class DLDevice(ctypes.Structure):
    _fields_ = [("device_type", ctypes.c_int32), ("device_id", ctypes.c_int32)]


class DLDataType(ctypes.Structure):
    _fields_ = [("code", ctypes.c_uint8), ("bits", ctypes.c_uint8), ("lanes", ctypes.c_uint16)]


class DLTensor(ctypes.Structure):
    _fields_ = [("data", ctypes.c_void_p), ("device", DLDevice), ("ndim", ctypes.c_int32), ("dtype", DLDataType),
                ("shape", ctypes.POINTER(ctypes.c_int64)), ("strides", ctypes.POINTER(ctypes.c_int64)),
                ("byte_offset", ctypes.c_uint64)]


class DLManagedTensor(ctypes.Structure):
    pass


DELETER = ctypes.CFUNCTYPE(None, ctypes.POINTER(DLManagedTensor))
DLManagedTensor._fields_ = [("dl_tensor", DLTensor), ("manager_ctx", ctypes.c_void_p), ("deleter", DELETER)]

PyCapsule_New = ctypes.pythonapi.PyCapsule_New
PyCapsule_New.restype = ctypes.py_object
PyCapsule_New.argtypes = [ctypes.c_void_p, ctypes.c_char_p, ctypes.c_void_p]
PyCapsule_GetPointer = ctypes.pythonapi.PyCapsule_GetPointer
PyCapsule_GetPointer.restype = ctypes.c_void_p
PyCapsule_GetPointer.argtypes = [ctypes.py_object, ctypes.c_char_p]

_noop = DELETER(lambda p: None)  # bộ nhớ do mình quản lý (cudaMalloc một lần), không giải phóng theo capsule


class CudaFrame:
    """Mảng (H, W) uint32 trên card, đưa cho nvvfx qua DLPack."""

    def __init__(self, h, w):
        self.h, self.w, self.nbytes = h, w, h * w * 4
        self.shape = (h, w)  # nvvfx đọc .shape trước khi lấy DLPack
        self.ptr = ctypes.c_void_p()
        ck(cudart.cudaMalloc(ctypes.byref(self.ptr), self.nbytes), "cudaMalloc")
        self._shape = (ctypes.c_int64 * 2)(h, w)
        self._mt = DLManagedTensor()
        t = self._mt.dl_tensor
        t.data, t.device, t.ndim = self.ptr, DLDevice(2, 0), 2  # kDLCUDA
        t.dtype, t.shape, t.strides, t.byte_offset = DLDataType(1, 32, 1), self._shape, None, 0  # kDLUInt 32
        self._mt.deleter = _noop

    def upload(self, buf):
        ck(cudart.cudaMemcpy(self.ptr, buf, self.nbytes, H2D), "H2D")

    def __dlpack__(self, stream=None, max_version=None, dl_device=None, copy=None):
        return PyCapsule_New(ctypes.addressof(self._mt), b"dltensor", None)

    def __dlpack_device__(self):
        return (2, 0)


class Shaped:
    """Ảnh ra của một hiệu ứng nvvfx (DLPack, không có .shape) → đưa thẳng vào hiệu ứng sau, vẫn nằm trên card."""

    def __init__(self, img, h, w):
        self.img, self.shape = img, (h, w)

    def __dlpack__(self, *args, **kw):
        return self.img.__dlpack__(*args, **kw)

    def __dlpack_device__(self):
        return self.img.__dlpack_device__()


class Pinned:
    """Vòng bộ đệm RAM pinned (cudaMallocHost) – không cấp phát mới mỗi khung."""

    def __init__(self, nbytes, count):
        self.nbytes, self.ptrs, self.free = nbytes, [], queue.Queue()
        for _ in range(count):
            p = ctypes.c_void_p()
            ck(cudart.cudaMallocHost(ctypes.byref(p), nbytes), "cudaMallocHost")
            self.ptrs.append(p)
            self.free.put((ctypes.c_char * nbytes).from_address(p.value))

    def close(self):
        for p in self.ptrs:
            cudart.cudaFreeHost(p)


def download(dl_obj, nbytes, out):
    """Chép ảnh ra (DLPack của nvvfx) về bộ nhớ máy."""
    cap = dl_obj.__dlpack__()
    mt = ctypes.cast(PyCapsule_GetPointer(cap, b"dltensor"), ctypes.POINTER(DLManagedTensor)).contents
    src = mt.dl_tensor.data + mt.dl_tensor.byte_offset
    ck(cudart.cudaMemcpy(out, src, nbytes, D2H), "D2H")
    del cap  # capsule chưa dùng → hàm huỷ của nvvfx tự gọi deleter


def probe(ffprobe, path):
    out = subprocess.check_output([ffprobe, "-v", "error", "-select_streams", "v:0", "-show_entries",
                                   "stream=width,height,r_frame_rate,nb_frames", "-of", "csv=p=0", path], text=True)
    parts = out.strip().split(",")
    w, h, fr = int(parts[0]), int(parts[1]), parts[2]
    n = int(parts[3]) if len(parts) > 3 and parts[3].isdigit() else 0
    return w, h, fr, n


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("src")
    ap.add_argument("dst")
    ap.add_argument("--width", type=int, required=True)
    ap.add_argument("--height", type=int, required=True)
    ap.add_argument("--quality", default="ULTRA")
    ap.add_argument("--ffmpeg", default="ffmpeg")
    ap.add_argument("--ffprobe", default="ffprobe")
    ap.add_argument("--cq", default="15")  # ưu tiên chất lượng: giữ chi tiết làm nét (19 mất vân da / tóc)
    ap.add_argument("--pre", default="DEBLUR_ULTRA", help="làm nét ở độ phân giải gốc trước khi phóng (NONE = bỏ)")
    a = ap.parse_args()

    w, h, fr, total = probe(a.ffprobe, a.src)
    W, H = a.width, a.height
    fmt = "x2bgr10le"  # R ở 10 bit thấp = R10G10B10A2
    dec = subprocess.Popen([a.ffmpeg, "-v", "error", "-i", a.src, "-f", "rawvideo", "-pix_fmt", fmt, "-"],
                           stdout=subprocess.PIPE, bufsize=w * h * 4 * 4)
    enc = subprocess.Popen([a.ffmpeg, "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", fmt, "-s", f"{W}x{H}",
                            "-framerate", fr, "-i", "-", "-i", a.src, "-map", "0:v:0", "-map", "1:a?",
                            "-c:v", "h264_nvenc", "-preset", "p5", "-profile:v", "high", "-rc", "vbr", "-cq", a.cq, "-b:v", "0",
                            "-pix_fmt", "yuv420p", "-c:a", "copy", "-movflags", "+faststart", a.dst],
                           stdin=subprocess.PIPE)

    sr = nvvfx.VideoSuperRes(QualityLevel[a.quality], 1.0, 0, ImageEncoding.RGB10A2)
    sr.output_width, sr.output_height = W, H
    sr.load()
    pre = None
    if a.pre and a.pre.upper() != "NONE":
        pre = nvvfx.VideoSuperRes(QualityLevel[a.pre.upper()], 1.0, 0, ImageEncoding.RGB10A2)
        pre.output_width, pre.output_height = w, h  # DEBLUR / DENOISE chỉ chạy 1:1
        pre.load()

    inq, outq = queue.Queue(), queue.Queue()
    insz, outsz = w * h * 4, W * H * 4
    inpool, outpool = Pinned(insz, 8), Pinned(outsz, 6)

    def reader():
        while True:
            b = inpool.free.get()
            mv, got = memoryview(b).cast("B"), 0
            while got < insz:
                k = dec.stdout.readinto(mv[got:])
                if not k:
                    break
                got += k
            if got < insz:
                break
            inq.put(b)
        inq.put(None)

    def writer():
        while True:
            b = outq.get()
            if b is None:
                break
            enc.stdin.write(memoryview(b).cast("B"))
            outpool.free.put(b)
        enc.stdin.close()

    threading.Thread(target=reader, daemon=True).start()
    tw = threading.Thread(target=writer, daemon=True)
    tw.start()

    frame = CudaFrame(h, w)
    n, t0 = 0, time.time()
    while True:
        b = inq.get()
        if b is None:
            break
        frame.upload(b)
        inpool.free.put(b)
        r0 = pre.run(frame) if pre else None
        r = sr.run(Shaped(r0.image, h, w) if r0 else frame)
        out = outpool.free.get()
        download(r.image, outsz, out)
        del r, r0
        outq.put(out)
        n += 1
        if n % 24 == 0:
            pct = f" ({100 * n / total:.1f}%)" if total else ""
            print(f"RTX VSR frame={n}/{total or '?'}{pct}; fps={n / (time.time() - t0):.1f}", flush=True)
    outq.put(None)
    tw.join()
    sr.close()
    if pre:
        pre.close()
    cudart.cudaFree(frame.ptr)
    inpool.close()
    outpool.close()
    rc = enc.wait()
    dec.wait()
    print(f"RTX VSR xong: {n} khung, {n / max(1e-6, time.time() - t0):.1f} fps", flush=True)
    sys.exit(rc if n else 2)


if __name__ == "__main__":
    main()
