# CSC339 Theory of Computation Term Project Report

## Cover Sheet

Project: Lexical Analyzer Driven by Regular Expressions  
Course: CSC339 Theory of Computation  
Students: ______________________________  
Signed pledge: We pledge that this project write-up and code are our own work.  
Signatures: ______________________________

## Objective

The project implements a lexical analyzer in Java. Token definitions are written as regular expressions. The analyzer converts each regular expression to an epsilon-NFA, combines all NFAs, converts the result to a DFA, and simulates the DFA to produce a token stream.

The implementation supports:

- Concatenation: `ab`
- Union: `a|b`
- Kleene star: `a*`
- Plus: `a+`
- Optional: `a?`
- Parentheses: `(ab|c)*`
- Character classes and ranges: `[a-z]`, `[0-9]`
- Escapes: `\+`, `\*`, `\(`, `\)`, `\.`, `\t`, `\n`, `\r`

## Token Set

The required token groups are included in priority order:

1. Spaces
2. Keywords: `if`, `then`, `else`, `while`, `return`, `for`, `break`, `continue`, `int`, `float`
3. Identifier: `[A-Za-z][A-Za-z0-9_]*`
4. Number: `[0-9]+(\.[0-9]+)?`
5. Operators: `+`, `-`, `*`, `/`, `=`, `==`, `!=`, `<=`, `>=`, `<`, `>`
6. Delimiters: `(`, `)`, `{`, `}`, `;`, `,`

Spaces are recognized but skipped in the printed token stream.

## Algorithms in Pseudocode

### Regex Parsing

```text
parseRegex(regex):
    position = 0
    return parseUnion()

parseUnion():
    options = [parseConcat()]
    while next character is '|':
        consume '|'
        options.add(parseConcat())
    if options has one item return it
    return Union(options)

parseConcat():
    parts = []
    while not end and next is not ')' and next is not '|':
        parts.add(parseRepeat())
    if parts is empty return Empty
    if parts has one item return it
    return Concat(parts)

parseRepeat():
    node = parseAtom()
    while next is '*', '+', or '?':
        consume operator
        wrap node as Star, Plus, or Optional
    return node

parseAtom():
    if next is '(':
        consume '('
        node = parseUnion()
        consume ')'
        return node
    if next is '[':
        return parseCharacterClass()
    if next is '\':
        return Literal(escaped character)
    return Literal(next character)
```

### Thompson Construction

```text
build(node):
    if node is Empty:
        create start and accept
        add epsilon start -> accept
    if node is Literal or CharacterClass:
        create start and accept
        add character transition(s) start -> accept
    if node is Concat:
        build every part
        connect each accept to next start with epsilon
    if node is Union:
        create new start and accept
        epsilon from new start to each option start
        epsilon from each option accept to new accept
    if node is Star:
        create new start and accept
        epsilon start -> child start and start -> accept
        epsilon child accept -> child start and child accept -> accept
    if node is Plus:
        like Star, but without epsilon start -> accept
    if node is Optional:
        like Union(child, Empty)
```

### Combined NFA

```text
combine(tokenSpecs):
    create combinedStart
    for each token spec in priority order:
        parse regex
        build token NFA
        copy token NFA into combined NFA
        add epsilon combinedStart -> tokenNfa.start
        mark tokenNfa.accept with token name and priority
```

### Subset Construction

```text
toDFA(nfa):
    startSet = epsilonClosure({nfa.start})
    create DFA state for startSet
    queue startSet
    while queue not empty:
        currentSet = dequeue
        for each ASCII character c:
            nextSet = epsilonClosure(move(currentSet, c))
            if nextSet is not empty:
                create DFA state if new
                add DFA transition currentSet --c--> nextSet
    for each DFA state:
        if it contains NFA accepting states:
            choose the accepting token with smallest priority number
```

### Tokenization Strategy

```text
scan(input):
    index = 0
    while index < input length:
        state = dfa.start
        lastAccept = none
        i = index
        while i < input length and transition exists:
            state = transition(state, input[i])
            i++
            if state is accepting:
                lastAccept = (i, token)
        if lastAccept is none:
            print Lexing Error with offending character and position
            stop
        lexeme = input[index:lastAccept.index]
        print token unless it is marked skip
        update line and column
        index = lastAccept.index
    print Lexing Completed
```

This implements longest match because scanning continues after reaching an accepting state. It implements the priority tie-break because each accepting DFA state chooses the lowest-priority token inherited from the NFA accept states.

## Data Structures

- `TokenSpec`: token name, regex, skip flag, and priority.
- Regex AST nodes: empty, literal, character class, concatenation, union, star, plus, optional.
- `NfaState`: integer state id, transition map, and optional accepting token.
- NFA transitions: `Map<Character, List<Integer>>`, using character `0` for epsilon.
- DFA states: represented by `BitSet` sets of NFA states.
- DFA transitions: `List<Map<Character, Integer>>`.
- Accepting DFA states: `Map<Integer, TokenSpec>`.

## Cost Analysis

Let `R` be the total size of all token regular expressions, `N` be the number of NFA states, `D` be the number of DFA states, `A` be the alphabet size, and `M` be the input length.

- Regex parsing: `O(R)` time and `O(R)` space.
- Thompson construction: `O(R)` time and `O(N)` space.
- Combining NFAs: `O(N)` time and `O(N)` space.
- Subset construction: worst-case `O(D * A * N)` time and `O(D * A)` transition space. In theory `D` can be up to `2^N`.
- Tokenization: `O(M * L)` in a direct maximal-munch view where `L` is the longest token attempt length. In practice every DFA transition is constant time, and the scanner progresses by one complete token at a time.

## Sample Run 1

Input:

```text
if x > y then {x=y; z=x-1} else x=y+5
```

Expected output:

```text
Lexeme           Token            Position
`if`             KW_IF            Line 1, col 1
`x`              ID               Line 1, col 4
`>`              GT               Line 1, col 6
`y`              ID               Line 1, col 8
`then`           KW_THEN          Line 1, col 10
`{`              LBRACE           Line 1, col 15
`x`              ID               Line 1, col 16
`=`              ASSIGN           Line 1, col 17
`y`              ID               Line 1, col 18
`;`              SEMI             Line 1, col 19
`z`              ID               Line 1, col 21
`=`              ASSIGN           Line 1, col 22
`x`              ID               Line 1, col 23
`-`              OP_MINUS         Line 1, col 24
`1`              NUM              Line 1, col 25
`}`              RBRACE           Line 1, col 26
`else`           KW_ELSE          Line 1, col 28
`x`              ID               Line 1, col 33
`=`              ASSIGN           Line 1, col 34
`y`              ID               Line 1, col 35
`+`              OP_PLUS          Line 1, col 36
`5`              NUM              Line 1, col 37
Lexing Completed
```

## Sample Run 2

Input:

```text
int count = 10
while count >= 1 then { count = count - 1; }
return count
```

Representative output:

```text
`int`            KW_INT           Line 1, col 1
`count`          ID               Line 1, col 5
`=`              ASSIGN           Line 1, col 11
`10`             NUM              Line 1, col 13
`while`          KW_WHILE         Line 2, col 1
`count`          ID               Line 2, col 7
`>=`             GE               Line 2, col 13
`1`              NUM              Line 2, col 16
`then`           KW_THEN          Line 2, col 18
...
Lexing Completed
```

## User Manual

### Compile

Install a JDK and run:

```bash
javac -d out src/LexAnalyzer.java
```

### Run the default assignment example

```bash
java -cp out LexAnalyzer
```

### Run an input file with the built-in required token set

```bash
java -cp out LexAnalyzer samples/sample1.txt
```

### Run a custom token specification file

```bash
java -cp out LexAnalyzer specs/default-token-specs.txt samples/sample1.txt
```

Specification format:

```text
TOKEN_NAME REGEX [skip]
```

Example:

```text
SPACE [\ \t\r\n]+ skip
KW_IF if
ID [A-Za-z][A-Za-z0-9_]*
NUM [0-9]+(\.[0-9]+)?
OP_PLUS \+
```

The file order is the priority order. If two tokens match the same longest lexeme, the earlier token is selected.

## Limitations and Future Improvements

The implementation is intentionally limited to ASCII because the project examples and token set use ASCII letters, digits, whitespace, operators, and delimiters. It supports the required regular-expression operators but does not support advanced library-regex features such as negated character classes, named groups, or Unicode categories.

Future improvements could include Unicode character classes, better formatted error recovery, exporting the DFA transition table, and a graphical visualization of the NFA and DFA.

## Acknowledgment

The implementation follows standard compiler construction algorithms: recursive-descent parsing for regular expressions, Thompson construction for epsilon-NFA creation, subset construction for DFA creation, and maximal-munch DFA simulation for lexical analysis.
