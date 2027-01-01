# English++ language reference (0.3.0)

## Sentences and comments

A sentence ends with a period. Capital letters don't matter. A line starting with `-` is a comment. Indentation is only for readers.

## Variables and constants

```epp
apple equals "fruit".
a pear equals 2.
an orange equals 3.
the max health equals 100.
max health points equals 5.
print apple plus " " plus pear plus " " plus orange plus " " plus max health.
```

* `x equals 1.` updates `x` if it exists, and creates it if it doesn't. A misspelled name therefore creates a new variable.
* `a x equals 1.` or `an x equals 1.` always creates a new variable. Doing it twice in one block is an error.
* `the x equals 1.` creates a constant.
* Names can have several words. `is`, `set to` and `becomes` also work in place of `equals`.
* A name created inside a block disappears when the block ends.

## Types

`integer`, `decimal`, `string`, `boolean`, `character` and `nothing`. A variable has a type only if you give it one with `as`.

```epp
number equals 5 as integer.
hero name equals "Arthur" as string.
alive equals true as boolean.
speed equals 2.5 as decimal.
count as integer.
print type of number.
print 5.5 as integer.
print "5" as integer plus 1.
speed equals 3.
print speed.
```

* `as` also casts, anywhere in an expression. It applies to everything before it: `x plus 1.5 as integer`.
* Casting a decimal to an integer drops the fraction (`-5.7` becomes `-5`).
* A typed variable refuses other types. `number equals 2.5.` is a TypeError; `number equals 2.5 as integer.` stores 2.
* A declaration without a value starts at `0`, `""`, `false`, a space, or `nothing`.
* Passing a typed variable to a method keeps its type. A parameter can also declare one: `to half use n as integer`.
* `decimal` values that are whole print without `.0`.

## Math

Math runs **left to right**: there is no precedence. Use parentheses to group.

| Words | Meaning |
|---|---|
| `plus` `minus` `times` `over` `divided by` | arithmetic (`plus` also joins text) |
| `power` `root` `modulo` | power, root, remainder |
| `bit and` `bit or` `bit xor` `bit not` | bitwise, whole numbers only |
| `shift left` `shift right` | bit shifts |

```epp
x equals 1.
print 2 plus 3 times 4.
print 2 plus (3 times 4).
print x plus 3 all power 4.
print 6 bit and 3.
print bit not 0.
print 1 shift left 4.
```

`all` means "everything so far". Because math already runs left to right, it only changes the meaning after a method call (see Methods). Elsewhere it is for readability.

### Changing a variable

```epp
health equals 10.
health inc.
health dec.
health add 5.
health sub 3.
health mul 2.
health div 4.
health pow 2.
health mod 7.
print health.
```

These work on variables and fields. `add` also joins text and appends to a list.

## Blocks

`do` opens a block and `done` closes it. `do` never means "loop".

```epp
x equals 0.
while x is less than 3 do
    print x.
    x inc.
done.
```

A one-line block needs no `do`. Join more sentences with `, then`. The period ends the whole block.

```epp
if true print 5, then x equals 4, then print x.
for i from 1 to 3 print i.
```

`then` after an `if` condition is optional. Use it, or `do`, when the first sentence starts with a name, so English++ can tell where the condition ends.

## Conditions and loops

```epp
x equals 4.
if x is greater than 3 and x is not 10 print "big".
or if x is 0 print "zero".
otherwise print "small".

check x do
    when 1, 2, or 3 print "low".
    when 4 do print "four". done.
    otherwise print "other".
done.

for i from 10 to 1 by 3 print i.
for letter in "hi" print letter.
while true do leave. done.
```

Comparisons: `is`, `equals`, `is not`, `is greater than`, `is less than`, `is at least`, `is at most`. Join conditions with `and`, `or`, `not`. `leave` exits a loop, `skip` goes to the next round.

## Methods

```epp
to sum use a, b do
    give back a plus b.
done.

to dance print "left foot right stomp", then print "right foot left stomp", then print "cha cha real smooth".

to fib use n do
    if n is less than 2 give back n.
    give back fib n minus 1 all plus fib n minus 2.
done.

result equals sum 5, 10.
print result.
dance.
print fib 10.
```

* Call a method with its values separated by commas. `using` is still accepted.
* **A value takes as much of the expression as it can**: `fib n minus 1` is `fib (n minus 1)`.
* To continue after a call, use `all` or parentheses: `fib n minus 1 all plus 2`, or `(fib 5) plus 2`.
* Exception: a one-value function from a Java library binds tightly, so `cos x plus 1` is `(cos x) plus 1`.
* Functions are defined at the top level and may be used before their definition.
* A one-line method body should start with a reserved word such as `print`, `if` or `give back`. Otherwise write `then` or `do` first, or the body's first word is read as part of the name: `to birthday then grow 1.`

## Essays (objects)

```epp
essay about Player:
    header:
        health equals 100.
        speed equals 5.
    body:
        to jump print "Jumping!".
        to hurt use amount do
            health sub amount.
        done.
        to double hurt use amount then hurt amount times 2.
    closing:
        print "Player destroyed".
done.

a player equals essay about Player.
a fast player equals essay about Player using speed equals 9.
a third player equals Player using 50, 7.
player jump.
player double hurt 10.
print player's health plus " " plus fast player's speed plus " " plus third player's health.
close player.
```

* `header:`, `body:` and `closing:` are each optional, but must appear in that order. `done.` ends the essay.
* Every value given in `header:` is a property. Declare the essay before constructing it.
* Constructor values fill properties in header order, or by name with `property equals value`.
* Inside `body:`, properties are used by name and the essay's own methods can be called directly. `it` means the object itself.
* `closing:` runs once: at `close thing.`, when a temporary object's sentence ends, or when the program ends (also after an error).
* `Player` alone constructs one only if no variable has that name. Names ignore capitals.

## Medium objects

An object you build and use without storing it.

```epp
essay about Health Pot:
    header: health regen equals 1.
    body: to amount give back health regen.
    closing: print "pot gone".
done.

essay about Hero:
    header: health equals 10.
    body: to use use pot do health add pot amount. done.
done.

to consume use pot give back pot amount.

player equals Hero.
player use essay about Health Pot using health regen equals 4.
print consume an essay about Health Pot using health regen equals 2.
print (essay about Health Pot using 7) amount.
print player's health.
```

Lifetime rules:

* A new object that nothing stores is closed when the sentence that made it finishes, even if that sentence fails.
* "Stored" means put in a variable, field or list, or handed to a Java library. A stored object lives until you close it or the program ends.
* An object returned with `give back` belongs to the caller's sentence.
* Closing twice does nothing the second time.
* An object stored in a short-lived local variable is still treated as stored, so it closes at program end.

## Libraries

`cite` sentences come first in a file.

| Library | Gives you |
|---|---|
| `lists` | `list of 1, 2, and 3` |
| `grids` | `2 by 3 grid`, `... of 0s`, `... of 1, 2, 3, 4, 5, 6` |
| `arrays` | `2 by 2 by 2 array` |
| `math` | `sqrt abs floor ceil round min max sin cos tan pi` |
| `input` | `read line`, `read number`, optionally `with "prompt"` |

```epp
cite lists, grids, arrays and math.

loot equals list of 3, 9, 4.
loot add 10.
loot remove item 0.
loot insert 1 at 0.
loot set 1 to 8.
print loot.
print item 0 of loot.
print length of loot.
print loot sum plus loot average.
print loot largest minus loot smallest.
print loot product.
print loot times 2.

board equals 2 by 3 grid of 0s.
board set 1 by 2 to 7.
print board get 1 by 2.
print board plus 1.

cube equals 2 by 2 by 2 array of 1s.
cube set at using 1, 1, 1 to 5.
print cube get at using 1, 1, 1.
print cube sum.
print sqrt 81.
```

Math with a list, grid or array works item by item. `sum`, `product`, `average`, `largest` and `smallest` need numbers. Collections are copied when assigned or passed.

You can also cite `.epp` files (which expose names with `share`) and Java libraries installed with `english research MyLib.java`. See [EXTENDING.md](EXTENDING.md). A program file named like a standard library (say `lists.epp`) does not get in the way unless it has a `share` sentence.

## Errors

```epp
try do
    print 1 over 0.
done.
catch the problem print problem.
else print "no problem".
```

Errors report the line, a caret under the column, and a suggestion. Set the environment variable `EPP_DEBUG=1` to also see the Java trace.

## Other sentences

`print`, `write` (no new line), `debug`, `wipe`, `wait 1.`, `end.` (stop the program), and `set dialect to pirate.` or `set dialect to code.`

## Reserved words

A single-word name can't be one of these. They can appear inside longer names.

`a` `an` `the` `equals` `print` `debug` `write` `wipe` `plus` `minus` `times` `over` `power` `root` `modulo` `cite` `share` `check` `when` `if` `then` `do` `is` `or` `not` `and` `less` `greater` `than` `stop` `done` `all` `as` `otherwise` `true` `false` `while` `for` `in` `from` `to` `by` `leave` `skip` `nothing` `add` `remove` `insert` `at` `clear` `item` `length` `contains` `of` `get` `set` `try` `catch` `else` `essay` `about` `header` `body` `closing` `using` `use` `give` `back` `it` `close` `type` `wait` `end`
