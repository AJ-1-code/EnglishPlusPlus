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
