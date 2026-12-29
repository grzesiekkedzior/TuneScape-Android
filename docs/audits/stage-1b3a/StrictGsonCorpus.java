import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CancellationException;

/** Synthetic, standalone audit probe. No fixtures or results contain remote response data. */
public final class StrictGsonCorpus {
    private static final int STATIONS = 4 * 1024 * 1024;
    private static final int COUNTRIES = 1024 * 1024;
    private static final String[] KNOWN = {"stationuuid", "url", "url_resolved", "name", "bitrate"};
    private final List<String> results = new ArrayList<>();

    public static void main(String[] args) throws IOException {
        List<String> lines = run();
        for (String line : lines) System.out.println(line);
    }

    public static List<String> run() throws IOException {
        StrictGsonCorpus audit = new StrictGsonCorpus();
        audit.malformed();
        audit.valid();
        audit.unicode();
        audit.depth();
        audit.duplicates();
        audit.primitives();
        audit.bounds();
        audit.results.add("Total passing checks: " + audit.results.size());
        return audit.results;
    }

    private void malformed() throws IOException {
        String[] scalars = {"garbage", "NaN", "Infinity", "-Infinity", "01", "+1", ".1", "1.",
            "-.1", "1e", "1e+", "1e-", "/*x*/1", "TRUE", "nullx"};
        for (int i = 0; i < scalars.length; i++) {
            reject("malformed/scalar-" + i + " (" + scalars[i] + ")", "[{\"name\":" + scalars[i] + "}]");
        }
        for (char control : new char[] {'\n', '\r', '\0', '\t', '\f', 31}) {
            reject("malformed/unescaped U+" + Integer.toHexString(control),
                "[{\"name\":\"before" + control + "after\"}]");
        }
        reject("malformed/comment", "[/*x*/{}]");
        reject("malformed/unquoted key", "[{name:1}]");
        reject("malformed/single-quoted string", "[{\"name\":'x'}]");
        reject("malformed/trailing array comma", "[{},]");
        reject("malformed/trailing object comma", "[{\"a\":1,}]");
        reject("malformed/missing comma", "[1 2]");
        reject("malformed/missing colon", "[{\"a\" 1}]");
        reject("malformed/concatenated", "[] []");
        reject("malformed/trailing garbage", "[] xyz");
        reject("malformed/empty", "");
        reject("malformed/whitespace only", " \r\n\t");
        reject("malformed/invalid escape", "[\"\\q\"]");
        reject("malformed/invalid Unicode escape", "[\"\\u12x4\"]");
        reject("malformed/truncated string", "[\"abc");
        reject("malformed/truncated object", "[{\"a\":1");
        reject("malformed/truncated array", "[1");
        reject("malformed/unknown value", "[{\"unknown\":NaN}]");
        reject("malformed/nested unknown value", "[{\"unknown\":{\"x\":\"a\nb\"}}]");
        reject("malformed/nested unknown name", "[{\"unknown\":{\"a\nb\":1}}]");
        reject("malformed/nested array", "[{\"unknown\":[1,+1]}]");
        reject("malformed/structurally rejected array", "[[\"a\nb\"],{}]");
        reject("malformed/structurally rejected scalar", "[NaN,{}]");
        reject("malformed/earlier duplicate value", "[{\"stationuuid\":garbage,\"stationuuid\":\"good\"}]");
        reject("malformed/later duplicate value", "[{\"stationuuid\":\"good\",\"stationuuid\":garbage}]");
        reject("malformed/unknown duplicate previous value", "[{\"x\":\"a\nb\",\"x\":0}]");

        String nestedInvalid = "{\"unknown\":{\"x\":\"a\nb\"}}";
        try (JsonReader reader = reader(bytes(nestedInvalid), STATIONS)) {
            reader.skipValue();
            require(reader.peek() == JsonToken.END_DOCUMENT);
        }
        pass("observation/native skip accepts malformed nested string; validating traversal rejects it");
    }

    private void valid() throws IOException {
        accept("valid/empty array", "[]");
        accept("valid/stations", "[{\"stationuuid\":\"sample\",\"name\":\"Station\","
            + "\"url\":\"http://example.invalid\",\"bitrate\":128}]");
        accept("valid/country codes", "[{\"name\":\"PL\",\"stationcount\":\"7\"},{\"name\":\"DE\",\"stationcount\":2}]");
        accept("valid/nested unknown fields", "[{\"x\":[{\"y\":{},\"z\":[1,2]},null,[]]}]");
        accept("valid/escaped controls and quotes", "[\"\\r\\n\\t\\b\\f\\u0000\\\"\"]");
        accept("valid/Unicode escapes", "[\"\\u0141\\u00f3\\u0064\\u017a\",\"\\uD83C\\uDFB5\"]");
        accept("valid/Polish and multilingual", "[\"Łódź\",\"東京 العربية\",\"🎵\"]");
        accept("valid/numeric grammar", "[-17,0,-0,12.34,-0.5,1.0,1e2,1E+2,1e-2,1e307,2147483648]");
        accept("valid/whitespace null and Boolean", " \t\r\n [true,false,null] \t\r\n");
        accept("valid/1023-character numeric token", "[" + repeat('1', 1023) + "]");
        reject("observation/1024-character numeric token hits reader bound", "[" + repeat('1', 1024) + "]");
        try (JsonReader reader = reader(bytes("[false]{}"), STATIONS)) {
            reader.skipValue();
            expectIo(() -> reader.peek());
        }
        pass("framing/native skip still requires explicit END_DOCUMENT");
    }

    private void unicode() throws IOException {
        int[][] invalid = {{0xC2, 0x20}, {0xC0, 0xAF}, {0xE2, 0x82}, {0xED, 0xA0, 0x80},
            {0xF4, 0x90, 0x80, 0x80}, {0x80}};
        for (int i = 0; i < invalid.length; i++) {
            boolean truncated = i == 2;
            byte[] data = new byte[(truncated ? 2 : 4) + invalid[i].length];
            data[0] = '[';
            data[1] = '"';
            for (int j = 0; j < invalid[i].length; j++) data[j + 2] = (byte) invalid[i][j];
            if (!truncated) {
                data[data.length - 2] = '"';
                data[data.length - 1] = ']';
            }
            try {
                validate(data, STATIONS, false);
                throw new AssertionError("Invalid UTF-8 was accepted");
            } catch (CharacterCodingException expected) {
                pass("utf8/rejected malformed byte sequence " + i);
            }
        }
        accept("utf8/one initial BOM", "\uFEFF[\"🎵\"]");
        reject("utf8/double initial BOM", "\uFEFF\uFEFF[]");
        reject("utf8/BOM after whitespace", " \uFEFF[]");
        reject("utf8/BOM after document", "[]\uFEFF");
        accept("utf8/BOM character inside a string", "[\"\uFEFF\"]");
        try (JsonReader reader = reader(bytes("[\"🎵\",\"\\uD83C\\uDFB5\"]"), STATIONS)) {
            reader.beginArray();
            require(reader.nextString().equals("🎵") && reader.nextString().equals("🎵"));
            reader.endArray();
            require(reader.peek() == JsonToken.END_DOCUMENT);
        }
        pass("utf8/direct and escaped supplementary character preserved");
        reject("unicode policy/escaped unpaired high surrogate", "[\"\\uD800\"]");
        reject("unicode policy/escaped unpaired low surrogate", "[\"\\uDC00\"]");
        reject("unicode policy/escaped unpaired surrogate in property name", "[{\"\\uD800\":1}]");
    }

    private void depth() throws IOException {
        for (int depth : new int[] {31, 32, 33}) {
            String arrays = nest(depth, 0);
            String objects = nest(depth, 1);
            String mixed = nest(depth, 2);
            String unknown = "[{\"unknown\":" + nest(depth - 2, 2) + "}]";
            String rejectedShape = "[" + nest(depth - 1, 0) + "]";
            String[] examples = {arrays, objects, mixed, unknown, rejectedShape};
            for (int i = 0; i < examples.length; i++) {
                byte[] doc = bytes(examples[i]);
                for (boolean nativeSkip : new boolean[] {false, true}) {
                    if (depth <= 32) validate(doc, STATIONS, nativeSkip);
                    else expectIo(() -> validate(doc, STATIONS, nativeSkip));
                    pass("depth/" + depth + " shape " + i + " nativeSkip=" + nativeSkip);
                }
            }
        }
        for (boolean nativeSkip : new boolean[] {false, true}) {
            expectIo(() -> validate(bytes(nest(30_000, 2)), STATIONS, nativeSkip));
            pass("depth/30000 with nativeSkip=" + nativeSkip);
        }
    }

    private void duplicates() throws IOException {
        for (int i = 0; i < KNOWN.length; i++) {
            String key = KNOWN[i];
            require(duplicateMask("{\"" + key + "\":0,\"" + key + "\":1}") == 1 << i);
            pass("duplicates/bounded detection for " + key);
        }
        require(duplicateMask("{\"unknown\":0,\"unknown\":1,\"nested\":{\"name\":0,\"name\":1}}") == 0);
        pass("duplicates/unknown repeats consume every occurrence without tracking names");
        require(duplicateMask("{\"name\":0,\"n\\u0061me\":1}") == 1 << 3);
        pass("duplicates/detect equivalent escaped property name");
    }

    private void primitives() throws IOException {
        try (JsonReader reader = reader(bytes("[\"123\",123,true,false,null,{},[],\"text\"]"), STATIONS)) {
            reader.beginArray();
            JsonToken[] tokens = {JsonToken.STRING, JsonToken.NUMBER, JsonToken.BOOLEAN, JsonToken.BOOLEAN,
                JsonToken.NULL, JsonToken.BEGIN_OBJECT, JsonToken.BEGIN_ARRAY, JsonToken.STRING};
            for (JsonToken token : tokens) {
                require(reader.peek() == token);
                drain(reader);
            }
            reader.endArray();
            require(reader.peek() == JsonToken.END_DOCUMENT);
        }
        pass("primitive/distinct tokens and alignment after unexpected field types");
        try (JsonReader reader = reader(bytes("[\"123\",123,1.0,1e2]"), STATIONS)) {
            reader.beginArray();
            require(reader.nextInt() == 123 && reader.nextString().equals("123"));
            require(reader.nextInt() == 1 && reader.nextInt() == 100);
            reader.endArray();
        }
        pass("observation/nextInt and nextString coerce without a token and lexical gate");
        try (JsonReader reader = reader(bytes("[\"123\",true,{},[],1.5,1.0,1e2,2147483648,-2147483649,0,-7,-2147483648,2147483647]"), STATIONS)) {
            reader.beginArray();
            Integer[] expected = {null,null,null,null,null,null,null,null,null,0,-7,Integer.MIN_VALUE,Integer.MAX_VALUE};
            for (Integer value : expected) require(java.util.Objects.equals(value, lexicalInt(reader)));
            reader.endArray();
            require(reader.peek() == JsonToken.END_DOCUMENT);
        }
        pass("primitive/integer token extraction and overflow without losing alignment");
        try (JsonReader reader = reader(bytes("[true,123,\"123\",null]"), STATIONS)) {
            reader.beginArray();
            require(stringField(reader) == null && stringField(reader) == null);
            require("123".equals(stringField(reader)) && stringField(reader) == null);
            reader.endArray();
        }
        pass("primitive/string token prevents Boolean and number coercion");
    }

    private void bounds() throws IOException {
        for (int cap : new int[] {COUNTRIES, STATIONS}) {
            for (int offset : new int[] {-1, 0, 1}) {
                byte[] data = largeString(cap + offset);
                if (offset > 0) expectIo(() -> validate(data, cap, false));
                else validate(data, cap, false);
                pass("bounds/" + cap + " bytes offset " + offset + " large unknown string");
            }
            byte[] malformed = largeString(cap);
            malformed[cap - 10] = '\n';
            expectIo(() -> validate(malformed, cap, false));
            pass("bounds/" + cap + " malformed late in a large string");
        }
        int records = 50_000;
        byte[] array = bytes("[" + repeatText("{},", records - 1) + "{}]");
        require(recordCount(array, records + 1) == records);
        try {
            recordCount(array, 19);
            throw new AssertionError("Cancellation not observed");
        } catch (CancellationException expected) {
            pass("bounds/large array and cancellation at record boundary");
        }
    }

    private static JsonReader reader(byte[] input, int cap) throws IOException {
        if (input.length > cap) throw new IOException("Synthetic size gate");
        JsonReader reader = new JsonReader(new InputStreamReader(new ByteArrayInputStream(input),
            StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)));
        reader.setStrictness(Strictness.STRICT);
        reader.setNestingLimit(32);
        return reader;
    }

    private static void validate(byte[] doc, int cap, boolean nativeSkip) throws IOException {
        try (JsonReader reader = reader(doc, cap)) {
            if (nativeSkip) reader.skipValue();
            else drain(reader);
            require(reader.peek() == JsonToken.END_DOCUMENT);
        }
    }

    // Visit every token using the library. Using nextName/nextString is material to validation.
    private static void drain(JsonReader reader) throws IOException {
        switch (reader.peek()) {
            case BEGIN_ARRAY:
                reader.beginArray();
                while (reader.hasNext()) drain(reader);
                reader.endArray();
                break;
            case BEGIN_OBJECT:
                reader.beginObject();
                while (reader.hasNext()) {
                    require(reader.nextName() != null);
                    drain(reader);
                }
                reader.endObject();
                break;
            case STRING: case NUMBER:
                reader.nextString();
                break;
            case BOOLEAN:
                reader.nextBoolean();
                break;
            case NULL:
                reader.nextNull();
                break;
            default:
                throw new IOException("No complete synthetic value");
        }
    }

    private static int duplicateMask(String json) throws IOException {
        try (JsonReader reader = reader(bytes(json), STATIONS)) {
            int seen = 0, duplicates = 0;
            reader.beginObject();
            while (reader.hasNext()) {
                int index = Arrays.asList(KNOWN).indexOf(reader.nextName());
                if (index >= 0) {
                    int bit = 1 << index;
                    duplicates |= seen & bit;
                    seen |= bit;
                }
                drain(reader);
            }
            reader.endObject();
            require(reader.peek() == JsonToken.END_DOCUMENT);
            return duplicates;
        }
    }

    private static Integer lexicalInt(JsonReader reader) throws IOException {
        if (reader.peek() == JsonToken.NUMBER) {
            try {
                return Integer.valueOf(reader.nextString());
            } catch (NumberFormatException expected) {
                return null;
            }
        }
        drain(reader);
        return null;
    }

    private static String stringField(JsonReader reader) throws IOException {
        if (reader.peek() == JsonToken.STRING) return reader.nextString();
        drain(reader);
        return null;
    }

    private static int recordCount(byte[] doc, int cancelAt) throws IOException {
        try (JsonReader reader = reader(doc, STATIONS)) {
            reader.beginArray();
            int count = 0;
            while (reader.hasNext()) {
                if (count == cancelAt) throw new CancellationException();
                drain(reader);
                count++;
            }
            reader.endArray();
            require(reader.peek() == JsonToken.END_DOCUMENT);
            return count;
        }
    }

    private void accept(String label, String json) throws IOException {
        validate(bytes(json), STATIONS, false);
        pass(label);
    }

    private void reject(String label, String json) throws IOException {
        try {
            expectIo(() -> validate(bytes(json), STATIONS, false));
        } catch (AssertionError failure) {
            throw new AssertionError(label, failure);
        }
        pass(label);
    }

    private void pass(String label) { results.add("PASS " + label); }

    private static void expectIo(Checked action) throws IOException {
        try {
            action.run();
        } catch (IOException expected) {
            return;
        }
        throw new AssertionError("Expected input rejection");
    }

    private interface Checked { void run() throws IOException; }

    private static void require(boolean condition) {
        if (!condition) throw new AssertionError("Synthetic probe invariant");
    }

    private static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    private static String repeat(char c, int count) {
        char[] chars = new char[count];
        Arrays.fill(chars, c);
        return new String(chars);
    }

    private static String repeatText(String text, int count) {
        StringBuilder builder = new StringBuilder(text.length() * count);
        for (int i = 0; i < count; i++) builder.append(text);
        return builder.toString();
    }

    private static String nest(int depth, int shape) {
        StringBuilder open = new StringBuilder();
        char[] close = new char[depth];
        for (int i = 0; i < depth; i++) {
            boolean object = shape == 1 || (shape == 2 && i % 2 == 1);
            open.append(object ? "{\"x\":" : "[");
            close[depth - i - 1] = object ? '}' : ']';
        }
        return open.append('0').append(close).toString();
    }

    private static byte[] largeString(int length) {
        byte[] data = new byte[length];
        Arrays.fill(data, (byte) 'a');
        byte[] prefix = bytes("[{\"unknown\":\"");
        byte[] suffix = bytes("\"}]");
        System.arraycopy(prefix, 0, data, 0, prefix.length);
        System.arraycopy(suffix, 0, data, length - suffix.length, suffix.length);
        return data;
    }
}
