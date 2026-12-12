package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.nio.charset.Charset;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** An ordered name or number tree from a PDF document. / PDF 문서의 정렬된 이름 또는 숫자 트리. */
final class PdfTree {

    /** Preserves unsigned byte ordering for name-tree string keys. / 이름 트리의 문자열 키를 부호 없는 바이트 순서 그대로 보존하는 문자셋. */
    private static final Charset BYTE_CHARSET = Charset.forName("ISO-8859-1");
    /** Maximum path length for a tree. / 트리의 최대 경로 길이. */
    private static final int MAX_DEPTH = 100;
    /** Maximum total tree nodes visited. / 방문할 수 있는 최대 트리 노드 수. */
    private static final int MAX_NODES = 32768;
    /** Maximum number of indexed pairs. / 인덱스에 넣을 최대 쌍의 수. */
    private static final int MAX_PAIRS = 65536;
    /** Maximum retained name key bytes. / 보관할 이름 키 바이트 수의 상한. */
    private static final int MAX_NAME_BYTES = 8 * 1024 * 1024;

    /** Whether keys are integers. / 키가 정수인지 여부. */
    private final boolean numeric;
    /** Ordered key and value references in the tree. / 트리의 정렬된 키와 값 참조. */
    private final TreeMap<Key, PdfObject> values = new TreeMap<Key, PdfObject>();

    /** Creates an empty index of the given key kind. / 지정한 키 종류를 갖는 빈 인덱스를 만든다.
     * @param numeric whether this index uses numbers / 정수 키를 사용하는지 여부
     */
    private PdfTree(boolean numeric) {
        this.numeric = numeric;
    }

    /** Loads the ordered keys underneath a name or number tree root. / 이름이나 숫자 트리의 루트 아래에서 정렬된 키를 읽는다.
     * @param file document that resolves references / 참조를 해석할 문서
     * @param root root node or null when absent / 루트 노드 또는 누락되었으면 null
     * @param numeric whether the tree uses integers / 트리가 정수 키를 쓰는지 여부
     * @return indexed tree / 인덱스를 만든 트리
     * @throws IOException if keys, ranges or nodes are invalid / 키·범위·노드 오류 시
     */
    static PdfTree read(PdfFile file, PdfObject root, boolean numeric) throws IOException {
        PdfTree tree = new PdfTree(numeric);
        if (!PdfCatalog.missing(root)) {
            tree.new Reader(file).visit(root, 0);
        }
        return tree;
    }

    /** Finds an entry with the exact byte name. / 정확한 바이트 이름을 쓰는 항목을 찾는다.
     * @param name PDF string bytes in the name tree / 이름 트리 PDF 문자열의 바이트
     * @return raw value or null for an unknown key / 원시 값 또는 알 수 없는 키이면 null
     */
    PdfObject name(byte[] name) {
        return numeric ? null : values.get(new Key(new String(name, BYTE_CHARSET), 0));
    }

    /** Finds an entry with the exact numeric key. / 정확한 숫자 키를 쓰는 항목을 찾는다.
     * @param number number tree key / 숫자 트리 키
     * @return raw value or null for an unknown key / 원시 값 또는 알 수 없는 키이면 null
     */
    PdfObject number(long number) {
        return numeric ? values.get(new Key(null, number)) : null;
    }

    /** Returns the greatest numeric key that does not exceed the given value. / 지정한 숫자를 넘지 않는 가장 큰 키를 반환한다.
     * @param number upper bound for the lookup / 조회할 숫자의 상한
     * @return matching key or -1 if none / 찾은 키 또는 없으면 -1
     */
    long numberAtOrBefore(long number) {
        Key key = numeric ? values.floorKey(new Key(null, number)) : null;
        return key == null ? -1 : key.number;
    }

    /** Comparable raw byte string or numeric key. / 비교 가능한 원시 바이트 문자열 또는 숫자 키. */
    private static final class Key implements Comparable<Key> {
        /** Raw bytes mapped to characters, or null for a number. / 문자로 옮긴 원시 바이트 또는 숫자 키이면 null. */
        private final String text;
        /** Numeric key value. / 숫자 키의 값. */
        private final long number;

        /** Creates a key for one kind of tree. / 한 종류의 트리에 쓰는 키를 만든다.
         * @param text byte-preserving text for a name tree / 이름 트리의 바이트를 보존한 텍스트
         * @param number key for a number tree / 숫자 트리의 키
         */
        Key(String text, long number) {
            this.text = text;
            this.number = number;
        }

        /** Compares keys from the same kind of tree. / 같은 종류의 트리에서 가져온 키를 비교한다.
         * @param other key to compare / 비교할 키
         * @return negative, zero or positive comparison result / 음수·0·양수 비교 결과
         */
        public int compareTo(Key other) {
            if (text != null) {
                return text.compareTo(other.text);
            }
            if (number < other.number) {
                return -1;
            }
            return number == other.number ? 0 : 1;
        }
    }

    /** Builds the index while checking ordered, non-overlapping ranges. / 정렬되고 겹치지 않는 범위를 확인하며 인덱스를 만든다. */
    private final class Reader {
        /** Document for resolving referenced nodes and keys. / 참조한 노드와 키를 해석할 문서. */
        private final PdfFile file;
        /** Indirect node numbers already visited. / 이미 방문한 간접 노드 번호. */
        private final BitSet visited = new BitSet();
        /** Number of nodes entered so far. / 지금까지 순회한 노드 수. */
        private int nodes;
        /** Sum of retained name key lengths. / 보관한 이름 키 길이의 합계. */
        private int nameBytes;
        /** Estimated retained memory across keys and direct values. / 키와 직접 값들이 보관될 것으로 추정한 메모리 크기. */
        private long retained;

        /** Starts one tree traversal. / 트리 순회를 시작한다.
         * @param file document context / 문서 문맥
         */
        Reader(PdfFile file) {
            this.file = file;
        }

        /** Reads a leaf's pairs or traverses a branch's children. / 잎의 쌍을 읽거나 내부 노드의 자식을 순회한다.
         * @param node current node value / 현재 노드 값
         * @param depth path length so far / 현재까지의 경로 길이
         * @throws IOException on an invalid or oversized tree / 트리 형식·크기 오류 시
         */
        void visit(PdfObject node, int depth) throws IOException {
            PdfInput.checkInterrupted();
            if (depth >= MAX_DEPTH || ++nodes > MAX_NODES) {
                throw PdfLexer.limit("PDF name or number tree limit exceeded", 0);
            }
            if (node != null && node.type == PdfObject.Type.REFERENCE) {
                int number = node.reference().number;
                if (visited.get(number)) {
                    throw PdfLexer.error("Repeated or cyclic PDF name or number tree node", 0);
                }
                visited.set(number);
            }
            Map<String, PdfObject> entries = PdfCatalog.dictionary(file.resolve(node), "tree node");
            Key prior = values.isEmpty() ? null : values.lastKey();
            PdfObject children = file.resolve(entries.get("Kids"));
            PdfObject pairs = file.resolve(entries.get(numeric ? "Nums" : "Names"));
            if (!PdfCatalog.missing(children)) {
                if (children.type != PdfObject.Type.ARRAY || !PdfCatalog.missing(pairs)) {
                    throw PdfLexer.error("Invalid PDF tree Kids array", 0);
                }
                // 선언한 자식 순서대로 방문해 각 범위가 앞 범위의 뒤에 이어지는지 확인한다.
                for (PdfObject child : children.items()) {
                    visit(child, depth + 1);
                }
            } else {
                addPairs(pairs);
            }
            checkLimits(file.resolve(entries.get("Limits")), prior);
        }

        /** Adds a leaf's alternating keys and values. / 잎에 번갈아 적힌 키와 값의 쌍을 추가한다.
         * @param pairs resolved name or number array / 해석한 이름 또는 숫자 배열
         * @throws IOException if the array is malformed or too large / 배열 형식 오류 또는 크기 한도 초과 시
         */
        private void addPairs(PdfObject pairs) throws IOException {
            if (pairs == null || pairs.type != PdfObject.Type.ARRAY || (pairs.items().size() & 1) != 0) {
                throw PdfLexer.error("Invalid PDF tree key/value array", 0);
            }
            List<PdfObject> items = pairs.items();
            if (items.size() / 2 > MAX_PAIRS - values.size()) {
                throw PdfLexer.limit("Too many PDF tree entries", 0);
            }
            // 짝수 번째 항목은 키, 바로 뒤 항목은 나중에 해석할 값이다.
            for (int i = 0; i < items.size(); i += 2) {
                if ((i & 1023) == 0) {
                    PdfInput.checkInterrupted();
                }
                Key key = readKey(items.get(i));
                if (!values.isEmpty() && values.lastKey().compareTo(key) >= 0) {
                    throw PdfLexer.error("Unordered or duplicate PDF tree key", 0);
                }
                if (key.text != null) {
                    nameBytes += key.text.length();
                    if (nameBytes > MAX_NAME_BYTES) {
                        throw PdfLexer.limit("PDF name tree keys exceed the byte budget", 0);
                    }
                }
                PdfObject value = items.get(i + 1);
                retained += 80 + value.retainedBytes() + (key.text == null ? 0 : 2L * key.text.length());
                if (retained > PdfFilters.outputLimit() * 2L) {
                    throw PdfLexer.limit("PDF tree metadata exceeds its memory budget", 0);
                }
                values.put(key, value);
            }
        }

        /** Validates optional declared bounds against the keys actually found. / 선택으로 선언한 범위를 실제 키의 범위와 대조한다.
         * @param limits resolved optional Limits array / 해석한 선택 Limits 배열
         * @param prior last key before the current subtree / 현재 하위 트리 앞의 마지막 키
         * @throws IOException if the declared limits are invalid / 선언한 범위가 잘못되었을 때
         */
        private void checkLimits(PdfObject limits, Key prior) throws IOException {
            if (PdfCatalog.missing(limits)) {
                return;
            }
            if (limits.type != PdfObject.Type.ARRAY || limits.items().size() != 2 || values.isEmpty()) {
                throw PdfLexer.error("Invalid PDF tree Limits array", 0);
            }
            Key first = prior == null ? values.firstKey() : values.higherKey(prior);
            Key lower = readKey(limits.items().get(0));
            Key upper = readKey(limits.items().get(1));
            if (first == null || first.compareTo(lower) != 0 || values.lastKey().compareTo(upper) != 0) {
                throw PdfLexer.error("PDF tree Limits do not match the subtree", 0);
            }
        }

        /** Resolves a PDF string or integer key without converting it to a display encoding. / 표시용 인코딩으로 바꾸지 않고 PDF 문자열 또는 정수 키를 해석한다.
         * @param value key value or reference / 키 값 또는 참조
         * @return comparable tree key / 비교 가능한 트리 키
         * @throws IOException if the key or its reference is invalid / 키 또는 참조 오류 시
         */
        private Key readKey(PdfObject value) throws IOException {
            PdfObject resolved = file.resolve(value);
            if (numeric && resolved != null && resolved.type == PdfObject.Type.INTEGER && resolved.integerValue() >= 0) {
                return new Key(null, resolved.integerValue());
            }
            if (!numeric && resolved != null && resolved.type == PdfObject.Type.STRING) {
                return new Key(new String(resolved.stringBytes(), BYTE_CHARSET), 0);
            }
            throw PdfLexer.error("Invalid PDF tree key", 0);
        }
    }
}
