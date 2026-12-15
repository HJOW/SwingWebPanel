package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks prefix trees with independently written wire codewords.
 * <p>
 * 독립적으로 작성한 전송 코드워드로 접두 트리를 검증한다.
 */
public final class JpegXlHuffmanTest {

    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXlHuffmanTest() {
    }

    /** Checks empty-bit leaves and the unequal four-leaf shape. / 비트 없는 잎과 불균형한 네 잎 모양을 검증한다. */
    public void testSimpleTrees() throws MediaException {
        verify("", 1, new int[] {0, 0}, 0);
        verify("31", 4, new int[] {3, 3}, 6);
        verify("eda0b503", 8, new int[] {6, 1, 0, 5}, 26);
    }

    /** Checks ordered codewords and repeated nonzero and zero lengths. / 순서화된 코드워드와 0 및 비영 길이 반복을 검증한다. */
    public void testComplexTreesAndRuns() throws MediaException {
        verify("dc5903", 6, new int[] {0, 1, 2}, 18);
        verify("303836461536", 15, new int[] {11, 12, 13, 14}, 46);
        verify("70007032", 4, new int[] {3}, 30);
    }

    /** Rejects duplicate, out-of-range, oversubscribed and truncated trees. / 중복, 범위 초과, 초과 배정, 잘린 트리를 거부한다. */
    public void testCorruptTrees() throws MediaException {
        reject("55", 4);
        reject("31", 3);
        reject("70007031", 4);
        reject("700070", 4);
        reject("303836461536", 10);
        reject("00200000", 8);
    }

    /** Reads all expected symbols and checks the position of the next field. / 모든 기대 기호를 읽고 다음 필드 위치를 확인한다. */
    private static void verify(String wire, int alphabet, int[] expected, long next) throws MediaException {
        JpegXlBits bits = new JpegXlBits(bytes(wire));
        JpegXlHuffman code = JpegXlHuffman.read(bits, alphabet);
        for (int symbol : expected) { // 복호할 때 호출자가 기호 수를 정한다.
            Check.equal(symbol, code.symbol(bits), "canonical prefix symbol");
        }
        Check.equal(Long.valueOf(next), Long.valueOf(bits.position()), "next bit");
    }

    /** Checks the error kind for invalid wire fields. / 잘못된 전송 필드의 오류 종류를 확인한다. */
    private static void reject(String wire, int alphabet) throws MediaException {
        try {
            JpegXlHuffman.read(new JpegXlBits(bytes(wire)), alphabet);
            throw new AssertionError("accepted invalid prefix description: " + wire);
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.CORRUPT, expected.getKind(), "prefix code error kind");
        }
    }

    /** Decodes pairs of fixture hex digits. / 검증 자료의 16진수 두 자리씩을 복호한다. */
    private static byte[] bytes(String wire) {
        byte[] bytes = new byte[wire.length() / 2];
        for (int index = 0; index < bytes.length; index++) { // 한 쌍에 한 바이트.
            bytes[index] = (byte) Integer.parseInt(wire.substring(2 * index, 2 * index + 2), 16);
        }
        return bytes;
    }
}
