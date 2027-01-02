# English++

**A lite esolang built around programming in (almost) plain English.**

<div align="center">
<img src="icons/epp.ico" alt="English++ Logo" width="180">
</div>

English++ (EPP) is an interpreted programming language written in Java. It's a **lite esolang** built around an unusual idea: what if programming looked a little more like writing in English?

Instead of relying on conventional programming syntax, E++ uses words and phrases to express instructions. Variables can be declared with `a`, values can be assigned with `equals`, and output can be produced with `print`.

```epp
a greeting equals "Hello, world!".

print greeting.
```

That's the general idea. English++ takes familiar programming concepts and gives them an English-inspired twist.

It's not intended to replace mainstream languages or compete with them. It's an experiment in language design, with a deliberately unconventional approach to syntax.

But that doesn't mean it's just a toy interpreter. Underneath the English-like surface is a proper programming language with its own lexer, parser, runtime, type system, and extensible library system.

English++ supports variables, expressions, conditions, loops, functions, objects, error handling, and more. It also has custom libraries, user-defined object types, and dialects that can change the vocabulary of the language.

In other words, it's a little strange, a little impractical, and a lot of fun to experiment with.

---

## Contents

- [Features](#features)
- [Getting Started](#getting-started)
- [Your First Program](#your-first-program)
- [The Language](#the-language)
- [Libraries](#libraries)
- [Dialects](#dialects)
- [Command-Line Usage](#command-line-usage)
- [VS Code Integration](#vs-code-integration)
- [Project Structure](#project-structure)
- [Building from Source](#building-from-source)
- [Troubleshooting](#troubleshooting)
- [Reserved Words](#reserved-words)
- [Contributing](#contributing)
- [License](#license)

---

## Features

English++ takes familiar programming concepts and expresses them in a somewhat less familiar way.

Some of its features include:

- **English-like syntax:** Write statements using words such as `equals`, `print`, `if`, `while`, and `otherwise`.
- **Flexible wording:** There are often several ways to express the same operation. `is`, `equal`, `set to`, `becomes`, and `will be` can all assign values. Verbs also support different tenses, such as `adds`, `added`, and `removes`.
- **Multi-word names:** Variables, functions, and methods can have names consisting of multiple words, such as `player health` or `calculate distance`.
- **Variables and types:** Supports numbers, text, true/false values, and `nothing`, with optional types and casting.
- **Mathematical expressions:** Arithmetic uses readable operators, with parentheses for grouping.
- **Control flow:** Includes conditions, `check` statements, `while` loops, counting loops, and collection loops.
- **Collections:** Optional libraries provide lists, grids, and arrays, including operations that work on every item at once.
- **Functions:** Define reusable functions using `to ... do ... done.`
- **Error handling:** Handle runtime errors using `try`, `catch`, and `else`, with friendly error messages and suggestions.
- **Objects:** Define custom object types, fields, and methods using essays.
- **Extensible libraries:** Add functionality through reusable EPP modules or Java libraries that can introduce functions, values, types, and even new syntax.
- **Custom dialects:** Change the vocabulary of the language. Write E++ like a pirate, or invent your own dialect using a simple text file.
- **VS Code support:** Includes syntax highlighting, `.epp` file recognition, a custom file icon, and a Run command.

Not every feature needs to be used in every program. Sometimes all you need is a couple of variables and a `print` statement. Other times, you can get considerably more complicated.

---

## Getting Started

### Installing English++ (Windows)

1. Run `EnglishPlusPlus-Setup.exe`.
2. Keep or change the installation folder (`C:\EnglishPlusPlus`).
3. Open a **new** terminal and run `english`.

You do not need Java installed: the installer includes its own runtime. It adds English++ to your user PATH and, if VS Code is installed, also installs the extension and associates `.epp` files with it.

The installer works offline and does not require an internet connection.

**Windows SmartScreen:** The installer is not code-signed, so Windows may display a security warning. Choose "More info", then "Run anyway".

**Updating:** Run the newer installer over the existing installation. Your installed libraries, modules, and dialects are kept. If the library API has changed, run `english research` again for Java libraries.

**Uninstalling:** Use "Installed apps" in Windows settings, or run `uninstall.exe` from the installation folder.

---

## Your First Program

Let's start with the traditional first program.

Create a file called `hello.epp` and write:

```epp
a greeting equals "Hello, world!".

print greeting.
```

Save the file and run it using the English++ Run button in VS Code, or from a terminal:

```powershell
english hello.epp
```

The `.epp` extension is optional, so this also works:

```powershell
english hello
```

You should see:

```text
Hello, world!
```

Congratulations! You've just written your first English++ program.

---

## The Language

English++ has its own syntax, vocabulary, and rules. Although many statements resemble ordinary English, they're still part of a defined programming language, not unrestricted natural-language instructions.

The full language reference is available in [docs/LANGUAGE.md](docs/LANGUAGE.md).

Here's a small example showing some of the language's features:

```epp
cite lists.

the greeting equals "Hello".
to greet use name print greeting plus ", " plus name.

guests equals list of "Ada" and "Grace".
for guest in guests greet guest.

essay about Dog:
    header: age equals 1 as integer.
    body: to bark print "woof".
done.

rex equals Dog.
if rex's age is 1 do
    rex bark.
    rex's age inc.
done.
```

This example demonstrates several things:

- Declaring and using values.
- Defining and calling functions.
- Working with collections.
- Iterating over a list.
- Defining custom object types.
- Accessing object properties and calling methods.
- Using conditions and modifying values.

The syntax is unusual, but the underlying concepts should be familiar to anyone who has programmed before.

For a larger example, see [app/examples/showcase.epp](app/examples/showcase.epp), which demonstrates the language's features.

If you're updating programs written for version 0.2, see [CHANGELOG.md](CHANGELOG.md) for changes that may affect existing code.

---

## Libraries

One of the more substantial parts of English++ is its library system.

Libraries allow programs to use functionality that isn't part of the core language. They can be written in EPP itself or in Java, and Java libraries can even extend the language with entirely new syntax.

There are two main kinds of libraries:

1. **EPP libraries** — Reusable modules written in English++.
2. **Java libraries** — Java plugins that extend the interpreter itself.

The two can work together. An EPP library can depend on a Java library, and programs using the EPP library don't need to know which parts were implemented in Java.

### The `cite` Statement

Libraries are loaded using `cite`:

```epp
cite math.
cite math and shout.
cite math, shout, and graphics.
```

Some rules:

- `cite` sentences must appear at the **top** of the file, before anything else. The only exception is a `set dialect to ...` sentence, which may appear before them.
- Library names are lowercase.
- Citing the same library more than once is harmless. It is only loaded once.
- If a library cannot be found, the error message lists the available libraries and where the interpreter searched.

Library names can be used directly or qualified with the library's name using `'s`:

```epp
cite math.

print round 2.6.
- The same thing:
print math's round 2.6.
```

You can also give a library a shorter name using `as`. This creates another way to reference it without hiding its original name:

```epp
cite math as m.

print round 2.6.
print m's round 2.6.
print math's round 2.6.
```

Qualification is also useful when two libraries provide something with the same name.

For example, if two libraries both provide `size`, writing `size` asks you which one you mean. You can resolve the conflict with `one's size` or `two's size`.

A conflict that is never actually used is not an error. Your own variables also take priority over library names.

### The Built-in Math Library

English++ ships with a `math` library. Like other libraries, it must be cited before use:

```epp
cite math.

print sin 0.
print round 3.6.
print max using 3 and 9.
print pi.
print random.
```

The library includes:

| Name | Description |
| --- | --- |
| `sin`, `cos`, `tan` | Trigonometry (radians) |
| `round`, `floor`, `ceil` | Rounding |
| `abs` | Absolute value |
| `min using a and b` | Smaller of two numbers |
| `max using a and b` | Larger of two numbers |
| `random` | A random number from 0 up to 1 |
| `pi`, `e` | Mathematical constants |

As with other one-input functions, parentheses can be used to group an expression:

```epp
print round (2.4 plus 0.2).
```

### EPP Libraries

An EPP library is an ordinary `.epp` file containing functions and other declarations, along with a `share` sentence that specifies what other programs can access.

Anything that isn't shared stays private to the library.

For example, here's a library called `shapes.epp`:

```epp
cite math.

the pi times two equals pi times 2.

to square use number do
    give back number times number.
done.

to circle area use radius do
    give back round (pi times square using radius).
done.

essay about rectangle:
    header:
        a width equals 1.
        a height equals 1.
    body:
        to area do
            give back width times height.
        done.
    closing:
done.

share circle area, pi times two, and rectangle.
```

A program can then use the library:

```epp
cite shapes.

print circle area using 3.         - 28
print pi times two.                - 6.283185307179586

a box equals essay about rectangle using 4 and 5.
print box area.                    - 20
```

The `share` statement determines which declarations are accessible outside the library.

The following can be shared:

- Functions.
- Essays.
- Constants declared with `the`.

Variables cannot be shared.

#### How EPP Libraries Behave

There are a few details worth knowing about how libraries work:

- **Separate environments:** A library has its own variables, functions, and essays. They don't collide with declarations in the program using the library. For example, `square` in the example above is private.
- **Loaded once:** A library's top-level code runs the first time it is cited, regardless of how many files cite it. Its own `cite` statements are loaded first.
- **Explicit dependencies:** A library's dependencies are loaded through its own `cite` statements. These dependencies are not automatically passed on to programs using that library. If your program wants to use `round`, it must cite `math` itself.
- **Values can cross library boundaries:** An object returned from a library works in the calling program even if that program never directly cited the Java library that produced it.
- **Circular dependencies are detected:** Circular cites produce an error showing the dependency chain, such as `Circular cite: a cites b cites a.`
- **Library discovery:** A matching `name.epp` file next to the program is checked first, followed by the installed `modules` folder.

Library names must consist of lowercase letters and digits, such as `shapes`.

### Java Libraries

Java libraries allow developers to extend English++ with functionality that would be difficult or impractical to implement directly in EPP.

They're effectively plugins for the interpreter: they can add new capabilities without requiring anyone to modify the interpreter's source code.

A Java library can register:

- **Functions and constants**, which can be called using EPP syntax such as `tan 1`.
- **Custom value types**, with properties and methods that work with EPP's own `'s` and method syntax.
- **New syntax**, including keywords, expressions, and statements.

For example, a `players` library could provide a custom `player` type:

```epp
cite players.

a hero equals player.
hero's name equals "Ada".
hero's x equals 10.
hero move using 1 and 2.
print hero.
```

A different library, such as `dictionaries`, could introduce entirely new syntax:

```epp
cite dictionaries.

a dict equals dictionary with 1 as "hello", 2 as "world", and 3 as "!".
dict define 4 as "hello world!".
print dict get 4.
```

Library-defined values retain their type and identity wherever they go. They can be assigned to other names, passed to functions, returned from functions, stored in lists, essays, or inside other library values.

Writing a Java library takes one class.

For a step-by-step walkthrough, see the **library guide** (`README.md` in the library folder).

English++ also includes several example Java libraries:

- `ShoutLib.java`
- `PlayersLib.java`
- `DictionariesLib.java`

### Installing Libraries

English++ includes a command called `research` for installing libraries and dialects.

The general form is:

```powershell
english research <file>
```

Supported file types:

| File | Purpose | Installed into |
| --- | --- | --- |
| `.epp` | Installs an EPP library | `modules` |
| `.java` | Compiles and installs a Java library | `libs` |
| `.jar` | Installs a compiled Java library | `libs` |
| `.dialect` | Installs a language dialect | `dialects` |

Examples:

```powershell
english research shapes.epp
english research PlayersLib.java
english research PlayersLib.jar
english research casual.dialect
```

After installation, the library or dialect can be used by programs from any working directory.

The `research` command validates files before installing them. Invalid files are rejected with an explanation.

For example, it checks for:

- Java libraries without an `EppLibrary` class.
- Names that conflict with built-in libraries.
- Invalid dialect rules.
- EPP files containing syntax errors.

Installing a file with the same name again replaces the existing version, making the command useful for updating libraries as well.

To uninstall something, delete its file from the appropriate `libs`, `modules`, or `dialects` folder.

#### Where Things Are Installed

Installed files live in the English++ installation directory, next to `english.jar`.

See [Project Structure](#project-structure) for the directory layout.

You can use the `EPP_HOME` environment variable to specify a different installation directory.

#### Installing Java Source Libraries

When installing a `.java` library, English++ automatically compiles the source code.

The filename does not need to match the class inside it.

This requires a **JDK**, because a JRE alone does not include the Java compiler.

If you only have a JRE, you can compile the library separately and install the resulting `.jar` file instead. The library guide explains how.

---

## Dialects

One of the more unusual features of English++ is its support for custom dialects.

A dialect changes the **words** that the language understands without changing how the language actually works.

This means you can give familiar programming operations completely different names while keeping the same underlying language rules.

For example, here's a simple program in standard English++:

```epp
a gold equals 10.
print gold.
```

And here's the same idea using the built-in `pirate` dialect:

```epp
set dialect to pirate.
cite lists.

aye gold be 10.
bellow gold.
```

The standard words still work inside a dialect, so you can mix standard and custom vocabulary.

> Dialects change vocabulary: words and short phrases. They don't change punctuation, so periods and `do ... done` blocks stay the same.

### Selecting a Dialect

Use `set dialect to` as the **first sentence** of a program, before any `cite` statements:

```epp
set dialect to pirate.
```

A dialect only applies to the file that selects it. Each file chooses its own dialect.

### The Pirate Dialect

English++ includes a pirate dialect as an example of what can be done with the system.

Here's a longer program using it:

```epp
set dialect to pirate.
cite lists.

aye gold be 10.
aye crew be haul of 1, 2, and 3.

bellow gold.
crew stow 4.

should gold is greater than 5 tharfore bellow "rich".

fer mate in crew do
    bellow mate.
avast.

to hail use name text do
    hand over "ahoy " plus name text.
avast.
bellow hail using "matey".
```

Some of the vocabulary mappings are:

| Standard | Pirate | Standard | Pirate |
| --- | --- | --- | --- |
| `a`, `an` | `aye` | `list` | `haul` |
| `the` | `thar` | `add` | `stow` |
| `equals` | `be` | `remove` | `scuttle` |
| `print` | `bellow`, `shout` | `insert` | `slip` |
| `write` | `scrawl` | `clear` | `empty` |
| `read` | `hearken` | `item` | `booty` |
| `wait` | `belay` | `length` | `girth` |
| `wipe` | `swab` | `contains` | `holds` |
| `if` | `should` | `nothing` | `naught` |
| `then` | `tharfore` | `give back` | `hand over` |
| `while` | `whilst` | `cite` | `borrow` |
| `for` | `fer` | `share` | `lend` |
| `done` | `avast` | `check` | `ponder` |
| `leave` | `abandon` | `when` | `whence` |
| `skip` | `bypass` | | |

### Writing Your Own Dialect

Custom dialects are stored in plain text files ending in `.dialect`.

Each line specifies a standard English++ word or phrase, followed by the alternative words you want to use.

For example, a file called `casual.dialect` could contain:

```text
# casual.dialect
print = say, tell
equals = gets, is now
give back = hand back
```

The format is straightforward:

- The part before `=` is the standard English++ word or phrase.
- After `=`, list the alternative words, separated by commas.
- Each alternative can be one word or several words.
- Lines beginning with `#` are comments.
- New words can contain letters, digits, and underscores.

There are a few restrictions:

- A dialect cannot give a new meaning to a word EPP already uses on its own. For example, it cannot make `if` mean `print`.
- A single word cannot be assigned two different meanings.
- Invalid dialects are rejected, with an error identifying the file and line.

You can put a dialect file next to your program or install it so that every program can use it.

To install it:

```powershell
english research casual.dialect
```

Then select it in an EPP program:

```epp
set dialect to casual.

a x gets 4.
say x.
```

That's all it takes to give English++ a different vocabulary.

---

## Command-Line Usage

English++ can be run from the Windows terminal using the `english` command.

### Running a Program

```powershell
english hello.epp
```

The `.epp` extension is optional:

```powershell
english hello
```

You can also provide a full path:

```powershell
english "C:\My Programs\hello.epp"
```

### Installing a Library or Dialect

Use the `research` command:

```powershell
english research mylibrary.epp
```

For Java source libraries:

```powershell
english research MyLibrary.java
```

For compiled Java libraries:

```powershell
english research MyLibrary.jar
```

For dialects:

```powershell
english research mydialect.dialect
```

The `english` command is made available through the installation directory being added to your user PATH.

You can also run the interpreter directly through Java:

```powershell
java -jar english.jar hello.epp
```

---

## VS Code Integration

English++ includes a Visual Studio Code extension for working with `.epp` files.

The extension provides:

- EPP language recognition.
- Syntax highlighting.
- A custom file icon.
- A Run English++ editor command.
- A keyboard shortcut for running the current file.

### Running English++ in VS Code

1. Open a `.epp` file.
2. Save your changes.
3. Click the **Run English++** button in the editor toolbar.

The extension opens the integrated terminal and runs the current file using the installed English++ interpreter.

You can also run the command through the Command Palette:

`Run English++`

The default keyboard shortcut is:

`Ctrl + Shift + R`

---

## Project Structure

The default English++ installation directory is:

```text
C:\EnglishPlusPlus\
│
├── english.jar
├── English.bat
│
├── icons\
│   └── epp.ico
│
├── libs\
│   └── Java library JARs
│
├── modules\
│   └── EPP libraries
│
└── dialects\
    └── Custom dialect files
```

### Directory Descriptions

| Directory | Description |
| --- | --- |
| `libs` | Stores installed Java libraries. |
| `modules` | Stores installed EPP libraries. |
| `dialects` | Stores installed dialect definitions. |
| `icons` | Contains the `.epp` file icon. |

The interpreter discovers installed libraries and dialects from these directories, which are located next to `english.jar`.

To use another location, set the `EPP_HOME` environment variable.

### Source Layout

The source code is organized into the following structure:

```text
app/
├── build.gradle
├── examples/                   Example programs and library examples
└── src/main/
    ├── java/epp/
    │   ├── Main.java           Program entry point and research command
    │   ├── reader/              Lexer, Vocabulary, Parser, Interpreter
    │   ├── ast/                 Statement and expression nodes
    │   ├── token/               Token types
    │   ├── value/               EppValue: runtime values
    │   ├── runtime/             Environments, essays, objects, modules
    │   ├── errors/              Error reporting
    │   ├── lib/                 Library API, loader, installer
    │   └── builtin/             Built-in libraries (math)
    └── resources/               Built-in dialects and word forms
```

---

## Building from Source

To build English++ from source, you need:

- JDK 21.
- NSIS 3 (for building the Windows installer).

Set `JAVA_HOME` to your JDK installation and run:

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-21"
.\installer\build.ps1
java tests\RunTests.java java -jar build\stage\english.jar
```

The installer is written to `build\dist`.

On Linux, use:

```bash
installer/build.sh /path/to/windows-jdk
```

To test the installer on a clean machine or in Windows Sandbox:

```powershell
powershell -ExecutionPolicy Bypass -File installer\test-install.ps1 -Setup build\dist\EnglishPlusPlus-Setup.exe
```

### How the Interpreter Works

Underneath the English-like syntax, English++ uses a fairly conventional interpreter architecture.

Its main components are:

- **Lexer:** `Lexer`, with `Vocabulary` handling dialects.
- **Parser:** `Parser`, which produces an abstract syntax tree.
- **AST:** The statement and expression nodes representing the program.
- **Interpreter:** A tree-walking interpreter that executes the AST.
- **Runtime:** Handles environments, values, objects, and modules.
- **Library system:** Loads and installs EPP and Java libraries, with standard libraries in `builtin`.

The language may look a little different from most programming languages, but its implementation is built around familiar compiler and interpreter concepts.

---

## Troubleshooting

Here are some common problems and their solutions.

| Problem | What to do |
| --- | --- |
| `'english' is not recognized` | Open a **new** terminal after installing so the updated PATH is picked up. |
| `Unknown variable 'sin'` (or `round`, `cos`) with a note about a library | Functions such as `sin`, `cos`, and `round` belong to the `math` library. Add `cite math.` at the top. |
| `'cite' sentences must come first in your file` | Move every `cite` statement to the top, before other sentences. A `set dialect to ...` sentence may come before them. |
| `I couldn't find a library called 'x'` | Check the spelling, make sure the library is installed using `english research ...`, or check that `x.epp` is next to your program. The error message lists the Java libraries the interpreter knows about. |
| `'x' is a reserved word` | A reserved word cannot be used as a name by itself. Try a multi-word name such as `my list`, or choose another word. See [Reserved Words](#reserved-words). |
| `'x' is provided by more than one library you cited` | Specify which library you mean using `one's x` or `two's x`. |
| `Unknown variable 'x'` inside a `try` isn't caught | Unknown names are detected before the program runs. `try` catches errors that happen during execution. |
| An installed library isn't found | Libraries are stored next to `english.jar` (or in `EPP_HOME`). Check the `libs`, `modules`, or `dialects` directory. |
| `'x' is both a Java library and an EPP file` | Rename the `.epp` file so the name refers to only one library. |

---

## Reserved Words

English++ has reserved words that cannot be used as standalone identifiers.

For the complete list, see the end of [docs/LANGUAGE.md](docs/LANGUAGE.md#reserved-words).

---

## Contributing

English++ is an experimental language project, and contributions, suggestions, bug reports, and ideas are welcome.

If you find a bug or have an idea for a new feature, please open a GitHub issue.

If you want to contribute code:

1. Fork the repository.
2. Create a branch for your changes.
3. Test your changes.
4. Submit a pull request describing what you changed.

When contributing language features, try to preserve the central idea behind English++: an unconventional, English-inspired approach to programming without making the language unnecessarily complicated.

There's plenty of room to experiment with new ideas, libraries, dialects, and ways of expressing familiar programming concepts.

---

## License

See [LICENSE](LICENSE) for the license and terms of use.

---

**English++ is an ongoing experiment.** Its syntax, interpreter, libraries, and tooling will continue to evolve. Whether you're here to write something useful, build something ridiculous, or just see what happens when you make a programming language out of English, have fun with it.
