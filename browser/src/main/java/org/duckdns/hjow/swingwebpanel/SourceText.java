package org.duckdns.hjow.swingwebpanel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Indexes the original source for bounded Swing text views and literal search.
 * Swing의 텍스트 표시 범위를 제한하고 리터럴 검색을 할 수 있도록 수신 원문을 색인한다.
 */
final class SourceText {
    /** The largest number of UTF-16 units shown at once. / 한 번에 표시할 최대 UTF-16 단위 수. */
    static final int CHUNK_SIZE = 16384;

    /** The original source as received. / 수신한 원문. */
    private final String source;
    /** Display spans in source order. / 원문 순으로 정렬한 표시 구간. */
    private final List<Chunk> chunks = new ArrayList<Chunk>();

    /**
     * Builds a compact display index. / 표시 구간 색인을 만든다.
     * @param source received text / 수신 원문
     * @throws InterruptedException when the view has been closed / 보기가 닫혀서 작업이 중단된 경우
     */
    SourceText(String source) throws InterruptedException {
        this.source = source;
        int start = 0;
        int line = 1;
        // 원문 끝까지 구간의 시작·끝과 줄 번호만 보관한다. 빈 원문도 하나의 구간을 만든다.
        do {
            checkInterrupted();
            int end = start + Math.min(CHUNK_SIZE, source.length() - start);
            if (end < source.length()) {
                // 구간 후반에 줄 끝이 있으면 다음 구간을 새 줄에서 시작한다.
                int boundary = end;
                int minimum = start + CHUNK_SIZE / 2;
                // 줄바꿈이 없는 원문에서도 구간 바깥으로 검색하지 않는다.
                while (boundary > minimum && source.charAt(boundary - 1) != '\n') {
                    boundary--;
                }
                if (boundary > minimum) {
                    end = boundary;
                } else if ((Character.isHighSurrogate(source.charAt(end - 1)) && Character.isLowSurrogate(source.charAt(end)))
                        || (source.charAt(end - 1) == '\r' && source.charAt(end) == '\n')) {
                    end--;
                }
            }
            chunks.add(new Chunk(start, end, line, start > 0 && source.charAt(start - 1) != '\n'));
            // 이 구간의 줄 끝 수를 다음 구간의 첫 줄 번호에 더한다.
            for (int offset = start; offset < end; offset++) {
                if (source.charAt(offset) == '\n') {
                    line++;
                }
            }
            start = end;
        } while (start < source.length());
    }

    /** Returns the number of display spans. / 표시 구간 개수를 반환한다.
     * @return display span count / 표시 구간 개수 */
    int chunkCount() {
        return chunks.size();
    }

    /** Finds the index of the span containing an offset. / 오프셋을 포함하는 구간 번호를 구한다.
     * @param offset UTF-16 offset in the source / 원문의 UTF-16 오프셋
     * @return zero-based span index / 0부터 시작하는 구간 번호 */
    int chunkAt(int offset) {
        int low = 0;
        int high = chunks.size() - 1;
        // 시작 위치를 기준으로 해당 위치가 속한 마지막 구간을 찾는다.
        while (low < high) {
            int middle = low + (high - low + 1) / 2;
            if (chunks.get(middle).start <= offset) {
                low = middle;
            } else {
                high = middle - 1;
            }
        }
        return low;
    }

    /** Finds the UTF-16 offset of a line, clamping past the end. / 줄의 UTF-16 오프셋을 찾으며 끝을 지나면 원문 끝을 반환한다.
     * @param line one-based line number / 1부터 시작하는 줄 번호
     * @return line start or end of source / 줄 시작 또는 원문 끝 */
    int offsetForLine(int line) {
        if (line <= 1) {
            return 0;
        }
        int low = 0;
        int high = chunks.size();
        // 해당 줄이 시작되기 직전의 표시 구간을 이분 탐색한다.
        while (low < high) {
            int middle = (low + high) / 2;
            if (chunks.get(middle).firstLine < line) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        Chunk chunk = chunks.get(Math.max(0, low - 1));
        int row = chunk.firstLine;
        int offset = chunk.start;
        // 한 구간 안에서만 줄 끝을 세어 원하는 줄의 시작을 찾는다.
        while (offset < chunk.end && row < line) {
            if (source.charAt(offset++) == '\n') {
                row++;
            }
        }
        return row == line ? offset : source.length();
    }

    /** Finds the one-based source line at an offset. / 오프셋에 해당하는 원문의 1부터 시작하는 줄 번호를 반환한다.
     * @param offset UTF-16 source offset / 원문의 UTF-16 오프셋
     * @return one-based line number / 1부터 시작하는 줄 번호 */
    int lineAt(int offset) {
        Chunk chunk = chunks.get(chunkAt(offset));
        int line = chunk.firstLine;
        // 검색 위치까지 해당 구간에서 지나간 줄 끝을 더한다.
        for (int at = chunk.start; at < offset; at++) {
            if (source.charAt(at) == '\n') {
                line++;
            }
        }
        return line;
    }

    /** Retrieves a span. / 표시 구간을 반환한다.
     * @param index zero-based span index / 0부터 시작하는 구간 번호
     * @return display span / 표시 구간 */
    Chunk chunk(int index) {
        return chunks.get(index);
    }

    /** Reads the source text of a span. / 지정한 구간의 원문을 읽는다.
     * @param chunk span inside this source / 이 원문에 속한 구간
     * @return substring exactly as received / 수신한 그대로의 문자열 */
    String read(Chunk chunk) {
        return source.substring(chunk.start, chunk.end);
    }

    /**
     * Finds non-overlapping literal matches across the entire source. / 전체 원문에서 겹치지 않는 리터럴 일치를 검색한다.
     * @param query literal text / 검색어
     * @param matchCase whether case is significant / 대소문자 구분 여부
     * @return match positions in source order / 원문 순서의 일치 위치
     * @throws InterruptedException if the search is cancelled / 검색이 취소된 경우
     */
    Matches find(String query, boolean matchCase) throws InterruptedException {
        return find(query, matchCase, Integer.MAX_VALUE);
    }

    /** Searches up to a given number of literal matches. / 정해진 개수까지 리터럴 일치를 찾는다.
     * @param query literal text / 검색어
     * @param matchCase whether case is significant / 대소문자 구분 여부
     * @param limit maximum matches / 최대 일치 수
     * @return first matching offsets / 앞에서부터의 일치 오프셋
     * @throws InterruptedException if cancelled / 취소하면 */
    Matches find(String query, boolean matchCase, int limit) throws InterruptedException {
        if (query.length() == 0 || limit <= 0) {
            return new Matches(new int[0], 0);
        }
        int flags = matchCase ? Pattern.LITERAL : Pattern.LITERAL | Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
        Matcher matcher = Pattern.compile(query, flags).matcher(source);
        int[] starts = new int[Math.min(16, limit)];
        int size = 0;
        // 표시 구간과 상관없이 원문 전체를 검색하며 결과의 시작 위치만 저장한다.
        while (size < limit && matcher.find()) {
            checkInterrupted();
            if (size == starts.length) {
                starts = Arrays.copyOf(starts, Math.min(limit, starts.length * 2));
            }
            starts[size++] = matcher.start();
        }
        return new Matches(Arrays.copyOf(starts, size), query.length());
    }

    /** Exits a background operation promptly after cancellation. / 취소한 백그라운드 작업을 일찍 종료한다.
     * @throws InterruptedException if this thread was interrupted / 현재 스레드가 인터럽트된 경우 */
    private static void checkInterrupted() throws InterruptedException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException();
        }
    }

    /** The immutable boundaries of one display span. / 한 표시 구간의 불변 경계. */
    static final class Chunk {
        /** Inclusive UTF-16 start. / 포함하는 UTF-16 시작점. */
        final int start;
        /** Exclusive UTF-16 end. / 포함하지 않는 UTF-16 끝점. */
        final int end;
        /** One-based first source line. / 첫 원문 줄의 1부터 시작하는 번호. */
        final int firstLine;
        /** Whether the first line already started in another chunk. / 첫 줄이 앞 구간에서 시작됐는지 여부. */
        final boolean continuation;

        /** Saves the range and line info. / 범위와 줄 정보를 보관한다.
         * @param start inclusive start / 포함하는 시작점
         * @param end exclusive end / 포함하지 않는 끝점
         * @param firstLine first line number / 첫 줄 번호
         * @param continuation whether this span starts within a line / 줄 중간에서 시작하는지 여부 */
        Chunk(int start, int end, int firstLine, boolean continuation) {
            this.start = start;
            this.end = end;
            this.firstLine = firstLine;
            this.continuation = continuation;
        }
    }

    /** Ordered results of one literal search. / 한 리터럴 검색에서 얻은 정렬된 결과. */
    static final class Matches {
        /** Sorted UTF-16 start offsets. / 정렬된 UTF-16 시작 오프셋. */
        private final int[] starts;
        /** The UTF-16 length of the matched literal. / 일치한 리터럴의 UTF-16 길이. */
        final int length;

        /** Retains the owned search results. / 검색 결과를 보관한다.
         * @param starts ordered match offsets / 정렬한 일치 오프셋
         * @param length match length / 일치 길이 */
        Matches(int[] starts, int length) {
            this.starts = starts;
            this.length = length;
        }

        /** Gives the number of matches. / 일치 개수를 반환한다.
         * @return number of matches / 일치 개수 */
        int size() {
            return starts.length;
        }

        /** Finds the first match at or after the source offset, wrapping to the start.
         * 원문 오프셋 이상인 첫 일치를 찾고 없으면 처음으로 돌아간다.
         * @param offset UTF-16 source offset / 원문의 UTF-16 오프셋
         * @return match index or -1 if empty / 일치 번호. 결과가 없으면 -1 */
        int atOrAfter(int offset) {
            if (starts.length == 0) {
                return -1;
            }
            int index = Arrays.binarySearch(starts, offset);
            int insertion = index >= 0 ? index : -index - 1;
            return insertion == starts.length ? 0 : insertion;
        }

        /** Retrieves a match offset. / 일치한 위치를 반환한다.
         * @param index match index / 일치 번호
         * @return UTF-16 source offset / 원문의 UTF-16 오프셋 */
        int start(int index) {
            return starts[index];
        }
    }
}
