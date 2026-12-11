package org.duckdns.hjow.swingwebpanel.render;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.Rectangle2D;
import java.text.AttributedString;
import java.text.Bidi;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.media.vtt.VttCue;
import org.duckdns.hjow.swingwebpanel.media.vtt.VttCueText;
import org.duckdns.hjow.swingwebpanel.media.vtt.VttNode;

/**
 * An immutable horizontal WebVTT cue for a video display list. The document thread captures the cue and the paint thread lays it out
 * with the viewport dimensions and the current font metrics.
 * <p>영상 디스플레이 리스트의 불변 가로 WebVTT cue. 문서 스레드가 cue를 캡처하고 그리기 스레드가 영상 영역과 글꼴 치수로 배치한다.
 */
public final class VttCaption {

    /** The default WebVTT cue background. / 기본 WebVTT cue 배경. */
    private static final Color BACKGROUND = new Color(0, 0, 0, 204);
    /** Underline bit in addition to the two AWT font style bits. / AWT 글꼴 스타일의 두 비트에 추가하는 밑줄 비트. */
    private static final int UNDERLINE = 4;
    /** Cue text after WebVTT markup and whitespace processing. / WebVTT 마크업과 공백을 처리한 cue 텍스트. */
    private final String text;
    /** The text styles, one bit mask per UTF-16 code unit. / UTF-16 코드 단위당 하나의 텍스트 스타일 비트마스크. */
    private final byte[] styles;
    /** Box width in percent. / 백분율 상자 너비. */
    private final double size;
    /** Text alignment keyword. / 텍스트 정렬 키워드. */
    private final String align;
    /** Horizontal position as a fraction of the viewport. / 영상 영역에서의 가로 위치 비율. */
    private final double position;
    /** Fraction of the box width that precedes the horizontal anchor. / 가로 기준점 앞에 놓이는 상자 너비의 비율. */
    private final double positionAlign;
    /** Numbered line or percentage of the viewport height. / 줄 번호 또는 영상 영역 높이의 백분율. */
    private final double line;
    /** Whether the vertical offset is a line number. / 세로 오프셋이 줄 번호인지 여부. */
    private final boolean snapToLines;
    /** Fraction of a percentage-positioned box that precedes its line anchor. / 백분율로 배치한 상자에서 줄 기준점 앞에 놓이는 높이의 비율. */
    private final double lineAlign;

    /** Captures the text and settings while on the document thread. / 문서 스레드에서 텍스트와 설정을 캡처한다.
     * @param cue source cue / 원본 cue
     * @param automaticLine the negative line index assigned to the showing track / 표시 트랙에 부여한 음수 줄 번호 */
    public VttCaption(VttCue cue, int automaticLine) {
        StringBuilder content = new StringBuilder();
        StringBuilder mask = new StringBuilder();
        collect(VttCueText.parse(cue.text, null), content, mask);
        text = content.toString();
        styles = new byte[mask.length()];
        // 스타일을 디스플레이 리스트의 불변 배열에 복사한다.
        for (int i = 0; i < styles.length; i++) {
            styles[i] = (byte) mask.charAt(i);
        }
        boolean leftToRight = new Bidi(text, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).baseIsLeftToRight();
        size = cue.size;
        align = cue.align;
        position = (VttCue.isAuto(cue.position) ? ("left".equals(align) ? 0.0 : "right".equals(align) ? 100.0 : 50.0)
                : cue.position) / 100.0;
        double naturalAlign = switchTextAlignment(align, leftToRight);
        positionAlign = "line-left".equals(cue.positionAlign) ? 0.0 : "line-right".equals(cue.positionAlign) ? 1.0
                : "auto".equals(cue.positionAlign) ? naturalAlign : 0.5;
        snapToLines = cue.snapToLines;
        line = snapToLines ? VttCue.isAuto(cue.line) ? automaticLine : cue.line
                : VttCue.isAuto(cue.line) || cue.line < 0 || cue.line > 100 ? 100.0 : cue.line;
        lineAlign = "center".equals(cue.lineAlign) ? 0.5 : "end".equals(cue.lineAlign) ? 1.0 : 0.0;
    }

    /** Stores the node and the font style inherited from its parent. / 노드와 부모로부터 물려받은 글꼴 스타일을 보관한다. */
    private static final class StyledNode {
        /** The node to visit. / 방문할 노드. */
        final VttNode node;
        /** The inherited font and underlining bits. / 물려받은 글꼴과 밑줄 비트. */
        final int style;

        /** Stores a node to visit. / 방문할 노드를 보관한다.
         * @param node the markup node / 마크업 노드
         * @param style inherited style / 물려받은 스타일 */
        StyledNode(VttNode node, int style) {
            this.node = node;
            this.style = style;
        }
    }

    /** Flattens the cue tree in order, preserving newlines, bold, italic and underline. / cue 트리를 순서대로 펼쳐 줄바꿈과 굵게·기울임·밑줄을 보존한다.
     * @param root parsed cue tree / 해석한 cue 트리
     * @param text text buffer / 텍스트 버퍼
     * @param bits style buffer / 스타일 버퍼 */
    private static void collect(VttNode root, StringBuilder text, StringBuilder bits) {
        ArrayDeque<StyledNode> nodes = new ArrayDeque<StyledNode>();
        nodes.push(new StyledNode(root, Font.PLAIN));
        // 깊게 중첩된 마크업을 호출 스택에 올리지 않고 트리 순서대로 훑는다.
        while (!nodes.isEmpty()) {
            StyledNode part = nodes.pop();
            VttNode node = part.node;
            if (node.kind == VttNode.TEXT) {
                // 연속된 가로 공백을 하나로 만들고 줄바꿈은 유지한다.
                for (int i = 0; i < node.value.length(); i++) {
                    char c = node.value.charAt(i);
                    if (c == ' ' || c == '\t' || c == '\f' || c == '\r') {
                        if (text.length() == 0 || text.charAt(text.length() - 1) == ' ' || text.charAt(text.length() - 1) == '\n') {
                            continue;
                        }
                        c = ' ';
                    }
                    text.append(c);
                    bits.append((char) part.style);
                }
            } else if (node.kind != VttNode.RUBY_TEXT) {
                int style = part.style | (node.kind == VttNode.BOLD ? Font.BOLD : node.kind == VttNode.ITALIC ? Font.ITALIC
                        : node.kind == VttNode.UNDERLINE ? UNDERLINE : 0);
                // 같은 수준에서 왼쪽 노드를 먼저 처리하도록 역순으로 쌓는다.
                for (int i = node.children.size() - 1; i >= 0; i--) {
                    nodes.push(new StyledNode(node.children.get(i), style));
                }
            }
        }
    }

    /** Converts physical or logical alignment to a factor between left and right. / 물리·논리 정렬을 좌우 사이의 비율로 바꾼다.
     * @param alignment cue text alignment / cue 텍스트 정렬
     * @param ltr text direction / 텍스트 방향
     * @return zero for left, one for right or one half for center / 왼쪽 0, 오른쪽 1, 가운데 0.5 */
    private static double switchTextAlignment(String alignment, boolean ltr) {
        if ("left".equals(alignment) || ("start".equals(alignment) && ltr) || ("end".equals(alignment) && !ltr)) {
            return 0;
        }
        return "center".equals(alignment) ? 0.5 : 1;
    }

    /** Paints captions in the fitted picture and keeps them above the controls. / 표시 영상 안에 자막을 그리며 컨트롤 위에 배치한다.
     * @param graphics parent graphics / 상위 그래픽스
     * @param viewport the fitted picture / 표시 영상
     * @param controlsTop the top edge of controls or the bottom of the video / 컨트롤의 위쪽 경계 또는 영상 아래쪽
     * @param captions active showing cues in track order / 트랙 순서의 활성 표시 cue */
    static void paintAll(Graphics2D graphics, Rectangle2D viewport, double controlsTop, List<VttCaption> captions) {
        double bottom = Math.min(viewport.getMaxY(), controlsTop);
        if (captions.isEmpty() || viewport.isEmpty() || bottom <= viewport.getY()) {
            return;
        }
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.clip(new Rectangle2D.Double(viewport.getX(), viewport.getY(), viewport.getWidth(), bottom - viewport.getY()));
            Font font = new Font(Font.SANS_SERIF, Font.PLAIN, 1).deriveFont((float) (viewport.getHeight() * 0.05));
            List<Rectangle2D> boxes = new ArrayList<Rectangle2D>();
            // 앞서 배치된 자막을 피하면서 각 cue를 트랙 순서대로 그린다.
            for (VttCaption caption : captions) {
                caption.paint(g, viewport, bottom, font, boxes);
            }
        } finally {
            g.dispose();
        }
    }

    /** Measures text and paints one positioned cue. / 텍스트 치수를 재서 배치한 cue 하나를 그린다.
     * @param g clipped graphics / 클리핑한 그래픽스
     * @param viewport picture rectangle / 영상 영역
     * @param bottom the lower edge available to captions / 자막을 배치할 수 있는 하단 경계
     * @param font default cue font / 기본 cue 글꼴
     * @param boxes occupied cue boxes / 이미 차지한 cue 상자 */
    private void paint(Graphics2D g, Rectangle2D viewport, double bottom, Font font, List<Rectangle2D> boxes) {
        double space = positionAlign == 0 ? 1 - position : positionAlign == 1 ? position : 2 * Math.min(position, 1 - position);
        double width = Math.min(space, size / 100.0) * viewport.getWidth();
        if (text.length() == 0 || width < 1) {
            return;
        }
        double x = viewport.getX() + viewport.getWidth() * position - width * positionAlign;
        List<TextLayout> layouts = layouts(g.getFontRenderContext(), font, (float) width);
        double step = layouts.isEmpty() ? 0 : lineHeight(layouts.get(0));
        if (step == 0) {
            return;
        }
        double height = 0;
        // 글꼴 스타일과 실제 글리프의 높이를 포함한 상자 높이를 얻는다.
        for (TextLayout layout : layouts) {
            height += lineHeight(layout);
        }
        double top = viewport.getY();
        double y = snapToLines ? line < 0 ? bottom + (line + 1) * step - height : top + line * step
                : top + line * viewport.getHeight() / 100.0 - lineAlign * height;
        y = Math.max(top, Math.min(y, bottom - height));
        Rectangle2D box = new Rectangle2D.Double(x, y, width, height);
        // 줄 번호에 맞춘 cue는 번호의 방향으로 빈 줄을 찾고 경계에 닿으면 반대 방향을 시도한다.
        if (snapToLines && overlaps(box, boxes) && !place(box, boxes, top, bottom, line < 0 ? -step : step)) {
            return;
        }
        boxes.add(box);
        y = box.getY();
        // 줄에 맞춘 배경과 글리프를 각각 그린다.
        for (TextLayout layout : layouts) {
            double advance = layout.getVisibleAdvance();
            double offset = x + Math.max(0, width - advance) * switchTextAlignment(align, layout.isLeftToRight());
            double row = lineHeight(layout);
            if (advance > 0) {
                double pad = font.getSize2D() * 0.13;
                g.setColor(BACKGROUND);
                g.fill(new Rectangle2D.Double(offset - pad, y, advance + 2 * pad, row));
                g.setColor(Color.WHITE);
                layout.draw(g, (float) offset, (float) (y + layout.getAscent()));
            }
            y += row;
        }
    }

    /** Finds a line-snapped placement without overlap. / 이미 배치한 상자와 겹치지 않는 줄 위치를 찾는다.
     * @param box the cue to place / 배치할 cue
     * @param boxes previously placed cues / 먼저 배치한 cue들
     * @param top available top edge / 사용할 수 있는 위쪽 경계
     * @param bottom available bottom edge / 사용할 수 있는 아래쪽 경계
     * @param step first direction and size of a movement / 처음 찾는 방향과 이동 크기
     * @return whether a position was found / 위치를 찾았는지 여부 */
    private static boolean place(Rectangle2D box, List<Rectangle2D> boxes, double top, double bottom, double step) {
        double origin = box.getY();
        // 지정 방향을 먼저 훑은 후 반대 방향을 훑는다.
        for (int attempt = 0; attempt < 2; attempt++, step = -step) {
            for (double y = origin + step; y >= top && y + box.getHeight() <= bottom; y += step) {
                box.setRect(box.getX(), y, box.getWidth(), box.getHeight());
                if (!overlaps(box, boxes)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Checks for an overlap with a previously positioned caption. / 먼저 배치한 자막과 겹치는지 확인한다.
     * @param box candidate position / 후보 위치
     * @param boxes previously placed captions / 먼저 배치한 자막
     * @return true if they overlap / 겹치면 true */
    private static boolean overlaps(Rectangle2D box, List<Rectangle2D> boxes) {
        // 각 상자를 새 후보와 비교한다.
        for (Rectangle2D other : boxes) {
            if (box.intersects(other)) {
                return true;
            }
        }
        return false;
    }

    /** Shapes and wraps the paragraphs with the cue's text attributes. / cue의 텍스트 속성을 적용해 문단의 글자 모양과 줄바꿈을 정한다.
     * @param frc graphics font context / 그래픽 글꼴 문맥
     * @param font base font / 기본 글꼴
     * @param width line width / 줄의 너비
     * @return the measured lines / 치수를 얻은 줄들 */
    private List<TextLayout> layouts(FontRenderContext frc, Font font, float width) {
        AttributedString attributed = new AttributedString(text);
        // 스타일이 같은 연속 문자에 글꼴과 밑줄을 적용한다.
        for (int start = 0; start < styles.length;) {
            int end = start + 1;
            // 스타일이 달라지는 첫 문자 직전까지 한 번에 적용할 범위를 넓힌다.
            while (end < styles.length && styles[end] == styles[start]) {
                end++;
            }
            int style = styles[start];
            attributed.addAttribute(TextAttribute.FONT, font.deriveFont(style & (Font.BOLD | Font.ITALIC)), start, end);
            if ((style & UNDERLINE) != 0) {
                attributed.addAttribute(TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON, start, end);
            }
            start = end;
        }
        List<TextLayout> lines = new ArrayList<TextLayout>();
        // 줄바꿈으로 나뉜 각 문단을 따로 재서 문단마다 양방향 텍스트의 기본 방향을 결정하게 한다.
        for (int start = 0; start < text.length();) {
            int end = text.indexOf('\n', start);
            if (end < 0) {
                end = text.length();
            }
            if (start == end) {
                lines.add(new TextLayout(" ", font, frc));
            } else {
                LineBreakMeasurer measurer = new LineBreakMeasurer(attributed.getIterator(null, start, end), frc);
                // 단어가 영상보다 길면 LineBreakMeasurer가 글자 경계에서 나눈다.
                while (measurer.getPosition() < end) {
                    lines.add(measurer.nextLayout(width));
                }
            }
            start = end + 1;
        }
        return lines;
    }

    /** Returns the height of a shaped line including its leading. / 행간을 포함한 줄의 높이를 반환한다.
     * @param line a measured line / 치수를 얻은 줄
     * @return its height / 높이 */
    private static double lineHeight(TextLayout line) {
        return line.getAscent() + line.getDescent() + line.getLeading();
    }
}
