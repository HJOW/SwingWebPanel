package org.duckdns.hjow.swingwebpanel;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies source indexing and literal search. / 소스 원문의 색인과 리터럴 검색을 검증한다. */
public final class SourceTextTest {
    /** Checks line offsets across display chunks and the bounded file-search path. / 표시 구간을 넘는 줄 오프셋과 제한 검색 경로를 검증한다.
     * @throws Exception if indexing is interrupted / 색인 중 인터럽트되면 */
    public void testLineOffsetsAcrossChunks() throws Exception {
        StringBuilder source = new StringBuilder();
        // 두 구간에 걸친 첫 줄과 그 뒤 줄의 위치를 구분한다.
        for (int i = 0; i < SourceText.CHUNK_SIZE + 6; i++) {
            source.append('a');
        }
        source.append("\r\nneedle\nneedle\n");
        SourceText text = new SourceText(source.toString());
        int first = source.indexOf("needle");
        Check.equal(first, text.offsetForLine(2), "second line after a long continued row");
        Check.equal(2, text.lineAt(first), "offset points to the second original line");
        Check.equal(first + 7, text.offsetForLine(3), "third line starts after the second LF");
        Check.equal(source.length(), text.offsetForLine(50), "going beyond the document clamps to the end");
        Check.equal(1, text.find("NEEDLE", false, 1).size(), "all-file matching honors its per-query result limit");
    }

    /** Creates this suite. / 이 시험 모음을 만든다. */
    public SourceTextTest() {
    }

    /** Finds literal matches even across a display boundary. / 표시 구간 경계를 넘어선 리터럴도 찾는다.
     * @throws Exception if indexing fails / 색인 생성이 실패한 경우 */
    public void testLiteralMatchingAndWrap() throws Exception {
        int boundary = SourceText.CHUNK_SIZE;
        SourceText text = new SourceText(fill(boundary - 1) + "a.B\r\nA.b A_B");
        Check.equal(1, text.chunkAt(boundary), "the search term crosses a display boundary");
        SourceText.Matches matches = text.find("A.B", false);
        Check.equal(2, matches.size(), "a dot is literal and case can be ignored");
        Check.equal(boundary - 1, matches.start(0), "first result offset");
        Check.equal(1, matches.atOrAfter(boundary), "start from the next result");
        Check.equal(0, matches.atOrAfter(boundary + 20), "wrap to first result");
        Check.equal(0, text.find("A.B", true).size(), "matching case uses exact text");
        Check.equal(-1, text.find("", false).atOrAfter(0), "an empty query has no results");
    }

    /** Keeps surrogate pairs, CRLF and line numbers across boundaries. / 구간 경계에서 대리 쌍·CRLF·줄 번호를 유지한다.
     * @throws Exception if indexing fails / 색인 생성이 실패한 경우 */
    public void testChunkBoundaries() throws Exception {
        String prefix = fill(SourceText.CHUNK_SIZE - 1);
        String emoji = new String(Character.toChars(0x1f600));
        SourceText split = new SourceText(prefix + emoji + "next");
        Check.equal(prefix, split.read(split.chunk(0)), "the surrogate pair stays together");
        Check.isTrue(split.chunk(1).continuation, "a long source line continues in the next span");
        Check.equal(emoji + "next", split.read(split.chunk(1)), "the second span starts with the complete symbol");
        SourceText lines = new SourceText(prefix + "\r\nnext");
        Check.equal("\r\nnext", lines.read(lines.chunk(1)), "CRLF stays together");
        lines = new SourceText(fill(SourceText.CHUNK_SIZE - 2) + "\nsecond\nthird");
        Check.equal(2, lines.chunk(1).firstLine, "line numbers count preceding newlines");
        Check.isFalse(lines.chunk(1).continuation, "a boundary on a newline starts a new line");
    }

    /** Retains multi-megabyte source without giant display spans. / 수 MB 원문을 큰 표시 구간 없이 보존한다.
     * @throws Exception if indexing fails / 색인 생성이 실패한 경우 */
    public void testLargeSingleLine() throws Exception {
        String source = fill(3 * 1024 * 1024) + "끝";
        SourceText text = new SourceText(source);
        int offset = 0;
        // 표시 구간이 원문을 빈틈 없이 덮으며 배치 크기 제한을 지키는지 확인한다.
        for (int i = 0; i < text.chunkCount(); i++) {
            SourceText.Chunk chunk = text.chunk(i);
            Check.equal(offset, chunk.start, "adjacent chunks are continuous");
            Check.isTrue(chunk.end - chunk.start <= SourceText.CHUNK_SIZE, "bounded display cost");
            offset = chunk.end;
        }
        Check.equal(source.length(), offset, "the last chunk reaches the original end");
        Check.equal(source.length() - 1, text.find("끝", true).start(0), "search reaches the original end");
        Check.equal(1, new SourceText("").chunkCount(), "empty source has a single empty view");
    }

    /** Builds a single long test line. / 줄바꿈 없는 긴 시험 원문을 만든다.
     * @param length number of characters / 문자 개수
     * @return test line / 시험 원문 */
    private static String fill(int length) {
        char[] chars = new char[length];
        Arrays.fill(chars, 'x');
        return new String(chars);
    }
}
