# Extending English++

English++ can be extended in four ways, and none of them needs a change to the interpreter.

| You want to...                                   | Write                      | Install with                      | Use with                 |
| ------------------------------------------------ | -------------------------- | --------------------------------- | ------------------------ |
| Add functions, values, types, or syntax          | a Java library (`.java`)   | `english research Name.java`      | `cite name.`             |
| Build reusable code in EPP                       | an EPP library (`.epp`)    | `english research name.epp`       | `cite name.`             |
| Change the words and symbols EPP understands     | a dialect (`.dialect`)     | `english research name.dialect`   | `set dialect to name.`   |

Installed files live next to `english.jar`, in the `libs`, `modules`, and `dialects` folders (set `EPP_HOME` to use
another folder). A file next to your program is found first.

- **Java libraries:** see `libs/README.md`, which builds a complete 2D graphics library step by step and lists the whole API.
- **EPP libraries, dialects, and everything else about the language:** see the main `README.md`.

## Collection and shape syntax (0.3.0)

* `lib.collection("bag", (call, items) -> ...)` adds `bag of a, b, and c`.
* `lib.shape("board", (call, dimensions, items, fill) -> ...)` adds `3 by 3 board`, optionally `of 0s` or `of 1, 2, ...`.
* Implement `EppNative.change(verb, call)` to support `add`, `remove`, `remove item`, `insert`, `clear`, `set` and `set cell`, and `positions()` to say how many indices one step of `get at` takes.
* `call.math(a, b)` applies the sentence's operator to two values, for item-by-item math.

See `ListsLib` and `ListValue` in `app/src/main/java/epp/builtin`.
