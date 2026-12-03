package ark.service.veo;

import java.nio.ByteBuffer;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Mã 2FA 6 số (TOTP, Google Authenticator) từ khoá bí mật base32 – như generateTOTP của Vidora. */
public final class Totp {
    private Totp() {}

    /** Mã hiện tại; khoá trống / sai → null. */
    public static String now(String secret) {
        return at(secret, System.currentTimeMillis() / 1000 / 30);
    }

    static String at(String secret, long step) {
        byte[] key = base32(secret);
        if (key == null || key.length == 0) return null;
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            byte[] h = mac.doFinal(ByteBuffer.allocate(8).putLong(step).array());
            int o = h[h.length - 1] & 0xf;
            int bin = ((h[o] & 0x7f) << 24) | ((h[o + 1] & 0xff) << 16) | ((h[o + 2] & 0xff) << 8) | (h[o + 3] & 0xff);
            return String.format("%06d", bin % 1_000_000);
        } catch (Exception e) {
            return null;
        }
    }

    static byte[] base32(String s) {
        if (s == null) return null;
        String in = s.replaceAll("[\\s=-]", "").toUpperCase(Locale.ROOT);
        if (in.isEmpty()) return null;
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        ByteBuffer out = ByteBuffer.allocate(in.length() * 5 / 8 + 1);
        int buffer = 0, bits = 0;
        for (char c : in.toCharArray()) {
            int v = alphabet.indexOf(c);
            if (v < 0) return null;
            buffer = (buffer << 5) | v;
            bits += 5;
            if (bits >= 8) {
                out.put((byte) (buffer >> (bits - 8)));
                bits -= 8;
            }
        }
        byte[] r = new byte[out.position()];
        out.flip();
        out.get(r);
        return r;
    }
}
