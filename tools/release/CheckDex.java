import java.nio.*;
import java.util.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;

// Run with java CheckDex.java path/to.apk
class CheckDex {
    record Definition(String parent, boolean isPublic, String dex) {}

    static String descriptor(ByteBuffer data, int index) {
        int stringIndex = data.getInt(data.getInt(68) + index * 4);
        int start = data.getInt(data.getInt(60) + stringIndex * 4);
        while (data.get(start++) < 0) {}
        int end = start;
        while (data.get(end) != 0) end++;
        return new String(data.array(), start, end - start, StandardCharsets.UTF_8);
    }

    static String packageName(String type) {
        return type.substring(0, type.lastIndexOf('/') + 1);
    }

    public static void main(String[] args) throws Exception {
        var classes = new TreeMap<String, Definition>();
        try (var apk = new ZipFile(args[0])) {
            for (var entry : Collections.list(apk.entries())) {
                if (!entry.getName().matches("classes[0-9]*[.]dex")) continue;
                var data = ByteBuffer.wrap(apk.getInputStream(entry).readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
                int count = data.getInt(96);
                System.out.println(entry.getName() + " classes=" + count);
                for (int i = 0; i < count; i++) {
                    int offset = data.getInt(100) + 32 * i;
                    int parent = data.getInt(offset + 8);
                    var definition = new Definition(parent == -1 ? "" : descriptor(data, parent),
                            (data.getInt(offset + 4) & 1) != 0, entry.getName());
                    if (classes.put(descriptor(data, data.getInt(offset)), definition) != null)
                        throw new IllegalStateException("Duplicate class");
                }
            }
        }
        if (classes.isEmpty()) throw new IllegalStateException("No DEX classes");
        int errors = 0;
        int checked = 0;
        for (var entry : classes.entrySet()) {
            String parent = entry.getValue().parent();
            var base = classes.get(parent);
            if (base == null) continue;
            checked++;
            if (!base.isPublic() && !packageName(entry.getKey()).equals(packageName(parent))) {
                System.out.println(entry.getKey() + " extends inaccessible " + parent);
                errors++;
            }
        }
        System.out.println("In-APK superclass edges=" + checked + " errors=" + errors);
        if (errors > 0) System.exit(1);
    }
}
