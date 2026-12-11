import static epp.value.EppValue.list;
import static epp.value.EppValue.nativeValue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import epp.ast.Expr;
import epp.lib.Call;
import epp.lib.EppLibrary;
import epp.lib.EppNative;
import epp.lib.Library;
import epp.value.EppValue;

/**
 * An example library with new syntax:
 *
 *   a dict equals dictionary with 1 as "hello", 2 as "world", and 3 as "!".
 *   dict define 4 as "hello world!".
 *   dict forget 1.
 */
public class DictionariesLib extends EppLibrary {

    // The dictionary itself. It implements EppNative directly, because it has no ordinary Java class to wrap.
    static final class Dict implements EppNative {
        final Map<EppValue, EppValue> map = new LinkedHashMap<>();

        @Override public String typeName() { return "dictionary"; }

        @Override
        public String display() {
            List<String> pairs = new ArrayList<>();
            map.forEach((k, v) -> pairs.add(k + ": " + v));
            return "{" + String.join(", ", pairs) + "}";
        }

        @Override
        public EppValue callMethod(String name, Call call) {
            return switch (name) {
                case "keys" -> list(new ArrayList<>(map.keySet()));
                case "values" -> list(new ArrayList<>(map.values()));
                default -> null;
            };
        }

        @Override public EppValue length(Call call) { return EppValue.number(map.size()); }

        @Override public Boolean contains(EppValue key, Call call) { return map.containsKey(key); }

        // "dict get 3" and "item 3 of dict": look a key up. 
        @Override
        public EppValue item(Call call) {
            EppValue found = map.get(call.arg(0));
            if (found == null) {
                throw call.error("KeyError", "The dictionary has no key " + call.arg(0) + ".",
                    "Check with: if my dict contains " + call.arg(0) + " then ...");
            }
            return found;
        }

        // "for each in dict" walks the keys. 
        @Override public List<EppValue> items(Call call) { return new ArrayList<>(map.keySet()); }
    }

    @Override
    public String id() {
        return "dictionaries";
    }

    @Override
    protected void register(Library lib) {
        lib.keyword("as");

        // dictionary -> an empty one
        // dictionary with 1 as "a", 2 as "b", and 3 as "c"
        lib.operand("dictionary", p -> {
            List<Expr> keys = new ArrayList<>();
            List<Expr> values = new ArrayList<>();

            if (p.acceptWord("with")) {
                do {
                    keys.add(p.expression());
                    p.expectWord("as");
                    values.add(p.expression());
                } while (p.acceptSeparator());
            }

            return ctx -> {
                Dict dict = new Dict();
                for (int i = 0; i < keys.size(); i++) {
                    dict.map.put(ctx.eval(keys.get(i)).copyForAssignment(), ctx.eval(values.get(i)).copyForAssignment());
                }
                return nativeValue(dict);
            };
        });

        // my dict define 4 as "hello world!".
        lib.verb("define", (target, p) -> {
            Expr key = p.expression();
            p.expectWord("as");
            Expr value = p.expression();

            return ctx -> ctx.nativeOf(target, Dict.class).map.put(
                ctx.eval(key).copyForAssignment(), ctx.eval(value).copyForAssignment());
        });

        // my dict forget 4.
        lib.verb("forget", (target, p) -> {
            Expr key = p.expression();

            return ctx -> {
                Dict dict = ctx.nativeOf(target, Dict.class);
                EppValue k = ctx.eval(key);
                if (dict.map.remove(k) == null) {
                    throw ctx.error("KeyError", "The dictionary has no key " + k + " to forget.", "Check the spelling or the number.");
                }
            };
        });
    }
}
