# CSC339 Lexical Analyzer Term Project

This submission implements a lexical analyzer in Java. It builds token recognizers from regular expressions using the complete pipeline required by the project:

1. Parse each regular expression.
2. Convert the expression to an epsilon-NFA with Thompson construction.
3. Combine token NFAs under one new start state.
4. Convert the combined NFA to a DFA with subset construction.
5. Scan input with maximal munch: longest match, then earlier token specification priority.

The program does not use Java regular-expression libraries for recognition.

## Files

- `src/LexAnalyzer.java` - complete Java source code.
- `specs/default-token-specs.txt` - default token list in required priority order.
- `samples/sample1.txt` - sample input from the assignment.
- `samples/sample2.txt` - extra sample input.
- `REPORT.md` - write-up, algorithms, data structures, complexity, sample runs, and manual.

## Compile

Use a JDK, not only a JRE:

```bash
javac -d out src/LexAnalyzer.java
```

## Run with built-in required token set

```bash
java -cp out LexAnalyzer samples/sample1.txt
```

If no arguments are given, the program scans the assignment's example input.

```bash
java -cp out LexAnalyzer
```

## Run with a custom token specification file

```bash
java -cp out LexAnalyzer specs/default-token-specs.txt samples/sample1.txt
```

Each specification line has this form:

```text
TOKEN_NAME REGEX [skip]
```

Blank lines and lines beginning with `#` are ignored. The optional `skip` flag is used for spaces.
