# Changelog

## 0.3.0

### Changes that can break existing programs
* `stop` is gone. Close blocks with `done`.
* `do ... stop` no longer groups math. Use parentheses or `all`.
* Essays use `essay about Name:` with `header:`, `body:`, `closing:` and a final `done.`
* `list of` needs `cite lists.`, grids need `cite grids.`, arrays need `cite arrays.`, and `read` needs `cite input.`
* A method you wrote yourself that takes one value now reads the whole expression: `f x plus 1` is `f (x plus 1)`. Java library functions are unchanged.
* `done`, `all` and `as` are reserved words.

### New
* `if` needs no `then`; one-line blocks with `, then`; one-line method bodies.
* Optional article for new variables. `x equals 1.` creates `x` if needed.
* Types with `as` (integer, decimal, string, boolean, character, nothing) and casting. Typed parameters.
* Calls without `using`. Methods of an essay can call each other by name.
* `all`, `inc dec sub mul div pow mod`, `bit and/or/xor/not`, `shift left/right`.
* Optional essay sections, named constructor values, `Name` as a short constructor, medium (temporary) objects.
* Libraries `lists`, `grids`, `arrays`, `input`; `sqrt` in `math`; `sum product average largest smallest` for collections.
* Java library authors can register `collection(...)` and `shape(...)` syntax and override `EppNative.change(...)`.
* Windows installer with its own Java runtime.

### Fixed
* `wipe` no longer crashes outside Windows.
* `end.` no longer ends the program with an InternalError message.
* Very deep recursion reports a RecursionError instead of a Java trace.

### Performance
Median of 9 runs, Linux, one CPU core, including Java startup:

| Program | 0.2 | 0.3 |
|---|---|---|
| hello | 0.212 s | 0.222 s |
| 3,000,000-step loop | 0.832 s | 0.771 s |
| recursive fib 24 | 0.490 s | 0.499 s |
| 200,000 objects | 0.905 s | 0.899 s |

Execution speed is essentially unchanged. In a separate test, a Java class-data archive took hello from 0.217 s to 0.164 s; the Windows launcher is set up to use one, which has not been measured on Windows.

## Known limitations
* Numbers are 64-bit floating point, so integers are exact only up to 2^53.
* A misspelled name in `x equals ...` creates a new variable.
* The number of values an object's method takes is only known when it runs, so `print my pet fetch 1, 2.` gives all of `1, 2` to `fetch`. Use parentheses to stop earlier.
* A temporary object stored anywhere, even in a local variable, closes only when the program ends.
* Java libraries that keep an object handed to them keep it until the program ends, and objects passed to them are never closed early.
* A conditional's first sentence starting with a name needs `then`, `do` or a comma form to separate it from the condition.
* The Windows installer is not code-signed, so SmartScreen may warn about it.
