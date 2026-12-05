import java.util.LinkedHashMap;
import kotlinx.serialization.SerializationException;
import kotlinx.serialization.json.Json;
import kotlinx.serialization.json.JsonArray;
import kotlinx.serialization.json.JsonObject;
import kotlinx.serialization.json.JsonPrimitive;
import kotlinx.serialization.json.JsonKt;
import kotlin.Unit;

class Probe {
    public static void main(String[] args) {
        Json json = JsonKt.Json(Json.Default, builder -> {
            builder.setLenient(false);
            builder.setAllowComments(false);
            builder.setAllowTrailingComma(false);
            builder.setAllowSpecialFloatingPointValues(false);
            builder.setCoerceInputValues(false);
            builder.setExceptionsWithDebugInfo(false);
            builder.setMaxNestingDepth(32);
            return Unit.INSTANCE;
        });
        var cases = new LinkedHashMap<String, String>();
        cases.put("valid control", "[{\"field\":\"value\",\"number\":3,\"bool\":false,\"none\":null}]");
        cases.put("unquoted key", "[{field:\"value\"}]");
        cases.put("unquoted unknown scalar", "[{\"field\":garbage}]");
        cases.put("special NaN", "[{\"field\":NaN}]");
        cases.put("special Infinity", "[{\"field\":Infinity}]");
        cases.put("invalid leading zero", "[{\"field\":01}]");
        cases.put("invalid leading plus", "[{\"field\":+1}]");
        cases.put("unescaped LF in string", "[{\"field\":\"row\nbreak\"}]");
        cases.put("unescaped NUL in string", "[{\"field\":\"row" + (char)0 + "break\"}]");
        cases.put("escaped LF in string", "[{\"field\":\"row\\nbreak\"}]");
        cases.put("comment between tokens", "[/* comment */{}]");
        cases.put("inline comment-like token", "[{\"field\":/*x*/1}]");
        cases.put("trailing comma", "[{},]");
        cases.put("concatenated documents", "[][]");
        cases.put("trailing garbage", "[]end");
        cases.put("whitespace only", " \t\r\n");
        cases.put("arrays level 31", "[".repeat(31) + "0" + "]".repeat(31));
        cases.put("arrays level 32", "[".repeat(32) + "0" + "]".repeat(32));
        cases.put("unknown mixed depth 31", "[{\"unknown\":" + "[".repeat(29) + "0" + "]".repeat(29) + "}]");
        cases.put("unknown mixed depth 32", "[{\"unknown\":" + "[".repeat(30) + "0" + "]".repeat(30) + "}]");
        cases.put("invalid scalar hidden by duplicate", "[{\"stationuuid\":garbage,\"stationuuid\":\"second\"}]");
        cases.put("arrays level 33", "[".repeat(33) + "0" + "]".repeat(33));
        cases.put("unknown mixed depth 33", "[{\"unknown\":" + "[".repeat(31) + "0" + "]".repeat(31) + "}]");
        for (var entry : cases.entrySet()) {
            try {
                json.parseToJsonElement(entry.getValue());
                System.out.println(entry.getKey() + " = ACCEPTED");
            } catch (SerializationException e) {
                System.out.println(entry.getKey() + " = REJECTED (" + e.getClass().getSimpleName() + ")");
            }
        }
        var tree = (JsonArray) json.parseToJsonElement("[{\"stationuuid\":\"first\",\"stationuuid\":\"second\",\"url_resolved\":\"first\",\"url_resolved\":\"second\"}]");
        var object = (JsonObject) tree.get(0);
        for (var field : new String[] {"stationuuid", "url_resolved"}) {
            var value = (JsonPrimitive) object.get(field);
            System.out.println("duplicate " + field + " last value wins = " + value.getContent().equals("second"));
        }
    }
}
