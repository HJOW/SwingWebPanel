package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Executes PDF text state, positioning and showing operators in one content stream. / 콘텐츠 스트림 하나에서 PDF 텍스트 상태·위치·표시 연산을 실행한다. */
final class PdfText {
    /** Text operators dispatched separately from paths and external objects. / 경로와 외부 객체와 구분해 실행하는 텍스트 연산자. */
    private enum Command {
        /** Begins a text object. / 텍스트 객체를 시작한다. */
        BEGIN("BT"),
        /** Ends a text object. / 텍스트 객체를 끝낸다. */
        END("ET"),
        /** Changes character spacing. / 문자 간격을 변경한다. */
        CHARACTER_SPACING("Tc"),
        /** Changes word spacing. / 단어 간격을 변경한다. */
        WORD_SPACING("Tw"),
        /** Changes horizontal scale. / 가로 배율을 변경한다. */
        SCALE("Tz"),
        /** Changes leading. / 행간을 변경한다. */
        LEADING("TL"),
        /** Selects a font and size. / 글꼴과 크기를 선택한다. */
        FONT("Tf"),
        /** Changes rendering mode. / 렌더링 모드를 변경한다. */
        MODE("Tr"),
        /** Changes rise from the baseline. / 기준선에서의 상승량을 변경한다. */
        RISE("Ts"),
        /** Moves to the start of a line. / 행 시작점으로 이동한다. */
        MOVE("Td"),
        /** Moves to a line and changes leading. / 행을 이동하고 행간을 변경한다. */
        MOVE_LEADING("TD"),
        /** Replaces both text matrices. / 두 텍스트 행렬을 교체한다. */
        MATRIX("Tm"),
        /** Advances to the next line. / 다음 행으로 이동한다. */
        NEXT("T*"),
        /** Shows one byte string. / 바이트 문자열 하나를 표시한다. */
        SHOW("Tj"),
        /** Shows strings with individual position adjustments. / 개별 위치 조정을 준 문자열들을 표시한다. */
        ADJUSTED("TJ"),
        /** Advances a line and shows one string. / 다음 행에 문자열 하나를 표시한다. */
        SHOW_NEXT("'"),
        /** Sets spacing and shows the string on the next line. / 간격을 설정하고 다음 행에 문자열을 표시한다. */
        SHOW_SPACED("\"");

        /** Exact spelling of the operator. / 연산자의 정확한 표기. */
        final String name;

        /** Associates an operator with its PDF name. / 연산자를 PDF 이름과 연결한다.
         * @param name case-sensitive spelling / 대소문자를 구분하는 표기
         */
        Command(String name) {
            this.name = name;
        }
    }

    /** Lookup table for recognized text operators. / 알려진 텍스트 연산자의 조회 표. */
    private static final Map<String, Command> COMMANDS = new HashMap<String, Command>();
    /** Coordinate limit before delegating a glyph outline to the graphics interpreter. / 글리프 외곽선을 그래픽 해석기에 넘기기 전의 좌표 한도. */
    private static final double MAX_COORDINATE = 1.0E9;

    static {
        // 정확한 PDF 연산자 표기를 각 명령에 연결한다.
        for (Command command : Command.values()) {
            COMMANDS.put(command.name, command);
        }
    }

    /** Text values that participate in the graphics state save and restore operators. / 그래픽 상태 저장·복원 연산의 대상인 텍스트 값. */
    static final class Style {
        /** Selected font or null until one is set. / 선택한 글꼴, 지정하기 전에는 null. */
        PdfFont font;
        /** Font size in unscaled text units. / 배율 없는 텍스트 단위의 글꼴 크기. */
        double size;
        /** Character spacing in unscaled text units. / 배율 없는 텍스트 단위의 문자 간격. */
        double characterSpacing;
        /** Additional spacing for a single-byte code 32. / 단일 바이트 코드 32의 추가 간격. */
        double wordSpacing;
        /** Horizontal scale as a factor, not a percentage. / 백분율을 비율로 나타낸 가로 배율. */
        double horizontalScale = 1;
        /** Positive vertical distance used when moving to a new line. / 다음 행으로 이동할 때 쓰는 양의 세로 거리. */
        double leading;
        /** Text rise above the baseline. / 기준선보다 높은 텍스트 상승량. */
        double rise;
        /** PDF text rendering mode. / PDF 텍스트 렌더링 모드. */
        int mode;
        /** Whether the text object knocks out previous glyphs. / 텍스트 객체에서 앞 글리프를 녹아웃할지 여부. */
        boolean knockout = true;

        /** Initializes the defaults at the start of a page. / 쪽 시작 시 기본값을 초기화한다. */
        Style() {
        }

        /** Copies saved text state without affecting text-object matrices. / 텍스트 객체 행렬에 영향을 주지 않고 저장된 텍스트 상태를 복사한다.
         * @param saved original text state / 원래 텍스트 상태
         */
        Style(Style saved) {
            font = saved.font;
            size = saved.size;
            characterSpacing = saved.characterSpacing;
            wordSpacing = saved.wordSpacing;
            horizontalScale = saved.horizontalScale;
            leading = saved.leading;
            rise = saved.rise;
            mode = saved.mode;
            knockout = saved.knockout;
        }
    }

    /** Glyph placement and graphics parameters captured before advancing the text matrix. / 텍스트 행렬을 전진하기 전 보관한 글리프 배치와 그래픽 매개변수. */
    static final class Mark {
        /** Normalized outline or Type 3 procedure. / 정규화 외곽선 또는 Type 3 제작 명령. */
        final PdfFont.Glyph glyph;
        /** Transformation from the glyph to the initial page space. / 글리프에서 초기 쪽 공간으로의 변환. */
        final AffineTransform placement;
        /** Graphics parameters shared by the marks from one string. / 문자열 하나의 표시에서 공유하는 그래픽 매개변수. */
        final PdfGraphicsState state;
        /** Source position for diagnostics. / 진단용 원본 위치. */
        final long offset;

        /** Stores a glyph with its placement and saved state. / 배치 및 저장한 상태와 함께 글리프를 보관한다.
         * @param glyph normalized font glyph / 정규화 글꼴 글리프
         * @param placement glyph to page transform / 글리프에서 쪽으로의 변환
         * @param state saved graphics parameters / 저장한 그래픽 매개변수
         * @param offset source position / 원본 위치
         */
        Mark(PdfFont.Glyph glyph, AffineTransform placement, PdfGraphicsState state, long offset) {
            this.glyph = glyph;
            this.placement = placement;
            this.state = state;
            this.offset = offset;
        }
    }

    /** Whether a BT operator has started a text object. / BT 연산자가 텍스트 객체를 시작했는지 여부. */
    private boolean active;
    /** Matrix containing the current glyph position. / 현재 글리프 위치를 포함한 행렬. */
    private final AffineTransform matrix = new AffineTransform();
    /** Matrix containing the start of the current line. / 현재 행의 시작 위치를 포함한 행렬. */
    private final AffineTransform line = new AffineTransform();
    /** Combined text clipping outline in page coordinates until ET. / ET를 만나기 전까지 쪽 좌표로 보관하는 텍스트 자르기 외곽선. */
    private Path2D.Double clip;
    /** Segment count of the accumulated text clip. / 누적한 텍스트 자르기 외곽선의 선분 수. */
    private int clipSegments;
    /** Text knockout value captured at BT. / BT에서 보관하는 텍스트 녹아웃 값. */
    private boolean knockout;
    /** Ordered visible glyphs for a knockout text object. / 녹아웃 텍스트 객체에서 보이는 글리프의 순서 있는 목록. */
    private final List<Mark> marks = new ArrayList<Mark>();

    /** Creates a text operator scope for one page or form. / 쪽 또는 폼 하나의 텍스트 연산자 범위를 만든다. */
    PdfText() {
    }

    /** Verifies that no incomplete text object remains in the content stream. / 콘텐츠 스트림에 미완료 텍스트 객체가 없는지 확인한다.
     * @throws PdfException when a BT is missing its ET / BT를 닫는 ET가 없을 때
     */
    void finish() throws PdfException {
        if (active) {
            throw PdfLexer.error("Unclosed PDF text object", 0);
        }
    }

    /** Indicates whether text object operators may use the current matrices. / 텍스트 객체 연산자가 현재 행렬을 사용할 수 있는지 알린다.
     * @return whether BT has been matched with ET yet / 아직 ET로 닫지 않은 BT가 있는지 여부
     */
    boolean active() {
        return active;
    }

    /** Dispatches recognized text operators and leaves other operators to their existing handler. / 알려진 텍스트 연산자를 실행하고 나머지 연산자는 기존 처리기에 맡긴다.
     * @param name exact operator spelling / 정확한 연산자 표기
     * @param operands current operand list / 현재 피연산자 목록
     * @param state current PDF graphics state / 현재 PDF 그래픽 상태
     * @param graphics interpreter that resolves fonts and paints shapes / 글꼴을 해석하고 모양을 그리는 해석기
     * @param offset drawing source position / 그리기 원본 위치
     * @throws IOException on invalid text, font or geometry / 텍스트·글꼴·영역 오류 시
     */
    void apply(String name, List<PdfObject> operands, PdfGraphicsState state, PdfGraphics graphics, long offset) throws IOException {
        Command command = COMMANDS.get(name);
        if (command == null) {
            return;
        }
        Style style = state.text;
        // 텍스트 상태 연산은 객체 밖에서도 남아 있고, 위치와 표시는 객체 안에서만 처리한다.
        switch (command) {
            case CHARACTER_SPACING:
                style.characterSpacing = PdfGraphics.single(operands, offset);
                return;
            case WORD_SPACING:
                style.wordSpacing = PdfGraphics.single(operands, offset);
                return;
            case SCALE:
                style.horizontalScale = PdfGraphics.single(operands, offset) / 100;
                return;
            case LEADING:
                style.leading = PdfGraphics.single(operands, offset);
                return;
            case RISE:
                style.rise = PdfGraphics.single(operands, offset);
                return;
            case MODE:
                double mode = PdfGraphics.single(operands, offset);
                if (mode < 0 || mode > 7 || mode != (int) mode) {
                    throw PdfLexer.error("Invalid PDF text rendering mode", offset);
                }
                style.mode = (int) mode;
                return;
            case FONT:
                PdfGraphics.require(operands, 2, offset);
                PdfObject font = operands.get(0);
                if (font.type != PdfObject.Type.NAME) {
                    throw PdfLexer.error("Expected PDF text font resource name", offset);
                }
                style.size = PdfGraphics.number(operands.get(1), offset);
                style.font = graphics.textFont(font.name(), offset);
                return;
            case BEGIN:
                PdfGraphics.require(operands, 0, offset);
                if (active) {
                    throw PdfLexer.error("Nested PDF text object", offset);
                }
                active = true;
                knockout = style.knockout;
                matrix.setToIdentity();
                line.setToIdentity();
                return;
            default:
                inText(command, operands, state, graphics, offset);
        }
    }

    /** Applies an operator that requires an open text object. / 열린 텍스트 객체가 필요한 연산자를 적용한다.
     * @param command recognized text operator / 알려진 텍스트 연산자
     * @param operands current operand list / 현재 피연산자 목록
     * @param state current PDF graphics state / 현재 PDF 그래픽 상태
     * @param graphics interpreter that paints glyphs / 글리프를 그리는 해석기
     * @param offset drawing source position / 그리기 원본 위치
     * @throws IOException on invalid text, font or geometry / 텍스트·글꼴·영역 오류 시
     */
    private void inText(Command command, List<PdfObject> operands, PdfGraphicsState state, PdfGraphics graphics, long offset)
            throws IOException {
        if (!active) {
            throw PdfLexer.error("PDF text operator appears outside a text object", offset);
        }
        Style style = state.text;
        // 행 시작점과 실제 글리프 전진 위치를 구분해 관리한다.
        switch (command) {
            case END:
                PdfGraphics.require(operands, 0, offset);
                // 텍스트를 표시하는 동안에는 이전 클립을 유지하고 ET에서 모은 외곽선을 교차한다.
                if (!marks.isEmpty()) {
                    graphics.paintTextObject(marks, offset);
                    marks.clear();
                }
                if (clip != null) {
                    graphics.intersectClip(clip, offset);
                    clip = null;
                    clipSegments = 0;
                }
                active = false;
                break;
            case MOVE: case MOVE_LEADING:
                double[] delta = PdfGraphics.numbers(operands, 2, offset);
                if (command == Command.MOVE_LEADING) {
                    style.leading = -delta[1];
                }
                move(delta[0], delta[1]);
                break;
            case MATRIX:
                line.setTransform(new AffineTransform(PdfGraphics.numbers(operands, 6, offset)));
                matrix.setTransform(line);
                break;
            case NEXT:
                PdfGraphics.require(operands, 0, offset);
                move(0, -style.leading);
                break;
            case SHOW: case SHOW_NEXT:
                PdfGraphics.require(operands, 1, offset);
                if (command == Command.SHOW_NEXT) {
                    move(0, -style.leading);
                }
                show(operands.get(0), state, graphics, offset);
                break;
            case SHOW_SPACED:
                PdfGraphics.require(operands, 3, offset);
                style.wordSpacing = PdfGraphics.number(operands.get(0), offset);
                style.characterSpacing = PdfGraphics.number(operands.get(1), offset);
                move(0, -style.leading);
                show(operands.get(2), state, graphics, offset);
                break;
            case ADJUSTED:
                PdfGraphics.require(operands, 1, offset);
                PdfObject array = operands.get(0);
                if (array.type != PdfObject.Type.ARRAY) {
                    throw PdfLexer.error("Expected PDF text adjustment array", offset);
                }
                if (style.font == null) {
                    throw PdfLexer.error("PDF text adjustment requires a selected font", offset);
                }
                // 문자열 뒤의 수치 조정은 다음 글리프 위치에만 적용한다.
                for (PdfObject value : array.items()) {
                    if (value.type == PdfObject.Type.STRING) {
                        show(value, state, graphics, offset);
                    } else {
                        double adjustment = PdfGraphics.number(value, offset);
                        advance(style, -adjustment * style.size / 1000);
                    }
                }
                break;
            default:
                throw new IllegalArgumentException("Non-positioning PDF text operator");
        }
    }

    /** Updates the line start and returns the glyph position to it. / 행 시작점을 갱신하고 글리프 위치를 행 시작점으로 되돌린다.
     * @param x relative horizontal move / 상대 가로 이동량
     * @param y relative vertical move / 상대 세로 이동량
     */
    private void move(double x, double y) {
        line.translate(x, y);
        matrix.setTransform(line);
    }

    /** Shows a string and advances the text matrix for each decoded code. / 문자열을 표시하고 디코딩한 코드마다 텍스트 행렬을 전진한다.
     * @param value PDF text string / PDF 텍스트 문자열
     * @param state current graphics state / 현재 그래픽 상태
     * @param graphics interpreter that paints glyphs / 글리프를 그리는 해석기
     * @param offset drawing source position / 그리기 원본 위치
     * @throws IOException on invalid text, font or geometry / 텍스트·글꼴·영역 오류 시
     */
    private void show(PdfObject value, PdfGraphicsState state, PdfGraphics graphics, long offset) throws IOException {
        if (value.type != PdfObject.Type.STRING || state.text.font == null) {
            throw PdfLexer.error("PDF text showing requires a string and a selected font", offset);
        }
        byte[] codes = value.stringBytes();
        Style style = state.text;
        boolean visible = graphics.paintingVisible();
        PdfGraphicsState paintState = knockout && visible && graphics.extraction == null && style.mode != 3 && codes.length != 0
                ? new PdfGraphicsState(state) : null;
        // 글꼴에서 유효하게 해석한 한 바이트 코드 32에만 단어 간격을 추가한다.
        for (int start = 0; start < codes.length;) {
            graphics.chargeGlyphs(1, offset);
            PdfCMap.Code code = style.font.next(codes, start);
            PdfFont.Glyph glyph = style.font.glyph(code);
            double word = code.valid && code.length == 1 && code.value == 32 ? style.wordSpacing : 0;
            double displacement = glyph.advance * style.size + style.characterSpacing + word;
            // 추출은 렌더링 모드와 무관하게 문자열을 수집하고 Type 3 모양은 Tr 3에서만 숨긴다.
            if (graphics.extraction != null) {
                graphics.extractGlyph(style.font, code, matrix, displacement * (style.font.vertical() ? 1 : style.horizontalScale), offset);
            } else if (style.mode != 3) {
                paintGlyph(glyph, state, paintState, graphics, visible, offset);
            }
            advance(style, displacement);
            start += code.length;
        }
    }

    /** Advances the glyph position along the writing axis. / 쓰기 축을 따라 글리프 위치를 전진한다.
     * @param style active font and horizontal scale / 활성 글꼴 및 가로 배율
     * @param distance unscaled text-space displacement / 배율 없는 텍스트 공간 이동량
     */
    private void advance(Style style, double distance) {
        if (style.font.vertical()) {
            matrix.translate(0, distance);
        } else {
            matrix.translate(distance * style.horizontalScale, 0);
        }
    }

    /** Maps a normalized glyph shape to initial page coordinates and paints it. / 정규화 글리프 모양을 초기 쪽 좌표에 대응시켜 그린다.
     * @param glyph normalized glyph outline and metrics / 정규화 글리프 외곽선과 메트릭
     * @param state current graphics and text parameters / 현재 그래픽 및 텍스트 매개변수
     * @param paintState saved parameters for deferred painting, or null / 지연 표시를 위해 저장한 매개변수 또는 null
     * @param graphics interpreter that paints the mapped shape / 대응한 모양을 그리는 해석기
     * @param visible whether the glyph may be painted / 글리프를 그릴 수 있는지 여부
     * @param offset drawing source position / 그리기 원본 위치
     * @throws IOException on invalid geometry or paint budget failure / 영역 오류 또는 그리기 한도 초과 시
     */
    private void paintGlyph(PdfFont.Glyph glyph, PdfGraphicsState state, PdfGraphicsState paintState, PdfGraphics graphics,
            boolean visible, long offset) throws IOException {
        Style style = state.text;
        AffineTransform toPage = new AffineTransform(state.transform);
        toPage.concatenate(matrix);
        toPage.translate(0, style.rise);
        toPage.scale(style.size * style.horizontalScale, style.size);
        if (glyph.type3 != null) {
            if (visible && glyph.procedure != null) {
                if (paintState == null) {
                    graphics.paintType3(glyph, toPage, offset);
                } else {
                    marks.add(new Mark(glyph, toPage, paintState, offset));
                }
            }
            return;
        }
        toPage.translate(-glyph.originX, -glyph.originY);
        Shape outline = toPage.createTransformedShape(glyph.outline);
        Rectangle2D bounds = outline.getBounds2D();
        if (!bounded(bounds.getMinX()) || !bounded(bounds.getMaxX()) || !bounded(bounds.getMinY()) || !bounded(bounds.getMaxY())) {
            throw PdfLexer.limit("PDF glyph position exceeds its coordinate budget", offset);
        }
        if (!bounds.isEmpty()) {
            int mode = style.mode & 3;
            if (visible && mode != 3) {
                if (paintState == null) {
                    graphics.paintTextOutline(outline, mode, offset);
                } else {
                    marks.add(new Mark(glyph, toPage, paintState, offset));
                }
            }
            // 모드 4–7은 획의 굵기와 관계없이 글리프 외곽선으로 자른다.
            if (style.mode >= 4) {
                clipSegments = PdfGraphics.clipSegments(outline, clipSegments, offset);
                if (clip == null) {
                    clip = new Path2D.Double(Path2D.WIND_NON_ZERO);
                }
                clip.append(outline, false);
            }
        }
    }

    /** Tests a transformed glyph bound against the coordinate budget. / 변환한 글리프 경계를 좌표 한도와 대조한다.
     * @param coordinate transformed coordinate / 변환한 좌표
     * @return whether the coordinate is finite and safe to rasterize / 좌표가 유한하고 래스터화할 수 있는지 여부
     */
    private static boolean bounded(double coordinate) {
        return Math.abs(coordinate) <= MAX_COORDINATE;
    }
}
