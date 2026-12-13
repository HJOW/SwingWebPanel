package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.geom.AffineTransform;

/** Collects Unicode in content order with spacing inferred from PDF text positions. / PDF 텍스트 위치에서 간격을 추정해 콘텐츠 순서의 유니코드를 수집한다. */
final class PdfTextExtraction {
    /** Maximum UTF-16 units supplied by one page. / 쪽 하나에서 제공하는 최대 UTF-16 단위 수. */
    private static final int MAX_TEXT = 2 * 1024 * 1024;
    /** Output text in the order in which page operations show it. / 쪽 연산이 표시하는 순서의 출력 텍스트. */
    private final StringBuilder result = new StringBuilder();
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
        if (result.length() > MAX_TEXT - text.length() - 1) {
            throw PdfLexer.limit("PDF extracted text exceeds its character budget", offset);
        }
        double currentX = length == 0 ? (vertical ? 0 : 1) : vx / length;
        double currentY = length == 0 ? (vertical ? -1 : 0) : vy / length;
        if (text.length() > 0) {
            if (positioned && result.length() != 0) {
                separator(text.charAt(0), x, y, currentX, currentY, fullHeight);
            }
            result.append(text);
        }
        nextX = x + vx * end;
        nextY = y + vy * end;
        axisX = currentX;
        axisY = currentY;
        height = fullHeight;
        positioned = true;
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
}
