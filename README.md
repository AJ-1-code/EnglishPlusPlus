# English++

<div align="center">

<img src="icons/epp.ico" alt="English++ Logo" width="180">

# English++

**A programming language that brings code closer to natural language.**

</div>

English++ (EPP) is an interpreted programming language built in Java. Its goal is to make programming feel more like writing instructions in English, without giving up the fundamental ideas that make programming powerful: variables, expressions, conditions, loops, functions, objects, and extensibility.

Instead of relying entirely on symbols and punctuation, English++ uses readable phrases to express operations.

```epp
a greeting equals "Hello, world!".

print greeting.
```

English++ also supports custom libraries (written in EPP or in Java), user-defined object types, and dialects that change the words the language understands.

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

English++ includes:

- **English-like syntax:** Write readable statements using words such as `equals`, `print`, `if`, `while`, and `otherwise`.
- **Flexible wording:** Say the same thing several ways: `is`, `equal`, `set to`, `becomes`, and `will be` all give a variable a value, and verbs work in other tenses (`adds`, `added`, `removes`).
- **Multi-word names:** Variables, functions, and methods can have names consisting of multiple words, such as `player health` or `calculate distance`.
- **Variables and types:** Numbers, text, true/false values and `nothing`, with optional types and casting.
- **Mathematical expressions:** Perform arithmetic with readable operators, and group with parentheses.
- **Control flow:** Use conditions, `check` statements, `while` loops, counting loops, and collection loops.
- **Optional collection libraries:** Lists, grids and arrays, with math on every item at once.
- **Functions:** Define reusable functions with `to ... do ... done.`
- **Error handling:** Handle runtime errors using `try`, `catch`, and `else`, and get friendly error messages with suggestions.
- **Object-oriented programming:** Define custom object types, fields, and methods using essays.
- **Extensible libraries:** Add new functionality through EPP libraries (reusable modules written in EPP) or Java libraries (plugins that add functions, values, types, and even new syntax).
- **Custom dialects:** Change the vocabulary of the language. Write EPP in pirate, or invent your own dialect with a simple text file.
- **VS Code support:** Syntax highlighting, `.epp` file recognition, a custom file icon, and a Run command.

---

## Getting Started

### Installing English++ (Windows)

1. Run `EnglishPlusPlus-Setup.exe`.
2. Keep or change the folder (`C:\EnglishPlusPlus`).
3. Open a **new** terminal and run `english`.

You do not need Java: the installer includes its own runtime. It adds English++ to your user PATH and, if VS Code is installed, adds the extension and opens `.epp` files with it. It needs no internet connection.

The installer is not code-signed, so Windows SmartScreen may warn you: choose "More info", then "Run anyway".

Updating: run the new installer over the old one. Libraries, modules and dialects you installed are kept. Run `english research` again for Java libraries if the library API changed.

Uninstalling: use "Installed apps" in Windows settings, or `uninstall.exe` in the install folder.

---

## Your First Program

Create a new file called `hello.epp`.

Write:

```epp
a greeting equals "Hello, world!".

print greeting.
```

Save the file and run it using the English++ Run button in VS Code, or from a terminal:

```powershell
english hello.epp
```

The `.epp` extension is optional, so `english hello` works too.

You should see:

```text
Hello, world!
```

Congratulations! You've written and executed your first English++ program.

---

## The Language

The full reference is in [docs/LANGUAGE.md](docs/LANGUAGE.md). A taste:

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

See [app/examples/showcase.epp](app/examples/showcase.epp) for a program that uses every feature, and [CHANGELOG.md](CHANGELOG.md) if you are updating programs written for 0.2.

---

## Libraries

One of English++'s most important features is its extensible library system.

There are two main kinds of libraries:

1. **EPP libraries** — Reusable modules written in English++.
2. **Java libraries** — Written in Java and used to extend the interpreter itself. They can add functions, constants, new kinds of values, and even new syntax.

The two work together: an EPP library can build on a Java library, and the programs that use it never need to know which parts were written in which language.

### The cite Statement

Libraries are loaded with `cite`:

```epp
cite math.
cite math and shout.
cite math, shout, and graphics.
```

Rules:

- `cite` sentences go at the **top** of the file, before anything else (only a `set dialect to ...` sentence may come before them).
- Library names are lowercase.
- Citing a library twice is harmless; it is loaded once.
- If a library can't be found, the error lists what is available and where it looked.

A library's names can be used as they are, or qualified with the library's name using `'s`:

```epp
cite math.

print round 2.6.
- the same thing:
print math's round 2.6.
```

Give a library a shorter name with `as`. This adds a second way to write it and hides nothing:

```epp
cite math as m.

print round 2.6.
print m's round 2.6.
print math's round 2.6.
```

Qualifying is also how you resolve a clash. If two libraries you cited both provide `size`, writing plain `size` asks you which one you mean, and you answer with `one's size` or `two's size`. (A clash that you never use is not an error.) Your own variables take priority over library names.

### The Built-in math Library

English++ ships with a `math` library. It must be cited before use:

```epp
cite math.

print sin 0.
print round 3.6.
print max using 3 and 9.
print pi.
print random.
```

| Name                       | Description                         |
| -------------------------- | ----------------------------------- |
| `sin`, `cos`, `tan`        | Trigonometry (radians)              |
| `round`, `floor`, `ceil`   | Rounding                            |
| `abs`                      | Absolute value                      |
| `min using a and b`        | Smaller of two numbers              |
| `max using a and b`        | Larger of two numbers               |
| `random`                   | A random number from 0 up to 1      |
| `pi`, `e`                  | Constants                           |

As with all one-input functions, use parentheses for an expression: `round (2.4 plus 0.2)`.

### EPP Libraries

An EPP library is an ordinary `.epp` file made of [functions](#functions), plus a `share` sentence naming what other programs may use. Anything not shared stays private.

`shapes.epp`:

```epp
cite math.

the pi times two equals pi times 2.

to square use number do
    give back number times number.
done.

to circle area use radius do
    give back round (pi times square using radius).
done.

essay about rectangle: header:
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

A program that uses it:

```epp
cite shapes.

print circle area using 3.         - 28
print pi times two.                - 6.283185307179586

a box equals essay about rectangle using 4 and 5.
print box area.                    - 20
```

What can be shared: functions, essays, and constants declared with `the`. Variables can't be shared.

How EPP libraries behave:

- **They have their own world.** A library's variables, functions, and essays are separate from the program's. `square` above is private, and the program can't call it or collide with it.
- **They run once.** A library's top-level code runs the first time it is cited, no matter how many files cite it. Its own `cite` sentences are loaded first.
- **Dependencies are just cites.** The `cite math.` at the top of `shapes.epp` loads what `shapes` needs. What a library cites is **not** passed on to the programs that use it: a program that wants `round` cites `math` itself.
- **Values flow freely.** An object returned from a library works in the program even if the program never cited the Java library that produced it.
- **Circular cites are reported**, with the chain: `Circular cite: a cites b cites a.`
- **Where files are found:** a `name.epp` next to the program is used first, then the installed `modules` folder (see [Installing Libraries](#installing-libraries)). A library's name must be lowercase letters and digits, such as `shapes`.

### Java Libraries

Java libraries allow developers to extend English++ with functionality that would be difficult or impractical to implement directly in EPP. They are plugins: they add to the language without anyone editing the interpreter.

A Java library can register:

- **Functions and constants**, called with natural syntax such as `tan 1`.
- **Custom value types** with properties and methods that work with EPP's own `'s` and method syntax.
- **New syntax:** keywords, expressions, and sentences of its own.

For example, a `players` library can provide a `player` type:

```epp
cite players.

a hero equals player.
hero's name equals "Ada".
hero's x equals 10.
hero move using 1 and 2.
print hero.
```

and a `dictionaries` library can add new syntax:

```epp
cite dictionaries.

a dict equals dictionary with 1 as "hello", 2 as "world", and 3 as "!".
dict define 4 as "hello world!".
print dict get 4.
```

Library-defined values keep their type and identity wherever they go: assigned to other names, passed to functions, returned from them, stored in lists, essays, or inside other library values.

Writing a Java library takes one class. See the **library guide** (`README.md` in the library folder) for a step-by-step walkthrough, and the example libraries that ship with English++: `ShoutLib.java`, `PlayersLib.java`, and `DictionariesLib.java`.

### Installing Libraries

English++ includes a command called `research` for installing libraries and dialects.

The general form is:

```powershell
english research <file>
```

Supported file types:

| File       | Purpose                              | Installed into |
| ---------- | ------------------------------------ | -------------- |
| `.epp`     | Installs an EPP library              | `modules`      |
| `.java`    | Compiles and installs a Java library | `libs`         |
| `.jar`     | Installs a compiled Java library     | `libs`         |
| `.dialect` | Installs a language dialect          | `dialects`     |

Examples:

```powershell
english research shapes.epp
english research PlayersLib.java
english research PlayersLib.jar
english research casual.dialect
```

After installation, the library or dialect can be used by programs from any working directory.

`research` checks what it installs and refuses anything invalid, with a message explaining why: a library with no `EppLibrary` class, a name that clashes with a built-in, an invalid dialect rule, or an `.epp` file with a syntax error. Installing a file with the same name again replaces the old version, which is also how you upgrade. To uninstall something, delete its file from the `libs`, `modules`, or `dialects` folder.

#### Where things are installed

Installed files live in the English++ folder, next to `english.jar` (see [Project Structure](#project-structure)). Set the `EPP_HOME` environment variable to use a different folder.

#### Installing Java source libraries

When installing a `.java` library, English++ compiles the source automatically. The file's name doesn't need to match the class inside it.

This requires a **JDK**, because a JRE alone does not include the Java compiler.

If you only have a JRE, you can compile the library separately and install its resulting `.jar` file instead (the library guide explains how).

---

## Dialects

English++ supports custom dialects that change the **words** the language understands. A dialect never changes how the language works, only how you say it.

For example, here is the same program in standard English++ and in the built-in `pirate` dialect:

```epp
a gold equals 10.
print gold.
```

```epp
set dialect to pirate.
cite lists.

aye gold be 10.
bellow gold.
```

The standard words always keep working inside a dialect, so you can mix them.

> Dialects change vocabulary: words and short phrases. They don't change punctuation, so periods and `do ... done` blocks stay the same.

### Selecting a dialect

Use `set dialect to` as the **first sentence** of a program (before any `cite`):

```epp
set dialect to pirate.
```

A dialect applies to the file that selects it. Each file chooses its own.

### The pirate dialect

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

| Standard   | Pirate                | Standard    | Pirate        |
| ---------- | --------------------- | ----------- | ------------- |
| `a`, `an`  | `aye`                 | `list`      | `haul`        |
| `the`      | `thar`                | `add`       | `stow`        |
| `equals`   | `be`                  | `remove`    | `scuttle`     |
| `print`    | `bellow`, `shout`     | `insert`    | `slip`        |
| `write`    | `scrawl`              | `clear`     | `empty`       |
| `read`     | `hearken`             | `item`      | `booty`       |
| `wait`     | `belay`               | `length`    | `girth`       |
| `wipe`     | `swab`                | `contains`  | `holds`       |
| `if`       | `should`              | `nothing`   | `naught`      |
| `then`     | `tharfore`            | `give back` | `hand over`   |
| `while`    | `whilst`              | `cite`      | `borrow`      |
| `for`      | `fer`                 | `share`     | `lend`        |
| `done`     | `avast`               | `check`     | `ponder`      |
| `leave`    | `abandon`             | `when`      | `whence`      |
| `skip`     | `bypass`              |             |               |

### Writing your own dialect

A dialect is a text file ending in `.dialect`. Each line says which standard words it is about, then the other ways to say them:

```text
# casual.dialect
print = say, tell
equals = gets, is now
give back = hand back
```

- The part before the `=` is standard English++ (one or more words).
- After the `=`, list the new ways to say it, separated by commas. Each can be one word or several words.
- Lines starting with `#` are comments.
- New words use letters, digits, and underscores.
- A dialect can't give a new meaning to a word EPP already uses on its own (it can't make `if` mean `print`), and can't give one word two meanings. Invalid dialects are rejected with the file and line.

Put the file next to your program, or install it for every program:

```powershell
english research casual.dialect
```

```epp
set dialect to casual.

a x gets 4.
say x.
```

---

## Command-Line Usage

English++ can be run from the Windows terminal.

### Running a program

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

### Installing a library or dialect

```powershell
english research mylibrary.epp
```

```powershell
english research MyLibrary.java
```

```powershell
english research mydialect.dialect
```

The `english` command is made available through the installation directory being added to PATH.

You can also run the interpreter directly with Java:

```powershell
java -jar english.jar hello.epp
```

---

## VS Code Integration

English++ includes a Visual Studio Code extension for `.epp` files.

The extension provides:

- EPP language recognition.
- Syntax highlighting.
- A custom file icon.
- A Run English++ editor command.
- A keyboard shortcut for running the current file.

### Running a program in VS Code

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

The installed English++ directory is:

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

### Directory descriptions

| Directory  | Description                           |
| ---------- | ------------------------------------- |
| `libs`     | Stores installed Java libraries.      |
| `modules`  | Stores installed EPP libraries.       |
| `dialects` | Stores installed dialect definitions. |
| `icons`    | Contains the `.epp` file icon.        |

The interpreter discovers installed libraries and dialects from these directories, which are found next to `english.jar`. Set the `EPP_HOME` environment variable to keep them somewhere else.

### Source layout

```text
app/
├── build.gradle
├── examples/                   Example programs (and examples/libraries for library examples)
└── src/main/
    ├── java/epp/
    │   ├── Main.java           Entry point: running programs and the research command
    │   ├── reader/             Lexer, Vocabulary, Parser, Interpreter
    │   ├── ast/                Statement and expression nodes
    │   ├── token/              Token types
    │   ├── value/              EppValue: the runtime values
    │   ├── runtime/            Environments, essays, objects, modules
    │   ├── errors/             Error reporting
    │   ├── lib/                The library API, loader, and installer
    │   └── builtin/            Built-in libraries (math)
    └── resources/              Built-in dialects and word forms
```

---

## Building from Source

You need a JDK 21 and, for the installer, NSIS 3.

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-21"
.\installer\build.ps1
java tests\RunTests.java java -jar build\stage\english.jar
```

The installer is written to `build\dist`. On Linux use `installer/build.sh /path/to/windows-jdk`. To check an installer on a clean machine or Windows Sandbox:

```powershell
powershell -ExecutionPolicy Bypass -File installer\test-install.ps1 -Setup build\dist\EnglishPlusPlus-Setup.exe
```

The interpreter is a lexer (`Lexer`, with `Vocabulary` for dialects), a parser producing a syntax tree (`Parser`, `ast`), a tree-walking interpreter (`Interpreter`), and a library system (`lib`, with the standard libraries in `builtin`).

---

## Troubleshooting

| Problem | What to do |
| ------- | ---------- |
| `'english' is not recognized` | Open a **new** terminal after installing so the updated PATH is picked up. |
| `Unknown variable 'sin'` (or `round`, `cos`) with a note about a library | Functions such as `sin`, `cos`, and `round` live in the `math` library. Add `cite math.` at the top. |
| `'cite' sentences must come first in your file` | Move every `cite` to the top, before other sentences. A `set dialect to ...` sentence may come before them. |
| `I couldn't find a library called 'x'` | Check the spelling, that the library is installed (`english research ...`), or that `x.epp` is next to your program. The message lists the Java libraries it knows. |
| `'x' is a reserved word` | A reserved word can't be a name by itself. Use two words (`my list`), or pick another word. See [Reserved Words](#reserved-words). |
| `'x' is provided by more than one library you cited` | Say which one: `one's x` or `two's x`. |
| `Unknown variable 'x'` inside a `try` isn't caught | Unknown names are found before the program runs. `try` catches errors that happen while it runs. |
| An installed library isn't found | Libraries are stored next to `english.jar` (or in `EPP_HOME`). Check the `libs`, `modules`, or `dialects` folder there. |
| `'x' is both a Java library and an EPP file` | Rename the `.epp` file, so the name refers to one thing. |

---

## Reserved Words

See the end of [docs/LANGUAGE.md](docs/LANGUAGE.md#reserved-words).

---

## Contributing

Contributions, suggestions, bug reports, and ideas are welcome!

If you find a bug or have an idea for improving English++, please open a GitHub issue.

If you want to contribute code:

1. Fork the repository.
2. Create a branch for your changes.
3. Make your changes.
4. Test your changes.
5. Submit a pull request describing what you changed.

When contributing language features, try to preserve the central goal of English++: making code readable and expressive without making the language unnecessarily complicated.

---

## License

See LICENSE for the license and terms of use.

---

**English++ is an ongoing project.** The language, interpreter, libraries, and tooling will continue to evolve. Feedback and contributions help shape its future.
