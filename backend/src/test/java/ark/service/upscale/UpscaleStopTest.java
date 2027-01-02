package ark.service.upscale;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import ark.config.Config;
import ark.entity.ClipUpscale;
import ark.entity.ScriptClip;
import ark.repository.ClipUpscaleRepository;
import ark.repository.ScriptClipRepository;
import ark.service.FileLibraryService;
import ark.service.access.WorkGate;

/** Clip đang nâng 4K: app dừng thì về hàng đợi (kể cả khi cổng mở lại ngay), người dùng bấm Huỷ thì không. */
class UpscaleStopTest {
    @TempDir Path tmp;
    private final ClipUpscaleRepository rows = mock(ClipUpscaleRepository.class);
    private final WorkGate gate = new WorkGate();
    private Upscale4kService service;

    private ClipUpscale run(java.util.function.Consumer<Upscale4kService> stop) throws Exception {
        Path video = Files.writeString(tmp.resolve("001.mp4"), "x");
        ScriptClip c = new ScriptClip();
        c.setId(7L);
        c.setProjectId(1L);
        c.setFileId(3L);
        ScriptClipRepository clips = mock(ScriptClipRepository.class);
        when(clips.findById(7L)).thenReturn(Optional.of(c));
        when(rows.findById(7L)).thenReturn(Optional.empty());
        when(rows.save(any())).thenAnswer(i -> i.getArgument(0));
        FileLibraryService files = mock(FileLibraryService.class);
        when(files.pathOf(any())).thenReturn(video);
        service = new Upscale4kService(mock(Config.class), rows, clips, files, gate);
        gate.open();
        ReflectionTestUtils.setField(service, "runningClip", 7L);
        stop.accept(service);
        String none = tmp.resolve("khong-co.exe").toString();
        UpscaleSettings s = mock(UpscaleSettings.class, i -> i.getMethod().getReturnType() == String.class ? none : RETURNS_DEFAULTS.answer(i));
        ReflectionTestUtils.invokeMethod(service, "process", 7L, s);
        var saved = org.mockito.ArgumentCaptor.forClass(ClipUpscale.class);
        verify(rows, atLeastOnce()).save(saved.capture());
        return saved.getValue();
    }

    @Test
    void appStopPutsTheClipBackInTheQueueEvenIfReopened() throws Exception {
        assertEquals(ClipUpscale.Status.QUEUED, run(s -> {
            gate.close();
            s.halt();
            gate.open();
        }).getStatus());
    }

    @Test
    void userCancelIsNotUndoneByAnAppStop() throws Exception {
        assertEquals(ClipUpscale.Status.FAILED, run(s -> {
            s.cancel(7L);
            gate.close();
            s.halt();
        }).getStatus());
    }
}
