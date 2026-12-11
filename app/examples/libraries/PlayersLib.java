import static epp.value.EppValue.NOTHING;
import static epp.value.EppValue.number;

import java.util.ArrayList;
import java.util.List;

import epp.lib.EppLibrary;
import epp.lib.Library;
import epp.lib.TypeBuilder;

/** An example library with two custom types: a player, and a squad that holds players. */
public class PlayersLib extends EppLibrary {

    public static class Player {
        double x, y;
        String name = "nobody";
    }

    public static class Squad {
        final List<Player> members = new ArrayList<>();
    }

    @Override
    public String id() {
        return "players";
    }

    @Override
    protected void register(Library lib) {
        TypeBuilder<Player> player = lib.type("player", Player.class)
            .create(c -> new Player())
            .numberProperty("x", p -> p.x, (p, v) -> p.x = v)
            .numberProperty("y", p -> p.y, (p, v) -> p.y = v)
            .stringProperty("name", p -> p.name, (p, v) -> p.name = v)
            .property("distance", p -> number(Math.hypot(p.x, p.y)))
            .method("move", 2, (p, c) -> {
                p.x += c.number(0);
                p.y += c.number(1);
                return NOTHING;
            })
            .display(p -> p.name + " at " + number(p.x) + ", " + number(p.y));

        lib.type("squad", Squad.class)
            .create(c -> new Squad())
            .method("recruit", 1, (s, c) -> {
                s.members.add(c.nativeOf(0, Player.class));
                return NOTHING;
            })
            .length(s -> s.members.size())
            .contains((s, v) -> player.unwrap(v) != null && s.members.contains(player.unwrap(v)))
            .item((s, c) -> player.wrap(s.members.get(c.index(0, s.members.size()))))
            .items(s -> s.members.stream().map(player::wrap).toList())
            .display(s -> "squad of " + s.members.size());

        lib.function("spawn player", 0, c -> player.wrap(new Player()));
    }
}
