import static epp.value.EppValue.NOTHING;
import static epp.value.EppValue.bool;
import static epp.value.EppValue.number;
import static epp.value.EppValue.string;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Map;

import javax.imageio.ImageIO;
import javax.swing.ImageIcon;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

import epp.ast.Expr;
import epp.lib.Call;
import epp.lib.Context;
import epp.lib.EppLibrary;
import epp.lib.Library;
import epp.lib.TypeBuilder;
import epp.value.EppValue;

/**
 * A small 2D graphics library.
 *
 *   cite graphics.
 *
 *   a pic equals canvas using 200 and 120.
 *   pic's color equals "red".
 *   pic draw filled circle at 100 by 60 with radius 40.
 *   pic draw line from 0 by 0 to 199 by 119.
 *   pic save using "picture.png".
 *
 * It shows every layer of the library API: a function (rgb), a custom type with properties and methods
 * (canvas), and custom syntax (the "draw" sentences).
 */
public class GraphicsLib extends EppLibrary {

    // Step 1: the Java class behind the EPP type. It knows nothing about EPP.

    public static class Canvas {
        final BufferedImage image;
        final Graphics2D pen;
        Color color = Color.BLACK;
        float thickness = 1;

        Canvas(int width, int height) {
            image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            pen = image.createGraphics();
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            pen.setColor(Color.WHITE);              // start with a white page
            pen.fillRect(0, 0, width, height);
            pen.setColor(color);
        }

        void setColor(Color color) {
            this.color = color;
            pen.setColor(color);
        }

        void stroke() {
            pen.setStroke(new BasicStroke(thickness, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        }

        void line(double x1, double y1, double x2, double y2) {
            stroke();
            pen.draw(new Line2D.Double(x1, y1, x2, y2));
        }

        void rectangle(double x, double y, double width, double height, boolean filled) {
            stroke();
            Rectangle2D shape = new Rectangle2D.Double(x, y, width, height);
            if (filled) pen.fill(shape); else pen.draw(shape);
        }

        void circle(double x, double y, double radius, boolean filled) {
            stroke();
            Ellipse2D shape = new Ellipse2D.Double(x - radius, y - radius, radius * 2, radius * 2);
            if (filled) pen.fill(shape); else pen.draw(shape);
        }

        void text(String text, double x, double y) {
            pen.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 16));
            pen.drawString(text, (float) x, (float) y);
        }
    }

    // Step 2: colors. Names like "red", or hex like "#ff8800".

    private static final Map<String, Color> NAMED = Map.ofEntries(
        Map.entry("black", Color.BLACK), Map.entry("white", Color.WHITE), Map.entry("red", Color.RED),
        Map.entry("green", new Color(0, 160, 0)), Map.entry("blue", Color.BLUE), Map.entry("yellow", Color.YELLOW),
        Map.entry("orange", Color.ORANGE), Map.entry("purple", new Color(128, 0, 128)), Map.entry("pink", Color.PINK),
        Map.entry("gray", Color.GRAY), Map.entry("cyan", Color.CYAN), Map.entry("magenta", Color.MAGENTA),
        Map.entry("brown", new Color(139, 69, 19)));

    private static Color parseColor(String text, Call call) {
        String name = text.trim().toLowerCase();

        if (NAMED.containsKey(name)) return NAMED.get(name);

        if (name.matches("#[0-9a-f]{6}")) return new Color(Integer.parseInt(name.substring(1), 16));

        throw call.error("ValueError", "I don't know the color '" + text + "'.",
            "Use a name like \"red\" (" + String.join(", ", NAMED.keySet().stream().sorted().toList())
                + ") or hex like \"#ff8800\".");
    }

    private static String hex(Color color) {
        return String.format("#%02x%02x%02x", color.getRed(), color.getGreen(), color.getBlue());
    }

    private static int channel(Call c, int index) {
        double value = c.number(index);
        if (value < 0 || value > 255) {
            throw c.error("ValueError", "A color channel must be from 0 to 255, but this is " + value + ".",
                "Use numbers from 0 to 255.");
        }
        return (int) Math.round(value);
    }

    private static int canvasSize(Call c, int index) {
        double size = c.number(index);
        if (size < 1 || size > 4000 || size != Math.floor(size)) {
            throw c.error("ValueError", "A canvas side must be a whole number from 1 to 4000, but this is " + size + ".",
                "Try something like: canvas using 400 and 300.");
        }
        return (int) size;
    }

    // Step 3: describe the library.

    @Override
    public String id() {
        return "graphics";
    }

    @Override
    protected void register(Library lib) {

        // A plain function: rgb using 255, 128, 0   ->   "#ff8000"
        lib.function("rgb", 3, c -> string(hex(new Color(channel(c, 0), channel(c, 1), channel(c, 2)))));

        // The canvas type: a Java class, wrapped.
        TypeBuilder<Canvas> canvas = lib.type("canvas", Canvas.class)
            .create(2, c -> new Canvas(canvasSize(c, 0), canvasSize(c, 1)))     // canvas using 200 and 120

            // properties:   pic's width   pic's color equals "red".
            .numberProperty("width", cv -> cv.image.getWidth())                  // read-only
            .numberProperty("height", cv -> cv.image.getHeight())                // read-only
            .numberProperty("thickness", cv -> cv.thickness, (cv, v) -> cv.thickness = (float) Math.max(0.5, v))
            .property("color", cv -> string(hex(cv.color)),
                (cv, v, call) -> {
                    if (!v.isString()) throw call.error("TypeError", "A color is text, like \"red\" or \"#ff8800\".", "Use text.");
                    cv.setColor(parseColor(v.asString(), call));
                })

            // methods:   pic segment using 0, 0, 50, 50.
            .method("background", 1, (cv, c) -> {
                Color previous = cv.color;
                cv.setColor(parseColor(c.string(0), c));
                cv.pen.fillRect(0, 0, cv.image.getWidth(), cv.image.getHeight());
                cv.setColor(previous);
                return NOTHING;
            })
            .method("segment", 4, (cv, c) -> { cv.line(c.number(0), c.number(1), c.number(2), c.number(3)); return NOTHING; })
            .method("rectangle", 4, (cv, c) -> { cv.rectangle(c.number(0), c.number(1), c.number(2), c.number(3), false); return NOTHING; })
            .method("filled rectangle", 4, (cv, c) -> { cv.rectangle(c.number(0), c.number(1), c.number(2), c.number(3), true); return NOTHING; })
            .method("circle", 3, (cv, c) -> { cv.circle(c.number(0), c.number(1), c.number(2), false); return NOTHING; })
            .method("filled circle", 3, (cv, c) -> { cv.circle(c.number(0), c.number(1), c.number(2), true); return NOTHING; })
            .method("text", 3, (cv, c) -> { cv.text(c.string(0), c.number(1), c.number(2)); return NOTHING; })
            .method("plot", 2, (cv, c) -> { cv.rectangle(c.number(0), c.number(1), 1, 1, true); return NOTHING; })
            .method("pixel", 2, (cv, c) -> {
                int x = c.index(0, cv.image.getWidth());
                int y = c.index(1, cv.image.getHeight());
                return string(hex(new Color(cv.image.getRGB(x, y))));
            })
            .method("save", 1, (cv, c) -> {
                try {
                    ImageIO.write(cv.image, "png", new File(c.string(0)));
                } catch (IOException e) {
                    throw c.error("FileError", "I couldn't save '" + c.string(0) + "': " + e.getMessage(), "Check the folder exists.");
                }
                return NOTHING;
            })
            .method("show", 0, (cv, c) -> {
                if (GraphicsEnvironment.isHeadless()) {
                    throw c.error("DisplayError", "There is no screen to show a window on.", "Use 'save' to write a picture file instead.");
                }
                SwingUtilities.invokeLater(() -> {
                    JFrame window = new JFrame("English++ canvas");
                    window.add(new JLabel(new ImageIcon(cv.image)));
                    window.pack();
                    window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
                    window.setVisible(true);
                });
                return NOTHING;
            })
            .display(cv -> "canvas " + cv.image.getWidth() + " by " + cv.image.getHeight());

        // Step 4: custom syntax. "draw" becomes a sentence you can write after a canvas:
        //
        //   pic draw circle at 50 by 50 with radius 20.
        //   pic draw filled rectangle from 10 by 10 to 60 by 40.
        //   pic draw line from 0 by 0 to 100 by 100.
        //   pic draw text "Hello" at 10 by 20.

        lib.verb("draw", (target, p) -> {
            boolean filled = p.acceptWord("filled");

            if (p.acceptWord("line")) {
                Expr[] a = corners(p);                          // from x by y to x by y
                return ctx -> canvasOf(ctx, target).line(num(ctx, a[0]), num(ctx, a[1]), num(ctx, a[2]), num(ctx, a[3]));
            }

            if (p.acceptWord("rectangle")) {
                Expr[] a = corners(p);
                return ctx -> {
                    double x1 = num(ctx, a[0]), y1 = num(ctx, a[1]), x2 = num(ctx, a[2]), y2 = num(ctx, a[3]);
                    canvasOf(ctx, target).rectangle(Math.min(x1, x2), Math.min(y1, y2), Math.abs(x2 - x1), Math.abs(y2 - y1), filled);
                };
            }

            if (p.acceptWord("circle")) {
                p.expectWord("at");
                Expr x = p.expression();
                p.expectWord("by");
                Expr y = p.expression();
                p.expectWord("with");
                p.acceptWord("radius"); // the word "radius" is optional
                Expr radius = p.expression();
                return ctx -> canvasOf(ctx, target).circle(num(ctx, x), num(ctx, y), num(ctx, radius), filled);
            }

            if (p.acceptWord("text")) {
                Expr words = p.expression();
                p.expectWord("at");
                Expr x = p.expression();
                p.expectWord("by");
                Expr y = p.expression();
                return ctx -> {
                    EppValue value = ctx.eval(words);
                    canvasOf(ctx, target).text(value.toString(), num(ctx, x), num(ctx, y));
                };
            }

            throw p.error("SyntaxError", "I don't know how to draw that.",
                "Try: draw line ..., draw rectangle ..., draw circle ..., or draw text ...");
        });
    }

    // "from X by Y to X by Y" as four expressions.
    private static Expr[] corners(epp.lib.ParserApi p) {
        p.expectWord("from");
        Expr x1 = p.expression();
        p.expectWord("by");
        Expr y1 = p.expression();
        p.expectWord("to");
        Expr x2 = p.expression();
        p.expectWord("by");
        Expr y2 = p.expression();
        return new Expr[] {x1, y1, x2, y2};
    }

    private static Canvas canvasOf(Context ctx, Expr target) {
        return ctx.nativeOf(target, Canvas.class);
    }

    private static double num(Context ctx, Expr expression) {
        EppValue value = ctx.eval(expression);
        if (!value.isNumber()) {
            throw ctx.error("TypeError", "Expected a number here, but found a " + value.typeName() + ".", "Use a number.");
        }
        return value.asNumber();
    }
}
