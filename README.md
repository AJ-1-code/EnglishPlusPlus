# English++

**A programming language that brings code closer to natural language.**

English++ (EPP) is an interpreted programming language built in Java. Its goal is to make programming feel more like writing instructions in English, without giving up the fundamental ideas that make programming powerful: variables, expressions, conditions, loops, functions, objects, and extensibility.

Instead of relying entirely on symbols and punctuation, English++ uses readable phrases to express operations.

```epp
a greeting equals "Hello, world!".

print greeting.
```

English++ also supports custom libraries, user-defined object types, and dialects that can change how the language is written.

---

## Contents

- [Features](#features)
- [Getting Started](#getting-started)
- [Your First Program](#your-first-program)
- [Language Basics](#language-basics)
  - [Statements and Punctuation](#statements-and-punctuation)
  - [Variables](#variables)
  - [Data Types](#data-types)
  - [Output](#output)
  - [Comments](#comments)
- [Expressions and Mathematics](#expressions-and-mathematics)
- [Conditions](#conditions)
- [Loops](#loops)
- [Lists and Grids](#lists-and-grids)
- [Error Handling](#error-handling)
- [Essays and Objects](#essays-and-objects)
- [Libraries](#libraries)
  - [Using EPP Libraries](#using-epp-libraries)
  - [Using Java Libraries](#using-java-libraries)
  - [Installing Libraries](#installing-libraries)
- [Dialects](#dialects)
- [Command-Line Usage](#command-line-usage)
- [VS Code Integration](#vs-code-integration)
- [Project Structure](#project-structure)
- [Building from Source](#building-from-source)
- [Contributing](#contributing)
- [License](#license)

---

## Features

English++ includes:

- **English-like syntax:** Write readable statements using words such as `equals`, `print`, `if`, `while`, and `otherwise`.
- **Multi-word names:** Variables and methods can have names consisting of multiple words, such as `player health` or `calculate distance`.
- **Variables and values:** Work with numbers, strings, booleans, lists, and other values.
- **Mathematical expressions:** Perform arithmetic and use mathematical operations.
- **Control flow:** Use conditions, loops, counting loops, and collection iteration.
- **Lists and grids:** Store and modify collections of values.
- **Error handling:** Handle runtime errors using `try`, `catch`, and `else`.
- **Object-oriented programming:** Define custom object types, fields, and methods using essays.
- **Extensible libraries:** Add new functionality through either EPP or Java libraries.
- **Custom dialects:** Change vocabulary, punctuation, operators, and block syntax.
- **VS Code support:** Syntax highlighting, `.epp` file recognition, a custom file icon, and a Run command.

---

## Getting Started

### Requirements

Before installing English++, make sure you have:

- **Java:** A compatible Java installation available through your system's PATH.
- **Visual Studio Code:** Recommended for editing English++ programs. The installer can install the EPP extension when it detects VS Code.

You can check whether Java is installed by opening a terminal and running:

```powershell
java -version
```

If Java is not installed, download it.

### Installing English++

1. Download the latest English++ release from the GitHub Releases page.
2. Extract the downloaded ZIP file.
3. Open the extracted folder.
4. Double-click `installer.bat`.
5. Allow the installer to finish.

The installer will:

- Create `C:\EnglishPlusPlus`.
- Install the interpreter and launcher.
- Copy the libraries, modules, and dialects directories.
- Add English++ to your user PATH.
- Install the English++ VS Code extension if VS Code is detected.
- Register `.epp` files so they open in VS Code.

The installer preserves existing user-created libraries, modules, and dialects when updating an installation.

After installation, open a **new terminal** so Windows can recognize the updated PATH.

### Updating English++

Download and extract the latest release, then run `installer.bat` again.

The installer copies the new interpreter files without deleting your existing libraries, modules, or dialects.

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

You should see:

```text
Hello, world!
```

Congratulations! You've written and executed your first English++ program.

---

## Language Basics

### Statements and Punctuation

English++ is designed around readable statements.

In its standard syntax, statements generally end with a period:

```epp
a number equals 10.
a message equals "Welcome".
print message.
```

A block begins with `do` and ends with `stop.`:

```epp
do
    print "Inside the block".
    print "Still inside the block".
stop.
```

Blocks are used by conditions, loops, and other language structures.

Parentheses are also available for grouping expressions.

### Variables

Variables store values that can be used and changed throughout a program.

A variable can be introduced using an article:

```epp
a score equals 100.
an answer equals 42.
```

The article `the` creates a constant-style declaration that cannot be reassigned:

```epp
the maximum score equals 1000.
```

Variable names can contain multiple words:

```epp
a player health equals 100.
a movement speed equals 5.
a welcome message equals "Hello!".
```

To change a variable, use `equals`:

```epp
a score equals 10.
score equals 25.

print score.
```

Variable names are resolved using the names already introduced in the current scope. This allows English++ to distinguish multi-word identifiers from ordinary words.

### Data Types

English++ supports several fundamental value types.

| Type    | Example                |
| ------- | ---------------------- |
| Number  | `42`, `3.14`           |
| String  | `"Hello!"`             |
| Boolean | `true`, `false`        |
| List    | A collection of values |
| Nothing | `nothing`              |

Strings are surrounded by double quotation marks.

Common escape sequences include:

- `\n` — New line.
- `\t` — Tab.
- `\"` — Double quotation mark.
- `\\` — Backslash.

Example:

```epp
a message equals "Hello\nWorld".
print message.
```

### Output

Use `print` to display a value followed by a newline:

```epp
print "Hello!".
print 25.
```

Use `write` when you want to write output without the normal newline behavior:

```epp
write "Loading".
write "...".
```

Use `debug` to display a value for debugging:

```epp
debug player health.
```

Use `wipe` to clear the terminal:

```epp
wipe.
```

### Comments

Comments allow you to write notes that are ignored by the interpreter.

A hyphen (`-`) begins a single-line comment.

```epp
- This is a comment.

a score equals 100. - This is also a comment.
```

Comments are useful for documenting what a program does and explaining complicated sections of code.

---

## Expressions and Mathematics

English++ supports mathematical expressions using readable operators.

| Operation      | English++ operator |
| -------------- | ------------------ |
| Addition       | `plus`             |
| Subtraction    | `minus`            |
| Multiplication | `times`            |
| Division       | `over`             |
| Exponentiation | `power`            |
| Modulo         | `modulo`           |

For example:

```epp
a result equals 10 plus 5.
print result.
```

Expressions can be combined:

```epp
a result equals (10 plus 5) times 2.
print result.
```

These operations provide the foundation for more complicated calculations.

---

## Conditions

Conditions allow a program to make decisions.

English++ supports comparisons such as:

- `equals`
- `is`
- `is not`
- `greater than`
- `less than`

For example:

```epp
a score equals 85.

if score is greater than 50 then
    print "You passed!".
otherwise
    print "You failed.".
```

### Multiple conditions

Use `and`, `or`, and `not` to combine conditions.

```epp
if score is greater than 50 and score is less than 100 then
    print "Your score is in range".
```

English++ supports readable condition lists, including the Oxford comma:

```epp
if score is 1, 2, or 3 then
    print "Small score".
```

### Multiple branches

Use `or if` to add additional conditions:

```epp
if score is greater than 90 then
    print "Excellent".
or if score is greater than 70 then
    print "Good".
otherwise
    print "Keep practicing".
```

### Single-line and block conditions

Use `then` for a single statement, or `do ... stop.` for multiple statements.

```epp
if score equals 100 then print "Perfect!".

if score is greater than 50 do
    print "Passed".
    print "Congratulations!".
stop.
```

### Check statements

For checking a value against several possible cases, use `check` and `when`.

```epp
check score do
    when 1 then print "One".
    when 2 then print "Two".
    when 3, 4, or 5 then print "Between three and five".
    otherwise print "Something else".
stop.
```

This provides a readable alternative to writing many separate equality conditions.

### Conditional expressions

A value can also depend on a condition:

```epp
a result equals 100 if score is greater than 50 else it equals 0.
```

The expression chooses one value when the condition is true and another when it is false.

---

## Loops

Loops allow you to repeat instructions.

### While loops

A `while` loop repeats as long as its condition is true.

```epp
a counter equals 0.

while counter is less than 5 do
    print counter.
    counter equals counter plus 1.
stop.
```

A single statement can also be used with `then`:

```epp
while counter is less than 5 then counter equals counter plus 1.
```

### Counting loops

Use `for ... from ... to` to count through a range.

```epp
for i from 1 to 10 do
    print i.
stop.
```

An optional `by` specifies the step:

```epp
for i from 0 to 100 by 10 do
    print i.
stop.
```

### For-each loops

Use `for ... in` to iterate over a collection:

```epp
for item in my list do
    print item.
stop.
```

### Leaving and skipping iterations

Use `leave.` to exit the current loop:

```epp
for i from 1 to 10 do
    if i equals 5 then leave.
    print i.
stop.
```

Use `skip.` to skip the rest of the current iteration and continue with the next one:

```epp
for i from 1 to 5 do
    if i equals 3 then skip.
    print i.
stop.
```

---

## Lists and Grids

Lists store multiple values in an ordered collection.

English++ provides operations for adding, removing, inserting, replacing, and clearing values.

### Adding values

```epp
my list add 10.
my list add 20.
```

### Removing values

Remove a value:

```epp
my list remove 10.
```

Remove an item by its position:

```epp
my list remove item 0.
```

### Inserting values

Insert a value at a particular position:

```epp
my list insert 99 at 1.
```

### Replacing values

Replace the value at an index:

```epp
my list set 0 to 5.
```

### Clearing a list

```epp
my list clear.
```

Lists use zero-based indexing, meaning the first item is at index `0`.

### Grids

Grids provide a two-dimensional collection of values.

Grid operations can address a position using a row and column:

```epp
my grid set 0 by 1 to 5.
```

This sets the value at the specified grid position.

---

## Error Handling

English++ supports structured error handling using `try`, `catch`, and `else`.

Use `try` to execute code that might produce an error.

```epp
try do
    print unknown value.
stop.
catch do
    print "Something went wrong".
stop.
```

The `catch` block executes when an EPP runtime error occurs.

You can also give the caught error a name:

```epp
try do
    print unknown value.
stop.
catch the problem do
    print problem.
stop.
```

Use `else` to execute code when the `try` block completes without an error:

```epp
try do
    print "Everything worked".
stop.
catch do
    print "An error occurred".
stop.
else do
    print "The try block completed successfully".
stop.
```

This makes it possible to handle expected runtime failures without immediately terminating the program.

---

## Essays and Objects

English++ uses **essays** to define custom object types.

An essay describes the fields an object contains and the methods it can perform.

An essay has three main sections:

- `header` — Defines the object's fields and initial values.
- `body` — Defines the object's methods.
- `closing` — Defines the object's cleanup behavior.

### Defining an essay

```epp
an essay about dog equals

    header do
        a name equals "Unknown".
        a happiness equals 100.
    stop.

    body do

        to bark do
            print "Woof!".
        stop.

        to rename use new name do
            name equals new name.
        stop.

    stop.

    closing do
        print "The dog is leaving".
    stop.
```

### Methods

Methods are defined using `to`.

```epp
to greet use person do
    print "Hello!".
stop.
```

The `use` keyword introduces method parameters.

Multiple parameters can be separated using commas and `and`:

```epp
to move use dx and dy do
    print dx.
    print dy.
stop.
```

### Returning values

Use `give back` to return a value from a method.

```epp
to add use first number and second number do
    give back first number plus second number.
stop.
```

A method can also return without a value:

```epp
give back.
```

### Fields and properties

Objects have fields declared in their headers. Fields can be accessed and updated through an object's properties.

For example, the language supports possessive property syntax:

```epp
dog's name equals "Buddy".
```

Essays provide a way to organize related data and behavior into reusable object types.

---

## Libraries

One of English++'s most important features is its extensible library system.

There are two main kinds of libraries:

1. **EPP libraries** — Written in English++.
2. **Java libraries** — Written in Java and used to extend the interpreter.

Libraries are loaded through `cite` statements.

A library must be cited before its functionality is used.

```epp
cite shout.

print shout greeting.
```

Library names are written in lowercase.

### Using EPP Libraries

EPP libraries are ordinary `.epp` files that provide additional English++ functionality.

For example, suppose a library named `shout.epp` provides:

- `shout`
- `make loud`
- `explode`
- `greeting`

A program can use those features like this:

```epp
cite shout.

print shout greeting.
print make loud using "hello" and 3.
```

A one-argument function can be called without `using`. For multiple arguments, use `using` to introduce the arguments.

EPP libraries can be installed and reused by other programs.

### Using Java Libraries

Java libraries allow developers to extend English++ with functionality that would be difficult or impractical to implement directly in EPP.

A Java library is built around the `EppLibrary` API.

A library can register:

- Functions.
- Constants.
- New syntax forms.
- Custom value types.
- Properties and methods for custom values.
- Additional statement and expression behavior.

Java libraries are especially useful when connecting English++ to existing Java code or building more advanced functionality.

For example, a Java library can expose a custom `player` value with properties and methods that can be used directly in an EPP program.

Custom values retain their underlying Java object identity when passed through the EPP value system.

### Installing Libraries

English++ includes a command called `research` for installing libraries and dialects.

The general form is:

```powershell
english research <file>
```

Supported file types:

| File       | Purpose                              |
| ---------- | ------------------------------------ |
| `.epp`     | Installs an EPP library              |
| `.java`    | Compiles and installs a Java library |
| `.jar`     | Installs a compiled Java library     |
| `.dialect` | Installs a language dialect          |

Examples:

```powershell
english research shout.epp
english research PlayersLib.java
english research PlayersLib.jar
english research casual.dialect
```

After installation, the library or dialect can be used by programs from any working directory.

#### Installing Java source libraries

When installing a `.java` library, English++ compiles the source automatically.

This requires a **JDK**, because a JRE alone does not include the Java compiler.

If you only have a JRE, you can compile the library separately and install its resulting `.jar` file instead.

---

## Dialects

English++ supports custom dialects that can change how programs are written.

A dialect can customize parts of the language's vocabulary and syntax, including:

- Operators.
- Punctuation.
- Block delimiters.
- Alternative keywords and expressions.

For example, a program using the standard English-like syntax might look like this:

```epp
if x equals 1 then do
    print 3.
stop.
```

A dialect can provide an alternative form resembling conventional programming languages:

```javascript
if x == 1 then {
    print 3;
}
```

The underlying language functionality remains the same; the dialect changes how the programmer expresses it.

### Selecting a dialect

Use `set dialect to` at the beginning of a program:

```epp
set dialect to casual.
```

The name refers to an installed dialect.

### Installing dialects

Dialect files use the `.dialect` extension.

Install one using:

```powershell
english research casual.dialect
```

Once installed, it can be selected by any English++ program.

---

## Command-Line Usage

English++ can be run from the Windows terminal.

### Running a program

```powershell
english hello.epp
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
english research mydialect.dialect
```

The `english` command is made available through the installation directory being added to PATH.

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

The interpreter discovers installed libraries and dialects from these directories.

---

## Building from Source

English++ is implemented in Java.

Developers interested in modifying the interpreter or contributing to the project can clone the repository and explore its source code.

### Requirements

- A JDK.
- Git.
- Visual Studio Code or another Java development environment.

### Getting the source

```bash
git clone <repository-url>
```

Open the cloned project in your Java development environment.

### Understanding the interpreter

The interpreter is organized into several major parts:

| Component         | Responsibility                                     |
| ----------------- | -------------------------------------------------- |
| Lexer             | Converts source text into tokens.                  |
| Parser            | Converts tokens into the language's syntax tree.   |
| AST               | Represents statements and expressions.             |
| Interpreter       | Executes parsed programs.                          |
| EppValue          | Represents runtime values.                         |
| Library system    | Loads and exposes built-in and external libraries. |
| Vocabulary system | Handles language vocabulary and dialects.          |

The source code also contains the library API and tools used to install external libraries and dialects.

### Building

Use the project's Gradle build configuration and wrapper, if included, to build the interpreter.

The distributable interpreter is packaged as `english.jar`.

The VS Code extension is maintained separately and packaged as a `.vsix` file.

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
