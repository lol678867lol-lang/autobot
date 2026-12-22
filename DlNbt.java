package de.autobot;

import java.io.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/** Minimaler NBT-Leser (unabhaengig von Minecraft-Klassen). */
final class DlNbt {
    private DlNbt() {}

    static Object read(byte[] bytes) throws IOException {
        InputStream raw = new ByteArrayInputStream(bytes);
        if (bytes.length > 2 && (bytes[0] & 0xFF) == 0x1F && (bytes[1] & 0xFF) == 0x8B) {
            raw = new GZIPInputStream(raw);
        }
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(raw))) {
            int type = in.readByte();
            if (type != 10) throw new IOException("Keine NBT-Datei");
            in.readUTF();
            return payload(in, type);
        }
    }

    private static Object payload(DataInputStream in, int type) throws IOException {
        switch (type) {
            case 1: return in.readByte();
            case 2: return in.readShort();
            case 3: return in.readInt();
            case 4: return in.readLong();
            case 5: return in.readFloat();
            case 6: return in.readDouble();
            case 7: { int n = len(in.readInt()); byte[] b = new byte[n]; in.readFully(b); return b; }
            case 8: return in.readUTF();
            case 9: {
                int t = in.readByte();
                int n = len(in.readInt());
                List<Object> l = new ArrayList<>(Math.min(n, 4096));
                for (int i = 0; i < n; i++) l.add(payload(in, t));
                return l;
            }
            case 10: {
                Map<String, Object> m = new HashMap<>();
                while (true) {
                    int t = in.readByte();
                    if (t == 0) break;
                    String name = in.readUTF();
                    m.put(name, payload(in, t));
                }
                return m;
            }
            case 11: { int n = len(in.readInt()); int[] a = new int[n]; for (int i = 0; i < n; i++) a[i] = in.readInt(); return a; }
            case 12: { int n = len(in.readInt()); long[] a = new long[n]; for (int i = 0; i < n; i++) a[i] = in.readLong(); return a; }
            default: throw new IOException("Unbekannter NBT-Typ " + type);
        }
    }

    private static int len(int n) throws IOException {
        if (n < 0 || n > 200_000_000) throw new IOException("Ungueltige NBT-Laenge");
        return n;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> map(Object o) {
        if (o instanceof Map) return (Map<String, Object>) o;
        return new HashMap<>();
    }

    @SuppressWarnings("unchecked")
    static List<Object> list(Object o) {
        if (o instanceof List) return (List<Object>) o;
        return new ArrayList<>();
    }

    static int i(Object o) {
        return o instanceof Number ? ((Number) o).intValue() : 0;
    }
}
