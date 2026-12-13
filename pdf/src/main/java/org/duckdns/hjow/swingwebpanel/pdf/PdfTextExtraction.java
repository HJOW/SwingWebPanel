package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.geom.AffineTransform;
import java.util.ArrayDeque;
import java.util.Deque;

/** Collects Unicode in content order with spacing inferred from PDF text positions. / PDF 텍스트 위치에서 간격을 추정해 콘텐츠 순서의 유니코드를 수집한다. */
final class PdfTextExtraction {
    /** Maximum UTF-16 units supplied by one page. / 쪽 하나에서 제공하는 최대 UTF-16 단위 수. */
    private static final int MAX_TEXT = 2 * 1024 * 1024;
    /** Output text in the order in which page operations show it. / 쪽 연산이 표시하는 순서의 출력 텍스트. */
    private final StringBuilder result = new StringBuilder();
    /** Marked content frames shared by parent and Form XObject extraction. / 상위 및 Form XObject 추출이 공유하는 표시 콘텐츠 프레임. */
    private final Deque<Replacement> marked = new ArrayDeque<Replacement>();
    /** First enclosing ActualText sequence when present. / 있으면 처음 감싼 ActualText 수열. */
    private Replacement replacement;
    /** Whether the previous emitted text was an ActualText substitution. / 이전에 출력한 텍스트가 ActualText 대체였는지 여부. */
    private boolean previousReplacement;
    /** Previous glyph's expected following position along the baseline. / 기준선에서 이전 글리프 다음에 예상한 위치. */
    private double nextX;
    /** Previous glyph's expected following position along the baseline. / 기준선에서 이전 글리프 다음에 예상한 세로 위치. */
    private double nextY;
    /** Previous writing direction's normalized horizontal component. / 이전 쓰기 방향의 정규화 가로 성분. */
    private double axisX;
    /** Previous writing direction's normalized vertical component. / 이전 쓰기 방향의 정규화 세로 성분. */
    private double axisY;
    /** Last font height transformed into page coordinates. / 쪽 좌표로 변환한 마지막 글꼴 높이. */
    private double height;
    /** Whether there is a preceding positioned glyph. / 위치가 있는 이전 글리프가 있는지 여부. */
    private boolean positioned;

    /** Enters a marked content scope with optional replacement text. / 선택 대체 텍스트가 있는 표시 콘텐츠 범위에 들어간다.
     * @param text replacement text or null when no override applies / 대체 텍스트, 대체가 없으면 null
     */
    void beginMarked(String text) {
        Replacement entry = new Replacement(text);
        marked.push(entry);
        if (text != null && replacement == null) {
            replacement = entry;
        }
    }

    /** Closes a marked content scope and emits unused substitution text for nontext marks. / 표시 콘텐츠 범위를 닫고 비텍스트 표시에 쓰지 않은 대체 문자를 출력한다.
     * @param offset source operator position / 원본 연산자 위치
     * @throws PdfException when the text budget is exceeded / 텍스트 한도를 넘을 때
     */
    void endMarked(long offset) throws PdfException {
        Replacement entry = marked.pop();
        if (replacement == entry) {
            replacement = null;
            if (!entry.emitted && entry.text.length() > 0) {
                spaceFor(entry.text, offset);
                result.append(entry.text);
                previousReplacement = true;
                positioned = false;
            }
        }
    }

    /** Checks whether the current glyph belongs to replacement text. / 현재 글리프가 대체 텍스트에 속하는지 확인한다.
     * @return whether individual glyph meanings are replaced / 개별 글리프 의미를 대체하는지 여부
     */
    boolean replacing() {
        return replacement != null;
    }

    /** Appends a glyph's meaning and records its next baseline position. / 글리프의 문자 의미를 추가하고 다음 기준선 위치를 기록한다.
     * @param text mapped Unicode sequence / 매핑한 유니코드 수열
     * @param placement text coordinates transformed into the page / 쪽으로 변환한 텍스트 좌표
     * @param vertical vertical writing mode / 세로 쓰기 모드
     * @param advance glyph displacement after character and word spacing / 자간·단어 간격을 적용한 글리프 이동량
     * @param size current font size / 현재 글꼴 크기
     * @param offset text operator position / 텍스트 연산자 위치
     * @throws PdfException when extraction or its coordinates exceed their limits / 추출 또는 좌표가 한도를 넘을 때
     */
    void append(String text, AffineTransform placement, boolean vertical, double advance, double size, long offset) throws PdfException {
        double x = placement.getTranslateX();
        double y = placement.getTranslateY();
        double vx = vertical ? -placement.getShearX() : placement.getScaleX();
        double vy = vertical ? -placement.getScaleY() : placement.getShearY();
        double length = Math.hypot(vx, vy);
        double end = advance * (vertical ? -1 : 1);
        double fullHeight = Math.abs(size) * (vertical ? Math.hypot(placement.getScaleX(), placement.getShearY())
                : Math.hypot(placement.getScaleY(), placement.getShearX()));
        if (!(Math.abs(x) <= 1E9 && Math.abs(y) <= 1E9 && Math.abs(end * length) <= 1E9 && fullHeight <= 1E9)) {
            throw PdfLexer.limit("PDF extracted text position exceeds its coordinate budget", offset);
        }
        boolean replacing = replacement != null;
        if (replacing) {
            text = replacement.emitted ? "" : replacement.text;
            replacement.emitted = true;
        }
        spaceFor(text, offset);
        double currentX = length == 0 ? (vertical ? 0 : 1) : vx / length;
        double currentY = length == 0 ? (vertical ? -1 : 0) : vy / length;
        if (text.length() > 0) {
            if (positioned && result.length() != 0 && !(previousReplacement && replacing)) {
                separator(text.charAt(0), x, y, currentX, currentY, fullHeight);
            }
            result.append(text);
            previousReplacement = replacing;
        }
        nextX = x + vx * end;
        nextY = y + vy * end;
        axisX = currentX;
        axisY = currentY;
        height = fullHeight;
        positioned = true;
    }

    /** Checks room for a Unicode sequence and its possible layout separator. / 유니코드 수열과 선택 레이아웃 구분 문자의 공간을 확인한다.
     * @param text incoming Unicode sequence / 들어오는 유니코드 수열
     * @param offset text operator position / 텍스트 연산자 위치
     * @throws PdfException if the per-page character limit is exhausted / 쪽 문자 한도를 넘을 때
     */
    private void spaceFor(String text, long offset) throws PdfException {
        if (result.length() > MAX_TEXT - text.length() - 1) {
            throw PdfLexer.limit("PDF extracted text exceeds its character budget", offset);
        }
    }

    /** Inserts a line break or space for meaningful baseline separation. / 기준선 사이에 의미 있는 간격이 있으면 줄바꿈 또는 공백을 삽입한다.
     * @param first first character of the incoming sequence / 새 수열의 첫 문자
     * @param x new baseline start x / 새 기준선 시작 x
     * @param y new baseline start y / 새 기준선 시작 y
     * @param currentX normalized horizontal writing axis / 정규화한 쓰기 축 가로값
     * @param currentY normalized vertical writing axis / 정규화한 쓰기 축 세로값
     * @param newHeight incoming font's transformed height / 변환한 새 글꼴 높이
     */
    private void separator(char first, double x, double y, double currentX, double currentY, double newHeight) {
        double dx = x - nextX;
        double dy = y - nextY;
        double along = dx * axisX + dy * axisY;
        double across = dx * axisY - dy * axisX;
        double em = Math.max(.01, Math.max(height, newHeight));
        char prior = result.charAt(result.length() - 1);
        // 글꼴 크기 대비 기준선 옆의 거리나 진행 방향의 변화는 줄 경계로 본다.
        if (Math.abs(across) > .45 * em || along < -.7 * em || axisX * currentX + axisY * currentY < .9) {
            if (prior != '\n' && prior != '\r' && first != '\n' && first != '\r') {
                result.append('\n');
            }
        } else if (along > .2 * em && !space(prior) && !space(first)) {
            result.append(' ');
        }
    }

    /** Checks whether either Unicode whitespace category already separates glyphs. / 두 유니코드 공백 분류 중 하나가 이미 글리프를 분리하는지 확인한다.
     * @param value character at a text boundary / 텍스트 경계 문자
     * @return whether the character is whitespace / 문자가 공백인지 여부
     */
    private static boolean space(char value) {
        return Character.isWhitespace(value) || Character.isSpaceChar(value);
    }

    /** Returns all collected Unicode sequences. / 수집한 유니코드 수열을 모두 반환한다.
     * @return page text in content order / 콘텐츠 순서의 쪽 텍스트
     */
    String text() {
        return result.toString();
    }

    /** Tracks one replacement-bearing marked content frame. / 대체가 있는 표시 콘텐츠 프레임 하나를 추적한다. */
    private static final class Replacement {
        /** Optional explicit replacement string. / 선택 명시 대체 문자열. */
        final String text;
        /** Whether the first positioned glyph already emitted the replacement. / 위치가 있는 첫 글리프가 이미 대체 문자열을 출력했는지 여부. */
        boolean emitted;

        /** Creates a frame for plain or replacement-bearing marked content. / 일반 또는 대체가 있는 표시 콘텐츠 프레임을 만든다.
         * @param text decoded replacement string or null / 디코딩한 대체 문자열 또는 null
         */
        Replacement(String text) {
            this.text = text;
        }
    }
}
