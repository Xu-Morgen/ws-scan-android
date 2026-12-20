package cn.m8.wsscan;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.*;

/** Portable single-deck snapshot. No pictures, credentials or server-side identifiers. */
final class DeckCode {
    static final String PREFIX = "WSD1:";
    // These are resource limits for untrusted input, not WS deck-building rules.
    static final int MAX_ENTRIES = 10_000;
    static final int MAX_CODE_CHARS = 6_000_000;
    private static final int NO_SERIES = Integer.MIN_VALUE; // -1 is a real catalog series
    final String name;
    final LinkedHashMap<String, Integer> counts = new LinkedHashMap<>();
    final Map<String, Integer> sids = new LinkedHashMap<>();

    private DeckCode(String name) { this.name = name; }

    // WSD1: base64url(zlib(name, u16 size, [id, i32 copies, i32 sid]...) + CRC32).
    // Integers are big endian; strings are u16 byte length followed by standard UTF-8.
    static String encode(String name, Map<String, Integer> counts,
                         Map<String, Integer> sids) throws IOException {
        if (counts == null || counts.size() > MAX_ENTRIES)
            throw new IOException("卡组码最多可分享 10000 种卡牌");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        CRC32 crc = new CRC32();
        try (DataOutputStream out = new DataOutputStream(
                new DeflaterOutputStream(new CheckedOutputStream(bytes, crc)))) {
            writeText(out, name, 100);
            out.writeShort(counts.size());
            for (Map.Entry<String, Integer> entry : counts.entrySet()) {
                String id = entry.getKey();
                writeText(out, id, 120);
                Integer copies = entry.getValue();
                if (copies == null || copies <= 0) throw invalid();
                out.writeInt(copies);
                Integer sid = sids == null ? null : sids.get(id);
                out.writeInt(sid == null ? NO_SERIES : sid);
            }
        }
        new DataOutputStream(bytes).writeInt((int) crc.getValue());
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
    }

    static DeckCode decode(String code) throws IOException {
        if (code == null || code.length() > MAX_CODE_CHARS) throw invalid();
        StringBuilder clean = new StringBuilder(code.length());
        for (int i = 0; i < code.length(); i++) {
            char c = code.charAt(i);
            if (!Character.isWhitespace(c) && !Character.isSpaceChar(c)) clean.append(c);
        }
        if (clean.indexOf(PREFIX) != 0) throw new IOException("请粘贴完整的 WSD1: 卡组码");
        String payload = clean.substring(PREFIX.length());
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(payload);
            int length = bytes.length - 4;
            // Reject noncanonical last characters that differ only in unused padding bits.
            if (length <= 0 || !Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(bytes).equals(payload)) throw invalid();
            CRC32 crc = new CRC32();
            crc.update(bytes, 0, length);
            if ((int) crc.getValue() != ByteBuffer.wrap(bytes, length, 4).getInt()) throw invalid();
            return unpack(bytes, length);
        } catch (IllegalArgumentException | IOException e) {
            throw invalid();
        }
    }

    private static DeckCode unpack(byte[] bytes, int length) throws IOException {
        // Stream only the declared fields, at most 302 + 2 + 10000 * 370 bytes, then
        // check EOF with one extra read. Never inflate arbitrary input into memory.
        ByteArrayInputStream source = new ByteArrayInputStream(bytes, 0, length);
        Inflater inflater = new Inflater();
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                new InflaterInputStream(source, inflater)))) {
            DeckCode result = new DeckCode(readText(in, 100));
            int size = in.readUnsignedShort();
            if (size > MAX_ENTRIES) throw invalid();
            for (int i = 0; i < size; i++) {
                String id = readText(in, 120);
                int copies = in.readInt(), sid = in.readInt();
                if (copies <= 0 || result.counts.put(id, copies) != null) throw invalid();
                if (sid != NO_SERIES) result.sids.put(id, sid);
            }
            if (in.read() != -1 || !inflater.finished() || inflater.getRemaining() != 0
                    || source.available() != 0) throw invalid();
            return result;
        } finally {
            inflater.end();
        }
    }

    private static void writeText(DataOutputStream out, String value, int max) throws IOException {
        checkText(value, max);
        byte[] data = value.getBytes(StandardCharsets.UTF_8);
        if (!value.equals(new String(data, StandardCharsets.UTF_8))) throw invalid();
        out.writeShort(data.length);
        out.write(data);
    }

    private static String readText(DataInputStream in, int max) throws IOException {
        int length = in.readUnsignedShort();
        if (length == 0 || length > max * 3) throw invalid();
        byte[] data = new byte[length];
        in.readFully(data);
        String value = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString();
        checkText(value, max);
        return value;
    }

    private static void checkText(String value, int max) throws IOException {
        if (value == null || value.length() > max || value.trim().isEmpty()) throw invalid();
        for (int i = 0; i < value.length(); i++)
            if (Character.isISOControl(value.charAt(i))) throw invalid();
    }

    private static IOException invalid() {
        return new IOException("卡组码无效或不完整，请重新复制");
    }
}
