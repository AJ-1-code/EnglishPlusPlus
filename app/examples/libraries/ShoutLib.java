import static epp.value.EppValue.*;

import epp.lib.*;

public class ShoutLib extends EppLibrary {
    public String id() {
        return "shout";
    }

    protected void register(Library lib) {
        lib.function("shout", 1, c -> string(c.string(0).toUpperCase() + "!"));
        lib.function("make loud", 2, c -> string(c.string(0).repeat((int) c.number(1))));
        lib.function("explode", 0, c -> {
            throw new IllegalStateException("boom");
        });
        lib.constant("greeting", string("hello"));
    }
}
