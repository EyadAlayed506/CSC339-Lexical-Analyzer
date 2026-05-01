import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

public class LexAnalyzer {
    private static final int ASCII_SIZE = 128;
    private static final char EPSILON = 0;

    public static void main(String[] args) throws Exception {
        List<TokenSpec> specs;
        String input;

        if (args.length == 0) {
            specs = defaultSpecs();
            input = "if x > y then {x=y; z=x-1} else x=y+5";
        } else if (args.length == 1) {
            specs = defaultSpecs();
            input = readFile(args[0]);
        } else {
            specs = readSpecs(args[0]);
            input = readFile(args[1]);
        }

        Lexer lexer = Lexer.fromSpecs(specs);
        lexer.scan(input);
    }

    private static String readFile(String path) throws IOException {
        byte[] bytes = Files.readAllBytes(Paths.get(path));
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static List<TokenSpec> defaultSpecs() {
        List<TokenSpec> specs = new ArrayList<TokenSpec>();

        specs.add(new TokenSpec("SPACE", "[ \\t\\r\\n]+", true));

        specs.add(new TokenSpec("KW_IF", "if", false));
        specs.add(new TokenSpec("KW_THEN", "then", false));
        specs.add(new TokenSpec("KW_ELSE", "else", false));
        specs.add(new TokenSpec("KW_WHILE", "while", false));
        specs.add(new TokenSpec("KW_RETURN", "return", false));
        specs.add(new TokenSpec("KW_FOR", "for", false));
        specs.add(new TokenSpec("KW_BREAK", "break", false));
        specs.add(new TokenSpec("KW_CONTINUE", "continue", false));
        specs.add(new TokenSpec("KW_INT", "int", false));
        specs.add(new TokenSpec("KW_FLOAT", "float", false));

        specs.add(new TokenSpec("ID", "[A-Za-z][A-Za-z0-9_]*", false));
        specs.add(new TokenSpec("NUM", "[0-9]+(\\.[0-9]+)?", false));

        specs.add(new TokenSpec("OP_PLUS", "\\+", false));
        specs.add(new TokenSpec("OP_MINUS", "-", false));
        specs.add(new TokenSpec("OP_MUL", "\\*", false));
        specs.add(new TokenSpec("OP_DIV", "/", false));
        specs.add(new TokenSpec("EQ", "==", false));
        specs.add(new TokenSpec("NE", "!=", false));
        specs.add(new TokenSpec("LE", "<=", false));
        specs.add(new TokenSpec("GE", ">=", false));
        specs.add(new TokenSpec("ASSIGN", "=", false));
        specs.add(new TokenSpec("LT", "<", false));
        specs.add(new TokenSpec("GT", ">", false));

        specs.add(new TokenSpec("LPAREN", "\\(", false));
        specs.add(new TokenSpec("RPAREN", "\\)", false));
        specs.add(new TokenSpec("LBRACE", "\\{", false));
        specs.add(new TokenSpec("RBRACE", "\\}", false));
        specs.add(new TokenSpec("SEMI", ";", false));
        specs.add(new TokenSpec("COMMA", ",", false));
        return specs;
    }

    private static List<TokenSpec> readSpecs(String path) throws IOException {
        List<TokenSpec> specs = new ArrayList<TokenSpec>();
        BufferedReader reader = new BufferedReader(new FileReader(path));
        String line;
        int lineNumber = 0;
        while ((line = reader.readLine()) != null) {
            lineNumber++;
            line = line.trim();
            if (line.length() == 0 || line.startsWith("#")) {
                continue;
            }
            int firstSpace = firstWhitespace(line);
            if (firstSpace < 0) {
                reader.close();
                throw new IllegalArgumentException("Bad token specification on line " + lineNumber);
            }
            String name = line.substring(0, firstSpace);
            String rest = line.substring(firstSpace).trim();
            boolean skip = false;
            if (rest.toLowerCase().endsWith(" skip")) {
                skip = true;
                rest = rest.substring(0, rest.length() - 5).trim();
            }
            if (rest.length() == 0) {
                reader.close();
                throw new IllegalArgumentException("Missing regex on line " + lineNumber);
            }
            specs.add(new TokenSpec(name, rest, skip));
        }
        reader.close();
        return specs;
    }

    private static int firstWhitespace(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (Character.isWhitespace(text.charAt(i))) {
                return i;
            }
        }
        return -1;
    }

    private static final class Lexer {
        private final DFA dfa;

        private Lexer(DFA dfa) {
            this.dfa = dfa;
        }

        static Lexer fromSpecs(List<TokenSpec> specs) {
            NFA combined = NFA.combine(specs);
            DFA dfa = DFA.fromNfa(combined);
            return new Lexer(dfa);
        }

        void scan(String input) {
            System.out.printf("%-16s %-16s %s%n", "Lexeme", "Token", "Position");
            int index = 0;
            int line = 1;
            int column = 1;

            while (index < input.length()) {
                int state = dfa.startState;
                int lastAcceptIndex = -1;
                TokenSpec lastToken = null;
                int i = index;

                while (i < input.length()) {
                    char ch = input.charAt(i);
                    if (ch >= ASCII_SIZE) {
                        break;
                    }
                    Integer next = dfa.transitions.get(state).get(ch);
                    if (next == null) {
                        break;
                    }
                    state = next.intValue();
                    i++;
                    TokenSpec token = dfa.acceptingTokens.get(state);
                    if (token != null) {
                        lastAcceptIndex = i;
                        lastToken = token;
                    }
                }

                if (lastAcceptIndex == -1) {
                    char bad = input.charAt(index);
                    System.out.println("Lexing Error: offending character `" + printable(bad) + "` at Line " + line + ", col " + column);
                    return;
                }

                String lexeme = input.substring(index, lastAcceptIndex);
                int tokenLine = line;
                int tokenColumn = column;
                Position after = advance(line, column, lexeme);
                line = after.line;
                column = after.column;
                index = lastAcceptIndex;

                if (!lastToken.skip) {
                    System.out.printf("`%-14s %-16s Line %d, col %d%n",
                            printable(lexeme) + "`",
                            lastToken.name,
                            tokenLine,
                            tokenColumn);
                }
            }
            System.out.println("Lexing Completed");
        }

        private static Position advance(int line, int column, String text) {
            for (int i = 0; i < text.length(); i++) {
                char ch = text.charAt(i);
                if (ch == '\n') {
                    line++;
                    column = 1;
                } else {
                    column++;
                }
            }
            return new Position(line, column);
        }
    }

    private static final class TokenSpec {
        final String name;
        final String regex;
        final boolean skip;
        final int priority;

        TokenSpec(String name, String regex, boolean skip) {
            this(name, regex, skip, -1);
        }

        TokenSpec(String name, String regex, boolean skip, int priority) {
            this.name = name;
            this.regex = regex;
            this.skip = skip;
            this.priority = priority;
        }

        TokenSpec withPriority(int p) {
            return new TokenSpec(name, regex, skip, p);
        }
    }

    private static final class Position {
        final int line;
        final int column;

        Position(int line, int column) {
            this.line = line;
            this.column = column;
        }
    }

    private static final class NFA {
        final List<NfaState> states;
        final int start;
        final int accept;

        NFA(List<NfaState> states, int start, int accept) {
            this.states = states;
            this.start = start;
            this.accept = accept;
        }

        static NFA combine(List<TokenSpec> specs) {
            List<NfaState> combinedStates = new ArrayList<NfaState>();
            NfaState combinedStart = new NfaState(0);
            combinedStates.add(combinedStart);

            for (int i = 0; i < specs.size(); i++) {
                TokenSpec spec = specs.get(i).withPriority(i);
                RegexParser parser = new RegexParser(spec.regex);
                RegexNode tree = parser.parse();
                NFA tokenNfa = Thompson.build(tree);
                int offset = combinedStates.size();
                for (NfaState state : tokenNfa.states) {
                    NfaState copy = new NfaState(state.id + offset);
                    combinedStates.add(copy);
                }
                for (NfaState state : tokenNfa.states) {
                    NfaState copy = combinedStates.get(state.id + offset);
                    for (Map.Entry<Character, List<Integer>> entry : state.transitions.entrySet()) {
                        for (Integer to : entry.getValue()) {
                            copy.addTransition(entry.getKey().charValue(), to.intValue() + offset);
                        }
                    }
                }
                combinedStart.addTransition(EPSILON, tokenNfa.start + offset);
                combinedStates.get(tokenNfa.accept + offset).acceptToken = spec;
            }
            return new NFA(combinedStates, 0, -1);
        }
    }

    private static final class NfaState {
        final int id;
        final Map<Character, List<Integer>> transitions = new HashMap<Character, List<Integer>>();
        TokenSpec acceptToken;

        NfaState(int id) {
            this.id = id;
        }

        void addTransition(char ch, int to) {
            Character key = Character.valueOf(ch);
            List<Integer> targets = transitions.get(key);
            if (targets == null) {
                targets = new ArrayList<Integer>();
                transitions.put(key, targets);
            }
            targets.add(Integer.valueOf(to));
        }
    }

    private static final class DFA {
        final int startState;
        final List<Map<Character, Integer>> transitions;
        final Map<Integer, TokenSpec> acceptingTokens;

        DFA(int startState, List<Map<Character, Integer>> transitions, Map<Integer, TokenSpec> acceptingTokens) {
            this.startState = startState;
            this.transitions = transitions;
            this.acceptingTokens = acceptingTokens;
        }

        static DFA fromNfa(NFA nfa) {
            List<Map<Character, Integer>> dfaTransitions = new ArrayList<Map<Character, Integer>>();
            Map<Integer, TokenSpec> acceptingTokens = new HashMap<Integer, TokenSpec>();
            Map<StateSet, Integer> ids = new LinkedHashMap<StateSet, Integer>();
            Queue<StateSet> queue = new ArrayDeque<StateSet>();

            StateSet start = epsilonClosure(singleton(nfa.start), nfa);
            ids.put(start, Integer.valueOf(0));
            dfaTransitions.add(new HashMap<Character, Integer>());
            queue.add(start);
            markAccepting(0, start, nfa, acceptingTokens);

            while (!queue.isEmpty()) {
                StateSet current = queue.remove();
                int currentId = ids.get(current).intValue();
                for (char ch = 1; ch < ASCII_SIZE; ch++) {
                    StateSet moved = move(current, ch, nfa);
                    if (moved.isEmpty()) {
                        continue;
                    }
                    StateSet closure = epsilonClosure(moved, nfa);
                    Integer nextId = ids.get(closure);
                    if (nextId == null) {
                        nextId = Integer.valueOf(ids.size());
                        ids.put(closure, nextId);
                        dfaTransitions.add(new HashMap<Character, Integer>());
                        queue.add(closure);
                        markAccepting(nextId.intValue(), closure, nfa, acceptingTokens);
                    }
                    dfaTransitions.get(currentId).put(Character.valueOf(ch), nextId);
                }
            }
            return new DFA(0, dfaTransitions, acceptingTokens);
        }

        private static void markAccepting(int dfaId, StateSet set, NFA nfa, Map<Integer, TokenSpec> acceptingTokens) {
            TokenSpec best = null;
            for (int stateId = set.bits.nextSetBit(0); stateId >= 0; stateId = set.bits.nextSetBit(stateId + 1)) {
                TokenSpec token = nfa.states.get(stateId).acceptToken;
                if (token != null && (best == null || token.priority < best.priority)) {
                    best = token;
                }
            }
            if (best != null) {
                acceptingTokens.put(Integer.valueOf(dfaId), best);
            }
        }

        private static StateSet singleton(int state) {
            BitSet bits = new BitSet();
            bits.set(state);
            return new StateSet(bits);
        }

        private static StateSet epsilonClosure(StateSet seed, NFA nfa) {
            BitSet result = (BitSet) seed.bits.clone();
            ArrayDeque<Integer> stack = new ArrayDeque<Integer>();
            for (int state = result.nextSetBit(0); state >= 0; state = result.nextSetBit(state + 1)) {
                stack.push(Integer.valueOf(state));
            }
            while (!stack.isEmpty()) {
                int state = stack.pop().intValue();
                List<Integer> eps = nfa.states.get(state).transitions.get(Character.valueOf(EPSILON));
                if (eps == null) {
                    continue;
                }
                for (Integer next : eps) {
                    if (!result.get(next.intValue())) {
                        result.set(next.intValue());
                        stack.push(next);
                    }
                }
            }
            return new StateSet(result);
        }

        private static StateSet move(StateSet set, char ch, NFA nfa) {
            BitSet result = new BitSet();
            for (int stateId = set.bits.nextSetBit(0); stateId >= 0; stateId = set.bits.nextSetBit(stateId + 1)) {
                List<Integer> targets = nfa.states.get(stateId).transitions.get(Character.valueOf(ch));
                if (targets == null) {
                    continue;
                }
                for (Integer target : targets) {
                    result.set(target.intValue());
                }
            }
            return new StateSet(result);
        }
    }

    private static final class StateSet {
        final BitSet bits;

        StateSet(BitSet bits) {
            this.bits = bits;
        }

        boolean isEmpty() {
            return bits.isEmpty();
        }

        public boolean equals(Object other) {
            return other instanceof StateSet && bits.equals(((StateSet) other).bits);
        }

        public int hashCode() {
            return bits.hashCode();
        }
    }

    private static final class Thompson {
        private final List<NfaState> states = new ArrayList<NfaState>();

        static NFA build(RegexNode root) {
            Thompson builder = new Thompson();
            Fragment fragment = builder.fragment(root);
            return new NFA(builder.states, fragment.start, fragment.accept);
        }

        private int newState() {
            int id = states.size();
            states.add(new NfaState(id));
            return id;
        }

        private Fragment fragment(RegexNode node) {
            if (node instanceof EmptyNode) {
                int s = newState();
                int a = newState();
                states.get(s).addTransition(EPSILON, a);
                return new Fragment(s, a);
            }
            if (node instanceof LiteralNode) {
                int s = newState();
                int a = newState();
                states.get(s).addTransition(((LiteralNode) node).ch, a);
                return new Fragment(s, a);
            }
            if (node instanceof CharClassNode) {
                int s = newState();
                int a = newState();
                for (Character ch : ((CharClassNode) node).characters) {
                    states.get(s).addTransition(ch.charValue(), a);
                }
                return new Fragment(s, a);
            }
            if (node instanceof ConcatNode) {
                ConcatNode concat = (ConcatNode) node;
                Fragment current = fragment(concat.parts.get(0));
                for (int i = 1; i < concat.parts.size(); i++) {
                    Fragment next = fragment(concat.parts.get(i));
                    states.get(current.accept).addTransition(EPSILON, next.start);
                    current = new Fragment(current.start, next.accept);
                }
                return current;
            }
            if (node instanceof UnionNode) {
                UnionNode union = (UnionNode) node;
                int s = newState();
                int a = newState();
                for (RegexNode option : union.options) {
                    Fragment f = fragment(option);
                    states.get(s).addTransition(EPSILON, f.start);
                    states.get(f.accept).addTransition(EPSILON, a);
                }
                return new Fragment(s, a);
            }
            if (node instanceof StarNode) {
                Fragment f = fragment(((StarNode) node).child);
                int s = newState();
                int a = newState();
                states.get(s).addTransition(EPSILON, f.start);
                states.get(s).addTransition(EPSILON, a);
                states.get(f.accept).addTransition(EPSILON, f.start);
                states.get(f.accept).addTransition(EPSILON, a);
                return new Fragment(s, a);
            }
            if (node instanceof PlusNode) {
                Fragment f = fragment(((PlusNode) node).child);
                int s = newState();
                int a = newState();
                states.get(s).addTransition(EPSILON, f.start);
                states.get(f.accept).addTransition(EPSILON, f.start);
                states.get(f.accept).addTransition(EPSILON, a);
                return new Fragment(s, a);
            }
            if (node instanceof OptionalNode) {
                Fragment f = fragment(((OptionalNode) node).child);
                int s = newState();
                int a = newState();
                states.get(s).addTransition(EPSILON, f.start);
                states.get(s).addTransition(EPSILON, a);
                states.get(f.accept).addTransition(EPSILON, a);
                return new Fragment(s, a);
            }
            throw new IllegalArgumentException("Unknown regex node");
        }
    }

    private static final class Fragment {
        final int start;
        final int accept;

        Fragment(int start, int accept) {
            this.start = start;
            this.accept = accept;
        }
    }

    private interface RegexNode {
    }

    private static final class EmptyNode implements RegexNode {
    }

    private static final class LiteralNode implements RegexNode {
        final char ch;

        LiteralNode(char ch) {
            this.ch = ch;
        }
    }

    private static final class CharClassNode implements RegexNode {
        final Set<Character> characters;

        CharClassNode(Set<Character> characters) {
            this.characters = characters;
        }
    }

    private static final class ConcatNode implements RegexNode {
        final List<RegexNode> parts;

        ConcatNode(List<RegexNode> parts) {
            this.parts = parts;
        }
    }

    private static final class UnionNode implements RegexNode {
        final List<RegexNode> options;

        UnionNode(List<RegexNode> options) {
            this.options = options;
        }
    }

    private static final class StarNode implements RegexNode {
        final RegexNode child;

        StarNode(RegexNode child) {
            this.child = child;
        }
    }

    private static final class PlusNode implements RegexNode {
        final RegexNode child;

        PlusNode(RegexNode child) {
            this.child = child;
        }
    }

    private static final class OptionalNode implements RegexNode {
        final RegexNode child;

        OptionalNode(RegexNode child) {
            this.child = child;
        }
    }

    private static final class RegexParser {
        private final String regex;
        private int pos;

        RegexParser(String regex) {
            this.regex = regex;
        }

        RegexNode parse() {
            RegexNode result = parseUnion();
            if (!atEnd()) {
                throw error("Unexpected character `" + peek() + "`");
            }
            return result;
        }

        private RegexNode parseUnion() {
            List<RegexNode> options = new ArrayList<RegexNode>();
            options.add(parseConcat());
            while (!atEnd() && peek() == '|') {
                pos++;
                options.add(parseConcat());
            }
            if (options.size() == 1) {
                return options.get(0);
            }
            return new UnionNode(options);
        }

        private RegexNode parseConcat() {
            List<RegexNode> parts = new ArrayList<RegexNode>();
            while (!atEnd() && peek() != ')' && peek() != '|') {
                parts.add(parseRepeat());
            }
            if (parts.isEmpty()) {
                return new EmptyNode();
            }
            if (parts.size() == 1) {
                return parts.get(0);
            }
            return new ConcatNode(parts);
        }

        private RegexNode parseRepeat() {
            RegexNode node = parseAtom();
            while (!atEnd()) {
                if (peek() == '*') {
                    pos++;
                    node = new StarNode(node);
                } else if (peek() == '+') {
                    pos++;
                    node = new PlusNode(node);
                } else if (peek() == '?') {
                    pos++;
                    node = new OptionalNode(node);
                } else {
                    break;
                }
            }
            return node;
        }

        private RegexNode parseAtom() {
            if (atEnd()) {
                return new EmptyNode();
            }
            char ch = peek();
            if (ch == '(') {
                pos++;
                RegexNode inside = parseUnion();
                expect(')');
                return inside;
            }
            if (ch == '[') {
                return parseClass();
            }
            if (ch == '\\') {
                pos++;
                return new LiteralNode(readEscaped());
            }
            if (ch == ')' || ch == '|' || ch == '*' || ch == '+' || ch == '?') {
                throw error("Unexpected operator `" + ch + "`");
            }
            pos++;
            return new LiteralNode(ch);
        }

        private RegexNode parseClass() {
            expect('[');
            Set<Character> chars = new HashSet<Character>();
            boolean closed = false;
            while (!atEnd()) {
                if (peek() == ']') {
                    pos++;
                    closed = true;
                    break;
                }
                char start = readClassChar();
                if (!atEnd() && peek() == '-' && pos + 1 < regex.length() && regex.charAt(pos + 1) != ']') {
                    pos++;
                    char end = readClassChar();
                    if (end < start) {
                        throw error("Invalid range in character class");
                    }
                    for (char ch = start; ch <= end; ch++) {
                        chars.add(Character.valueOf(ch));
                    }
                } else {
                    chars.add(Character.valueOf(start));
                }
            }
            if (!closed) {
                throw error("Unclosed character class");
            }
            return new CharClassNode(chars);
        }

        private char readClassChar() {
            if (atEnd()) {
                throw error("Unexpected end of character class");
            }
            if (peek() == '\\') {
                pos++;
                return readEscaped();
            }
            return regex.charAt(pos++);
        }

        private char readEscaped() {
            if (atEnd()) {
                throw error("Trailing escape");
            }
            char ch = regex.charAt(pos++);
            if (ch == 'n') {
                return '\n';
            }
            if (ch == 't') {
                return '\t';
            }
            if (ch == 'r') {
                return '\r';
            }
            return ch;
        }

        private void expect(char expected) {
            if (atEnd() || peek() != expected) {
                throw error("Expected `" + expected + "`");
            }
            pos++;
        }

        private char peek() {
            return regex.charAt(pos);
        }

        private boolean atEnd() {
            return pos >= regex.length();
        }

        private IllegalArgumentException error(String message) {
            return new IllegalArgumentException(message + " in regex `" + regex + "` at position " + pos);
        }
    }

    private static String printable(char ch) {
        if (ch == '\n') {
            return "\\n";
        }
        if (ch == '\t') {
            return "\\t";
        }
        if (ch == '\r') {
            return "\\r";
        }
        return String.valueOf(ch);
    }

    private static String printable(String text) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            builder.append(printable(text.charAt(i)));
        }
        return builder.toString();
    }
}
