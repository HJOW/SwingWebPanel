package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.duckdns.hjow.swingwebpanel.layout.SafeStroke;

/** Interprets PDF path-painting, clipping and basic graphics state operators. / PDF 경로 그리기·자르기·기본 그래픽 상태 연산자를 해석한다. */
final class PdfGraphics implements PdfContent.ImageOperator {

    /** Operators supported by the page graphics interpreter. / 쪽 그래픽 해석기가 지원하는 연산자. */
    private enum Command {
        /** Save the current graphics state. / 그래픽 상태 저장. */
        SAVE("q"),
        /** Restore a saved graphics state. / 그래픽 상태 복원. */
        RESTORE("Q"),
        /** Concatenate a transformation matrix. / 좌표 변환 결합. */
        MATRIX("cm"),
        /** Set the line width. / 선 굵기 설정. */
        WIDTH("w"),
        /** Set the line cap. / 선 끝 모양 설정. */
        CAP("J"),
        /** Set the line join. / 선 연결 모양 설정. */
        JOIN("j"),
        /** Set the miter limit. / 각진 연결 한도 설정. */
        MITER("M"),
        /** Set the dash pattern and phase. / 점선 패턴과 위상 설정. */
        DASH("d"),
        /** Apply an external graphics state. / 외부 그래픽 상태 적용. */
        STATE("gs"),
        /** Paint a named external object. / 이름으로 지정한 외부 객체 그리기. */
        XOBJECT("Do"),
        /** Paint a named shading resource. / 이름으로 지정한 음영 리소스 그리기. */
        SHADING("sh"),
        /** Begin marked content without a property list. / 속성 목록 없이 표시 콘텐츠를 시작한다. */
        MARK("BMC"),
        /** Begin marked content with a property list. / 속성 목록을 지정한 표시 콘텐츠를 시작한다. */
        MARK_PROPERTIES("BDC"),
        /** End one marked content section. / 표시 콘텐츠 구역 하나를 끝낸다. */
        MARK_END("EMC"),
        /** Start a path subpath. / 하위 경로 시작. */
        MOVE("m"),
        /** Append a straight line. / 직선 추가. */
        LINE("l"),
        /** Append a cubic curve. / 3차 곡선 추가. */
        CURVE("c"),
        /** Use the current point as first control point. / 현재점을 첫 제어점으로 사용. */
        CURVE_FROM_POINT("v"),
        /** Use the endpoint as second control point. / 끝점을 둘째 제어점으로 사용. */
        CURVE_TO_POINT("y"),
        /** Close the current subpath. / 현재 하위 경로 닫기. */
        CLOSE("h"),
        /** Append a closed rectangle. / 닫힌 사각형 추가. */
        RECTANGLE("re"),
        /** Stroke the current path. / 현재 경로의 획 그리기. */
        STROKE("S"),
        /** Close and stroke the path. / 경로를 닫고 획 그리기. */
        CLOSE_STROKE("s"),
        /** Fill with the nonzero winding rule. / 비영 감기 규칙으로 채우기. */
        FILL("f"),
        /** Accept the older equivalent fill operator. / 구형 채우기 연산자 처리. */
        OLD_FILL("F"),
        /** Fill with the even-odd rule. / 짝홀 규칙으로 채우기. */
        EVEN_FILL("f*"),
        /** Fill and stroke with nonzero fill. / 비영 규칙으로 채우고 획 그리기. */
        FILL_STROKE("B"),
        /** Fill and stroke with even-odd fill. / 짝홀 규칙으로 채우고 획 그리기. */
        EVEN_FILL_STROKE("B*"),
        /** Close, fill and stroke with nonzero fill. / 닫은 뒤 비영 규칙으로 채우고 획 그리기. */
        CLOSE_FILL_STROKE("b"),
        /** Close, fill and stroke with even-odd fill. / 닫은 뒤 짝홀 규칙으로 채우고 획 그리기. */
        CLOSE_EVEN_FILL_STROKE("b*"),
        /** End without painting the path. / 그리지 않고 경로 끝내기. */
        END_PATH("n"),
        /** Mark a nonzero clipping path. / 비영 규칙의 자르기 경로 표시. */
        CLIP("W"),
        /** Mark an even-odd clipping path. / 짝홀 규칙의 자르기 경로 표시. */
        EVEN_CLIP("W*"),
        /** Set the nonstroking colour space. / 채우기 색 공간 설정. */
        FILL_SPACE("cs"),
        /** Set the stroking colour space. / 획 색 공간 설정. */
        STROKE_SPACE("CS"),
        /** Set nonstroking components. / 채우기 색 성분 설정. */
        FILL_COLOR("sc"),
        /** Set extended nonstroking components. / 확장 채우기 색 성분 설정. */
        FILL_COLOR_EXTENDED("scn"),
        /** Set stroking components. / 획 색 성분 설정. */
        STROKE_COLOR("SC"),
        /** Set extended stroking components. / 확장 획 색 성분 설정. */
        STROKE_COLOR_EXTENDED("SCN"),
        /** Set nonstroking DeviceGray. / 채우기 DeviceGray 설정. */
        FILL_GRAY("g"),
        /** Set stroking DeviceGray. / 획 DeviceGray 설정. */
        STROKE_GRAY("G"),
        /** Set nonstroking DeviceRGB. / 채우기 DeviceRGB 설정. */
        FILL_RGB("rg"),
        /** Set stroking DeviceRGB. / 획 DeviceRGB 설정. */
        STROKE_RGB("RG"),
        /** Set nonstroking DeviceCMYK. / 채우기 DeviceCMYK 설정. */
        FILL_CMYK("k"),
        /** Set stroking DeviceCMYK. / 획 DeviceCMYK 설정. */
        STROKE_CMYK("K");

        /** PDF operator spelling. / PDF 연산자 표기. */
        final String operator;

        /** Associates one case-sensitive operator with its spelling. / 대소문자를 구분하는 PDF 연산자 표기를 연결한다.
         * @param operator PDF spelling / PDF 표기
         */
        Command(String operator) {
            this.operator = operator;
        }
    }

    /** Dispatch table keyed by the exact PDF operator. / 정확한 PDF 연산자를 키로 쓰는 실행 표. */
    private static final Map<String, Command> COMMANDS = new HashMap<String, Command>();

    static {
        // 원문 연산자 이름을 실행할 명령 종류에 대응시킨다.
        for (Command command : Command.values()) {
            COMMANDS.put(command.operator, command);
        }
    }

    /** Deepest supported saved graphics state stack. / 지원하는 그래픽 상태 저장의 최대 깊이. */
    private static final int MAX_SAVED = 128;
    /** Deepest supported stack of marked content regions. / 지원하는 표시 콘텐츠 구역의 최대 중첩 깊이. */
    private static final int MAX_MARKS = 128;
    /** Maximum number of font resources retained in one scope. / 범위 하나에 보관할 글꼴 리소스의 최대 수. */
    private static final int MAX_SCOPED_FONTS = 128;
    /** Maximum points and segments accumulated before painting a single path. / 단일 경로를 그리기 전 쌓을 점과 선분의 최대 수. */
    private static final int MAX_PATH_SEGMENTS = 65536;
    /** Maximum path segments allowed when intersecting a clipping shape. / 자르기 도형 교집합을 만들 때 허용하는 최대 경로 선분 수. */
    private static final int MAX_CLIP_SEGMENTS = 4096;
    /** Maximum potential dash sections generated for one stroke. / 단일 획에서 생길 수 있는 최대 점선 조각 수. */
    private static final int MAX_DASH_SECTIONS = 131072;
    /** Bound on the working page coordinates passed to Java2D. / Java2D에 전달하는 중간 쪽 좌표의 한도. */
    private static final double MAX_COORDINATE = 1.0E9;
    /** Upper bound for stroke and dash dimensions in user space. / 사용자 공간 획과 점선 크기의 상한. */
    private static final double MAX_LINE_VALUE = 1.0E6;

    /** Open file for indirect graphics resources. / 간접 그래픽 리소스를 읽을 열린 파일. */
    private final PdfFile file;
    /** Canvas transformed into the initial PDF page space. / 초기 PDF 쪽 공간으로 변환한 그리기 대상. */
    private final Graphics2D canvas;
    /** Backing raster for the current drawing scope. / 현재 그리기 범위의 실제 래스터. */
    private final BufferedImage surface;
    /** Current transparency group when inside a layer, otherwise null. / 계층 안의 현재 투명도 그룹, 나머지는 null. */
    private final PdfTransparencyGroup.Layer layer;
    /** Content dispatcher sharing the work budget across the page and forms. / 쪽과 폼이 작업 한도를 공유하는 콘텐츠 해석기. */
    private final PdfContent content;
    /** Viewing configuration and evaluation budget shared across the page. / 쪽 전체가 공유하는 보기 설정과 평가 예산. */
    private final PdfOptionalContent optional;
    /** Page resource dictionary used by legacy forms without their own resources. / 자체 리소스가 없는 구형 폼에서 쓰는 쪽 리소스 사전. */
    private final PdfObject pageResources;
    /** Resource dictionary for the current content stream. / 현재 콘텐츠 스트림의 리소스 사전. */
    private final PdfObject resources;
    /** Colour definitions resolved in the current resource scope. / 현재 리소스 범위에서 해석하는 색 정의. */
    private final PdfColorSpace.Resolver colors;
    /** Fonts resolved by name from the active resource scope. / 활성 리소스 범위에서 이름으로 해석한 글꼴. */
    private final Map<String, PdfFont> fonts;
    /** Text matrices and open object state for this content scope. / 이 콘텐츠 범위의 텍스트 행렬과 열린 객체 상태. */
    private final PdfText text = new PdfText();
    /** Shared optional extraction target in place of raster painting. / 래스터 그리기 대신 사용하는 공유 선택 추출 대상. */
    final PdfTextExtraction extraction;
    /** Output opacity applied to marks in this content context. / 이 콘텐츠 문맥의 표시에 적용하는 출력 불투명도. */
    private final float opacity;
    /** Whether the content may paint only with its caller's stencil colour. / 호출자가 지정한 스텐실 색으로만 칠할 수 있는지 여부. */
    private final boolean stencil;
    /** Whether this content only defines the shape of a Type 3 glyph. / 이 콘텐츠가 Type 3 글리프의 모양만 정의하는지 여부. */
    private boolean glyphMask;
    /** Type 3 glyph waiting for the required opening metrics operator. / 필수 첫 메트릭 연산자를 기다리는 Type 3 글리프. */
    private PdfFont.Glyph pendingGlyph;
    /** Graphics state saved by q. / q에서 저장한 그래픽 상태. */
    private final Deque<PdfGraphicsState> saved = new ArrayDeque<PdfGraphicsState>();
    /** Cumulative visibility of each active marked content region. / 열린 표시 콘텐츠 구역마다 누적한 가시성. */
    private final Deque<Boolean> marked = new ArrayDeque<Boolean>();
    /** Mutable graphics state for the current scope. / 현재 범위에서 변경할 수 있는 그래픽 상태. */
    private PdfGraphicsState state;
    /** Graphics state at entry to the current content stream series. / 현재 콘텐츠 스트림 구간에 진입했을 때의 그래픽 상태. */
    private PdfGraphicsState initialState;
    /** Path in initial page space so that changing the CTM leaves built segments in place. / CTM 변경 뒤에도 기존 선분의 위치를 보존하는 초기 쪽 공간 경로. */
    private final Path2D.Double path = new Path2D.Double();
    /** Number of segments in the current path. / 현재 경로의 선분 수. */
    private int segments;
    /** Pending clip rule, or -1 if no clip was requested. / 적용을 기다리는 자르기 규칙 또는 자르기 요청이 없으면 -1. */
    private int pendingClip = -1;

    /** Creates a graphics interpreter at the initial page state. / 초기 쪽 상태의 그래픽 해석기를 만든다.
     * @param file source document / 원본 문서
     * @param canvas page-space drawing target / 쪽 공간 그리기 대상
     * @param surface backing page raster / 쪽의 실제 그리기 래스터
     * @param layer explicit page layer for knockout when present / 녹아웃을 위한 명시 쪽 계층이 있으면 해당 계층
     * @param content page content dispatcher / 쪽 콘텐츠 해석기
     * @param resources resolved page resources, if any / 해석한 쪽 리소스
     * @param optional optional content configuration for the page / 쪽의 선택적 콘텐츠 설정
     * @param colors resolved page colour resources / 해석한 쪽 색 리소스
     * @throws IOException if colour resources are invalid / 색 리소스가 잘못되었을 때
     */
    PdfGraphics(PdfFile file, Graphics2D canvas, BufferedImage surface, PdfTransparencyGroup.Layer layer, PdfContent content,
            PdfObject resources, PdfOptionalContent optional, PdfColorSpace.Resolver colors) throws IOException {
        this(file, canvas, surface, layer, content, resources, optional, colors, null);
    }

    /** Creates a page interpreter in text collection mode without an output raster. / 출력 래스터 없이 텍스트 수집 모드로 쪽 해석기를 만든다.
     * @param file source document / 원본 문서
     * @param content page content dispatcher / 쪽 콘텐츠 해석기
     * @param resources page resources / 쪽 리소스
     * @param optional optional content configuration / 선택적 콘텐츠 설정
     * @param colors page colour resources / 쪽 색 리소스
     * @param extraction text collection target / 텍스트 수집 대상
     * @throws IOException when resources are invalid / 리소스가 잘못되었을 때
     */
    PdfGraphics(PdfFile file, PdfContent content, PdfObject resources, PdfOptionalContent optional,
            PdfColorSpace.Resolver colors, PdfTextExtraction extraction) throws IOException {
        this(file, null, null, null, content, resources, optional, colors, extraction);
    }

    /** Initializes a root page scope for raster painting or text extraction. / 래스터 그리기 또는 텍스트 추출을 위한 쪽 루트 범위를 초기화한다.
     * @param file source document / 원본 문서
     * @param canvas optional page-space drawing target / 선택 쪽 공간 그리기 대상
     * @param surface optional backing raster / 선택 실제 래스터
     * @param layer optional transparency layer / 선택 투명도 계층
     * @param content page content dispatcher / 쪽 콘텐츠 해석기
     * @param resources page resources / 쪽 리소스
     * @param optional optional content configuration / 선택적 콘텐츠 설정
     * @param colors page colour resources / 쪽 색 리소스
     * @param extraction optional text collector / 선택 텍스트 수집기
     * @throws IOException when resources are invalid / 리소스가 잘못되었을 때
     */
    private PdfGraphics(PdfFile file, Graphics2D canvas, BufferedImage surface, PdfTransparencyGroup.Layer layer, PdfContent content,
            PdfObject resources, PdfOptionalContent optional, PdfColorSpace.Resolver colors, PdfTextExtraction extraction) throws IOException {
        this.file = file;
        this.canvas = canvas;
        this.surface = surface;
        this.layer = layer;
        this.content = content;
        this.optional = optional;
        this.pageResources = resources;
        this.resources = resources;
        this.colors = colors;
        this.extraction = extraction;
        fonts = new HashMap<String, PdfFont>();
        opacity = 1;
        stencil = false;
        state = new PdfGraphicsState();
        PdfColorSpace initialSpace = colors.device(PdfDeviceColor.GRAY);
        Color initial = initialSpace.initial();
        setColor(false, initialSpace, initial, initialSpace.initialComponents());
        setColor(true, initialSpace, initial, initialSpace.initialComponents());
        captureInitialState();
    }

    /** Creates a scoped interpreter for a form or tiling pattern cell. / 폼 또는 타일 패턴 셀의 독립 해석기를 만든다.
     * @param parent calling graphics interpreter / 호출한 그래픽 해석기
     * @param target drawing target for this scope / 이 범위의 그리기 대상
     * @param surface backing raster of the drawing target / 그리기 대상의 실제 래스터
     * @param layer current transparency layer, if any / 현재 투명도 계층 또는 null
     * @param resources resolved resource dictionary / 해석한 리소스 사전
     * @param inherited graphics state inherited at entry / 진입 시 상속한 그래픽 상태
     * @param opacity enclosing output opacity / 상위 출력 불투명도
     * @param stencil whether colour choices are restricted to the inherited stencil / 상속한 스텐실 색만 허용할지 여부
     * @throws IOException if colour resources are invalid / 색 리소스가 잘못되었을 때
     */
    private PdfGraphics(PdfGraphics parent, Graphics2D target, BufferedImage surface, PdfTransparencyGroup.Layer layer,
            PdfObject resources, PdfGraphicsState inherited,
            float opacity, boolean stencil) throws IOException {
        file = parent.file;
        canvas = target;
        this.surface = surface;
        this.layer = layer;
        content = parent.content;
        optional = parent.optional;
        pageResources = parent.pageResources;
        this.resources = PdfCatalog.missing(resources) ? pageResources : resources;
        colors = parent.resources == this.resources ? parent.colors : new PdfColorSpace.Resolver(file, this.resources);
        fonts = parent.resources == this.resources ? parent.fonts : new HashMap<String, PdfFont>();
        state = new PdfGraphicsState(inherited);
        this.opacity = opacity;
        this.stencil = stencil;
        glyphMask = parent.glyphMask;
        extraction = parent.extraction;
    }

    /** Applies one drawing command after validating its operands. / 피연산자를 검증하고 그리기 명령 하나를 실행한다.
     * @param name exact PDF operator / 정확한 PDF 연산자 이름
     * @param operands operator arguments / 연산자 인수
     * @param offset current content stream offset / 현재 콘텐츠 스트림 오프셋
     * @throws IOException on invalid or oversized geometry or resources / 영역·리소스 오류 또는 한도 초과 시
     */
    public void apply(String name, List<PdfObject> operands, long offset) throws IOException {
        // d0과 d1은 오직 CharProcs의 첫 연산자로만 허용한다.
        if (pendingGlyph != null || "d0".equals(name) || "d1".equals(name)) {
            glyphMetrics(name, operands, offset);
            return;
        }
        Command command = COMMANDS.get(name);
        if (glyphMask && ("ri".equals(name) || changesColor(command))) {
            return;
        }
        if (stencil && ("ri".equals(name) || changesColor(command))) {
            throw PdfLexer.error("Colour operator in an uncoloured PDF pattern", offset);
        }
        if (command == null) {
            text.apply(name, operands, state, this, offset);
            return;
        }
        if (extraction != null && !textContext(command)) {
            return;
        }
        // 그래픽 상태와 경로, 칠하기 명령을 종류별로 적용한다.
        switch (command) {
            case SAVE:
                require(operands, 0, offset);
                if (saved.size() == MAX_SAVED) {
                    throw PdfLexer.limit("PDF graphics state stack limit exceeded", offset);
                }
                saved.push(state);
                state = new PdfGraphicsState(state);
                break;
            case RESTORE:
                require(operands, 0, offset);
                if (saved.isEmpty()) {
                    throw PdfLexer.error("PDF graphics state restore has no saved state", offset);
                }
                state = saved.pop();
                break;
            case MATRIX:
                concatenate(numbers(operands, 6, offset), offset);
                break;
            case WIDTH:
                state.width = lineValue(single(operands, offset), 0, offset);
                break;
            case CAP:
                state.cap = lineStyle(single(operands, offset), offset);
                break;
            case JOIN:
                state.join = lineStyle(single(operands, offset), offset);
                break;
            case MITER:
                state.miter = lineValue(single(operands, offset), 1, offset);
                break;
            case DASH:
                require(operands, 2, offset);
                dash(operands.get(0), number(operands.get(1), offset), offset);
                break;
            case STATE:
                applyExternalState(operands, offset);
                break;
            case XOBJECT:
                drawXObject(onlyName(operands, offset), offset);
                break;
            case SHADING:
                drawShading(onlyName(operands, offset), offset);
                break;
            case MARK:
            case MARK_PROPERTIES:
                beginMark(operands, command == Command.MARK_PROPERTIES, offset);
                break;
            case MARK_END:
                require(operands, 0, offset);
                if (marked.isEmpty()) {
                    throw PdfLexer.error("PDF marked content ends without a beginning", offset);
                }
                marked.pop();
                if (extraction != null) {
                    extraction.endMarked(offset);
                }
                break;
            case MOVE: case LINE: case CURVE: case CURVE_FROM_POINT: case CURVE_TO_POINT: case CLOSE: case RECTANGLE:
                pathCommand(command, operands, offset);
                break;
            case STROKE: case CLOSE_STROKE: case FILL: case OLD_FILL: case EVEN_FILL: case FILL_STROKE:
            case EVEN_FILL_STROKE: case CLOSE_FILL_STROKE: case CLOSE_EVEN_FILL_STROKE: case END_PATH:
                require(operands, 0, offset);
                endPath(command, offset);
                break;
            case CLIP: case EVEN_CLIP:
                require(operands, 0, offset);
                pendingClip = command == Command.CLIP ? Path2D.WIND_NON_ZERO : Path2D.WIND_EVEN_ODD;
                break;
            case FILL_SPACE: case STROKE_SPACE:
                applyColorSpace(command == Command.STROKE_SPACE, operands, offset);
                break;
            case FILL_COLOR: case FILL_COLOR_EXTENDED:
                selectColor(false, command == Command.FILL_COLOR_EXTENDED, operands, offset);
                break;
            case STROKE_COLOR: case STROKE_COLOR_EXTENDED:
                selectColor(true, command == Command.STROKE_COLOR_EXTENDED, operands, offset);
                break;
            case FILL_GRAY: case STROKE_GRAY:
                color(command == Command.STROKE_GRAY, colors.device(PdfDeviceColor.GRAY), operands, offset);
                break;
            case FILL_RGB: case STROKE_RGB:
                color(command == Command.STROKE_RGB, colors.device(PdfDeviceColor.RGB), operands, offset);
                break;
            case FILL_CMYK: case STROKE_CMYK:
                color(command == Command.STROKE_CMYK, colors.device(PdfDeviceColor.CMYK), operands, offset);
                break;
            default:
                break;
        }
    }

    /** Checks whether a graphics operation changes the scope or location of extracted text. / 그래픽 연산이 추출 텍스트 범위 또는 위치를 바꾸는지 확인한다.
     * @param command known graphics operator / 알려진 그래픽 연산자
     * @return whether to execute the operation during extraction / 추출 중 이 연산을 실행할지 여부
     */
    private static boolean textContext(Command command) {
        switch (command) {
            case SAVE: case RESTORE: case MATRIX: case STATE: case XOBJECT: case MARK: case MARK_PROPERTIES: case MARK_END:
                return true;
            default:
                return false;
        }
    }

    /** Identifies commands that set explicit colours or colour spaces. / 색 또는 색 공간을 명시적으로 지정하는 명령을 식별한다.
     * @param command recognized command or null / 해석한 명령 또는 null
     * @return true if the command sets colour / 명령이 색을 지정하면 true
     */
    private static boolean changesColor(Command command) {
        if (command == null) {
            return false;
        }
        switch (command) {
            case FILL_SPACE: case STROKE_SPACE: case FILL_COLOR: case STROKE_COLOR:
            case FILL_COLOR_EXTENDED: case STROKE_COLOR_EXTENDED: case FILL_GRAY: case STROKE_GRAY:
            case FILL_RGB: case STROKE_RGB: case FILL_CMYK: case STROKE_CMYK:
            case SHADING:
                return true;
            default:
                return false;
        }
    }

    /** Paints a shading in the current user space without changing path or colour state. / 경로와 색을 바꾸지 않고 현재 사용자 공간에 음영을 그린다.
     * @param name shading resource name / 음영 리소스 이름
     * @param offset source operator offset / 원본 연산자 오프셋
     * @throws IOException on invalid resources or failed rendering / 리소스 오류 또는 그리기 실패 시
     */
    private void drawShading(String name, long offset) throws IOException {
        if (!paintingVisible() || !shouldPaint(state.fillAlpha)) {
            return;
        }
        PdfShading shading = PdfShading.read(file, content, colors, resource("Shading", name), offset);
        paintShading(shading, offset);
    }

    /** Paints one shading mark with the active transform and transparency. / 활성 변환과 투명도로 음영 표시 하나를 그린다.
     * @param shading evaluated shading definition / 평가할 음영 정의
     * @param offset source operator position / 원본 연산자 위치
     * @throws IOException on invalid shading or a paint limit / 음영 오류 또는 그리기 한도 초과 시
     */
    private void paintShading(PdfShading shading, long offset) throws IOException {
        if (!shouldPaint(state.fillAlpha)) {
            return;
        }
        Mark mark = mark(Color.BLACK, state.fillAlpha, null, offset);
        if (mark == null) {
            return;
        }
        try {
            PdfColorSpace space = shading.processSpace();
            int plane = mark.primaryPlane(space);
            shading.paint(mark.graphics, content, state.transform, mark.graphics.getComposite(), plane, offset);
            if (plane == PdfProcessPaint.PRIMARY && space.components == 4) {
                Graphics2D black = mark.captured.openBlackPlane(offset);
                try {
                    shading.paint(black, content, state.transform, black.getComposite(), PdfProcessPaint.BLACK, offset);
                } finally {
                    black.dispose();
                }
            }
            mark.finish();
        } finally {
            mark.dispose();
        }
    }

    /** Applies a shading pattern's independent background and internal graphics state. / 음영 패턴의 독립 배경과 내부 그래픽 상태를 적용한다.
     * @param shading shading and optional background / 음영과 선택 배경
     * @param transform pattern-to-page transform / 패턴에서 쪽으로의 변환
     * @param entries pattern-specific graphics state / 패턴 전용 그래픽 상태
     * @param offset caller source position / 호출자 원본 위치
     * @throws IOException on invalid pattern state or paint errors / 패턴 상태 오류 또는 그리기 실패 시
     */
    void paintShadingPattern(PdfShading shading, AffineTransform transform, Map<String, PdfObject> entries, long offset) throws IOException {
        PdfShading.Background background = shading.background;
        // Background는 음영의 확장 상태를 적용하기 전에 별도 표시로 그룹의 모양을 채운다.
        if (background != null && background.color != null) {
            Mark mark = mark(background.color, 1, null, offset);
            if (mark != null) {
                try {
                    if (mark.captured != null) {
                        mark.captured.solidSpace = background.space;
                        mark.captured.solidComponents = background.components;
                    }
                    PdfSafeFill.fill(mark.graphics, mark.image(), mark.graphics.getClip());
                    mark.finish();
                } finally {
                    mark.dispose();
                }
            }
        }
        state.transform.setTransform(transform);
        applyTransparency(entries, offset);
        paintShading(shading, offset);
    }

    /** Captures the stream entry state used to anchor local patterns. / 이 스트림의 패턴 원점에 사용할 진입 상태를 보관한다. */
    private void captureInitialState() {
        initialState = new PdfGraphicsState(state);
    }

    /** Ensures opened marked-content spans and text objects are closed before leaving the stream. / 스트림을 끝내기 전에 연 표시 콘텐츠 구역과 텍스트 객체를 모두 닫았는지 확인한다.
     * @throws PdfException on unfinished marked content or text / 닫히지 않은 표시 콘텐츠 또는 텍스트 시
     */
    void finish() throws PdfException {
        if (!marked.isEmpty()) {
            throw PdfLexer.error("Unclosed PDF marked content", 0);
        }
        text.finish();
    }

    /** Resolves a named font in the current resource scope. / 현재 리소스 범위에서 이름이 있는 글꼴을 해석한다.
     * @param name font resource name / 글꼴 리소스 이름
     * @param offset operator source position / 연산자 원본 위치
     * @return ready PDF font / 준비한 PDF 글꼴
     * @throws IOException on invalid or missing resources / 잘못되거나 누락된 리소스 시
     */
    PdfFont textFont(String name, long offset) throws IOException {
        PdfFont font = fonts.get(name);
        if (font == null) {
            font = PdfFont.read(file, resource("Font", name), content, offset);
            if (fonts.size() < MAX_SCOPED_FONTS) {
                fonts.put(name, font);
            }
        }
        return font;
    }

    /** Charges requested glyphs to the shared content budget. / 요청한 글리프를 공유 콘텐츠 한도에서 차감한다.
     * @param count number of glyphs / 글리프 수
     * @param offset operator source position / 연산자 원본 위치
     * @throws IOException on cancellation or work budget exhaustion / 중단 또는 작업 한도 초과 시
     */
    void chargeGlyphs(int count, long offset) throws IOException {
        content.chargeGlyphs(count, offset);
    }

    /** Records a source text code and its movement even when its rendering mode is invisible. / 표시 모드가 보이지 않아도 원본 텍스트 코드와 이동을 기록한다.
     * @param font selected font supplying Unicode / 유니코드를 제공하는 선택 글꼴
     * @param code original encoded glyph code / 처음 부호화한 글리프 코드
     * @param matrix text matrix before advancing / 전진하기 전의 텍스트 행렬
     * @param distance glyph displacement with spacing / 간격을 넣은 글리프 이동량
     * @param offset text operator position / 텍스트 연산자 위치
     * @throws IOException on a Unicode mapping or extraction error / 유니코드 매핑 또는 추출 오류 시
     */
    void extractGlyph(PdfFont font, PdfCMap.Code code, AffineTransform matrix, double distance, long offset) throws IOException {
        if (paintingVisible()) {
            String unicode = extraction.replacing() ? null : font.unicode(code);
            AffineTransform placement = new AffineTransform(state.transform);
            placement.concatenate(matrix);
            extraction.append(unicode == null ? "\uFFFD" : unicode, placement, font.vertical(), distance, state.text.size, offset);
        }
    }

    /** Paints one visible text outline with the active path parameters. / 활성 경로 매개변수로 보이는 텍스트 외곽선 하나를 그린다.
     * @param outline glyph in initial page coordinates / 초기 쪽 좌표의 글리프
     * @param mode rendering mode reduced to its painting component / 렌더링 모드의 그리기 부분
     * @param offset operator source position / 연산자 원본 위치
     * @throws IOException on a drawing failure or work budget exhaustion / 그리기 실패 또는 작업 한도 초과 시
     */
    void paintTextOutline(Shape outline, int mode, long offset) throws IOException {
        paintOutline(outline, mode == 0 || mode == 2, mode == 1 || mode == 2, offset);
    }

    /** Composites the visible marks of one knockout text object in source order. / 녹아웃 텍스트 객체 하나의 보이는 표시를 원본 순서로 합성한다.
     * @param marks glyphs and their saved graphics settings / 글리프와 저장한 그래픽 설정
     * @param offset text object end position / 텍스트 객체 끝 위치
     * @throws IOException if glyph painting or temporary capture fails / 글리프 그리기 또는 임시 캡처 실패 시
     */
    void paintTextObject(List<PdfText.Mark> marks, long offset) throws IOException {
        if (marks.size() == 1 || !requiresTextLayer(marks)) {
            paintTextMarks(marks);
            return;
        }
        PdfGraphicsState end = state;
        Rectangle2D bounds = null;
        try {
            // 그림에 필요한 글리프 영역을 구해서 계층 크기를 제한한다.
            for (PdfText.Mark mark : marks) {
                state = mark.state;
                Rectangle2D glyph = textMarkBounds(mark);
                if (!glyph.isEmpty()) {
                    bounds = bounds == null ? glyph : bounds.createUnion(glyph);
                }
            }
        } finally {
            state = end;
        }
        if (bounds == null) {
            return;
        }
        PdfTransparencyGroup.Layer object = openTextLayer(bounds, true, offset);
        if (object == null) {
            return;
        }
        try {
            PdfGraphics child = new PdfGraphics(this, object.canvas, object.image, object, resources, state, opacity, stencil);
            child.paintTextMarks(marks);
            // BM, 마스크와 알파는 각 글리프에 적용했다. 완성된 텍스트 객체에는 다시 적용하지 않는다.
            object.paint(canvas, layer, PdfBlendMode.NORMAL, 1, false, null, offset);
        } finally {
            object.dispose();
        }
    }

    /** Allocates a text capture rounded outward to preserve fractional glyph edges. / 글리프의 소수점 경계를 보존하도록 바깥쪽 화소에 맞춘 텍스트 계층을 만든다.
     * @param bounds page-space paint bounds / 쪽 공간 그리기 경계
     * @param knockout whether glyphs knock out earlier elements / 글리프가 앞 요소를 녹아웃할지 여부
     * @param offset source position / 원본 위치
     * @return captured layer, or null when clipped out / 캡처 계층 또는 모두 잘리면 null
     * @throws IOException if capture exceeds the layer budget / 캡처가 계층 한도를 넘을 때
     */
    private PdfTransparencyGroup.Layer openTextLayer(Rectangle2D bounds, boolean knockout, long offset) throws IOException {
        if (bounds.isEmpty()) {
            return null;
        }
        AffineTransform pixels = canvas.getTransform();
        try {
            Shape clip = pixels.createInverse().createTransformedShape(pixels.createTransformedShape(bounds).getBounds());
            return PdfTransparencyGroup.open(canvas, clip, surface, layer, false, knockout, null, content, offset);
        } catch (NoninvertibleTransformException e) {
            return null;
        }
    }

    /** Identifies marks that can change knockout results through transparency. / 투명도 때문에 녹아웃 결과를 바꿀 수 있는 표시를 찾는다.
     * @param marks ordered glyphs and graphics settings / 순서대로 나열한 글리프와 그래픽 설정
     * @return whether a temporary text group is needed / 임시 텍스트 그룹이 필요한지 여부
     */
    private boolean requiresTextLayer(List<PdfText.Mark> marks) {
        if (opacity != 1 || layer != null && layer.tracksShape()) {
            return true;
        }
        // 불투명한 단색 표시만 있으면 일반 그리기와 녹아웃의 합성 결과가 같다.
        for (PdfText.Mark mark : marks) {
            PdfGraphicsState paint = mark.state;
            int mode = paint.text.mode & 3;
            if (mark.glyph.type3 != null || paint.blend != PdfBlendMode.NORMAL || paint.softMask != null
                    || mode != 1 && (paint.fillAlpha != 1 || paint.fillPattern != null)
                    || mode != 0 && (paint.strokeAlpha != 1 || paint.strokePattern != null)) {
                return true;
            }
        }
        return false;
    }

    /** Replays glyphs under their individual graphics states. / 개별 그래픽 상태에서 글리프를 다시 표시한다.
     * @param marks glyphs to paint in source order / 원본 순서로 그릴 글리프
     * @throws IOException if glyph drawing or a CharProcs stream fails / 글리프 또는 CharProcs 스트림 그리기 실패 시
     */
    private void paintTextMarks(List<PdfText.Mark> marks) throws IOException {
        PdfGraphicsState end = state;
        try {
            // 각 표시에서 위치, 색과 설정을 복원하되 ET 이후의 상태에는 영향을 주지 않는다.
            for (PdfText.Mark mark : marks) {
                PdfInput.checkInterrupted();
                state = mark.state;
                if (mark.glyph.type3 == null) {
                    paintTextOutline(mark.placement.createTransformedShape(mark.glyph.outline), state.text.mode & 3, mark.offset);
                } else {
                    paintType3(mark.glyph, mark.placement, mark.offset);
                }
            }
        } finally {
            state = end;
        }
    }

    /** Bounds a queued glyph including its stroke and current clipping region. / 획과 현재 자르기 영역을 포함해 대기 중인 글리프의 경계를 계산한다.
     * @param mark glyph to bound / 경계를 계산할 글리프
     * @return rectangle in the initial page space / 초기 쪽 공간의 직사각형
     * @throws PdfException on excessive stroke geometry / 획 영역이 한도를 넘을 때
     */
    private Rectangle2D textMarkBounds(PdfText.Mark mark) throws PdfException {
        if (mark.glyph.type3 != null) {
            return type3Bounds(mark.glyph, mark.placement);
        }
        Shape outline = mark.placement.createTransformedShape(mark.glyph.outline);
        Rectangle2D bounds = outline.getBounds2D();
        int mode = state.text.mode & 3;
        if (mode == 1 || mode == 2) {
            Shape stroke = strokeOutline(outline, mark.offset);
            if (stroke != null) {
                bounds = bounds.createUnion(stroke.getBounds2D());
            }
        }
        return state.clip == null ? bounds : bounds.createIntersection(state.clip.getBounds2D());
    }

    /** Places the declared Type 3 font bounds or uses the active clip when they are unspecified. / 선언한 Type 3 글꼴 경계를 배치하고 지정하지 않으면 활성 클립을 사용한다.
     * @param glyph Type 3 glyph and its font / Type 3 글리프와 그 글꼴
     * @param placement normalized text coordinates to page transform / 정규화 텍스트 좌표에서 쪽으로의 변환
     * @return resulting page-space bounds / 결과 쪽 공간 경계
     */
    private Rectangle2D type3Bounds(PdfFont.Glyph glyph, AffineTransform placement) {
        Rectangle2D clip = state.clip == null ? canvas.getClip().getBounds2D() : state.clip.getBounds2D();
        if (glyph.type3.bounds == null) {
            return clip;
        }
        AffineTransform transform = new AffineTransform(placement);
        transform.concatenate(glyph.type3.matrix);
        return clip.createIntersection(transform.createTransformedShape(glyph.type3.bounds).getBounds2D());
    }

    /** Executes a Type 3 glyph in glyph coordinates with a saved caller state. / 저장한 호출자 상태와 글리프 좌표에서 Type 3 글리프를 실행한다.
     * @param glyph glyph descriptor and optional CharProcs stream / 글리프 설명과 선택 CharProcs 스트림
     * @param placement normalized text coordinates to page transform / 정규화 텍스트 좌표에서 쪽으로의 변환
     * @param offset text operator source position / 텍스트 연산자 원본 위치
     * @throws IOException if the CharProcs stream or geometry is invalid / CharProcs 스트림 또는 영역이 잘못되었을 때
     */
    void paintType3(PdfFont.Glyph glyph, AffineTransform placement, long offset) throws IOException {
        if (layer != null && layer.knocksOut()) {
            // 한 Type 3 글리프의 여러 그리기 명령을 하나의 상위 녹아웃 요소로 보낸다.
            PdfTransparencyGroup.Layer object = openTextLayer(type3Bounds(glyph, placement), false, offset);
            if (object != null) {
                try {
                    runType3(glyph, placement, object.canvas, object.image, object, offset);
                    object.paint(canvas, layer, PdfBlendMode.NORMAL, 1, false, null, offset);
                } finally {
                    object.dispose();
                }
            }
            return;
        }
        runType3(glyph, placement, canvas, surface, layer, offset);
    }

    /** Interprets a nonempty Type 3 CharProcs stream in a local graphics scope. / 독립 그래픽 범위에서 비어 있지 않은 Type 3 CharProcs 스트림을 해석한다.
     * @param glyph Type 3 glyph and source stream / Type 3 글리프와 원본 스트림
     * @param placement normalized text coordinates to page transform / 정규화 텍스트 좌표에서 쪽으로의 변환
     * @param target page-space canvas / 쪽 공간 그리기 대상
     * @param image backing raster of the target / 그리기 대상의 실제 래스터
     * @param group active group, if any / 활성 그룹이 있으면 해당 그룹
     * @param offset text operator source position / 텍스트 연산자 원본 위치
     * @throws IOException on invalid stream or geometry / 스트림이나 영역이 잘못되었을 때
     */
    private void runType3(PdfFont.Glyph glyph, AffineTransform placement, Graphics2D target, BufferedImage image,
            PdfTransparencyGroup.Layer group, long offset) throws IOException {
        PdfGraphics child = new PdfGraphics(this, target, image, group, glyph.type3.resources, state, opacity, stencil);
        child.state.transform.setTransform(placement);
        double[] matrix = new double[6];
        glyph.type3.matrix.getMatrix(matrix);
        child.concatenate(matrix, offset);
        child.pendingGlyph = glyph;
        content.glyph(glyph.procedure, child);
        if (child.pendingGlyph != null) {
            throw PdfLexer.error("Missing PDF Type 3 d0 or d1 operator", glyph.procedure.streamOffset);
        }
        child.finish();
    }

    /** Validates the initial Type 3 metrics and clips shape-only glyphs to their own box. / Type 3 첫 메트릭을 검증하고 모양 전용 글리프를 자체 경계에서 자른다.
     * @param name opening operator name / 첫 연산자 이름
     * @param operands glyph width and optional bounding box / 글리프 폭과 선택 경계 상자
     * @param offset content operator position / 콘텐츠 연산자 위치
     * @throws IOException when metrics are misplaced, malformed or outside bounds / 메트릭 위치·형식·경계가 잘못되었을 때
     */
    private void glyphMetrics(String name, List<PdfObject> operands, long offset) throws IOException {
        boolean mask = "d1".equals(name);
        if (pendingGlyph == null || !mask && !"d0".equals(name)) {
            throw PdfLexer.error("Expected PDF Type 3 d0 or d1 at the start of a CharProcs stream", offset);
        }
        double[] values = numbers(operands, mask ? 6 : 2, offset);
        double width = pendingGlyph.glyphWidth;
        if (values[1] != 0 || Math.abs(values[0] - width) > 1E-6 * Math.max(1, Math.abs(width))) {
            throw PdfLexer.error("Invalid PDF Type 3 glyph width", offset);
        }
        if (mask) {
            if (values[4] < values[2] || values[5] < values[3]) {
                throw PdfLexer.error("Reversed PDF Type 3 glyph bounding box", offset);
            }
            glyphMask = true;
            clipToBox(values[2], values[3], values[4] - values[2], values[5] - values[3], offset);
        }
        pendingGlyph = null;
        captureInitialState();
    }

    /** Opens an ordinary or optional marked-content span without changing graphics state. / 그래픽 상태를 바꾸지 않고 일반 또는 선택적 표시 구역을 연다.
     * @param operands tag and possible property list / 태그와 선택 속성 목록
     * @param hasProperty operand form with a property list / 속성 목록이 있는 피연산자 형식
     * @param offset source offset / 원본 오프셋
     * @throws IOException if the operands or visibility property are invalid / 피연산자 또는 가시성 속성 오류 시
     */
    private void beginMark(List<PdfObject> operands, boolean hasProperty, long offset) throws IOException {
        require(operands, hasProperty ? 2 : 1, offset);
        PdfObject tag = operands.get(0);
        if (tag.type != PdfObject.Type.NAME) {
            throw PdfLexer.error("Expected a PDF marked content tag", offset);
        }
        if (marked.size() == MAX_MARKS) {
            throw PdfLexer.limit("PDF marked content stack limit exceeded", offset);
        }
        boolean visible = paintingVisible();
        String replacement = null;
        if (hasProperty) {
            PdfObject property = operands.get(1);
            if (property.type != PdfObject.Type.NAME && property.type != PdfObject.Type.DICTIONARY) {
                throw PdfLexer.error("Expected a PDF marked content property list", offset);
            }
            if (visible && "OC".equals(tag.name())) {
                visible = optional.visible(property.type == PdfObject.Type.NAME ? resource("Properties", property.name()) : property);
            }
            if (visible && extraction != null) {
                PdfObject list = file.resolve(property.type == PdfObject.Type.NAME ? resource("Properties", property.name()) : property);
                if (list != null && list.type == PdfObject.Type.DICTIONARY) {
                    PdfObject actual = file.resolve(list.entries().get("ActualText"));
                    if (actual != null && actual.type == PdfObject.Type.STRING) {
                        replacement = PdfTextStrings.decode(actual.stringBytes());
                    }
                }
            }
        }
        marked.push(Boolean.valueOf(visible));
        if (extraction != null) {
            extraction.beginMarked(replacement);
        }
    }

    /** Tests whether paint may reach the page within the current marked-content span. / 현재 표시 구역에서 쪽에 칠할 수 있는지 확인한다.
     * @return true when no enclosing optional span is hidden / 상위의 모든 선택 구역에서 숨기지 않으면 true
     */
    boolean paintingVisible() {
        return marked.isEmpty() || marked.peek().booleanValue();
    }

    /** Concatenates a bounded transformation onto the current user space. / 현재 사용자 공간에 한도를 확인한 좌표 변환을 이어 붙인다.
     * @param matrix six PDF transformation components / PDF 변환의 성분 여섯 개
     * @param offset source offset / 원본 오프셋
     * @throws PdfException if the combined transform exceeds coordinate limits / 연결한 변환이 좌표 한도를 넘을 때
     */
    private void concatenate(double[] matrix, long offset) throws PdfException {
        AffineTransform next = new AffineTransform(state.transform);
        next.concatenate(new AffineTransform(matrix));
        next.getMatrix(matrix);
        // 연속 변환으로 비유한 좌표가 만들어지기 전에 행렬 성분을 확인한다.
        for (double value : matrix) {
            coordinate(value, offset);
        }
        state.transform.setTransform(next);
    }

    /** Resolves and paints a named image or form XObject. / 이름으로 이미지 또는 Form XObject를 읽어 그린다.
     * @param name XObject resource name / XObject 리소스 이름
     * @param offset source offset / 원본 오프셋
     * @throws IOException on invalid resources, content or nested form references / 리소스·콘텐츠·중첩 폼 참조 오류 시
     */
    private void drawXObject(String name, long offset) throws IOException {
        // 숨긴 외부 객체는 호출자 상태를 바꿀 수 없으므로 스트림을 읽지 않는다.
        if (!paintingVisible()) {
            return;
        }
        PdfObject value = resource("XObject", name);
        if (value == null || value.type != PdfObject.Type.REFERENCE) {
            throw PdfLexer.error("Missing or invalid PDF XObject /" + name, offset);
        }
        PdfFile.Indirect object = file.object(value.reference());
        if (object == null || object.streamOffset < 0) {
            throw PdfLexer.error("Expected PDF XObject stream /" + name, offset);
        }
        Map<String, PdfObject> entries = PdfCatalog.dictionary(object.value, "XObject");
        if (!optional.visible(entries.get("OC"))) {
            return;
        }
        PdfObject subtype = file.resolve(entries.get("Subtype"));
        if (subtype == null || subtype.type != PdfObject.Type.NAME) {
            throw PdfLexer.error("Missing PDF XObject subtype", offset);
        }
        if ("Image".equals(subtype.name())) {
            if (extraction == null) {
                drawImage(object, entries, offset);
            }
            return;
        }
        // 구형 PostScript 객체는 화면에서 생략한다.
        if ("PS".equals(subtype.name())) {
            return;
        }
        if (!"Form".equals(subtype.name())) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF XObject /" + subtype.name());
        }
        drawForm(object, entries, offset);
    }

    /** Reads and paints a source image with its current clipping region and opacity. / 현재 자르기 영역과 불투명도로 원본 이미지를 읽어 그린다.
     * @param stream image XObject stream / 이미지 XObject 스트림
     * @param entries image dictionary / 이미지 사전
     * @param offset caller source position / 호출자 원본 위치
     * @throws IOException on malformed data, invalid masks or size limits / 데이터·마스크 오류 또는 크기 한도 초과 시
     */
    private void drawImage(PdfFile.Indirect stream, Map<String, PdfObject> entries, long offset) throws IOException {
        PdfImage image = PdfImage.readXObject(file, colors, content, stream, false, offset);
        if ((stencil || glyphMask) && !image.stencil) {
            if (glyphMask) {
                throw PdfLexer.error("Coloured image in a shape-only PDF Type 3 glyph", offset);
            }
            throw PdfLexer.error("Coloured image in an uncoloured PDF pattern", offset);
        }
        PdfObject maskValue = entries.get("Mask");
        PdfObject softMaskValue = entries.get("SMask");
        boolean embeddedSoftMask = image.hasEmbeddedSoftMask();
        // 내장 소프트 마스크가 활성화되면 사전의 두 마스크 모두 우선순위에서 밀린다.
        PdfObject softMask = embeddedSoftMask ? null : file.resolve(softMaskValue);
        boolean hasSoftMask = !PdfCatalog.missing(softMask) && !(softMask.type == PdfObject.Type.NAME && "None".equals(softMask.name()));
        PdfObject mask = embeddedSoftMask || hasSoftMask ? null : file.resolve(maskValue);
        if (image.stencil && (!PdfCatalog.missing(mask) || hasSoftMask)) {
            throw PdfLexer.error("PDF stencil cannot have an image mask", offset);
        }
        image.charge(content, stream.streamLength, offset);
        byte[] data = image.readSamples(file, stream, content);
        // Mask의 배열은 원본 샘플을 검사하고, 마스크 스트림은 별도의 격자로 본다.
        if (hasSoftMask) {
            drawSoftMask(stream, image, data, softMaskValue, offset);
        } else if (PdfCatalog.missing(mask) || mask.type == PdfObject.Type.ARRAY) {
            long[] colorKey = PdfCatalog.missing(mask) ? null : image.colorKey(file, mask, offset);
            drawRaster(image, data, colorKey, offset);
        } else {
            drawExplicitMask(stream, image, data, maskValue, offset);
        }
    }

    /** Loads a subsidiary image stream without allowing a cycle back to the primary image. / 주 이미지로 순환할 수 없도록 부속 이미지 스트림을 읽는다.
     * @param parent primary image stream / 주 이미지 스트림
     * @param value mask stream reference / 마스크 스트림 참조
     * @param offset caller source position / 호출자 원본 위치
     * @return validated subsidiary image stream / 검증한 부속 이미지 스트림
     * @throws IOException if the reference or stream type is invalid / 참조 또는 스트림 유형이 잘못되었을 때
     */
    private PdfFile.Indirect maskStream(PdfFile.Indirect parent, PdfObject value, long offset) throws IOException {
        if (value.type != PdfObject.Type.REFERENCE) {
            throw PdfLexer.error("Expected PDF image mask stream reference", offset);
        }
        if (value.reference().number == parent.reference.number) {
            throw PdfLexer.error("Cyclic PDF image mask reference", offset);
        }
        PdfFile.Indirect mask = file.object(value.reference());
        if (mask == null || mask.streamOffset < 0) {
            throw PdfLexer.error("Expected PDF image mask stream", offset);
        }
        Map<String, PdfObject> entries = PdfCatalog.dictionary(mask.value, "image mask");
        PdfObject subtype = file.resolve(entries.get("Subtype"));
        if (subtype == null || subtype.type != PdfObject.Type.NAME || !"Image".equals(subtype.name())) {
            throw PdfLexer.error("PDF image mask subtype must be Image", offset);
        }
        if (!PdfCatalog.missing(entries.get("Mask")) || !PdfCatalog.missing(entries.get("SMask"))) {
            throw PdfLexer.error("Nested PDF image masks are invalid", offset);
        }
        return mask;
    }

    /** Composites a distinct one-bit mask over the base image at their respective resolutions. / 개별 1비트 마스크와 원본 이미지를 각자의 해상도로 합성한다.
     * @param primary base image stream / 원본 이미지 스트림
     * @param layout base sample layout / 원본 샘플 배치
     * @param data decoded base samples / 디코딩한 원본 샘플
     * @param value explicit mask stream reference / 명시 마스크 스트림 참조
     * @param offset caller source position / 호출자 원본 위치
     * @throws IOException if the mask or either raster is invalid / 마스크 또는 이미지가 잘못되었을 때
     */
    private void drawExplicitMask(PdfFile.Indirect primary, PdfImage layout, byte[] data, PdfObject value, long offset) throws IOException {
        PdfFile.Indirect child = maskStream(primary, value, offset);
        PdfImage mask = PdfImage.readXObject(file, colors, content, child, false, offset);
        if (!mask.stencil) {
            throw PdfLexer.error("Explicit PDF image mask must be a stencil", offset);
        }
        mask.charge(content, child.streamLength, offset);
        byte[] maskData = mask.readSamples(file, child, content);
        BufferedImage alpha = mask.raster(maskData, Color.BLACK, null, offset);
        drawMaskedRaster(layout, data, null, alpha, mask.interpolate, false, offset);
    }

    /** Reads an independent opacity image and recovers colours preblended against its matte. / 독립 불투명도 이미지와 배경색으로 사전 합성한 색을 복원한다.
     * @param primary base image stream / 원본 이미지 스트림
     * @param layout base sample layout / 원본 샘플 배치
     * @param data decoded base samples / 디코딩한 원본 샘플
     * @param value soft-mask image reference / 소프트 마스크 이미지 참조
     * @param offset caller source position / 호출자 원본 위치
     * @throws IOException if the opacity or base raster is invalid / 불투명도 이미지 또는 원본 이미지가 잘못되었을 때
     */
    private void drawSoftMask(PdfFile.Indirect primary, PdfImage layout, byte[] data, PdfObject value, long offset) throws IOException {
        PdfFile.Indirect child = maskStream(primary, value, offset);
        Map<String, PdfObject> entries = child.value.entries();
        PdfImage mask = PdfImage.readXObject(file, colors, content, child, true, offset);
        mask.charge(content, child.streamLength, offset);
        byte[] maskData = mask.readSamples(file, child, content);
        PdfImage.Matte matte = layout.matte(file, entries.get("Matte"), mask, maskData, offset);
        BufferedImage alpha = mask.softAlpha(maskData, offset);
        drawMaskedRaster(layout, data, matte, alpha, mask.interpolate, true, offset);
    }

    /** Paints one coloured image through a supplied alpha raster and releases that raster. / 제공한 알파 이미지로 색 이미지를 칠하고 알파 이미지를 해제한다.
     * @param layout source sample layout / 원본 샘플 배치
     * @param data decoded base samples / 디코딩한 원본 샘플
     * @param matte optional prior blend information / 선택 사전 합성 정보
     * @param alpha mask raster owned by this call / 이 호출이 소유하는 마스크 이미지
     * @param maskInterpolate whether to interpolate the mask samples / 마스크 샘플을 보간할지 여부
     * @param soft whether the separate raster is an alpha mask rather than an explicit shape mask / 개별 래스터가 명시 모양 마스크 대신 알파 마스크인지 여부
     * @param offset caller source position / 호출자 원본 위치
     * @throws IOException if either raster cannot be painted / 어느 한 이미지라도 그릴 수 없을 때
     */
    private void drawMaskedRaster(PdfImage layout, byte[] data, PdfImage.Matte matte, BufferedImage alpha, boolean maskInterpolate,
            boolean soft, long offset) throws IOException {
        try {
            paintImage(layout, data, null, matte, alpha, maskInterpolate, soft, imagePlacement(layout), offset);
        } finally {
            alpha.flush();
        }
    }

    /** Consumes one inline image using the active colour resources and drawing state. / 현재 색 리소스와 그리기 상태로 인라인 이미지 하나를 처리한다.
     * @param inline inline image parser and dictionary / 인라인 이미지 해석기와 사전
     * @param offset source position of BI / BI의 원본 위치
     * @throws IOException if the inline data cannot be decoded / 인라인 데이터를 해석할 수 없을 때
     */
    public void inlineImage(PdfInlineImage inline, long offset) throws IOException {
        if (pendingGlyph != null) {
            throw PdfLexer.error("Expected PDF Type 3 d0 or d1 before an inline image", offset);
        }
        PdfImage image = new PdfImage(file, colors, inline.entries, offset);
        byte[] bytes = inline.samples(image, content, offset);
        // 숨긴 콘텐츠의 바이트 경계는 읽되 실제 그리기에는 포함하지 않는다.
        if (extraction == null && paintingVisible()) {
            if (glyphMask && !image.stencil) {
                throw PdfLexer.error("Coloured inline image in a shape-only PDF Type 3 glyph", offset);
            }
            if (stencil && !image.stencil) {
                throw PdfLexer.error("Coloured image in an uncoloured PDF pattern", offset);
            }
            drawRaster(image, bytes, null, offset);
        }
    }

    /** Places an image's top-to-bottom rows inside the PDF unit square and then applies the CTM. / 이미지의 위에서 아래로 가는 행을 PDF 단위 사각형에 놓고 CTM을 적용한다.
     * @param layout source dimensions and sample layout / 원본 치수와 샘플 배치
     * @param bytes decoded raster bytes / 디코딩한 이미지 바이트
     * @param colorKey optional ranges of samples to make transparent / 투명하게 처리할 선택 샘플 범위
     * @param offset caller source position / 호출자 원본 위치
     * @throws IOException on an invalid source raster or cancellation / 원본 이미지 오류 또는 중단 시
     */
    private void drawRaster(PdfImage layout, byte[] bytes, long[] colorKey, long offset) throws IOException {
        AffineTransform placement = imagePlacement(layout);
        // 패턴 스텐실은 마크 영역으로 자르고 원래 패턴 좌표에서 그린다.
        if (layout.stencil && state.fillPattern != null) {
            Shape clip = placement.createTransformedShape(layout.stencilClip(bytes, offset));
            paintPattern(state.fillPattern, clip, state.fillAlpha, offset);
            return;
        }
        paintImage(layout, bytes, colorKey, null, null, false, layout.hasEmbeddedSoftMask(), placement, offset);
    }

    /** Places image samples with a top-left origin in the PDF unit square. / 왼쪽 위를 원점으로 하는 이미지 샘플을 PDF 단위 사각형에 놓는다.
     * @param layout source image dimensions / 원본 이미지 치수
     * @return image-to-page transform / 이미지에서 쪽으로의 변환
     */
    private AffineTransform imagePlacement(PdfImage layout) {
        AffineTransform placement = new AffineTransform(state.transform);
        placement.translate(0, 1);
        placement.scale(1.0 / layout.width, -1.0 / layout.height);
        return placement;
    }

    /** Paints a complete image mark and retains its native channels when the parent tracks process blending. / 완전한 이미지 표시를 그리며 상위가 프로세스 혼합을 추적하면 원래 채널을 보존한다.
     * @param layout image sample layout / 이미지 샘플 배치
     * @param bytes decoded image samples / 디코딩한 이미지 샘플
     * @param colorKey optional transparent sample ranges / 선택 투명 샘플 범위
     * @param matte optional correction for samples already blended to a background / 원래 배경에 합성한 샘플의 선택 보정
     * @param alpha optional separate image mask / 선택 개별 이미지 마스크
     * @param maskInterpolate whether to interpolate the separate mask / 개별 마스크를 보간할지 여부
     * @param soft whether the image supplies an embedded or separate opacity mask / 이미지가 내장 또는 개별 불투명도 마스크를 제공하는지 여부
     * @param placement image-to-page placement / 이미지에서 쪽으로의 배치
     * @param offset caller source position / 호출자 원본 위치
     * @throws IOException on paint, sample or budget failure / 그리기·샘플·한도 오류 시
     */
    private void paintImage(PdfImage layout, byte[] bytes, long[] colorKey, PdfImage.Matte matte, BufferedImage alpha,
            boolean maskInterpolate, boolean soft, AffineTransform placement, long offset) throws IOException {
        // 이미지가 직접 제공한 마스크는 현재 그래픽 상태의 마스크보다 우선한다.
        PdfSoftMask inherited = alpha != null || colorKey != null || soft ? null : state.softMask;
        Mark mark = layout.stencil ? solidMark(false, unitBox(), offset) : mark(Color.BLACK, state.fillAlpha, unitBox(), inherited, offset);
        if (mark == null) {
            return;
        }
        try {
            PdfColorSpace space = layout.processSpace();
            int plane = mark.primaryPlane(space);
            paintImagePlane(mark.graphics, layout, bytes, colorKey, matte, alpha, maskInterpolate, placement, plane, offset);
            // 네 번째 성분은 별도 평면에서 같은 변환·보간·클립의 영향을 받는다.
            if (plane == PdfProcessPaint.PRIMARY && space.components == 4) {
                content.chargeImage((long) layout.width * layout.height * space.components, offset);
                Graphics2D black = mark.captured.openBlackPlane(offset);
                try {
                    paintImagePlane(black, layout, bytes, colorKey, matte, alpha, maskInterpolate, placement, PdfProcessPaint.BLACK, offset);
                } finally {
                    black.dispose();
                }
            }
            // 불투명도로 해석한 소프트 알파는 녹아웃에 필요한 이미지 자체 모양을 지우지 않는다.
            if (soft && !state.alphaIsShape && layer != null && layer.tracksShape()) {
                content.chargeImage((long) layout.width * layout.height * layout.components(), offset);
                Graphics2D shape = mark.captured.openShapePlane(offset);
                try {
                    paintImagePlane(shape, layout, bytes, colorKey, null, null, false, placement, PdfProcessPaint.SHAPE, offset);
                } finally {
                    shape.dispose();
                }
            }
            mark.finish();
        } finally {
            mark.dispose();
        }
    }

    /** Samples, places and releases one image plane. / 한 이미지 평면을 샘플링·배치하고 해제한다.
     * @param target paint plane canvas / 그리기 평면 캔버스
     * @param layout image sample layout / 이미지 샘플 배치
     * @param bytes decoded image samples / 디코딩한 이미지 샘플
     * @param colorKey optional transparent sample ranges / 선택 투명 샘플 범위
     * @param matte optional correction for preblended samples / 사전 합성 샘플에 대한 선택 보정
     * @param alpha optional separate image mask / 선택 개별 이미지 마스크
     * @param maskInterpolate whether to interpolate the separate mask / 개별 마스크를 보간할지 여부
     * @param placement image-to-page placement for an unmasked source / 별도 마스크가 없는 원본의 이미지에서 쪽으로의 배치
     * @param plane display, primary, black or intrinsic shape plane / 표시·기본·검정 또는 고유 모양 평면
     * @param offset caller source position / 호출자 원본 위치
     * @throws IOException on paint or sample failure / 그리기 또는 샘플 오류 시
     */
    private void paintImagePlane(Graphics2D target, PdfImage layout, byte[] bytes, long[] colorKey, PdfImage.Matte matte, BufferedImage alpha,
            boolean maskInterpolate, AffineTransform placement, int plane, long offset) throws IOException {
        BufferedImage raster = layout.raster(bytes, state.fill, colorKey, matte, plane, offset);
        try {
            if (alpha == null) {
                target.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        layout.interpolate ? RenderingHints.VALUE_INTERPOLATION_BILINEAR : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                target.drawImage(raster, placement, null);
            } else {
                // 타일 마스크가 장치 변환을 바꾸더라도 다른 평면의 기준 좌표를 유지한다.
                Graphics2D masked = (Graphics2D) target.create();
                try {
                    PdfMaskedImage.paint(masked, state.transform, raster, layout.interpolate, alpha, maskInterpolate, content, offset);
                } finally {
                    masked.dispose();
                }
            }
        } finally {
            raster.flush();
        }
    }

    /** Shapes an image's unit-square bounds in initial page space. / 이미지의 단위 사각형 경계를 초기 쪽 공간 도형으로 변환한다.
     * @return current image geometry / 현재 이미지 영역
     */
    private Shape unitBox() {
        return state.transform.createTransformedShape(new Rectangle2D.Double(0, 0, 1, 1));
    }

    /** Fits an annotation form into its rectangle and composites it above the page. / 주석 폼을 사각형에 맞춰 쪽 위에 합성한다.
     * @param appearance normal appearance stream / 보통 외형 스트림
     * @param rectangle annotation rectangle in initial page space / 초기 쪽 공간의 주석 사각형
     * @param placement optional fixed-orientation and zoom adjustment / 선택 고정 방향 및 확대 보정
     * @throws IOException on invalid appearance geometry or drawing failure / 외형 영역 오류나 그리기 실패 시
     */
    void paintAnnotation(PdfFile.Indirect appearance, Rectangle2D rectangle, AffineTransform placement) throws IOException {
        long offset = appearance.streamOffset;
        Map<String, PdfObject> entries = PdfCatalog.dictionary(appearance.value, "annotation appearance");
        PdfObject subtype = file.resolve(entries.get("Subtype"));
        if (!PdfCatalog.missing(subtype) && (subtype.type != PdfObject.Type.NAME || !"Form".equals(subtype.name()))) {
            throw PdfLexer.error("Expected PDF annotation Form appearance", offset);
        }
        Rectangle2D box = PdfAnnotations.rectangle(file, file.resolve(entries.get("BBox")), "annotation BBox");
        PdfObject matrix = file.resolve(entries.get("Matrix"));
        if (!PdfCatalog.missing(matrix)) {
            box = new AffineTransform(formNumbers(matrix, "Matrix", 6, offset)).createTransformedShape(box).getBounds2D();
        }
        if (rectangle.isEmpty() || box.isEmpty()) {
            return;
        }
        // 쪽 그리기에서 바뀐 상태를 상속하지 않고 보정한 Rect에 외형의 BBox를 맞춘다.
        PdfGraphics context = new PdfGraphics(this, canvas, surface, layer, resources, initialState, 1, false);
        double[] transform = new double[6];
        placement.getMatrix(transform);
        context.concatenate(transform, offset);
        context.clipToBox(rectangle.getX(), rectangle.getY(), rectangle.getWidth(), rectangle.getHeight(), offset);
        AffineTransform fit = AffineTransform.getTranslateInstance(rectangle.getX(), rectangle.getY());
        fit.scale(rectangle.getWidth() / box.getWidth(), rectangle.getHeight() / box.getHeight());
        fit.translate(-box.getX(), -box.getY());
        fit.getMatrix(transform);
        context.concatenate(transform, offset);
        PdfGraphics prepared = context.prepareForm(entries, offset);
        PdfTransparencyGroup group = PdfTransparencyGroup.read(file, entries.get("Group"), offset);
        context.drawGroupForm(appearance, prepared, group == null ? PdfTransparencyGroup.ANNOTATION_DEFAULT : group, offset);
    }

    /** Paints a form using its own transform, clipping area and resource namespace. / 폼의 좌표 변환, 자르기 영역, 리소스 이름 범위를 사용해 그린다.
     * @param form source form stream / 원본 폼 스트림
     * @param entries form stream dictionary / 폼 스트림 사전
     * @param offset caller source offset / 호출자 원본 오프셋
     * @throws IOException on invalid form geometry, resources or content / 폼 영역·리소스·콘텐츠 오류 시
     */
    private void drawForm(PdfFile.Indirect form, Map<String, PdfObject> entries, long offset) throws IOException {
        PdfGraphics child = prepareForm(entries, offset);
        if (extraction != null) {
            child.runForm(form);
            return;
        }
        PdfTransparencyGroup group = PdfTransparencyGroup.read(file, entries.get("Group"), offset);
        // 투명도 폼은 적합한 초기 배경에서 렌더링한 결과를 호출자 그래픽 상태로 한 번 합성한다.
        if (group != null) {
            drawGroupForm(form, child, group, offset);
        } else {
            child.runForm(form);
        }
    }

    /** Prepares form resources, transform and bounding clip in this interpreter's context. / 이 해석기 문맥에서 폼 리소스·변환·경계 클립을 준비한다.
     * @param entries form dictionary / 폼 사전
     * @param offset drawing source position / 그리기 원본 위치
     * @return prepared form interpreter / 준비한 폼 해석기
     * @throws IOException on invalid form metadata or resources / 폼 메타데이터 또는 리소스 오류 시
     */
    private PdfGraphics prepareForm(Map<String, PdfObject> entries, long offset) throws IOException {
        PdfObject type = file.resolve(entries.get("FormType"));
        if (!PdfCatalog.missing(type) && (type.type != PdfObject.Type.INTEGER || type.integerValue() != 1)) {
            throw PdfLexer.error("Invalid PDF XObject FormType", offset);
        }
        PdfObject ownResources = file.resolve(entries.get("Resources"));
        if (!PdfCatalog.missing(ownResources)) {
            PdfCatalog.dictionary(ownResources, "form Resources");
        }
        PdfGraphics child = new PdfGraphics(this, canvas, surface, layer, ownResources, state, opacity, stencil);
        PdfObject matrix = file.resolve(entries.get("Matrix"));
        if (!PdfCatalog.missing(matrix)) {
            child.concatenate(formNumbers(matrix, "Matrix", 6, offset), offset);
        }
        double[] box = formNumbers(file.resolve(entries.get("BBox")), "BBox", 4, offset);
        child.clipToBox(box[0], box[1], box[2] - box[0], box[3] - box[1], offset);
        return child;
    }

    /** Renders a form with a prepared initial state and checks its local content boundaries. / 준비한 초기 상태로 폼을 렌더링하고 지역 콘텐츠 경계를 확인한다.
     * @param form prepared Form XObject stream / 준비한 Form XObject 스트림
     * @throws IOException on invalid or cyclic form content / 형식이 잘못되었거나 순환한 폼 콘텐츠 시
     */
    private void runForm(PdfFile.Indirect form) throws IOException {
        captureInitialState();
        content.form(form, this);
        finish();
    }

    /** Paints a form layer with reset internal and preserved external transparency. / 폼 계층의 내부 투명도를 초기화하고 외부 투명도를 보존해 그린다.
     * @param form prepared Form XObject stream / 준비한 Form XObject 스트림
     * @param prepared form interpreter with applied transform and BBox / 변환과 BBox를 적용한 폼 해석기
     * @param group transparency attributes / 투명도 속성
     * @param offset drawing source position / 그리기 원본 위치
     * @throws IOException on invalid or excessive group rendering / 그룹 렌더링 오류 또는 한도 초과 시
     */
    private void drawGroupForm(PdfFile.Indirect form, PdfGraphics prepared, PdfTransparencyGroup group, long offset)
            throws IOException {
        PdfColorSpace space = group.space(prepared.colors, false, offset);
        if (!shouldPaint(state.fillAlpha)) {
            return;
        }
        PdfTransparencyGroup.Layer childLayer = PdfTransparencyGroup.open(canvas, prepared.state.clip, surface, layer,
                group.isolated, group.knockout, space, content, offset);
        if (childLayer == null) {
            return;
        }
        try {
            PdfGraphics child = new PdfGraphics(prepared, childLayer.canvas, childLayer.image, childLayer,
                    prepared.resources, prepared.state, 1, stencil);
            child.resetTransparency();
            child.runForm(form);
            paintCaptured(childLayer, opacity * state.fillAlpha, state.softMask, offset);
        } finally {
            childLayer.dispose();
        }
    }

    /** Reads a numeric array from the form dictionary, resolving indirect elements. / 폼 사전의 숫자 배열에서 간접 원소를 해석한다.
     * @param value resolved array / 해석한 배열
     * @param key expected form dictionary key / 폼 사전의 대상 키
     * @param size required element count / 필수 원소 개수
     * @param offset caller source offset / 호출자 원본 오프셋
     * @return numeric values / 숫자 값
     * @throws IOException on malformed or unresolved elements / 잘못되거나 해석하지 못한 원소 시
     */
    private double[] formNumbers(PdfObject value, String key, int size, long offset) throws IOException {
        if (value == null || value.type != PdfObject.Type.ARRAY || value.items().size() != size) {
            throw PdfLexer.error("Invalid PDF Form XObject " + key, offset);
        }
        double[] components = new double[size];
        // 폼 사전 값은 콘텐츠 연산자와 달리 간접 원소 참조를 따를 수 있다.
        for (int i = 0; i < size; i++) {
            components[i] = number(file.resolve(value.items().get(i)), offset);
        }
        return components;
    }

    /** Adds a path segment with its coordinates transformed immediately. / 즉시 변환한 좌표로 경로에 선분을 추가한다.
     * @param command path construction command / 경로 구성 명령
     * @param operands supplied arguments / 제공한 인수
     * @param offset stream offset / 스트림 오프셋
     * @throws PdfException on invalid geometry or excessive segments / 잘못된 영역 또는 선분 한도 초과 시
     */
    private void pathCommand(Command command, List<PdfObject> operands, long offset) throws PdfException {
        chargeSegments(command == Command.RECTANGLE ? 5 : 1, offset);
        Point2D a;
        Point2D b;
        Point2D c;
        double[] values;
        switch (command) {
            case MOVE:
                values = numbers(operands, 2, offset);
                a = point(values[0], values[1], offset);
                path.moveTo(a.getX(), a.getY());
                break;
            case LINE:
                values = numbers(operands, 2, offset);
                requireCurrentPoint(offset);
                a = point(values[0], values[1], offset);
                path.lineTo(a.getX(), a.getY());
                break;
            case CURVE:
                values = numbers(operands, 6, offset);
                requireCurrentPoint(offset);
                a = point(values[0], values[1], offset);
                b = point(values[2], values[3], offset);
                c = point(values[4], values[5], offset);
                curve(a, b, c);
                break;
            case CURVE_FROM_POINT:
                values = numbers(operands, 4, offset);
                a = requireCurrentPoint(offset);
                b = point(values[0], values[1], offset);
                c = point(values[2], values[3], offset);
                curve(a, b, c);
                break;
            case CURVE_TO_POINT:
                values = numbers(operands, 4, offset);
                requireCurrentPoint(offset);
                a = point(values[0], values[1], offset);
                c = point(values[2], values[3], offset);
                curve(a, c, c);
                break;
            case CLOSE:
                require(operands, 0, offset);
                requireCurrentPoint(offset);
                path.closePath();
                break;
            case RECTANGLE:
                values = numbers(operands, 4, offset);
                rectangle(values[0], values[1], values[2], values[3], offset);
                break;
            default:
                break;
        }
    }

    /** Adds a cubic curve from page-space control and end points. / 쪽 공간의 제어점과 끝점으로 3차 곡선을 추가한다.
     * @param first first control point / 첫 제어점
     * @param second second control point / 둘째 제어점
     * @param end curve endpoint / 곡선 끝점
     */
    private void curve(Point2D first, Point2D second, Point2D end) {
        path.curveTo(first.getX(), first.getY(), second.getX(), second.getY(), end.getX(), end.getY());
    }

    /** Appends a rectangle, preserving the winding direction of signed extents. / 부호 있는 크기의 감기 방향을 보존하며 사각형을 추가한다.
     * @param x first corner x coordinate / 첫 모서리의 x 좌표
     * @param y first corner y coordinate / 첫 모서리의 y 좌표
     * @param width signed width / 부호 있는 폭
     * @param height signed height / 부호 있는 높이
     * @param offset source offset / 원본 오프셋
     * @throws PdfException if a transformed corner is too far away / 변환한 모서리가 좌표 한도를 넘을 때
     */
    private void rectangle(double x, double y, double width, double height, long offset) throws PdfException {
        Point2D a = point(x, y, offset);
        Point2D b = point(x + width, y, offset);
        Point2D c = point(x + width, y + height, offset);
        Point2D d = point(x, y + height, offset);
        path.moveTo(a.getX(), a.getY());
        path.lineTo(b.getX(), b.getY());
        path.lineTo(c.getX(), c.getY());
        path.lineTo(d.getX(), d.getY());
        path.closePath();
    }

    /** Transforms one user-space point into bounded initial page coordinates. / 사용자 공간의 점을 제한한 초기 쪽 좌표로 변환한다.
     * @param x user-space x coordinate / 사용자 공간 x 좌표
     * @param y user-space y coordinate / 사용자 공간 y 좌표
     * @param offset source offset / 원본 오프셋
     * @return transformed point / 변환한 점
     * @throws PdfException on excessive or nonfinite coordinates / 좌표가 한도를 넘거나 유한하지 않을 때
     */
    private Point2D point(double x, double y, long offset) throws PdfException {
        Point2D point = new Point2D.Double(x, y);
        state.transform.transform(point, point);
        coordinate(point.getX(), offset);
        coordinate(point.getY(), offset);
        return point;
    }

    /** Checks a coordinate or transform factor before it is used for drawing. / 좌표 또는 변환 계수를 그리기에 사용하기 전에 확인한다.
     * @param value candidate coordinate / 후보 좌표
     * @param offset source offset / 원본 오프셋
     * @throws PdfException on excessive or nonfinite coordinates / 좌표가 한도를 넘거나 유한하지 않을 때
     */
    private static void coordinate(double value, long offset) throws PdfException {
        if (!(value >= -MAX_COORDINATE && value <= MAX_COORDINATE)) {
            throw PdfLexer.limit("PDF graphics coordinate exceeds its limit", offset);
        }
    }

    /** Gets the last path point for a line or curve. / 직선이나 곡선에 사용할 경로의 마지막 점을 얻는다.
     * @param offset source offset / 원본 오프셋
     * @return path point / 경로의 현재 점
     * @throws PdfException if the path is not initialized / 경로가 시작되지 않았을 때
     */
    private Point2D requireCurrentPoint(long offset) throws PdfException {
        Point2D point = path.getCurrentPoint();
        if (point == null) {
            throw PdfLexer.error("PDF path has no current point", offset);
        }
        return point;
    }

    /** Accounts for the next path segments prior to allocation. / 할당하기 전에 다음 경로 선분 수를 계산한다.
     * @param count segments to add / 추가할 선분 수
     * @param offset source offset / 원본 오프셋
     * @throws PdfException if the path becomes too complex / 경로가 한도를 넘을 때
     */
    private void chargeSegments(int count, long offset) throws PdfException {
        if (count > MAX_PATH_SEGMENTS - segments) {
            throw PdfLexer.limit("PDF path has too many segments", offset);
        }
        segments += count;
    }

    /** Paints and consumes the current path, including any subsequent clip update. / 현재 경로를 그려 소비하고 이어서 자르기 상태를 갱신한다.
     * @param command painting operator / 그리기 연산자
     * @param offset source offset / 원본 오프셋
     * @throws IOException if painting fails or clipping exceeds its budget / 그리기 실패 또는 자르기 예산 초과 시
     */
    private void endPath(Command command, long offset) throws IOException {
        boolean even = command == Command.EVEN_FILL || command == Command.EVEN_FILL_STROKE || command == Command.CLOSE_EVEN_FILL_STROKE;
        boolean stroke = command == Command.STROKE || command == Command.CLOSE_STROKE || command == Command.FILL_STROKE
                || command == Command.EVEN_FILL_STROKE || command == Command.CLOSE_FILL_STROKE || command == Command.CLOSE_EVEN_FILL_STROKE;
        boolean fill = command != Command.END_PATH && command != Command.STROKE && command != Command.CLOSE_STROKE;
        if (segments > 0) {
            if (command == Command.CLOSE_STROKE || command == Command.CLOSE_FILL_STROKE || command == Command.CLOSE_EVEN_FILL_STROKE) {
                path.closePath();
            }
            path.setWindingRule(even ? Path2D.WIND_EVEN_ODD : Path2D.WIND_NON_ZERO);
            if (paintingVisible()) {
                paintOutline(path, fill, stroke, offset);
            }
        }
        if (pendingClip >= 0) {
            // W 또는 W*는 현재 경로 그리기가 끝난 다음의 객체부터 적용한다.
            path.setWindingRule(pendingClip);
            if (segments > MAX_CLIP_SEGMENTS) {
                throw PdfLexer.limit("PDF clipping path has too many segments", offset);
            }
            intersectClip(path, offset);
        }
        path.reset();
        segments = 0;
        pendingClip = -1;
    }

    /** Intersects the active clip with a completed path or text object. / 활성 자르기 영역을 완성한 경로 또는 텍스트 객체와 교차한다.
     * @param source outline in initial page coordinates / 초기 쪽 좌표의 외곽선
     * @param offset operator position / 연산자 위치
     * @throws PdfException if the intersection exceeds the geometry budget / 교집합이 영역 한도를 넘을 때
     */
    void intersectClip(Shape source, long offset) throws PdfException {
        Area clip = new Area(source);
        if (state.clip != null) {
            clip.intersect(new Area(state.clip));
        }
        clipSegments(clip, 0, offset);
        state.clip = clip;
    }

    /** Paints an outline using the selected path rendering operations. / 선택한 경로 그리기 연산으로 외곽선을 표시한다.
     * @param source outline in initial page coordinates / 초기 쪽 좌표의 외곽선
     * @param fill whether the interior is painted / 내부를 그릴지 여부
     * @param stroke whether the boundary is painted / 경계를 그릴지 여부
     * @param offset operator source position / 연산자 원본 위치
     * @throws IOException on a rendering failure or work limit / 렌더링 실패 또는 작업 한도 초과 시
     */
    private void paintOutline(Shape source, boolean fill, boolean stroke, long offset) throws IOException {
        if (fill && stroke && needsCompoundPath()) {
            paintCompoundPath(source, offset);
        } else {
            paintPath(source, fill, stroke, null, offset);
        }
    }

    /** Checks whether the combined paint operation needs independent coverage. / 채우기·획 결합 연산에 독립 피복도가 필요한지 확인한다.
     * @return whether both marks must be evaluated as one source / 두 표시를 원본 하나로 평가해야 하는지 여부
     */
    private boolean needsCompoundPath() {
        boolean hasFill = state.fill != null || state.fillPattern != null;
        boolean hasStroke = state.stroke != null || state.strokePattern != null;
        return hasFill && hasStroke && (state.fillPattern != null || state.strokePattern != null
                || opacity != 1 || state.fillAlpha != 1 || state.strokeAlpha != 1 || state.blend != PdfBlendMode.NORMAL
                || state.softMask != null || layer != null && layer.tracksShape());
    }

    /** Paints fill and stroke as one source with priority for the stroking geometry. / 채우기와 획을 원본 하나로 그리며 획 영역을 우선한다.
     * @param source outline in initial page coordinates / 초기 쪽 좌표의 외곽선
     * @param offset operator source position / 연산자 원본 위치
     * @throws IOException on a path complexity or rendering limit / 경로 복잡도 또는 렌더링 한도 초과 시
     */
    private void paintCompoundPath(Shape source, long offset) throws IOException {
        Shape outline = strokeOutline(source, offset);
        if (outline == null || outline.getBounds2D().isEmpty()) {
            paintPath(source, true, false, null, offset);
            return;
        }
        Rectangle2D bounds = source.getBounds2D().createUnion(outline.getBounds2D());
        Graphics2D target = (Graphics2D) canvas.create();
        try {
            if (state.clip != null) {
                target.clip(state.clip);
            }
            // 채우기와 획은 각각 배경에 혼합하고, 겹친 부분에서는 획의 모양이 채우기를 대체한다.
            PdfTransparencyGroup.Layer object = PdfTransparencyGroup.open(target, bounds, surface, layer, false, true, null, content, offset);
            if (object != null) {
                try {
                    PdfGraphics child = new PdfGraphics(this, object.canvas, object.image, object, resources, state, opacity, stencil);
                    child.paintPath(source, true, true, outline, offset);
                    object.paint(canvas, layer, PdfBlendMode.NORMAL, 1, false, null, offset);
                } finally {
                    object.dispose();
                }
            }
        } finally {
            target.dispose();
        }
    }

    /** Paints the selected portions of an outline in their source order. / 외곽선의 선택한 부분을 원본 순서대로 그린다.
     * @param source outline in initial page coordinates / 초기 쪽 좌표의 외곽선
     * @param fill whether the interior is painted / 내부를 그릴지 여부
     * @param stroke whether the boundary is painted / 경계를 그릴지 여부
     * @param outline optional prepared stroking geometry / 선택 준비 획 영역
     * @param offset operator source position / 연산자 원본 위치
     * @throws IOException on a rendering error or work limit / 렌더링 오류 또는 작업 한도 초과 시
     */
    private void paintPath(Shape source, boolean fill, boolean stroke, Shape outline, long offset) throws IOException {
        if (fill) {
            fillShape(source, offset);
        }
        if (stroke && shouldPaint(state.strokeAlpha)) {
            if (state.strokePattern != null) {
                Shape shape = outline == null ? strokeOutline(source, offset) : outline;
                if (shape != null) {
                    paintPattern(state.strokePattern, shape, state.strokeAlpha, offset);
                }
            } else if (state.stroke != null) {
                stroke(source, offset);
            }
        }
    }

    /** Fills a path or glyph under the active colour, pattern and transparency. / 활성 색·패턴·투명도를 적용해 경로 또는 글리프를 채운다.
     * @param shape outline in initial page coordinates / 초기 쪽 좌표의 외곽선
     * @param offset source operator position / 원본 연산자 위치
     * @throws IOException on rendering failure or work limit / 렌더링 실패 또는 작업 한도 초과 시
     */
    private void fillShape(Shape shape, long offset) throws IOException {
        if (!shouldPaint(state.fillAlpha)) {
            return;
        }
        if (state.fillPattern != null) {
            paintPattern(state.fillPattern, shape, state.fillAlpha, offset);
        } else if (state.fill != null) {
            Mark mark = solidMark(false, shape, offset);
            if (mark != null) {
                try {
                    PdfSafeFill.fill(mark.graphics, mark.image(), shape);
                    mark.finish();
                } finally {
                    mark.dispose();
                }
            }
        }
    }

    /** Builds the shape of a PDF stroke for pattern or compound painting. / 패턴 또는 결합 그리기에 쓰는 PDF 획의 도형을 만든다.
     * @param source outline in initial page coordinates / 초기 쪽 좌표의 외곽선
     * @param offset source offset / 원본 오프셋
     * @return page-space outline or null if its transform is singular / 쪽 공간 외곽선 또는 변환이 특이하면 null
     * @throws PdfException if the dash expansion exceeds its budget / 점선 확장량이 예산을 넘을 때
     */
    private Shape strokeOutline(Shape source, long offset) throws PdfException {
        try {
            if (state.width == 0) {
                AffineTransform pixels = canvas.getTransform();
                Shape pixelPath = pixels.createTransformedShape(source);
                AffineTransform userToPixels = new AffineTransform(pixels);
                userToPixels.concatenate(state.transform);
                double scale = Math.sqrt(Math.abs(userToPixels.getDeterminant()));
                BasicStroke hairline = hairline(scale, offset);
                checkDashes(pixelPath, hairline.getDashArray(), offset);
                return pixels.createInverse().createTransformedShape(SafeStroke.outline(hairline, pixelPath));
            }
            Shape userPath = state.transform.createInverse().createTransformedShape(source);
            checkDashes(userPath, offset);
            return state.transform.createTransformedShape(SafeStroke.outline(state.line(), userPath));
        } catch (NoninvertibleTransformException e) {
            return null;
        }
    }

    /** Creates a one-pixel stroke, scaling dashes by the user transform's geometric mean. / 사용자 변환의 기하 평균만큼 점선을 조정한 1화소 획을 만든다.
     * @param scale effective user-unit scale in output pixels / 출력 화소 단위의 실질 사용자 단위 배율
     * @param offset source offset / 원본 오프셋
     * @return stroke in device coordinates / 장치 좌표의 획
     * @throws PdfException if a nonzero dash becomes smaller than the device stroke can represent / 장치 획이 나타낼 수 없을 만큼 점선이 작을 때
     */
    private BasicStroke hairline(double scale, long offset) throws PdfException {
        float[] dash = null;
        float phase = 0;
        if (state.dash != null && scale >= 1.0E-9 && scale <= 1.0E9) {
            dash = state.dash.clone();
            boolean nonzero = false;
            // 점선 배열을 복사한 뒤 장치 좌표의 길이와 위상으로 변환한다.
            for (int i = 0; i < dash.length; i++) {
                dash[i] = (float) (dash[i] * scale);
                nonzero |= dash[i] > 0;
            }
            if (!nonzero) {
                throw PdfLexer.limit("PDF hairline dash is too small in device space", offset);
            }
            phase = (float) (state.dashPhase * scale);
        }
        return new BasicStroke(1, state.cap, state.join, state.miter, dash, phase);
    }

    /** Applies a tiling pattern to a shape in initial page space. / 초기 쪽 공간의 도형에 타일 패턴을 적용한다.
     * @param selection pattern bound to the source context / 원본 문맥에 연결한 패턴
     * @param shape shape to paint / 칠할 도형
     * @param alpha currently selected opacity / 현재 불투명도
     * @param offset source offset / 원본 오프셋
     * @throws IOException if pattern rendering fails / 패턴 그리기에 실패했을 때
     */
    private void paintPattern(PdfPattern.Selection selection, Shape shape, float alpha, long offset) throws IOException {
        if (!shouldPaint(alpha)) {
            return;
        }
        Graphics2D target = (Graphics2D) canvas.create();
        try {
            if (state.clip != null) {
                target.clip(state.clip);
            }
            target.clip(shape);
            // 배경 독립이 확인된 타일은 고립 계층에서 같은 색과 알파를 만든다.
            boolean tiling = selection.pattern instanceof PdfPattern;
            boolean isolated = tiling && ((PdfPattern) selection.pattern).normalOnly;
            PdfTransparencyGroup.Layer pattern = PdfTransparencyGroup.open(target, target.getClip(), surface, layer,
                    isolated, !tiling, null, content, offset);
            if (pattern != null) {
                try {
                    PdfGraphics scope = new PdfGraphics(this, pattern.canvas, pattern.image, pattern, resources, selection.initial, 1, stencil);
                    scope.glyphMask = false;
                    scope.state.clip = null;
                    scope.resetTransparency();
                    selection.pattern.paint(scope, content, pattern.canvas, selection, offset);
                    paintCaptured(pattern, opacity * alpha, state.softMask, offset);
                } finally {
                    pattern.dispose();
                }
            }
        } finally {
            target.dispose();
        }
    }

    /** Interprets one pattern cell with independent CTM, graphics state and resources. / 독립 CTM·그래픽 상태·리소스로 패턴 셀 하나를 해석한다.
     * @param target page-space canvas clipped to the painting geometry / 그리기 영역에 맞춰 자른 쪽 공간 대상
     * @param pattern tiling pattern resource that owns this cell / 이 셀을 소유한 타일 패턴 리소스
     * @param selection pattern and its initial state / 패턴과 초기 상태
     * @param cell transform from cell space into initial page space / 셀 공간에서 초기 쪽 공간으로의 변환
     * @param texture optional separate image for repeating a cell / 셀 반복용 별도의 선택 이미지
     * @param offset caller source offset / 호출자 원본 오프셋
     * @throws IOException if the pattern content or geometry is invalid / 패턴 콘텐츠 또는 영역이 잘못되었을 때
     */
    void paintPatternCell(Graphics2D target, PdfPattern pattern, PdfPattern.Selection selection, AffineTransform cell,
            BufferedImage texture, long offset) throws IOException {
        PdfGraphics child = new PdfGraphics(this, target, texture == null ? surface : texture, texture == null ? layer : null,
                pattern.resources, selection.initial, 1, pattern.uncoloured());
        child.state.transform.setTransform(cell);
        child.state.clip = null;
        child.resetTransparency();
        if (pattern.uncoloured()) {
            child.setColor(false, selection.inkSpace, selection.ink, selection.inkComponents);
            child.setColor(true, selection.inkSpace, selection.ink, selection.inkComponents);
        }
        Rectangle2D box = pattern.box;
        child.clipToBox(box.getX(), box.getY(), box.getWidth(), box.getHeight(), offset);
        child.captureInitialState();
        content.pattern(pattern.stream, child);
        child.finish();
    }

    /** Reports whether a texture can use the current raster without losing coverage or process channels. / 피복도나 프로세스 채널을 잃지 않고 현재 래스터에 텍스처를 쓸 수 있는지 확인한다.
     * @return true for independent ARGB rendering / 독립 ARGB 렌더링이면 true
     */
    boolean canRepeatPatternTexture() {
        return layer == null || !layer.tracksAlpha();
    }

    /** Starts a grouped scope with the default transparency parameters. / 기본 투명도 매개변수로 그룹 범위를 시작한다. */
    private void resetTransparency() {
        state.blend = PdfBlendMode.NORMAL;
        state.fillAlpha = 1;
        state.strokeAlpha = 1;
        state.softMask = null;
    }

    /** Applies an object BBox in the new interpreter's current user space. / 새 해석기의 현재 사용자 공간에 객체 BBox를 적용한다.
     * @param x first horizontal coordinate / 첫 가로 좌표
     * @param y first vertical coordinate / 첫 세로 좌표
     * @param width signed box width / 부호 있는 상자 너비
     * @param height signed box height / 부호 있는 상자 높이
     * @param offset caller source offset / 호출자 원본 오프셋
     * @throws IOException if the box cannot be applied / 상자를 적용할 수 없을 때
     */
    private void clipToBox(double x, double y, double width, double height, long offset) throws IOException {
        rectangle(x, y, width, height, offset);
        segments = 5;
        pendingClip = Path2D.WIND_NON_ZERO;
        endPath(Command.END_PATH, offset);
    }

    /** Counts clipping geometry while enforcing a shared segment limit. / 공통 선분 한도를 적용하면서 자르기 영역의 선분을 센다.
     * @param clip outline to count / 선분을 셀 외곽선
     * @param count number of segments already counted in the clip / 자르기 영역에서 이미 센 선분 수
     * @param offset source offset / 원본 오프셋
     * @return accumulated segment count / 누적한 선분 수
     * @throws PdfException if the result has too many segments / 결과의 선분이 한도를 넘을 때
     */
    static int clipSegments(Shape clip, int count, long offset) throws PdfException {
        PathIterator iterator = clip.getPathIterator(null);
        // 교차로 생성한 경로와 누적 중인 텍스트 클립에 같은 한도를 적용한다.
        while (!iterator.isDone()) {
            if (++count > MAX_CLIP_SEGMENTS) {
                throw PdfLexer.limit("PDF clipping intersection has too many segments", offset);
            }
            iterator.next();
        }
        return count;
    }

    /** Paints a stroke with PDF line widths measured in the user space active at painting. / 그리기 시점의 사용자 공간 단위로 PDF 선 굵기를 적용한다.
     * @param source outline in initial page coordinates / 초기 쪽 좌표의 외곽선
     * @param offset source offset / 원본 오프셋
     * @throws IOException on too many dash sections or exhausted drawing work / 점선 조각 수 또는 그리기 작업 한도 초과 시
     */
    private void stroke(Shape source, long offset) throws IOException {
        Mark mark = solidMark(true, null, offset);
        if (mark == null) {
            return;
        }
        Graphics2D drawing = mark.graphics;
        try {
            drawing.setStroke(state.line());
            try {
                // 저장된 경로를 현재 사용자 공간으로 되돌려 획 굵기와 점선을 같은 CTM으로 그린다.
                Shape userPath = state.transform.isIdentity() ? source : state.transform.createInverse().createTransformedShape(source);
                checkDashes(userPath, offset);
                drawing.transform(state.transform);
                PdfSafeFill.draw(drawing, mark.image(), userPath);
            } catch (NoninvertibleTransformException e) {
                if (state.width == 0) {
                    checkDashes(source, offset);
                    PdfSafeFill.draw(drawing, mark.image(), source);
                }
            }
            mark.finish();
        } finally {
            mark.dispose();
        }
    }

    /** Bounds Java2D dash expansion using an upper bound on the path length. / 경로 길이의 상한으로 Java2D 점선 확장량을 제한한다.
     * @param shape shape measured in stroke space / 획 공간에서 측정할 도형
     * @param offset source offset / 원본 오프셋
     * @throws PdfException if the expanded path may exceed the budget / 확장한 경로가 한도를 넘을 수 있을 때
     */
    private void checkDashes(Shape shape, long offset) throws PdfException {
        checkDashes(shape, state.dash, offset);
    }

    /** Bounds the expanded path for a dash pattern in the shape's coordinate space. / 도형 좌표계의 점선 패턴이 확장할 경로 크기를 제한한다.
     * @param shape shape measured in stroke space / 획 공간에서 측정할 도형
     * @param dash stroke-length cycle in the same units / 같은 단위의 획 길이 주기
     * @param offset source offset / 원본 오프셋
     * @throws PdfException if the expanded path may exceed the budget / 확장한 경로가 한도를 넘을 수 있을 때
     */
    static void checkDashes(Shape shape, float[] dash, long offset) throws PdfException {
        if (dash == null) {
            return;
        }
        double total = 0;
        // 주기 길이를 조각 수로 나누어 각 조각의 평균 길이를 얻는다.
        for (float part : dash) {
            total += part;
        }
        double sectionsPerUnit = dash.length / total;
        double sections = 0;
        double[] points = new double[6];
        double x = 0;
        double y = 0;
        double startX = 0;
        double startY = 0;
        PathIterator iterator = shape.getPathIterator(null);
        // 직선·닫기 구간과 곡선의 제어 다각형으로 점선 작업량의 상한을 계산한다.
        while (!iterator.isDone()) {
            int type = iterator.currentSegment(points);
            if (type == PathIterator.SEG_MOVETO) {
                startX = x = points[0];
                startY = y = points[1];
                sections += dash.length;
            } else {
                int count = type == PathIterator.SEG_CUBICTO ? 6 : type == PathIterator.SEG_QUADTO ? 4 : 2;
                if (type == PathIterator.SEG_CLOSE) {
                    points[0] = startX;
                    points[1] = startY;
                }
                // 곡선 길이는 제어 다각형의 선분 합 이하이다.
                for (int i = 0; i < count; i += 2) {
                    sections += Math.hypot(points[i] - x, points[i + 1] - y) * sectionsPerUnit;
                    x = points[i];
                    y = points[i + 1];
                }
            }
            if (!(sections <= MAX_DASH_SECTIONS)) {
                throw PdfLexer.limit("PDF dashed stroke exceeds its expansion budget", offset);
            }
            iterator.next();
        }
    }

    /** Prepares drawing under the current clip and captures an independent mark in a tracked group. / 현재 자르기에서 그리기를 준비하고 추적 그룹에서는 독립 표시를 잡는다.
     * @param color colour for the operation / 연산에 사용할 색
     * @param alpha paint opacity / 그리기 불투명도
     * @param geometry optional bounds of the mark in initial page space / 초기 쪽 공간에서 표시의 선택 경계
     * @param offset PDF source position / PDF 원본 위치
     * @return drawing context or null if clipped out / 그리기 문맥, 전부 잘렸으면 null
     * @throws IOException on excessive temporary raster work or cancellation / 임시 래스터 작업 초과 또는 작업 중단 시
     */
    private Mark mark(Color color, float alpha, Shape geometry, long offset) throws IOException {
        return mark(color, alpha, geometry, state.softMask, offset);
    }

    /** Captures a mark with its effective soft mask already selected. / 적용할 소프트 마스크를 선택한 표시를 잡는다.
     * @param color colour for the operation / 연산에 사용할 색
     * @param alpha paint opacity / 그리기 불투명도
     * @param geometry optional bounds of the mark in initial page space / 초기 쪽 공간에서 표시의 선택 경계
     * @param mask effective graphics-state mask for this mark, if any / 표시의 실제 그래픽 상태 마스크 또는 null
     * @param offset PDF source position / PDF 원본 위치
     * @return drawing context or null if clipped out / 그리기 문맥, 전부 잘렸으면 null
     * @throws IOException on excessive temporary raster work or cancellation / 임시 래스터 작업 초과 또는 중단 시
     */
    private Mark mark(Color color, float alpha, Shape geometry, PdfSoftMask mask, long offset) throws IOException {
        Graphics2D drawing = (Graphics2D) canvas.create();
        if (state.clip != null) {
            drawing.clip(state.clip);
        }
        float outer = opacity * alpha;
        if (mask == null && (layer == null || !layer.tracksAlpha())) {
            drawing.setColor(color);
            drawing.setComposite(PdfBlendComposite.create(state.blend, outer, content, offset));
            return new Mark(drawing, null, outer, mask, offset);
        }
        // 배경이 이미 들어 있는 그룹에서도 표시의 고유 알파를 읽을 수 있도록 투명 계층에 먼저 그린다.
        PdfTransparencyGroup.Layer captured;
        try {
            if (geometry != null) {
                AffineTransform transform = drawing.getTransform();
                Rectangle2D bounds = transform.createTransformedShape(geometry.getBounds2D()).getBounds();
                drawing.clip(transform.createInverse().createTransformedShape(bounds));
            }
            captured = PdfTransparencyGroup.open(drawing, drawing.getClip(), null, null, true, false, null, content, offset);
        } catch (NoninvertibleTransformException e) {
            return null;
        } finally {
            drawing.dispose();
        }
        if (captured == null) {
            return null;
        }
        captured.canvas.setColor(color);
        return new Mark(captured.canvas, captured, outer, mask, offset);
    }

    /** Applies one completed mark with the caller's blend mode, alpha and optional soft mask. / 호출자의 혼합 모드·알파·선택 소프트 마스크로 완성한 표시 하나를 적용한다.
     * @param source captured mark or group / 잡은 표시 또는 그룹
     * @param alpha accumulated external opacity / 누적 외부 불투명도
     * @param softMask effective outer mask, if supplied / 제공한 경우 실제 외부 마스크
     * @param offset caller source position / 호출자 원본 위치
     * @throws IOException on excessive or invalid mask rendering / 마스크 렌더링 한도 초과 또는 오류 시
     */
    private void paintCaptured(PdfTransparencyGroup.Layer source, float alpha, PdfSoftMask softMask, long offset) throws IOException {
        PdfSoftMask.Samples mask = softMask == null ? null : sampleSoftMask(source, softMask, offset);
        try {
            source.paint(canvas, layer, state.blend, alpha, state.alphaIsShape, mask, offset);
        } finally {
            if (mask != null) {
                mask.dispose();
            }
        }
    }

    /** Renders a soft mask in the captured mark's local device space. / 잡은 표시의 지역 장치 공간에서 소프트 마스크를 렌더링한다.
     * @param source mark that will receive the mask / 마스크를 받을 표시
     * @param mask definition with the CTM captured by gs / gs에서 CTM을 보관한 마스크 정의
     * @param offset caller source position / 호출자 원본 위치
     * @return cropped samples and outside transfer value / 잘라 낸 샘플과 바깥 전달 함수 값
     * @throws IOException on invalid form, cancellation or excessive layer work / 폼 오류·중단 또는 계층 작업 한도 초과 시
     */
    private PdfSoftMask.Samples sampleSoftMask(PdfTransparencyGroup.Layer source, PdfSoftMask mask, long offset) throws IOException {
        PdfGraphics context = new PdfGraphics(this, source.canvas, source.image, null, resources, mask.initial, 1, false);
        PdfGraphics prepared = context.prepareForm(mask.entries, offset);
        PdfColorSpace space = mask.group.space(prepared.colors, true, offset);
        double[] backdrop = mask.backdrop(file, space, offset);
        int outside = mask.sample(mask.luminosity ? space.luminosity(backdrop) : 0, new double[1]);
        boolean isolated = !mask.luminosity || mask.group.isolated;
        // 알파 마스크는 배경을 생략하고 명도 마스크는 그룹의 고립 설정을 적용한다.
        PdfTransparencyGroup.Layer samples = PdfTransparencyGroup.open(source.canvas, prepared.state.clip, source.image, null,
                isolated, mask.group.knockout, space, !mask.luminosity, backdrop, content, offset);
        if (samples == null) {
            return new PdfSoftMask.Samples(null, outside);
        }
        boolean ready = false;
        try {
            PdfGraphics child = new PdfGraphics(prepared, samples.canvas, samples.image, samples, prepared.resources, prepared.state, 1, false);
            child.resetTransparency();
            child.runForm(mask.form);
            samples.mapMask(mask, backdrop, outside, offset);
            ready = true;
            return new PdfSoftMask.Samples(samples, outside);
        } finally {
            if (!ready) {
                samples.dispose();
            }
        }
    }

    /** Prepares a solid path mark with its original PDF colour components. / 원래 PDF 색 성분으로 단색 경로 표시를 준비한다.
     * @param stroke whether the mark paints a stroke / 획을 그리는 표시인지 여부
     * @param geometry optional mark bounds / 선택 표시 경계
     * @param offset PDF source position / PDF 원본 위치
     * @return drawing mark, or null when clipped out / 그리기 표시, 전부 잘리면 null
     * @throws IOException on excessive work or cancellation / 과도한 작업 또는 작업 중단 시
     */
    private Mark solidMark(boolean stroke, Shape geometry, long offset) throws IOException {
        Mark mark = stroke ? mark(state.stroke, state.strokeAlpha, geometry, offset) : mark(state.fill, state.fillAlpha, geometry, offset);
        PdfColorSpace space = stroke ? state.strokeSpace : state.fillSpace;
        double[] components = stroke ? state.strokeComponents : state.fillComponents;
        // 프로세스 색을 직접 쓰는 표시에서는 원래 공간의 성분을 그대로 넘긴다.
        if (mark != null && mark.captured != null && components != null) {
            mark.captured.solidSpace = space.blendingSpace();
            mark.captured.solidComponents = components;
        }
        return mark;
    }

    /** Determines whether a mark contributes colour or a shape used by a knockout group. / 표시가 색 또는 녹아웃 그룹의 모양에 기여하는지 확인한다.
     * @param alpha current paint opacity / 현재 그리기 불투명도
     * @return whether the mark must be evaluated / 표시를 평가해야 하는지 여부
     */
    private boolean shouldPaint(float alpha) {
        return alpha * opacity != 0 || layer != null && layer.tracksShape() && !state.alphaIsShape;
    }

    /** Represents one drawing mark, optionally held in a transparent temporary raster. / 투명 임시 래스터에 보관할 수 있는 그리기 표시 하나를 나타낸다. */
    private final class Mark {
        /** Graphics context used to draw this mark. / 이 표시를 그리는 그래픽 문맥. */
        final Graphics2D graphics;
        /** Temporary layer or null for direct rendering. / 임시 계층, 직접 렌더링이면 null. */
        private final PdfTransparencyGroup.Layer captured;
        /** Combined external opacity constant. / 결합한 외부 상수 불투명도. */
        private final float alpha;
        /** Effective mask saved for this mark independently from the surrounding state. / 주위 상태와 구분해 보관한 표시의 실제 마스크. */
        private final PdfSoftMask mask;
        /** Source position of the mark. / 표시의 원본 위치. */
        private final long offset;

        /** Records the drawing context and its external compositing options. / 그리기 문맥과 외부 합성 옵션을 기록한다.
         * @param graphics mark graphics context / 표시 그래픽 문맥
         * @param captured temporary layer, if used / 사용한 경우 임시 계층
         * @param alpha external opacity / 외부 불투명도
         * @param mask effective soft mask / 실제 소프트 마스크
         * @param offset source position / 원본 위치
         */
        Mark(Graphics2D graphics, PdfTransparencyGroup.Layer captured, float alpha, PdfSoftMask mask, long offset) {
            this.graphics = graphics;
            this.captured = captured;
            this.alpha = alpha;
            this.mask = mask;
            this.offset = offset;
        }

        /** Returns the image that {@link #graphics} paints into. / {@link #graphics} 가 칠하는 그림을 반환한다.
         * @return captured layer image, or the page surface / 잡은 계층의 그림 또는 쪽 그림
         */
        BufferedImage image() {
            return captured == null ? surface : captured.image;
        }

        /** Chooses native channels for a captured process raster. / 잡은 프로세스 래스터의 원래 채널을 선택한다.
         * @param space native source process space or null / 원래 원본 프로세스 공간 또는 null
         * @return native primary or display plane selector / 원래 기본 또는 표시 평면 선택값
         */
        int primaryPlane(PdfColorSpace space) {
            if (captured == null || layer == null || !layer.tracksAlpha() || layer.alphaOnly || space == null || space == PdfDeviceColor.RGB) {
                return PdfProcessPaint.DISPLAY;
            }
            captured.rasterSpace = space;
            return PdfProcessPaint.PRIMARY;
        }

        /** Composites the completed raster once if an independent mark was captured. / 독립 표시를 잡았으면 완성한 래스터를 한 번 합성한다.
         * @throws IOException on excessive compositing work or cancellation / 과도한 합성 작업 또는 작업 중단 시
         */
        void finish() throws IOException {
            if (captured != null) {
                paintCaptured(captured, alpha, mask, offset);
            }
        }

        /** Releases this mark's drawing context and optional memory allowance. / 표시의 그리기 문맥과 선택 메모리 한도를 해제한다. */
        void dispose() {
            if (captured == null) {
                graphics.dispose();
            } else {
                captured.dispose();
            }
        }
    }

    /** Applies a basic ExtGState resource. / 기본 ExtGState 리소스를 적용한다.
     * @param operands resource name operand / 리소스 이름 피연산자
     * @param offset source offset / 원본 오프셋
     * @throws IOException on a missing or invalid resource / 리소스 누락 또는 오류 시
     */
    private void applyExternalState(List<PdfObject> operands, long offset) throws IOException {
        String name = onlyName(operands, offset);
        PdfObject object = file.resolve(resource("ExtGState", name));
        Map<String, PdfObject> entries = PdfCatalog.dictionary(object, "ExtGState /" + name);
        PdfObject knockout = file.resolve(entries.get("TK"));
        if (!PdfCatalog.missing(knockout)) {
            // TK는 BT 이전에 설정하며, 열린 객체의 결합 방법은 바뀌지 않는다.
            if (knockout.type != PdfObject.Type.BOOLEAN || text.active()) {
                throw PdfLexer.error("PDF TK requires a boolean outside a text object", offset);
            }
            state.text.knockout = knockout.booleanValue();
        }
        if (extraction != null) {
            applyExternalFont(entries, offset);
            return;
        }
        if (stencil) {
            requireStencilState(entries, offset);
        }
        PdfObject width = file.resolve(entries.get("LW"));
        PdfObject cap = file.resolve(entries.get("LC"));
        PdfObject join = file.resolve(entries.get("LJ"));
        PdfObject miter = file.resolve(entries.get("ML"));
        PdfObject dash = file.resolve(entries.get("D"));
        if (!PdfCatalog.missing(width)) {
            state.width = lineValue(number(width, offset), 0, offset);
        }
        if (!PdfCatalog.missing(cap)) {
            state.cap = lineStyle(number(cap, offset), offset);
        }
        if (!PdfCatalog.missing(join)) {
            state.join = lineStyle(number(join, offset), offset);
        }
        if (!PdfCatalog.missing(miter)) {
            state.miter = lineValue(number(miter, offset), 1, offset);
        }
        if (!PdfCatalog.missing(dash)) {
            if (dash.type != PdfObject.Type.ARRAY || dash.items().size() != 2) {
                throw PdfLexer.error("Invalid PDF ExtGState dash", offset);
            }
            dash(file.resolve(dash.items().get(0)), number(file.resolve(dash.items().get(1)), offset), offset);
        }
        applyExternalFont(entries, offset);
        if (!glyphMask) {
            applyTransparency(entries, offset);
        }
    }

    /** Selects the font and size from an extended graphics state entry. / 확장 그래픽 상태 항목에서 글꼴과 크기를 선택한다.
     * @param entries extended state dictionary / 확장 상태 사전
     * @param offset operator position / 연산자 위치
     * @throws IOException if the embedded font selection is invalid / 내장 글꼴 선택이 잘못되었을 때
     */
    private void applyExternalFont(Map<String, PdfObject> entries, long offset) throws IOException {
        PdfObject font = file.resolve(entries.get("Font"));
        if (!PdfCatalog.missing(font)) {
            if (font.type != PdfObject.Type.ARRAY || font.items().size() != 2) {
                throw PdfLexer.error("Invalid PDF ExtGState Font entry", offset);
            }
            state.text.size = number(file.resolve(font.items().get(1)), offset);
            state.text.font = PdfFont.read(file, font.items().get(0), content, offset);
        }
    }

    /** Updates compositing parameters from an extended graphics state dictionary. / 확장 그래픽 상태 사전에서 합성 매개변수를 갱신한다.
     * @param entries resolved extended state or shading pattern entries / 해석한 확장 상태 또는 음영 패턴 항목
     * @param offset source position / 원본 위치
     * @throws IOException if an entry is malformed / 항목이 잘못되었을 때
     */
    private void applyTransparency(Map<String, PdfObject> entries, long offset) throws IOException {
        PdfObject fillAlpha = file.resolve(entries.get("ca"));
        PdfObject strokeAlpha = file.resolve(entries.get("CA"));
        PdfObject blend = file.resolve(entries.get("BM"));
        PdfObject alphaSource = file.resolve(entries.get("AIS"));
        if (!PdfCatalog.missing(fillAlpha)) {
            state.fillAlpha = PdfDeviceColor.unit(number(fillAlpha, offset));
        }
        if (!PdfCatalog.missing(strokeAlpha)) {
            state.strokeAlpha = PdfDeviceColor.unit(number(strokeAlpha, offset));
        }
        if (!PdfCatalog.missing(blend)) {
            state.blend = PdfBlendMode.read(file, blend, offset);
        }
        if (!PdfCatalog.missing(alphaSource)) {
            if (alphaSource.type != PdfObject.Type.BOOLEAN) {
                throw PdfLexer.error("PDF AIS must be a boolean", offset);
            }
            state.alphaIsShape = alphaSource.booleanValue();
        }
        PdfObject softMask = file.resolve(entries.get("SMask"));
        if (!PdfCatalog.missing(softMask)) {
            state.softMask = PdfSoftMask.read(file, softMask, state, offset);
        }
    }

    /** Rejects colour-related extended graphics state in stencil content. / 스텐실 콘텐츠가 색 관련 확장 그래픽 상태를 쓰면 거부한다.
     * @param entries extended graphics state dictionary / 확장 그래픽 상태 사전
     * @param offset source offset / 원본 오프셋
     * @throws PdfException when the dictionary changes colour-dependent parameters / 사전이 색 의존 매개변수를 바꿀 때
     */
    private static void requireStencilState(Map<String, PdfObject> entries, long offset) throws PdfException {
        String[] forbidden = { "BG", "BG2", "UCR", "UCR2", "TR", "TR2", "HT", "RI", "OP", "op", "OPM" };
        // 스텐실에서 선과 불투명도는 유지하되 색 변환·오버프린트 계열 속성은 금지한다.
        for (String key : forbidden) {
            if (!PdfCatalog.missing(entries.get(key))) {
                throw PdfLexer.error("Colour graphics state in an uncoloured PDF pattern", offset);
            }
        }
    }

    /** Sets the dash pattern, normalizing the phase into the complete repeating cycle. / 점선 패턴을 설정하고 위상을 반복 주기 범위에 맞춘다.
     * @param array dash lengths array / 점선 길이 배열
     * @param phase requested phase / 요청한 위상
     * @param offset source offset / 원본 오프셋
     * @throws IOException on an invalid dash entry or reference / 점선 항목 또는 참조 오류 시
     */
    private void dash(PdfObject array, double phase, long offset) throws IOException {
        if (array == null || array.type != PdfObject.Type.ARRAY || array.items().size() > 4096 || phase < 0) {
            throw PdfLexer.error("Invalid PDF dash pattern", offset);
        }
        List<PdfObject> values = array.items();
        if (values.isEmpty()) {
            state.dash = null;
            state.dashPhase = 0;
            return;
        }
        float[] lengths = new float[values.size()];
        double total = 0;
        // 각 길이를 검증하고 반복 주기를 구한다.
        for (int i = 0; i < lengths.length; i++) {
            lengths[i] = lineValue(number(file.resolve(values.get(i)), offset), 0, offset);
            total += lengths[i];
        }
        if (total == 0) {
            throw PdfLexer.error("Empty PDF dash cycle", offset);
        }
        if ((lengths.length & 1) != 0) {
            total *= 2;
        }
        state.dash = lengths;
        state.dashPhase = (float) (phase % total);
    }

    /** Resolves a page resource in one dictionary group. / 지정한 사전 그룹에서 쪽 리소스를 찾는다.
     * @param group resource class / 리소스 그룹
     * @param name resource key / 리소스 키
     * @return resource value or null when absent / 리소스 값 또는 없으면 null
     * @throws IOException on a malformed root or group / 루트 또는 그룹 오류 시
     */
    private PdfObject resource(String group, String name) throws IOException {
        if (PdfCatalog.missing(resources)) {
            return null;
        }
        PdfObject entries = file.resolve(PdfCatalog.dictionary(resources, "Resources").get(group));
        return PdfCatalog.missing(entries) ? null : PdfCatalog.dictionary(entries, group).get(name);
    }

    /** Selects a named colour space and its PDF initial colour. / 이름으로 색 공간과 PDF 초기 색을 선택한다.
     * @param stroke whether to change stroking colour space / 획 색 공간을 바꿀지 여부
     * @param operands name operand / 이름 피연산자
     * @param offset source offset / 원본 오프셋
     * @throws IOException on an unknown or unavailable colour space / 알 수 없거나 미지원 색 공간 시
     */
    private void applyColorSpace(boolean stroke, List<PdfObject> operands, long offset) throws IOException {
        String name = onlyName(operands, offset);
        PdfColorSpace space = colors.named(name);
        setColor(stroke, space, space.initial(), space.initialComponents());
    }

    /** Selects numeric colour components or a Pattern resource. / 숫자 색 성분 또는 Pattern 리소스를 선택한다.
     * @param stroke whether to update stroking colour / 획 색을 바꿀지 여부
     * @param extended whether the command supports a Pattern name / 패턴 이름을 받는 명령인지 여부
     * @param operands operator values / 연산자 값
     * @param offset source offset / 원본 오프셋
     * @throws IOException on invalid operands or resources / 피연산자 또는 리소스 오류 시
     */
    private void selectColor(boolean stroke, boolean extended, List<PdfObject> operands, long offset) throws IOException {
        PdfColorSpace space = stroke ? state.strokeSpace : state.fillSpace;
        if (!(space instanceof PdfPattern.Space)) {
            color(stroke, space, operands, offset);
            return;
        }
        if (!extended) {
            throw PdfLexer.error("PDF Pattern colour requires SCN or scn", offset);
        }
        require(operands, space.components + 1, offset);
        PdfObject patternName = operands.get(space.components);
        if (patternName.type != PdfObject.Type.NAME) {
            throw PdfLexer.error("Expected a PDF Pattern resource name", offset);
        }
        String name = patternName.name();
        PdfPatternSource pattern = PdfPattern.read(file, content, colors, resource("Pattern", name), offset);
        PdfColorSpace base = ((PdfPattern.Space) space).base;
        if (pattern.uncoloured() != (base != null)) {
            throw PdfLexer.error("PDF tiling PaintType does not match the Pattern colour space", offset);
        }
        double[] inkComponents = base == null ? null : base.bounded(numbers(operands.subList(0, space.components), space.components, offset));
        Color ink = base == null ? null : base.rgb(inkComponents);
        PdfPattern.Selection selection = new PdfPattern.Selection(pattern, initialState, ink, base, inkComponents);
        if (stroke) {
            state.strokePattern = selection;
            state.stroke = null;
        } else {
            state.fillPattern = selection;
            state.fill = null;
        }
    }

    /** Sets the requested space and colour from the command operands. / 연산자 피연산자로 색 공간과 색을 설정한다.
     * @param stroke whether the change is for stroking / 획에 적용하는 변경인지 여부
     * @param space target space / 대상 색 공간
     * @param operands component values / 색 성분 값
     * @param offset source offset / 원본 오프셋
     * @throws PdfException on an invalid component value or count / 색 성분 값 또는 수 오류 시
     */
    private void color(boolean stroke, PdfColorSpace space, List<PdfObject> operands, long offset) throws PdfException {
        double[] components = space.bounded(numbers(operands, space.components, offset));
        setColor(stroke, space, space.rgb(components), components);
    }

    /** Updates the stroking or nonstroking colour state. / 획 또는 채우기 색 상태를 갱신한다.
     * @param stroke whether the change is for stroking / 획에 적용할지 여부
     * @param space selected colour space / 선택한 색 공간
     * @param value converted colour / 변환한 색
     * @param components original PDF components / 원래 PDF 성분
     */
    private void setColor(boolean stroke, PdfColorSpace space, Color value, double[] components) {
        if (stroke) {
            state.strokeSpace = space;
            state.stroke = value;
            state.strokeComponents = components;
            state.strokePattern = null;
        } else {
            state.fillSpace = space;
            state.fill = value;
            state.fillComponents = components;
            state.fillPattern = null;
        }
    }

    /** Validates and retrieves a single PDF name operand. / PDF 이름 피연산자 하나를 검증하고 읽는다.
     * @param operands command arguments / 명령 인수
     * @param offset source offset / 원본 오프셋
     * @return decoded name / 해석한 이름
     * @throws PdfException on a malformed operand / 피연산자 형식 오류 시
     */
    private static String onlyName(List<PdfObject> operands, long offset) throws PdfException {
        require(operands, 1, offset);
        PdfObject value = operands.get(0);
        if (value.type != PdfObject.Type.NAME) {
            throw PdfLexer.error("Expected a PDF graphics name operand", offset);
        }
        return value.name();
    }

    /** Validates and retrieves one numeric operand. / 숫자 피연산자 하나를 검증하고 읽는다.
     * @param operands command arguments / 명령 인수
     * @param offset source offset / 원본 오프셋
     * @return numeric operand / 숫자 피연산자
     * @throws PdfException on malformed arguments / 잘못된 인수 시
     */
    static double single(List<PdfObject> operands, long offset) throws PdfException {
        require(operands, 1, offset);
        return number(operands.get(0), offset);
    }

    /** Reads an exact number of numeric arguments. / 정해진 수의 숫자 인수를 읽는다.
     * @param operands command arguments / 명령 인수
     * @param count expected number / 필요한 인수 개수
     * @param offset source offset / 원본 오프셋
     * @return validated numeric arguments / 확인한 숫자 인수
     * @throws PdfException on malformed arguments / 잘못된 인수 시
     */
    static double[] numbers(List<PdfObject> operands, int count, long offset) throws PdfException {
        require(operands, count, offset);
        double[] values = new double[count];
        // 인수가 모두 숫자인지 확인한 뒤 값 배열에 담는다.
        for (int i = 0; i < count; i++) {
            values[i] = number(operands.get(i), offset);
        }
        return values;
    }

    /** Retrieves one integer or real value. / 정수 또는 실수 값 하나를 반환한다.
     * @param value PDF object / PDF 객체
     * @param offset source offset / 원본 오프셋
     * @return finite number / 유한 수치
     * @throws PdfException if the argument is not numeric / 인수가 숫자가 아닐 때
     */
    static double number(PdfObject value, long offset) throws PdfException {
        if (value == null || (value.type != PdfObject.Type.INTEGER && value.type != PdfObject.Type.REAL)) {
            throw PdfLexer.error("Expected a PDF graphics number", offset);
        }
        return value.numberValue();
    }

    /** Validates an integer line cap or join option. / 선 끝 또는 연결의 정수 설정을 검사한다.
     * @param value requested style / 요청한 모양 번호
     * @param offset source offset / 원본 오프셋
     * @return supported style index / 지원하는 모양 번호
     * @throws PdfException if the style is invalid / 모양 번호가 잘못되었을 때
     */
    private static int lineStyle(double value, long offset) throws PdfException {
        int style = (int) value;
        if (style != value || style < 0 || style > 2) {
            throw PdfLexer.error("Invalid PDF stroke style", offset);
        }
        return style;
    }

    /** Validates a nonnegative stroke size or miter value before conversion to Java2D. / Java2D로 바꾸기 전에 음수 아닌 획 크기 또는 각진 연결 값을 확인한다.
     * @param value requested dimension / 요청한 크기
     * @param minimum smallest valid value / 허용하는 최솟값
     * @param offset source offset / 원본 오프셋
     * @return dimension suitable for a BasicStroke / BasicStroke에 사용할 크기
     * @throws PdfException if the size is invalid or exceeds the limit / 크기가 잘못되었거나 한도를 넘을 때
     */
    private static float lineValue(double value, double minimum, long offset) throws PdfException {
        if (value < minimum) {
            throw PdfLexer.error("Invalid PDF stroke dimension", offset);
        }
        if (value > MAX_LINE_VALUE) {
            throw PdfLexer.limit("PDF stroke dimension exceeds its limit", offset);
        }
        return (float) value;
    }

    /** Checks the operand count of a fixed-arity operator. / 인수 개수가 고정된 연산자의 피연산자 수를 검사한다.
     * @param operands actual operands / 전달된 피연산자
     * @param count required operands / 필요한 피연산자 수
     * @param offset source offset / 원본 오프셋
     * @throws PdfException when the operand count differs / 피연산자 수가 다를 때
     */
    static void require(List<PdfObject> operands, int count, long offset) throws PdfException {
        if (operands.size() != count) {
            throw PdfLexer.error("Incorrect PDF graphics operand count", offset);
        }
    }
}
