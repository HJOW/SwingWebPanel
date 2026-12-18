package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Reads JPEG XL's meta-adaptive tree for Modular sample prediction and residual contexts.
 * <p>
 * Modular 표본 예측 및 잔차 문맥에 쓰는 JPEG XL 메타 적응 트리를 읽는다.
 */
final class JpegXlModularTree {

    /** Number of entropy contexts used to serialize a tree. / 트리를 직렬화하는 데 사용하는 엔트로피 문맥 수. */
    private static final int TREE_CONTEXTS = 6;
    /** Split thresholds context. / 분기 임계값 문맥. */
    private static final int THRESHOLD = 0;
    /** Branch property context. / 분기 속성 문맥. */
    private static final int PROPERTY = 1;
    /** Leaf predictor context. / 잎 예측 방식 문맥. */
    private static final int PREDICTOR = 2;
    /** Leaf offset context. / 잎 오프셋 문맥. */
    private static final int OFFSET = 3;
    /** Leaf multiplier exponent context. / 잎 배율 지수 문맥. */
    private static final int MULTIPLIER_EXPONENT = 4;
    /** Leaf multiplier significand context. / 잎 배율 유효 숫자 문맥. */
    private static final int MULTIPLIER_VALUE = 5;
    /** Number of available tree properties. / 사용 가능한 트리 속성 개수. */
    private static final int PROPERTIES = 256;
    /** Maximum number of levels below the root. / 뿌리 아래에 있을 수 있는 최대 깊이. */
    private static final int MAX_DEPTH = 2048;
    /** Upper bound on nodes before the section-specific allocation limit. / 절에서 정한 한도를 적용하기 전 최대 노드 수. */
    private static final int MAX_NODES = 1 << 22;
    /** Number of decodable predictors. / 복호에 사용하는 예측 방식 개수. */
    private static final int PREDICTORS = 14;

    /** Nodes in breadth-first order. / 너비 우선 순서의 노드. */
    private final Node[] nodes;
    /** Number of residual contexts, one per leaf. / 잔차 문맥 수. 잎마다 하나씩. */
    final int contexts;
    /** Number of properties used by the tree, at least the base property count. / 트리가 사용하는 속성 수. 최소 기본 속성 개수. */
    final int properties;
    /** Whether any node depends on weighted prediction. / 가중 예측에 의존하는 노드가 있는지 여부. */
    final boolean weighted;

    /** Stores checked nodes and their leaf count. / 검증한 노드와 잎 개수를 보관한다. */
    private JpegXlModularTree(Node[] nodes, int contexts) {
        this.nodes = nodes;
        this.contexts = contexts;
        int count = JpegXlModularPrediction.BASE_PROPERTIES;
        boolean usesWeighted = false;
        for (Node node : nodes) { // 실제 트리에 필요한 참조 채널 수와 가중 계산 여부를 기록한다.
            count = Math.max(count, node.property + 1);
            usesWeighted |= node.property == JpegXlModularPrediction.WEIGHTED_PROPERTY
                    || node.property < 0 && node.predictor == JpegXlModularPrediction.WEIGHTED;
        }
        properties = count;
        weighted = usesWeighted;
    }

    /** Reads one breadth-first tree and validates its property ranges. / 너비 우선 트리 하나를 읽고 속성 범위를 검증한다. */
    static JpegXlModularTree read(JpegXlBits bits, int limit) throws MediaException {
        JpegXlEntropy coding = JpegXlEntropy.read(bits, TREE_CONTEXTS, 0);
        int maximum = Math.min(limit, MAX_NODES);
        List<Node> nodes = new ArrayList<Node>();
        int pending = 1;
        int leaves = 0;
        // 아직 읽지 않은 자식이 없어질 때까지 분기 노드와 잎을 너비 우선으로 읽는다.
        while (pending > 0) {
            if (nodes.size() + pending > maximum) {
                throw invalid("tree exceeds node limit");
            }
            int property = checked(coding.value(PROPERTY), PROPERTIES, "invalid property") - 1;
            pending--;
            // 가지의 자식은 이미 예약된 모든 노드 다음에 왼쪽·오른쪽 순서로 배치된다.
            if (property >= 0) {
                int split = signed(coding.value(THRESHOLD));
                nodes.add(new Node(property, split, nodes.size() + pending + 1, 0, 0, 1));
                pending += 2;
            } else {
                nodes.add(readLeaf(coding, leaves++));
            }
        }
        coding.finish();
        Node[] result = nodes.toArray(new Node[nodes.size()]);
        validateRanges(result);
        return new JpegXlModularTree(result, leaves);
    }

    /** Reads the predictor, signed offset and multiplier of one residual context. / 잔차 문맥 하나의 예측 방식, 부호 있는 오프셋, 배율을 읽는다. */
    private static Node readLeaf(JpegXlEntropy coding, int context) throws MediaException {
        int predictor = checked(coding.value(PREDICTOR), PREDICTORS - 1, "invalid predictor");
        int offset = signed(coding.value(OFFSET));
        int exponent = checked(coding.value(MULTIPLIER_EXPONENT), 30, "invalid multiplier exponent");
        int value = checked(coding.value(MULTIPLIER_VALUE), (int) ((1L << (31 - exponent)) - 2), "invalid multiplier");
        return new Node(-1, 0, context, predictor, offset, (value + 1) << exponent);
    }

    /** Validates a context-specific unsigned upper bound. / 문맥별 부호 없는 값의 상한을 검증한다. */
    private static int checked(long value, int max, String detail) throws MediaException {
        if (value > max) {
            throw invalid(detail);
        }
        return (int) value;
    }

    /** Checks that successive splits leave both sides reachable without using the Java call stack. / 연속 분기에서 두 경로가 모두 도달 가능한지 Java 호출 스택 없이 검증한다. */
    private static void validateRanges(Node[] nodes) throws MediaException {
        int[] lower = new int[PROPERTIES];
        int[] upper = new int[PROPERTIES];
        Arrays.fill(lower, Integer.MIN_VALUE);
        Arrays.fill(upper, Integer.MAX_VALUE);
        int[] position = new int[MAX_DEPTH + 1];
        int[] restoreLimit = new int[MAX_DEPTH + 1];
        byte[] branch = new byte[MAX_DEPTH + 1];
        int depth = 0;
        // 재귀 대신 스택으로 트리를 순회하며 모든 분기 임계값이 도달 가능한 범위인지 검사한다.
        while (depth >= 0) {
            Node node = nodes[position[depth]];
            int property = node.property;
            if (property < 0) {
                depth--;
            } else if (branch[depth] == 0) {
                if (depth == MAX_DEPTH || node.split < lower[property] || node.split >= upper[property]) {
                    throw invalid("unreachable split or excessive tree depth");
                }
                // 노드의 첫 경로는 임계값보다 큰 값만 받는다.
                restoreLimit[depth] = lower[property];
                lower[property] = node.split + 1;
                branch[depth] = 1;
                position[++depth] = node.destination;
                branch[depth] = 0;
            } else if (branch[depth] == 1) {
                // 첫 경로의 제한을 되돌리고 임계값 이하의 두 번째 경로를 검사한다.
                lower[property] = restoreLimit[depth];
                restoreLimit[depth] = upper[property];
                upper[property] = node.split;
                branch[depth] = 2;
                position[++depth] = node.destination + 1;
                branch[depth] = 0;
            } else {
                upper[property] = restoreLimit[depth];
                depth--;
            }
        }
    }

    /** Selects the context and predictor for the current sample. / 현재 표본의 문맥과 예측 방식을 선택한다. */
    Node select(int[] properties) {
        Node node = nodes[0];
        // 속성값과 임계값을 비교하며 루트에서 해당 잎까지 내려간다.
        while (node.property >= 0) {
            int value = node.property < properties.length ? properties[node.property] : 0;
            node = nodes[node.destination + (value > node.split ? 0 : 1)];
        }
        return node;
    }

    /** Restores a signed residual using its low-bit sign. / 하위 비트 부호에서 부호 있는 잔차를 복원한다. */
    static int signed(long value) {
        return (int) ((value >>> 1) ^ -(value & 1));
    }

    /** Creates a malformed tree diagnostic. / 손상된 트리에 대한 진단을 만든다. */
    private static MediaException invalid(String detail) {
        return new MediaException(MediaException.Kind.CORRUPT, "JPEG XL Modular tree: " + detail);
    }

    /** A decision node or a predictor and residual context. / 결정 노드 또는 예측 방식과 잔차 문맥. */
    static final class Node {
        /** Property index for a branch, or -1 for a leaf. / 분기 속성 인덱스. 잎이면 -1. */
        private final int property;
        /** Threshold of a branch. / 분기 임계값. */
        private final int split;
        /** First child index or residual context at a leaf. / 첫 자식 인덱스 또는 잎의 잔차 문맥. */
        final int destination;
        /** Predictor number stored at a leaf. / 잎에서 지정하는 예측 방식 번호. */
        final int predictor;
        /** Signed additive prediction offset. / 예측에 더하는 부호 있는 오프셋. */
        final int offset;
        /** Factor multiplying a signed residual. / 부호 있는 잔차에 곱하는 배율. */
        final int multiplier;

        /** Creates a node with checked decision or reconstruction fields. / 검증한 결정 또는 복원 필드로 노드를 만든다. */
        private Node(int property, int split, int destination, int predictor, int offset, int multiplier) {
            this.property = property;
            this.split = split;
            this.destination = destination;
            this.predictor = predictor;
            this.offset = offset;
            this.multiplier = multiplier;
        }

        /** Combines the predictor and signed residual using 32-bit sample arithmetic. / 예측값과 부호 있는 잔차를 32비트 표본 산술로 결합한다. */
        int sample(long prediction, long unsignedResidual) {
            return (int) (prediction + offset + (long) signed(unsignedResidual) * multiplier);
        }
    }
}
