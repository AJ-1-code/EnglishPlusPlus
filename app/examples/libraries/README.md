# Building Libraries for English++

This guide shows how to extend English++ with your own libraries. It lives in the `libs` folder, which is where
installed Java libraries are kept (`C:\EnglishPlusPlus\libs`).

English++ has two kinds of libraries:

| Kind              | Written in | Good for                                                              | Install                          |
| ----------------- | ---------- | --------------------------------------------------------------------- | -------------------------------- |
| **Java library**  | Java       | New functions, constants, value types, and syntax; talking to Java code | `english research MyLib.java`    |
| **EPP library**   | EPP        | Reusable code built from EPP itself                                   | `english research mylib.epp`     |

This guide is mostly about Java libraries, because they take the most explaining. It builds a complete **2D graphics
library** step by step, then lists the whole API. EPP libraries are covered briefly near the end.

## Contents

- [How it fits together](#how-it-fits-together)
- [Setup](#setup)
- [Quick start: a library in ten lines](#quick-start-a-library-in-ten-lines)
- [Worked example: a 2D graphics library](#worked-example-a-2d-graphics-library)
  - [What we are building](#what-we-are-building)
  - [Step 1: the plain Java class](#step-1-the-plain-java-class)
  - [Step 2: the library class](#step-2-the-library-class)
  - [Step 3: a function](#step-3-a-function)
  - [Step 4: a custom type with properties and methods](#step-4-a-custom-type-with-properties-and-methods)
  - [Step 5: errors](#step-5-errors)
  - [Step 6: custom syntax](#step-6-custom-syntax)
  - [Step 7: install it and try it](#step-7-install-it-and-try-it)
  - [Ideas for taking it further](#ideas-for-taking-it-further)
- [Reference](#reference)
- [Naming rules](#naming-rules)
- [Errors](#errors)
- [Packaging and installing](#packaging-and-installing)
- [EPP libraries](#epp-libraries)
- [Libraries and dialects](#libraries-and-dialects)
- [Pitfalls](#pitfalls)
- [Troubleshooting](#troubleshooting)
- [Complete source of the graphics library](#complete-source-of-the-graphics-library)

---

## How it fits together

A Java library is one class that extends `EppLibrary`. It describes what it offers (functions, constants, types, and
syntax) in one method, and English++ does the rest. You never edit the interpreter, the lexer, or the parser.

When a program says `cite graphics.`, English++:

1. Finds the library (built in, or a jar in the `libs` folder) and asks it to describe itself.
2. Makes its names and syntax available to **that file only**, before the file is parsed. So `canvas using 200 and 120` and
   `pic draw circle ...` are understood by the time the parser reaches them.
3. Runs your Java code when the program calls a function, reads a property, calls a method, or uses your syntax.

Values you create keep their identity everywhere: assigned to other names, passed to functions, returned from them,
stored in lists, essays, arrays, or other library values. A `canvas` is still the same canvas, with its methods and
properties, wherever it goes.

---

## Setup

You need:

- **English++**, installed. The interpreter is `english.jar` (in `C:\EnglishPlusPlus` after installing, and also after
  `gradlew jar` if you build from source).
- **A JDK, Java 21 or newer**, not just a JRE. Installing a library from a `.java` file compiles it, and only a JDK
  has the compiler. (With only a JRE, compile elsewhere and install the `.jar`; see [Packaging and installing](#packaging-and-installing).)

Your library's imports are **Java package names**, not folder paths:

```java
import epp.lib.*;                                  // EppLibrary, Library, Call, TypeBuilder, ...
import static epp.value.EppValue.*;                // number(...), string(...), bool(...), list(...), NOTHING
```

Do not write something like `import Users.you.documents.epp...`. The classes come from `english.jar`.

You can write the file anywhere, with any editor. To get code completion and error checking in an IDE, add `english.jar`
to the project's classpath (a "library" or "dependency"). You can also check it by hand:

```powershell
javac -cp C:\EnglishPlusPlus\english.jar MyLib.java
```

You don't have to do that to install it, though: `english research MyLib.java` compiles it for you.

---

## Quick start: a library in ten lines

Save this as `GreetingsLib.java` (any file name works; the class inside is what counts):

```java
import static epp.value.EppValue.*;

import epp.lib.*;

public class GreetingsLib extends EppLibrary {

    @Override
    public String id() {
        return "greetings";                       // what programs write after 'cite'
    }

    @Override
    protected void register(Library lib) {
        lib.function("greet", 1, c -> string("Hello, " + c.string(0) + "!"));
        lib.function("repeat text", 2, c -> string(c.string(0).repeat((int) c.number(1))));
        lib.constant("default name", string("friend"));
    }
}
```

Install it and use it:

```powershell
english research GreetingsLib.java
```

```epp
cite greetings.

print greet "Ada".
- prints Hello, Ada!
print greet default name.
- prints Hello, friend!
print repeat text using "ab" and 3.
- prints ababab
```

That is the whole pattern: **`id()`** names the library, and **`register`** describes it. Everything below is more of the
same: more things to register.

---

## Worked example: a 2D graphics library

### What we are building

A `graphics` library that lets an EPP program draw pictures. By the end this program works:

```epp
cite graphics.

a pic equals canvas using 200 and 120.

pic's color equals "red".
pic draw filled circle at 100 by 60 with radius 40.

pic's color equals "blue".
pic draw rectangle from 10 by 10 to 60 by 40.

pic's color equals "green".
pic's thickness equals 3.
pic draw line from 0 by 119 to 199 by 119.

pic text using "Hello", 70, 20.
print rgb using 255, 128, 0.
- prints #ff8000

pic save using "picture.png".
```

It uses every layer of the library API:

| Layer                         | In this library                                              |
| ----------------------------- | ------------------------------------------------------------ |
| A **function**                | `rgb using 255, 128, 0`                                      |
| A **custom type**             | `canvas`, a drawing surface                                  |
| **Properties**                | `pic's width`, `pic's color equals "red".`                   |
| **Methods**                   | `pic text using "Hi", 10, 20.`, `pic save using "a.png".`    |
| **Custom syntax**             | `pic draw circle at 100 by 60 with radius 40.`               |
| **Errors**                    | Unknown colors, bad sizes, drawing on the wrong thing        |

The finished source is in [the last section](#complete-source-of-the-graphics-library) and in
`examples/libraries/GraphicsLib.java`. We will build it up in pieces.

### Step 1: the plain Java class

Start with an ordinary Java class that knows nothing about English++. It holds an image and a pen, and it can draw:

```java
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
```

This is the key idea: **write your real logic as normal Java**, then describe how EPP should reach it. The class is a
`static` nested class here so the whole library fits in one `.java` file, which is what `english research` installs.

### Step 2: the library class

Now the class English++ looks for. It extends `EppLibrary` and has two methods:

```java
public class GraphicsLib extends EppLibrary {

    @Override
    public String id() {
        return "graphics";
    }

    @Override
    protected void register(Library lib) {
        // everything the library offers goes here
    }
}
```

- `id()` is the name programs write after `cite`. It must be lowercase letters and digits, start with a letter, and not
  be an English++ word.
- `register(Library lib)` is called once. You describe the library by calling methods on `lib`. Each returns `lib`
  (or a builder), so calls can be chained.

### Step 3: a function

A function takes some number of inputs and returns a value. Here is `rgb`, which builds a hex color from three channels:

```java
lib.function("rgb", 3, c -> string(hex(new Color(channel(c, 0), channel(c, 1), channel(c, 2)))));
```

`lib.function(name, arity, body)`: the **arity** is how many inputs it takes, and `c` is a `Call` holding them.

How a program writes a call depends on the arity:

| Arity | Written as                  | Example                       |
| ----- | --------------------------- | ----------------------------- |
| 0     | the name alone              | `random`                      |
| 1     | the name and a value        | `tan 1`, or `tan using 1`     |
| 2+    | the name, `using`, the values | `rgb using 255, 128, 0`     |

The `Call` gives you the inputs, already type-checked:

```java
private static int channel(Call c, int index) {
    double value = c.number(index);              // wrong type? EPP reports a normal TypeError for you
    if (value < 0 || value > 255) {
        throw c.error("ValueError", "A color channel must be from 0 to 255, but this is " + value + ".",
            "Use numbers from 0 to 255.");
    }
    return (int) Math.round(value);
}
```

`c.number(i)`, `c.string(i)`, `c.bool(i)`, `c.list(i)` return the Java value, or raise a friendly error pointing at the
user's code if the input is the wrong kind. Return values are made with `number(...)`, `string(...)`, `bool(...)`,
`list(...)`, or `NOTHING` (from `import static epp.value.EppValue.*`).

Functions may have several-word names (`"repeat text"`, `"circle area"`), and constants work the same way:
`lib.constant("pi", number(Math.PI))`.

### Step 4: a custom type with properties and methods

`lib.type(name, JavaClass)` teaches EPP about your class. It returns a **builder** you chain calls on:

```java
TypeBuilder<Canvas> canvas = lib.type("canvas", Canvas.class)
    .create(2, c -> new Canvas(canvasSize(c, 0), canvasSize(c, 1)))     // canvas using 200 and 120
```

`.create(arity, factory)` makes the word `canvas` build one. With two inputs, a program writes
`canvas using 200 and 120`. (Use `.create(factory)` for no inputs, and the program writes just `canvas`.)

**Properties** are read with `pic's width` and changed with `pic's color equals "red".`:

```java
    .numberProperty("width", cv -> cv.image.getWidth())                  // read-only (no setter)
    .numberProperty("height", cv -> cv.image.getHeight())                // read-only
    .numberProperty("thickness", cv -> cv.thickness, (cv, v) -> cv.thickness = (float) Math.max(0.5, v))
    .property("color", cv -> string(hex(cv.color)),
        (cv, v, call) -> {
            if (!v.isString()) throw call.error("TypeError", "A color is text, like \"red\" or \"#ff8800\".", "Use text.");
            cv.setColor(parseColor(v.asString(), call));
        })
```

- With no setter, a property is **read-only**. Trying to change it gives an error for free.
- `numberProperty` and `stringProperty` check the type for you. Use the general `property(name, getter, setter)` when
  you want to validate or convert, as `color` does.

**Methods** are called as `pic segment using 0, 0, 50, 50.` The arity is checked for you:

```java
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
    .method("pixel", 2, (cv, c) -> {
        int x = c.index(0, cv.image.getWidth());      // checks 0 <= x < width, with EPP's normal IndexError
        int y = c.index(1, cv.image.getHeight());
        return string(hex(new Color(cv.image.getRGB(x, y))));
    })
```

Each method body gets the Java object (`cv`) and the `Call` (`c`), and returns a value, or `NOTHING` if there is nothing to
give back. The name `line` isn't used because `line` is already an English++ word (see [Naming rules](#naming-rules)).

Finally, say how a canvas prints:

```java
    .display(cv -> "canvas " + cv.image.getWidth() + " by " + cv.image.getHeight());
```

so that `print pic.` shows `canvas 200 by 120`.

Because `Canvas` is an object, English++ **shares** it, like essays: `a copy equals pic.` gives two names for one canvas.
If you want value semantics (a copy on assignment, like lists), add `.copyWith(canvas -> ...)` to the builder. Other
optional behaviors are `equalBy` (equality), `onClose` (what `close pic.` does), and `length`, `contains`, `item` and
`items` (so `length of x`, `x contains y`, `item 2 of x`, and `for ... in x` work). See the [reference](#reference).

Saving and showing the picture are methods too:

```java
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
```

`show` opens a window and returns at once. The program stays running until the window is closed.

### Step 5: errors

Mistakes in a user's program should produce a message that points at their code and says how to fix it. Build one with
`call.error(type, message, suggestion)` and **throw** it:

```java
private static Color parseColor(String text, Call call) {
    String name = text.trim().toLowerCase();

    if (NAMED.containsKey(name)) return NAMED.get(name);
    if (name.matches("#[0-9a-f]{6}")) return new Color(Integer.parseInt(name.substring(1), 16));

    throw call.error("ValueError", "I don't know the color '" + text + "'.",
        "Use a name like \"red\" (" + String.join(", ", NAMED.keySet().stream().sorted().toList())
            + ") or hex like \"#ff8800\".");
}
```

A user who writes `pic's color equals "chartreuse".` sees:

```text
ValueError on line 3: I don't know the color 'chartreuse'.
  3 | pic's color equals "chartreuse".
        ^^
  Suggestion: Use a name like "red" (black, blue, brown, cyan, gray, green, magenta, orange, pink, purple, red, white, yellow) or hex like "#ff8800".
```

Errors you raise this way can be caught by the program's own `try` and `catch`. If your code throws an ordinary Java
exception by accident, English++ turns it into a `LibraryError` instead of crashing, but a hand-written message is much
kinder. See [Errors](#errors).

### Step 6: custom syntax

Functions and methods already give you `pic circle using 100, 60, 40.` But you can make the language read like English.
A **verb** adds a sentence of the form *thing verb ...*. Here is `draw`:

```java
lib.verb("draw", (target, p) -> {
    boolean filled = p.acceptWord("filled");

    if (p.acceptWord("line")) {
        Expr[] a = corners(p);                          // from x by y to x by y
        return ctx -> canvasOf(ctx, target).line(num(ctx, a[0]), num(ctx, a[1]), num(ctx, a[2]), num(ctx, a[3]));
    }

    if (p.acceptWord("circle")) {
        p.expectWord("at");
        Expr x = p.expression();
        p.expectWord("by");
        Expr y = p.expression();
        p.expectWord("with");
        p.acceptWord("radius");                         // the word "radius" is optional
        Expr radius = p.expression();
        return ctx -> canvasOf(ctx, target).circle(num(ctx, x), num(ctx, y), num(ctx, radius), filled);
    }

    // ... rectangle and text work the same way ...

    throw p.error("SyntaxError", "I don't know how to draw that.",
        "Try: draw line ..., draw rectangle ..., draw circle ..., or draw text ...");
});
```

How this works, in two halves:

1. **Reading the sentence** (the code outside `ctx -> ...`). When a program says `pic draw circle at 100 by 60 with radius 40.`,
   EPP has already read `pic` (the **target**) and the word `draw`. Your code reads the rest with `p`, the `ParserApi`:

   | `p.` method            | Does                                                                        |
   | ---------------------- | --------------------------------------------------------------------------- |
   | `acceptWord("x")`      | If the next word is `x`, consume it and return true                         |
   | `expectWord("x")`      | Consume `x`, or report a syntax error                                       |
   | `expression()`         | Read a value, like `100`, or `x plus 5`                                     |
   | `operand()`            | Read just one value, with no operators after it                             |
   | `items()`              | Read several values joined by commas and `and`                              |
   | `acceptSeparator()`    | Consume `,` / `, and` / `and`, for your own lists                           |
   | `atWord("x")`, `atSentenceEnd()`, `peek()` | Look ahead without consuming                         |
   | `error(type, msg, hint)` | Build an error at the current place; throw it                             |

   You do **not** read the final period: EPP does that.

2. **Running it** (the `ctx -> ...` you return). This runs later, when the program reaches the sentence. `ctx` is the
   `Context`: `ctx.eval(expr)` computes a value, `ctx.nativeOf(target, Canvas.class)` evaluates the target and checks it is
   really a canvas, and `ctx.error(...)` raises an error.

   The `Expr` values you got from `p` are just handles. You never look inside them; you give them back to `ctx.eval`.

**Choose your words carefully.** This is the most common source of trouble, so read it twice:

- After a *variable name*, EPP reads any plain word as a **method name**. So in `draw circle at x by y radius r`, the `y radius` would be
  read as "call a method `radius` on `y`". That is why this syntax puts the core word `with` in front of `radius`:
  `... at 100 by 60 with radius 40`. The words `at`, `by`, `with`, `from` and `to` are built in, so they always end a value cleanly.
- If you really need your own marker word, register it with `lib.keyword("marker")`. Then it ends values cleanly, but it
  becomes a reserved word for every program that cites your library (a program can no longer name a variable `marker`).
  Reserve as few words as you can.
- Words registered with `lib.verb` and `lib.statement` are reserved automatically (`draw` is reserved for programs that
  cite `graphics`; other programs can still use `draw` as a name).

There are four ways to add syntax:

| Registration                      | Gives users                                   | Example                          |
| --------------------------------- | --------------------------------------------- | -------------------------------- |
| `lib.verb(word, (target, p) -> ...)`   | A sentence of the form *thing word ...*  | `pic draw circle at 5 by 5 with radius 2.` |
| `lib.statement(word, p -> ...)`   | A sentence that begins with a word            | `shout "hi".`                    |
| `lib.operand(name, p -> ...)`     | An expression that begins with a word         | `dictionary with 1 as "a"`       |
| `lib.keyword(word)`               | A reserved marker word                        | `as`                             |

For a custom type, `.syntax(p -> ...)` on the builder makes the type's own name start an expression (instead of `.create`).
`examples/libraries/DictionariesLib.java` uses all of these.

### Step 7: install it and try it

Save the finished source as `GraphicsLib.java` and run:

```powershell
english research GraphicsLib.java
```

```text
Installed library 'graphics' (2 functions, 0 constants, 1 syntax forms).
  Use it from any program with: cite graphics.
  Stored at C:\EnglishPlusPlus\libs\graphics.jar
```

Now any program, in any folder, can say `cite graphics.`. Try the program from [the start](#what-we-are-building). It writes
`picture.png`: a red filled circle, a blue rectangle outline, a green line along the bottom, and some text.

To check a result without opening the picture, read pixels back:

```epp
print pic pixel using 100, 60.
- prints #ff0000 (inside the red circle)
```

It works the same in every [dialect](#libraries-and-dialects):

```epp
set dialect to code.
import graphics;

var pic = canvas using 100 and 100;
pic's color = "red";
pic draw filled circle at 50 by 50 with radius 20;
pic save using "c.png";
```

On a computer with no screen (a server, say), `show` reports a `DisplayError` and the rest still works. Use `save`.

### Ideas for taking it further

- More shapes: `ellipse`, `polygon` (take a list of points with `c.list(0)`), `arc`.
- Color constants: `lib.constant("red", string("#ff0000"))`.
- `pic's font size`, using a property.
- Animation: a `frame` type that repeats `show`, driven by EPP's `wait` and loops.
- A grid helper: `pic grid using 20` drawing guide lines.
- Reading images in: `lib.function("load image", 1, ...)`.

---

## Reference

### `EppLibrary`

| Method                           | Purpose                                               |
| -------------------------------- | ----------------------------------------------------- |
| `String id()`                    | The name used after `cite`. Lowercase letters and digits, starting with a letter. |
| `void register(Library lib)`     | Describe the library. Called once.                    |

### `Library` (the `lib` you register on)

| Method                                         | Purpose                                                   |
| ---------------------------------------------- | --------------------------------------------------------- |
| `function(name, arity, body)`                  | A function. `body` is `c -> value`.                       |
| `constant(name, value)`                        | A named value, like `pi`.                                 |
| `type(name, JavaClass)`                        | A custom type. Returns a `TypeBuilder`.                   |
| `operand(name, parser)`                        | A custom expression that starts with `name`.              |
| `verb(word, parser)`                           | A custom sentence *target word ...*. Reserves `word`.     |
| `statement(word, parser)`                      | A custom sentence that starts with `word`. Reserves it.   |
| `keyword(word)`                                | Reserves a marker word.                                   |

### `Call` (inputs and error reporting)

| Method                         | Returns / does                                                           |
| ------------------------------ | ------------------------------------------------------------------------ |
| `count()`                      | How many inputs                                                          |
| `arg(i)`                       | The raw `EppValue`                                                       |
| `number(i)`, `string(i)`, `bool(i)`, `list(i)` | The Java value, or raises a TypeError for the user          |
| `index(i, size)`               | Input `i` as a whole number from `0` to `size - 1`, with EPP's IndexError |
| `nativeOf(i, JavaClass)`       | A custom-value input, as your Java object                                |
| `error(type, message, hint)`   | An error pointing at the user's code. **Throw it.**                      |

### `EppValue` (what flows through the program)

Create with `number(double)`, `string(String)`, `bool(boolean)`, `list(List<EppValue>)`, and the constant `NOTHING`.
Inspect with `isNumber()`, `isString()`, `isBoolean()`, `isList()`, `isGrid()`, `isObject()`, `isNative()`; read with
`asNumber()`, `asString()`, `asBoolean()`, `asList()`; `typeName()` names the kind. `toString()` is how it prints.
Lists you are given are not copied, so call `copyForAssignment()` on anything you keep.

### `TypeBuilder<T>` (what `lib.type(...)` returns)

| Method                                   | Purpose                                                              |
| ---------------------------------------- | -------------------------------------------------------------------- |
| `create(factory)` / `create(arity, factory)` | The word that creates one (`canvas using 200 and 120`)           |
| `syntax(parser)`                         | Custom syntax for creating one, instead of `create`                  |
| `numberProperty(name, getter[, setter])` | A number property. No setter means read-only.                        |
| `stringProperty(name, getter[, setter])` | A text property                                                      |
| `property(name, getter[, setter])`       | Any kind of property. The setter gets `(self, value, call)`.         |
| `method(name, arity, (self, call) -> v)` | A method; return `NOTHING` for none                                  |
| `display(self -> String)`                | How it prints                                                        |
| `equalBy(self -> key)`                   | Two values are equal when their keys are                             |
| `copyWith(self -> copy)`                 | Copy on assignment, like lists (otherwise shared)                    |
| `onClose(self -> ...)`                   | What `close x.` does                                                 |
| `length`, `contains`, `item`, `items`    | `length of x`, `x contains y`, `item 2 of x` / `x get 2`, `for ... in x` |
| `wrap(javaObject)`                       | Turn your object into an EPP value (use it in functions and methods) |
| `unwrap(value)`                          | Get your object back, or `null` if it is something else              |

### `EppNative` (full control)

`TypeBuilder` covers most types. For anything unusual, such as arrays or dictionaries, implement `EppNative` yourself and return
`EppValue.nativeValue(yourObject)`. Every hook has a default, and **returning `null` (or `false`) means "not supported"**, which
EPP reports as a normal error.

| Hook                                          | For                                              |
| --------------------------------------------- | ------------------------------------------------ |
| `typeName()`, `display()`                     | `type of x`, and how it prints                   |
| `copy()`                                      | Return `this` to share, or a copy for value semantics |
| `getProperty(name, call)`, `setProperty(name, value, call)` | `x's name`, `x's name equals ...`  |
| `callMethod(name, call)`                      | `x method using ...`                             |
| `length(call)`, `contains(item, call)`        | `length of x`, `x contains y`                    |
| `item(call)`, `setItem(value, call)`          | `x get 2`, `x get at using 1, 2`, `x set at using 1, 2 to v` |
| `items(call)`                                 | `for each in x`                                  |
| `arithmetic(operation, left, right, call)`    | `x plus 1`, `10 times x` (operation is `plus`, `minus`, `times`, `over`, `power`, `root`, `modulo`) |
| `close()`                                     | `close x.`                                       |

The built-in n-dimensional array (`2 by 3 by 3 array`) is written exactly this way.

### `ParserApi`, `Context`, and the syntax interfaces

See [Step 6](#step-6-custom-syntax) for `ParserApi` (the `p`) and `Context` (the `ctx`). The interfaces you pass to `lib` are
`OperandParser` (`p -> ExtExpr`), `VerbParser` (`(target, p) -> ExtStmt`), and `StatementParser` (`p -> ExtStmt`).
An `ExtExpr` is `ctx -> EppValue`, and an `ExtStmt` is `ctx -> { ... }`.

---

## Naming rules

| Thing                                      | Rule                                                                              |
| ------------------------------------------ | --------------------------------------------------------------------------------- |
| Library id                                 | Lowercase letters and digits, starting with a letter. Not an English++ word. Not `math`. |
| Function, constant, type, property, method names | Lowercase words (letters, digits, underscores, starting with a letter), separated by single spaces. **No word may be an English++ word.** |
| Keywords (`keyword`, `verb`, `statement`)  | A single word, not already an English++ word                                      |

"English++ word" means a reserved word, such as `line`, `item`, `list`, `add`, `get`, `set`, `to`, `from`, `by`, `at`,
`print`, `length`, `type`, `use`, or `end`. The full list is in the main README under **Reserved Words**. `english research`
tells you immediately if a name is not allowed, for example:

```text
ResearchError: the library in 'GraphicsLib.java' is invalid: 'line' (in 'line') is already a word in EPP and can't be used as a library name.
```

If you want the word anyway, use two words (`draw line`), or pick a synonym (`segment`).

A library's plain names (functions, constants, types) are *soft*: a program's own variable with the same name takes priority.
Keywords are *hard*: they are reserved in files that cite the library.

**Clashes.** Two libraries may provide a function or type with the same name. That is only a problem if a program uses it plainly,
and then EPP asks which one (`one's size` or `two's size`). Two libraries can't share a keyword, verb, or statement word; EPP
says so at the `cite`.

---

## Errors

| You want to report...           | Use                                           |
| ------------------------------- | --------------------------------------------- |
| A mistake while running         | `throw call.error(type, message, hint)`       |
| The same, inside custom syntax  | `throw ctx.error(type, message, hint)`        |
| A mistake in how the sentence is written | `throw p.error(type, message, hint)` (inside a parser) |

The `type` is just a word shown to the user. Reuse EPP's: `TypeError` (wrong kind of value), `ValueError` (right kind, bad
value), `IndexError`, `KeyError`, `ArityError`, `ImmutabilityError`, `FileError`. Write the **message** as what went
wrong and the **hint** as how to fix it.

Things to know:

- Always **throw** the error: `throw c.error(...)`.
- A Java exception you didn't catch becomes a `LibraryError` ("A library failed: ..."), and the program's `try` and `catch` can catch it.
- Never return `null` from a function or method; return `NOTHING`. (`null` is reported as a `LibraryError`.)
- Errors from library code show the user's line and file, as with any EPP error.

---

## Packaging and installing

### From source (easiest)

```powershell
english research MyLib.java
```

- One `.java` file with one public class that extends `EppLibrary`. Helper classes can be nested inside it, as `Canvas` is above.
- The file's name does not have to match the class inside.
- Running it again **replaces** the installed version, which is how you upgrade.

### From a jar (several files, or no JDK on the target)

Compile against `english.jar`, list your library class in a services file, and make a jar:

```powershell
javac -cp C:\EnglishPlusPlus\english.jar -d out MyLib.java
mkdir out\META-INF\services
echo MyLib> out\META-INF\services\epp.lib.EppLibrary
jar --create --file mylib.jar -C out .
english research mylib.jar
```

The services file `META-INF/services/epp.lib.EppLibrary` holds the **class name** of each library in the jar, one per line
(include the package, such as `com.example.MyLib`). A jar may hold several libraries.

### Where things go, and how to remove them

Installed libraries live in `libs`, next to `english.jar` (or in the folder named by the `EPP_HOME` environment variable).
To remove one, delete its `.jar` from `libs`. To share one, send the `.java` or `.jar` file; the other person runs
`english research` on it.

When English++ itself is updated, re-run `english research` on your library's source so it is built against the new version.

---

## EPP libraries

A library can also be written in English++. It is an ordinary `.epp` file: functions, plus a `share` sentence naming
what other programs may use.

```epp
cite math.

to circle area use radius do
    give back round (pi times radius times radius).
stop

share circle area.
```

Save it as `shapes.epp`, then `english research shapes.epp` (or keep it next to your program), and use it with
`cite shapes.` Anything not shared stays private. It runs once, when first cited, after the libraries it cites.
**An EPP library can build on a Java library**: `cite graphics.` inside `shapes.epp` makes `canvas` and `draw` available there, and
the canvases it returns work in the program that cites `shapes`: that program can read their properties and call their methods without citing `graphics`. (Custom *syntax*, such as `pic draw ...`, is only understood in files that cite the library themselves.)

See the main README, under **Libraries**, for the details.

---

## Libraries and dialects

Libraries and dialects are independent. A dialect changes how the standard words and symbols are written; your library's
functions, types, and syntax work in every dialect. `pic draw filled circle at 50 by 50 with radius 20;` works under
`set dialect to code.` just as `pic draw filled circle at 50 by 50 with radius 20.` works in standard EPP.

One thing to avoid: a library keyword (`verb`, `statement`, `keyword`) that is also a word a dialect uses. Pick distinctive
words.

---

## Pitfalls

| Pitfall | What happens | Fix |
| ------- | ------------ | --- |
| A marker word right after a variable (`... at x by y radius r`) | `y radius` is read as a method call | Put a core word first (`with radius`), or reserve it with `lib.keyword` |
| A name that is an English++ word (`line`, `item`, `add`) | `research` rejects the library | Use two words or a synonym |
| Keeping the `EppValue` of a list argument | The program's list changes under you | Call `copyForAssignment()` on what you keep |
| Returning `null` | `LibraryError` | Return `NOTHING` |
| Forgetting to `throw` an error you built | Nothing happens | `throw call.error(...)` |
| A `.java` file with several top-level classes | Only a single file is accepted | Nest the helpers, or build a jar |
| Reserving common words with `keyword` | Programs that cite you can't use them as names | Reserve as little as possible |
| Two libraries registering the same verb or keyword | EPP reports it at `cite` | Choose distinctive words |
| A program that already has a `graphics.epp` next to it | "both a Java library and an EPP file" | Rename one of them |

---

## Troubleshooting

| Message | Meaning |
| ------- | ------- |
| `compiling a .java file needs a JDK` | Install a JDK, or compile yourself and install the `.jar` |
| `has no class that extends EppLibrary` | The class must be `public`, concrete, and extend `EppLibrary` |
| `... is invalid: ... is already a word in EPP` | A name uses a reserved word; see [Naming rules](#naming-rules) |
| `'x' is a built-in library, so it can't be replaced` | Choose a different `id()` |
| `I couldn't find a library called 'x'` | It isn't installed, the `id()` differs from what you wrote, or the jar failed to load (the message lists failures) |
| `The library function 'x' failed: ...` | Your code threw an exception. Fix it, or raise a proper error with `call.error` |
| `package epp.lib does not exist` (in an IDE) | `english.jar` isn't on the IDE's classpath |

Test quickly: write a short `.epp` file that cites your library and uses each feature, then run `english test.epp`. Add
`debug thing.` to see a value's name, type, and display.

---

## Complete source of the graphics library

<details>
<summary>GraphicsLib.java</summary>

```java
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

    // ------------------------------------------------------------------------------------------
    // Step 1: the Java class behind the EPP type. It knows nothing about EPP.
    // ------------------------------------------------------------------------------------------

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

    // ------------------------------------------------------------------------------------------
    // Step 2: colors. Names like "red", or hex like "#ff8800".
    // ------------------------------------------------------------------------------------------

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

    // ------------------------------------------------------------------------------------------
    // Step 3: describe the library.
    // ------------------------------------------------------------------------------------------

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

        // ------------------------------------------------------------------------------------------
        // Step 4: custom syntax. "draw" becomes a sentence you can write after a canvas:
        //
        //   pic draw circle at 50 by 50 with radius 20.
        //   pic draw filled rectangle from 10 by 10 to 60 by 40.
        //   pic draw line from 0 by 0 to 100 by 100.
        //   pic draw text "Hello" at 10 by 20.
        // ------------------------------------------------------------------------------------------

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
                p.acceptWord("radius");                         // the word "radius" is optional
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

    /** "from X by Y to X by Y" as four expressions. */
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
```

</details>