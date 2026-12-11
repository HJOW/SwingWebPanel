package org.duckdns.hjow.swingwebpanel.render;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.font.GlyphVector;
import java.awt.font.LineMetrics;
import java.awt.geom.Rectangle2D;
import java.text.Bidi;
import java.text.BreakIterator;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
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
        List<Line> layouts = layouts(font, width);
        LineMetrics metrics = font.getLineMetrics("M", TextRenderer.FRC);
        double step = metrics.getHeight();
        if (step == 0) {
            return;
        }
        double height = step * layouts.size();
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
        for (Line layout : layouts) {
            double advance = layout.advance;
            double offset = x + Math.max(0, width - advance) * switchTextAlignment(align, layout.leftToRight);
            if (advance > 0) {
                double pad = font.getSize2D() * 0.13;
                g.setColor(BACKGROUND);
                g.fill(new Rectangle2D.Double(offset - pad, y, advance + 2 * pad, step));
                g.setColor(Color.WHITE);
                layout.draw(g, offset, y + metrics.getAscent(), metrics);
            }
            y += step;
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

    /** Measures and wraps each paragraph using the Java 6 glyph path. / Java 6의 글리프 경로로 문단의 글자 치수와 줄바꿈을 정한다.
     * @param font base font / 기본 글꼴
     * @param width line width / 줄의 너비
     * @return the measured lines / 치수를 얻은 줄들 */
    private List<Line> layouts(Font font, double width) {
        Font[] fonts = { font, font.deriveFont(Font.BOLD), font.deriveFont(Font.ITALIC), font.deriveFont(Font.BOLD | Font.ITALIC) };
        List<Line> lines = new ArrayList<Line>();
        BreakIterator boundaries = BreakIterator.getLineInstance(Locale.ROOT);
        boundaries.setText(text);
        // 줄바꿈으로 나뉜 각 문단의 양방향 텍스트 방향과 글리프를 따로 구한다.
        for (int start = 0; start < text.length();) {
            int end = text.indexOf('\n', start);
            if (end < 0) {
                end = text.length();
            }
            if (start == end) {
                lines.add(new Line(Collections.<CaptionGlyph>emptyList(), true));
                start = end + 1;
                continue;
            }
            Bidi bidi = new Bidi(text.substring(start, end), Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT);
            List<CaptionGlyph> paragraph = new ArrayList<CaptionGlyph>();
            // TextLayout 대신 글자 군집별 글리프를 얻어 JRE 6의 네이티브 글꼴 충돌을 피한다.
            for (int index = start; index < end;) {
                int next = TextRenderer.clusterEnd(text, index);
                int style = styles[index];
                String cluster = text.substring(index, next);
                boolean space = " ".equals(cluster);
                boolean visible = !space && Character.getType(cluster.codePointAt(0)) != Character.FORMAT;
                GlyphVector glyphs = visible || space ? fonts[style & 3].createGlyphVector(TextRenderer.FRC, cluster) : null;
                paragraph.add(new CaptionGlyph(glyphs, (byte) bidi.getLevelAt(index - start), (style & UNDERLINE) != 0, space,
                        boundaries.isBoundary(next)));
                index = next;
            }
            wrap(lines, paragraph, width, bidi.baseIsLeftToRight());
            start = end + 1;
        }
        return lines;
    }

    /** Breaks one paragraph at a legal line boundary or an overlong word's cluster. / 가능한 줄 경계 또는 긴 단어의 군집에서 문단을 나눈다.
     * @param lines output lines / 결과 줄들
     * @param paragraph the logical glyph order / 논리 순서의 글리프
     * @param width available width / 가용 너비
     * @param ltr paragraph direction / 문단 방향 */
    private static void wrap(List<Line> lines, List<CaptionGlyph> paragraph, double width, boolean ltr) {
        if (paragraph.isEmpty()) {
            lines.add(new Line(paragraph, ltr));
        }
        // 적합한 줄바꿈을 기억하며 한 줄씩 글리프를 배치한다.
        for (int start = 0; start < paragraph.size();) {
            double used = 0;
            int end = start;
            int breakAt = start;
            // 더 넣을 수 없는 글리프의 직전 경계를 찾는다.
            while (end < paragraph.size()) {
                CaptionGlyph glyph = paragraph.get(end);
                if (end > start && used + glyph.advance > width && !glyph.space) {
                    if (breakAt > start) {
                        end = breakAt;
                    }
                    break;
                }
                used += glyph.advance;
                end++;
                if (glyph.breakAfter) {
                    breakAt = end;
                }
            }
            int visible = end;
            // 줄 끝의 공백은 상자 너비와 글리프 배치에 포함하지 않는다.
            while (visible > start && paragraph.get(visible - 1).space) {
                visible--;
            }
            lines.add(new Line(paragraph.subList(start, visible), ltr));
            start = end;
        }
    }

    /** A measured character cluster with text direction and decoration. / 방향과 장식을 가진 글자 군집의 치수. */
    private static final class CaptionGlyph {
        /** The glyph vector, null for direction controls. / 글리프 벡터. 방향 제어 문자는 null. */
        final GlyphVector glyphs;
        /** Advance width. / 진행 너비. */
        final double advance;
        /** Its bidirectional level. / 양방향 수준. */
        final byte level;
        /** Whether the cluster has underline style. / 군집에 밑줄 스타일이 있는지 여부. */
        final boolean underline;
        /** Whether it collapses at the end of a line. / 줄 끝에서 접히는 공백인지 여부. */
        final boolean space;
        /** Whether a line may break after it. / 군집 뒤에서 줄을 나눌 수 있는지 여부. */
        final boolean breakAfter;

        /** Records the measured cluster and its style. / 치수를 얻은 군집과 스타일을 기록한다.
         * @param glyphs mapped glyphs / 매핑한 글리프
         * @param level bidirectional level / 양방향 수준
         * @param underline whether to underline / 밑줄 여부
         * @param space whether the cluster is space / 공백 여부
         * @param breakAfter whether it permits a line break / 뒤에 줄바꿈을 허용하는지 여부 */
        CaptionGlyph(GlyphVector glyphs, byte level, boolean underline, boolean space, boolean breakAfter) {
            this.glyphs = glyphs;
            this.advance = glyphs == null ? 0 : glyphs.getGlyphPosition(glyphs.getNumGlyphs()).getX();
            this.level = level;
            this.underline = underline;
            this.space = space;
            this.breakAfter = breakAfter;
        }
    }

    /** A visual line of clusters. / 시각 순서의 글자 군집 줄. */
    private static final class Line {
        /** Clusters in visual order. / 시각 순서의 군집. */
        final CaptionGlyph[] clusters;
        /** Combined advance width. / 합한 진행 너비. */
        final double advance;
        /** Base direction of the line's paragraph. / 줄이 속한 문단의 기본 방향. */
        final boolean leftToRight;

        /** Reorders measured clusters and records the visual width. / 치수를 얻은 군집을 재배열하고 시각 너비를 기록한다.
         * @param logical clusters in logical order / 논리 순서의 군집
         * @param ltr paragraph direction / 문단 방향 */
        Line(List<CaptionGlyph> logical, boolean ltr) {
            clusters = logical.toArray(new CaptionGlyph[logical.size()]);
            byte[] levels = new byte[clusters.length];
            double width = 0;
            // 글자 군집별 양방향 수준을 모아서 한 번에 시각 순서로 바꾼다.
            for (int i = 0; i < clusters.length; i++) {
                levels[i] = clusters[i].level;
                width += clusters[i].advance;
            }
            if (clusters.length > 1) {
                Bidi.reorderVisually(levels, 0, clusters, 0, clusters.length);
            }
            advance = width;
            leftToRight = ltr;
        }

        /** Draws the measured glyphs and their underline on a baseline. / 기준선에 치수를 얻은 글리프와 밑줄을 그린다.
         * @param g graphics context / 그래픽스 문맥
         * @param x baseline start x / 기준선 시작 x
         * @param baseline baseline y / 기준선 y
         * @param metrics font line metrics / 글꼴 줄 치수 */
        void draw(Graphics2D g, double x, double baseline, LineMetrics metrics) {
            // 각 군집의 글리프와 장식을 그린 뒤 진행 너비만큼 이동한다.
            for (CaptionGlyph cluster : clusters) {
                if (cluster.glyphs != null) {
                    g.drawGlyphVector(cluster.glyphs, (float) x, (float) baseline);
                }
                if (cluster.underline) {
                    g.fill(new Rectangle2D.Double(x, baseline + metrics.getUnderlineOffset(), cluster.advance,
                            Math.max(1, metrics.getUnderlineThickness())));
                }
                x += cluster.advance;
            }
        }
    }
}
