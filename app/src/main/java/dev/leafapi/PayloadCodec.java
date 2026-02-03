package dev.leafapi;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Decoder for the Meteor addon plugin-message format.
 *
 * <p>Format (v2):
 * <ol>
 *   <li>VarInt protocolVersion (must be 2)</li>
 *   <li>String token (VarInt byteLength + UTF-8 bytes)</li>
 * </ol>
 *
 * <p>Legacy (v1) support is included for resilience, but the plugin defaults to
 * ignoring legacy payloads unless configured otherwise.
 */
public final class PayloadCodec {
    private PayloadCodec() {}

    public static final int MAX_STRING_BYTES = 32767 * 4; // generous upper bound
    public static final int MAX_STRING_CHARS = 32767;

    public static Decoded decode(byte[] message) throws IOException {
        try (InputStream in = new ByteArrayInputStream(message)) {
            int version = readVarInt(in);
            if (version == 2) {
                String token = readString(in, MAX_STRING_CHARS);
                return new Decoded(version, new Payload(token));
            }

            // Legacy v1: title + body. We collapse into a single token.
            // This lets you optionally accept v1 senders without crashing.
            if (version == 1) {
                String title = readString(in, MAX_STRING_CHARS);
                String body = readString(in, MAX_STRING_CHARS);
                String token = (title == null ? "" : title) + "\n" + (body == null ? "" : body);
                return new Decoded(version, new Payload(token));
            }

            // Unknown version: best-effort read a single token.
            String token = readString(in, MAX_STRING_CHARS);
            return new Decoded(version, new Payload(token));
        }
    }

    public static final class Decoded {
        private final int version;
        private final Payload payload;

        public Decoded(int version, Payload payload) {
            this.version = version;
            this.payload = payload;
        }

        public int version() {
            return version;
        }

        public Payload payload() {
            return payload;
        }
    }

    private static int readVarInt(InputStream in) throws IOException {
        int numRead = 0;
        int result = 0;
        int read;
        do {
            read = in.read();
            if (read == -1) throw new IOException("Unexpected end of stream while reading VarInt");
            int value = (read & 0b01111111);
            result |= (value << (7 * numRead));

            numRead++;
            if (numRead > 5) throw new IOException("VarInt is too big");
        } while ((read & 0b10000000) != 0);
        return result;
    }

    private static String readString(InputStream in, int maxChars) throws IOException {
        int byteLen = readVarInt(in);
        if (byteLen < 0 || byteLen > MAX_STRING_BYTES) throw new IOException("String length out of bounds: " + byteLen);
        byte[] data = in.readNBytes(byteLen);
        if (data.length != byteLen) throw new IOException("Unexpected end of stream while reading String");
        String s = new String(data, StandardCharsets.UTF_8);
        if (s.length() > maxChars) throw new IOException("String char length out of bounds: " + s.length());
        return s;
    }
}
