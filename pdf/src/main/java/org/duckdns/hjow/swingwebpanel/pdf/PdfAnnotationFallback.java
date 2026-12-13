package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.io.IOException;
import java.text.AttributedString;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Paints static link borders and form fields without stored appearances. / 저장 외형이 없는 링크 테두리와 정적 양식 필드를 그린다. */
final class PdfAnnotationFallback {
    /** Prevents construction of the static painter. / 정적 그리기 클래스의 인스턴스화를 막는다. */
    private PdfAnnotationFallback() {
    }

    /** Draws one supported fallback inside the adjusted annotation rectangle. / 보정한 주석 사각형 안에 지원하는 대체 외형 하나를 그린다.
     * @param canvas page-space graphics / 쪽 공간 그래픽
     * @param file source PDF / 원본 PDF
     * @param annotation annotation model / 주석 모델
     * @param placement annotation adjustment / 주석 위치 보정
     * @throws IOException on invalid style or geometry / 스타일 또는 영역 오류 시
     */
    static void paint(Graphics2D canvas, PdfFile file, PdfAnnotations.Annotation annotation, AffineTransform placement) throws IOException {
        boolean link = "Link".equals(annotation.subtype);
        PdfFormField field = annotation.field;
        if ((!link && field == null) || annotation.rectangle.isEmpty()) {
            return;
        }
        Rectangle2D box = annotation.rectangle;
        PdfObject mk = link ? null : file.resolve(annotation.entries.get("MK"));
        Map<String, PdfObject> widget = PdfCatalog.missing(mk) ? null : PdfCatalog.dictionary(mk, "widget MK");
        Color edge = color(file, link ? annotation.entries.get("C") : widget == null ? null : widget.get("BC"), link ? Color.BLACK : null);
        Color background = widget == null ? null : color(file, widget.get("BG"), null);
        Border border = edge == null ? null : new Border(file, annotation.entries);
        Style style = field == null ? null : Style.read(field.appearance);
        String caption = widget == null ? "" : PdfFormField.string(file.resolve(widget.get("CA")));
        Graphics2D target = (Graphics2D) canvas.create();
        try {
            // 위치 보정을 적용한 뒤 바탕과 테두리를 채우고 로컬 좌표로 값을 그린다.
            target.transform(placement);
            target.clip(box);
            if (background != null) {
                target.setColor(background);
                target.fill(box);
            }
            if (border != null) {
                border.paint(target, box, edge);
            }
            if (field != null) {
                target.translate(box.getMinX(), box.getMaxY());
                target.scale(1, -1);
                target.setColor(style.color);
                if ("Btn".equals(field.type)) {
                    button(target, field, style, caption, box.getWidth(), box.getHeight());
                } else if (!field.values.isEmpty()) {
                    text(target, field, style, box.getWidth(), box.getHeight());
                }
            }
        } finally {
            target.dispose();
        }
    }

    /** Draws a selected button indicator or a pushbutton caption. / 선택 단추 표식이나 누름 단추 제목을 그린다.
     * @param target widget-local graphics / 위젯 로컬 그래픽
     * @param field current field / 현재 필드
     * @param style default appearance style / 기본 외형 스타일
     * @param caption optional button caption / 선택 단추 제목
     * @param width widget width / 위젯 너비
     * @param height widget height / 위젯 높이
     */
    private static void button(Graphics2D target, PdfFormField field, Style style, String caption, double width, double height) {
        if ((field.flags & PdfFormField.PUSH_BUTTON) != 0) {
            oneLine(target, caption, style, width, height, 1);
        } else if (field.state != null && !"Off".equals(field.state)) {
            double extent = Math.min(width, height);
            double x = (width - extent) / 2;
            double y = (height - extent) / 2;
            if ((field.flags & PdfFormField.RADIO) != 0) {
                target.fill(new Ellipse2D.Double(x + .26 * extent, y + .26 * extent, .48 * extent, .48 * extent));
            } else {
                Path2D mark = new Path2D.Double();
                mark.moveTo(x + .21 * extent, y + .50 * extent);
                mark.lineTo(x + .43 * extent, y + .73 * extent);
                mark.lineTo(x + .79 * extent, y + .28 * extent);
                target.setStroke(new BasicStroke((float) (.13 * extent), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                target.draw(mark);
            }
        }
    }

    /** Paints aligned current text or choice values, with wrapping when applicable. / 해당하면 줄을 나누어 정렬한 현재 텍스트 또는 선택 값을 그린다.
     * @param target widget-local graphics / 위젯 로컬 그래픽
     * @param field current field / 현재 필드
     * @param style default appearance style / 기본 외형 스타일
     * @param width widget width / 위젯 너비
     * @param height widget height / 위젯 높이
     */
    private static void text(Graphics2D target, PdfFormField field, Style style, double width, double height) {
        if (width <= 4 || height <= 2) {
            return;
        }
        boolean multiline = (field.flags & PdfFormField.MULTILINE) != 0
                || "Ch".equals(field.type) && (field.flags & PdfFormField.COMBO) == 0;
        boolean password = "Tx".equals(field.type) && (field.flags & PdfFormField.PASSWORD) != 0;
        if (!multiline) {
            oneLine(target, display(field.values.get(0), password).replace('\r', ' ').replace('\n', ' '),
                    style, width, height, field.alignment);
            return;
        }
        Font font = style.font(height, true);
        float y = 2;
        // 선택 값과 명시 개행을 위에서부터 따라가며 위젯 하단에서 중단한다.
        for (String value : field.values) {
            // 값 하나를 개행에서 나누고 빈 문단도 한 줄 높이를 사용한다.
            for (String paragraph : display(value, password).split("\\r\\n|\\r|\\n", -1)) {
                if (y >= height) {
                    return;
                }
                if (paragraph.length() == 0) {
                    y += font.getSize2D();
                    continue;
                }
                AttributedString contents = new AttributedString(paragraph);
                contents.addAttribute(TextAttribute.FONT, font);
                LineBreakMeasurer lines = new LineBreakMeasurer(contents.getIterator(), target.getFontRenderContext());
                // 문단을 내부 너비에 맞춰 나누고 글꼴 메트릭으로 기준선을 전진한다.
                while (lines.getPosition() < paragraph.length() && y < height) {
                    TextLayout line = lines.nextLayout((float) (width - 4));
                    y += line.getAscent();
                    line.draw(target, aligned((float) width, line.getAdvance(), field.alignment), y);
                    y += line.getDescent() + line.getLeading();
                }
            }
        }
    }

    /** Masks password text with one dot per code point. / 암호 텍스트의 코드 포인트마다 점 하나로 가린다.
     * @param value current field value / 현재 필드 값
     * @param password whether masking is enabled / 가림을 적용하는지 여부
     * @return drawing text / 그릴 텍스트
     */
    private static String display(String value, boolean password) {
        if (!password) {
            return value;
        }
        int count = value.codePointCount(0, value.length());
        StringBuilder masked = new StringBuilder(count);
        // 보충 문자도 점 하나로 바꾼다.
        for (int i = 0; i < count; i++) {
            masked.append('\u2022');
        }
        return masked.toString();
    }

    /** Paints a vertically centered line and fits automatic font sizes to its width. / 세로 가운데에 한 줄을 그리고 자동 글꼴 크기를 너비에 맞춘다.
     * @param target widget-local graphics / 위젯 로컬 그래픽
     * @param text current display string / 현재 표시 문자열
     * @param style default appearance style / 기본 외형 스타일
     * @param width widget width / 위젯 너비
     * @param height widget height / 위젯 높이
     * @param alignment horizontal alignment / 가로 정렬
     */
    private static void oneLine(Graphics2D target, String text, Style style, double width, double height, int alignment) {
        if (text.length() == 0) {
            return;
        }
        Font font = style.font(height, false);
        TextLayout line = new TextLayout(text, font, target.getFontRenderContext());
        if (style.size == 0 && width > 4 && line.getAdvance() > width - 4) {
            font = font.deriveFont((float) Math.max(1, font.getSize2D() * (width - 4) / line.getAdvance()));
            line = new TextLayout(text, font, target.getFontRenderContext());
        }
        line.draw(target, aligned((float) width, line.getAdvance(), alignment), (float) (height + line.getAscent() - line.getDescent()) / 2);
    }

    /** Finds a text origin with a two-unit horizontal margin. / 가로 여백 2단위를 적용하는 텍스트 원점을 구한다.
     * @param width widget width / 위젯 너비
     * @param advance text advance / 텍스트 전진 폭
     * @param alignment left, middle or right / 왼쪽·가운데·오른쪽 정렬
     * @return local horizontal coordinate / 로컬 가로 좌표
     */
    private static float aligned(float width, float advance, int alignment) {
        return alignment == 1 ? (width - advance) / 2 : alignment == 2 ? width - advance - 2 : 2;
    }

    /** Decodes an annotation gray, RGB or CMYK colour array. / 주석의 회색·RGB·CMYK 색 배열을 디코딩한다.
     * @param file source PDF / 원본 PDF
     * @param value optional colour array or reference / 선택 색 배열 또는 참조
     * @param fallback default for a missing array / 누락된 배열의 기본색
     * @return colour or null for transparent / 색 또는 투명이면 null
     * @throws IOException on invalid colour data / 색 자료가 잘못되었을 때
     */
    private static Color color(PdfFile file, PdfObject value, Color fallback) throws IOException {
        PdfObject raw = file.resolve(value);
        if (PdfCatalog.missing(raw)) {
            return fallback;
        }
        if (raw.type == PdfObject.Type.ARRAY) {
            int count = raw.items().size();
            if (count == 0) {
                return null;
            }
            if (count == 1 || count == 3 || count == 4) {
                return device(count).rgb(PdfColorSpace.numbers(file, raw, "annotation color", count, null));
            }
        }
        throw PdfLexer.error("Invalid PDF annotation color", 0);
    }

    /** Selects a device colour space for one, three or four components. / 한·세·네 성분에 대응하는 장치 색 공간을 선택한다.
     * @param count allowed component count / 허용 성분 수
     * @return device colour space / 장치 색 공간
     */
    private static PdfDeviceColor device(int count) {
        return count == 1 ? PdfDeviceColor.GRAY : count == 3 ? PdfDeviceColor.RGB : PdfDeviceColor.CMYK;
    }

    /** Width, corners and optional dash pattern of a fallback border. / 대체 테두리의 폭과 모서리 및 선택 점선 주기. */
    private static final class Border {
        /** Line thickness in annotation space. / 주석 공간 선 굵기. */
        private float width = 1;
        /** Legacy rounded corner radii. / 이전 형식의 둥근 모서리 반지름. */
        private float radiusX;
        /** Vertical rounded corner radius. / 둥근 모서리의 세로 반지름. */
        private float radiusY;
        /** Optional dash cycle. / 선택 점선 주기. */
        private float[] dash;
        /** Whether to draw only the bottom edge. / 아래쪽 테두리만 그릴지 여부. */
        private boolean underline;

        /** Reads BS first and falls back to Border when BS is absent. / BS를 먼저 읽고 없으면 Border를 사용한다.
         * @param file source PDF / 원본 PDF
         * @param entries annotation dictionary / 주석 사전
         * @throws IOException on invalid border values / 테두리 값이 잘못되었을 때
         */
        Border(PdfFile file, Map<String, PdfObject> entries) throws IOException {
            PdfObject style = file.resolve(entries.get("BS"));
            if (!PdfCatalog.missing(style)) {
                Map<String, PdfObject> properties = PdfCatalog.dictionary(style, "annotation BS");
                width = dimension(file.resolve(properties.get("W")), 1);
                PdfObject name = file.resolve(properties.get("S"));
                if (name != null && name.type == PdfObject.Type.NAME) {
                    underline = "U".equals(name.name());
                    if ("D".equals(name.name())) {
                        PdfObject array = file.resolve(properties.get("D"));
                        dash = PdfCatalog.missing(array) ? new float[] { 3 } : dash(file, array);
                    }
                }
            } else {
                PdfObject legacy = file.resolve(entries.get("Border"));
                if (!PdfCatalog.missing(legacy)) {
                    if (legacy.type != PdfObject.Type.ARRAY || legacy.items().size() < 3 || legacy.items().size() > 4) {
                        throw PdfLexer.error("Invalid PDF annotation Border", 0);
                    }
                    List<PdfObject> fields = legacy.items();
                    radiusX = dimension(file.resolve(fields.get(0)), 0);
                    radiusY = dimension(file.resolve(fields.get(1)), 0);
                    width = dimension(file.resolve(fields.get(2)), 1);
                    dash = fields.size() == 4 ? dash(file, file.resolve(fields.get(3))) : null;
                }
            }
        }

        /** Paints a border within the declared rectangle. / 선언한 사각형 내부에 테두리를 그린다.
         * @param target adjusted painting target / 보정한 그리기 대상
         * @param bounds annotation bounds / 주석 경계
         * @param color border colour / 테두리 색
         * @throws PdfException when dash expansion exceeds its work budget / 점선 확장이 작업 한도를 넘을 때
         */
        void paint(Graphics2D target, Rectangle2D bounds, Color color) throws PdfException {
            if (width == 0) {
                return;
            }
            double x = bounds.getX() + width / 2;
            double y = bounds.getY() + width / 2;
            double w = Math.max(0, bounds.getWidth() - width);
            double h = Math.max(0, bounds.getHeight() - width);
            Shape outline = underline ? new Line2D.Double(x, y, x + w, y)
                    : new RoundRectangle2D.Double(x, y, w, h, 2 * radiusX, 2 * radiusY);
            PdfGraphics.checkDashes(outline, dash, 0);
            target.setColor(color);
            target.setStroke(new BasicStroke(width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, dash, 0));
            target.draw(outline);
        }

        /** Validates a finite nonnegative border dimension. / 유한한 음수 아닌 테두리 치수를 검증한다.
         * @param value resolved numeric value / 해석한 수치 값
         * @param fallback default dimension / 기본 치수
         * @return bounded dimension / 한도를 적용한 치수
         * @throws PdfException on an invalid numeric value / 수치가 잘못되었을 때
         */
        private static float dimension(PdfObject value, float fallback) throws PdfException {
            if (PdfCatalog.missing(value)) {
                return fallback;
            }
            if (value.type != PdfObject.Type.INTEGER && value.type != PdfObject.Type.REAL
                    || !(value.numberValue() >= 0 && value.numberValue() <= 1E6)) {
                throw PdfLexer.error("Invalid PDF annotation border dimension", 0);
            }
            return (float) value.numberValue();
        }

        /** Reads a positive dash cycle, with an empty cycle selecting solid. / 양의 점선 주기를 읽고 비어 있으면 실선을 사용한다.
         * @param file source PDF / 원본 PDF
         * @param raw resolved dash array / 해석한 점선 배열
         * @return stroke dash or null for solid / 획 점선 또는 실선이면 null
         * @throws IOException on invalid dash values / 점선 값이 잘못되었을 때
         */
        private static float[] dash(PdfFile file, PdfObject raw) throws IOException {
            if (PdfCatalog.missing(raw)) {
                return null;
            }
            if (raw.type != PdfObject.Type.ARRAY || raw.items().size() > 32) {
                throw PdfLexer.error("Invalid PDF annotation border dash", 0);
            }
            float[] lengths = new float[raw.items().size()];
            float total = 0;
            // 주기에 양의 길이가 들어 있는지 확인한다.
            for (int i = 0; i < lengths.length; i++) {
                lengths[i] = dimension(file.resolve(raw.items().get(i)), 0);
                total += lengths[i];
            }
            return total == 0 ? null : lengths;
        }
    }

    /** Font and device colour from the static subset of the DA program. / DA 프로그램의 정적 하위 집합으로 정한 글꼴과 장치 색. */
    private static final class Style {
        /** Logical display font family. / 논리 표시 글꼴 계열. */
        private String family = Font.SANS_SERIF;
        /** Font size, or zero for automatic sizing. / 글꼴 크기 또는 자동 크기이면 0. */
        private float size;
        /** Text colour. / 텍스트 색. */
        private Color color = Color.BLACK;

        /** Creates a default black system font style. / 검정 시스템 글꼴의 기본 스타일을 만든다. */
        Style() {
        }

        /** Reads Tf and nonstroking device colour operators without running the program. / 프로그램을 실행하지 않고 Tf와 채우기 장치 색 연산만 읽는다.
         * @param bytes optional encoded default appearance / 선택 부호화 기본 외형
         * @return parsed style / 해석한 스타일
         * @throws IOException on lexical error or interruption / 어휘 오류 또는 중단 시
         */
        static Style read(byte[] bytes) throws IOException {
            Style style = new Style();
            if (bytes == null) {
                return style;
            }
            PdfInput input = new PdfInput(bytes);
            try {
                PdfLexer lexer = new PdfLexer(input, 0, bytes.length);
                PdfLexer.Token[] operands = new PdfLexer.Token[4];
                int count = 0;
                // 연산자마다 피연산자 집합을 비우고 허용하는 외형 설정만 적용한다.
                for (PdfLexer.Token token = lexer.next(); token.type != PdfLexer.Type.END; token = lexer.next()) {
                    if (token.type == PdfLexer.Type.WORD) {
                        style.apply(token.text, operands, count);
                        count = 0;
                    } else if (count < operands.length) {
                        operands[count++] = token;
                    } else {
                        count = operands.length + 1;
                    }
                }
                return style;
            } finally {
                input.close();
            }
        }

        /** Applies one recognized style operator to its operands. / 알려진 스타일 연산 하나를 피연산자에 적용한다.
         * @param operator PDF operator name / PDF 연산자 이름
         * @param operands bounded source operands / 길이를 제한한 원본 피연산자
         * @param count actual operand count / 실제 피연산자 수
         */
        private void apply(String operator, PdfLexer.Token[] operands, int count) {
            if ("Tf".equals(operator) && count == 2 && operands[0].type == PdfLexer.Type.NAME) {
                double requested = number(operands[1]);
                if (requested >= 0 && requested <= 1000) {
                    size = (float) requested;
                    String name = operands[0].text.toLowerCase(Locale.ENGLISH);
                    family = name.startsWith("co") ? Font.MONOSPACED : name.startsWith("ti") ? Font.SERIF : Font.SANS_SERIF;
                }
                return;
            }
            int components = "g".equals(operator) ? 1 : "rg".equals(operator) ? 3 : "k".equals(operator) ? 4 : 0;
            if (components == 0 || count != components) {
                return;
            }
            double[] channels = new double[components];
            // 유한한 수치 성분을 모두 읽은 경우에만 색을 바꾼다.
            for (int i = 0; i < components; i++) {
                channels[i] = number(operands[i]);
                if (Double.isNaN(channels[i]) || Double.isInfinite(channels[i])) {
                    return;
                }
            }
            color = device(components).rgb(channels);
        }

        /** Reads numeric operands identified by the lexer. / 어휘 분석기가 수치로 분류한 피연산자를 읽는다.
         * @param token candidate numeric token / 수치 토큰 후보
         * @return number or NaN for a nonnumeric token / 수치 값 또는 숫자가 아니면 NaN
         */
        private static double number(PdfLexer.Token token) {
            if (token.type != PdfLexer.Type.INTEGER && token.type != PdfLexer.Type.REAL) {
                return Double.NaN;
            }
            try {
                return Double.parseDouble(token.text);
            } catch (NumberFormatException e) {
                return Double.NaN;
            }
        }

        /** Returns the logical font sized for the display rectangle. / 표시 사각형에 맞춘 크기의 논리 글꼴을 반환한다.
         * @param height widget height / 위젯 높이
         * @param multiline whether values span several lines / 값이 여러 줄에 걸치는지 여부
         * @return Java display font / Java 표시 글꼴
         */
        Font font(double height, boolean multiline) {
            double automatic = Math.min(multiline ? 12 : 36, height * .7);
            return new Font(family, Font.PLAIN, 1).deriveFont(size == 0 ? (float) Math.max(1, automatic) : size);
        }
    }
}
