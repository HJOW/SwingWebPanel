package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Font;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;

/** Resolves PDF font character codes, declared advances and outline sources. / PDF 글꼴의 문자 코드·선언 전진 폭·외곽선 원본을 해석한다. */
final class PdfFont {
    /** Render context that leaves advances in unscaled design units. / 배율 없는 설계 단위로 전진 폭을 유지하는 렌더 문맥. */
    private static final FontRenderContext DESIGN = new FontRenderContext(new AffineTransform(), true, true);
    /** Conversion from thousand-unit Java glyph coordinates to upward PDF units. / 1,000 단위 Java 글리프 좌표에서 위로 증가하는 PDF 단위로의 변환. */
    private static final AffineTransform TO_PDF = AffineTransform.getScaleInstance(.001, -.001);

    /** Code-to-glyph-name resolver for the chosen font encoding. / 선택한 글꼴 인코딩의 코드에서 글리프 이름으로의 해석기. */
    private final PdfFontEncoding encoding;
    /** Standard font widths, when this is a standard face. / 표준 글꼴이면 표준 폭. */
    private final PdfStandardFonts.Face standard;
    /** Logical font used for outlines until an embedded program is available. / 내장 프로그램을 사용할 때까지 외곽선에 사용하는 논리 글꼴. */
    private final Font fallback;
    /** First code covered by the explicit widths. / 명시 폭이 덮는 첫 코드. */
    private final int first;
    /** Explicit widths or null if no widths are declared. / 명시 폭, 폭 선언이 없으면 null. */
    private final double[] widths;
    /** Width from the descriptor, or NaN if none is declared. / 설명자의 폭 또는 선언하지 않았으면 NaN. */
    private final double missingWidth;
    /** Whether glyph names use the separate Zapf Dingbats list. / 글리프 이름에 별도 Zapf Dingbats 목록을 사용하는지 여부. */
    private final boolean dingbats;
    /** Embedded Type 1 outlines when a FontFile is supplied. / FontFile을 제공하면 내장 Type 1 외곽선. */
    private final PdfType1Program type1;
    /** Embedded TrueType outline program supplied through FontFile2. / FontFile2로 공급한 내장 TrueType 외곽선 프로그램. */
    private final PdfTrueTypeFont trueType;
    /** Embedded CFF1 outline data supplied through a compact or OpenType FontFile3. / 압축 또는 OpenType FontFile3로 공급한 내장 CFF1 외곽선 자료. */
    private final PdfCffProgram cff;
    /** Whether the TrueType program's symbolic mapping takes priority. / TrueType 프로그램의 기호 매핑을 우선하는지 여부. */
    private final boolean symbolicTrueType;
    /** Content-stream glyphs for a Type 3 font or null for an outline font. / Type 3 글꼴의 콘텐츠 스트림 글리프, 외곽선 글꼴이면 null. */
    private final PdfType3Font type3;
    /** Composite font supplying CID mapping and writing mode. / CID 매핑과 쓰기 모드를 제공하는 복합 글꼴. */
    private final PdfCidFont composite;
    /** Shared page budget for interpreted glyphs. / 해석 글리프의 공유 쪽 한도. */
    private final PdfContent content;
    /** Font resource selection position for diagnostics. / 진단에 사용할 글꼴 리소스 선택 위치. */
    private final long offset;
    /** Simple glyphs cached on first use within the page. / 쪽에서 처음 사용할 때 보관하는 단순 글리프. */
    private final Glyph[] glyphs = new Glyph[256];
    /** Source document for a lazily loaded ToUnicode stream. / 지연 로딩하는 ToUnicode 스트림의 원본 문서. */
    private PdfFile unicodeSource;
    /** Optional Unicode mapping entry from the outer font dictionary. / 바깥 글꼴 사전의 선택 유니코드 매핑 항목. */
    private PdfObject unicodeEntry;
    /** Decoded explicit mapping, if a valid map is available. / 유효 매핑이 있으면 디코딩한 명시 매핑. */
    private PdfToUnicode unicodeMap;

    /** Records a simple face with its width and encoding information. / 폭과 인코딩 정보가 있는 단순 글꼴을 기록한다.
     * @param encoding resolved glyph-name encoding / 해석한 글리프 이름 인코딩
     * @param standard standard metrics when available / 사용할 수 있는 경우 표준 메트릭
     * @param fallback thousand-unit Java face / 1,000 단위 Java 글꼴
     * @param first first code in the declared widths / 선언 폭의 첫 코드
     * @param widths declared widths or null / 선언 폭 또는 null
     * @param missingWidth descriptor width or NaN / 설명자 폭 또는 NaN
     * @param dingbats whether the special glyph list applies / 특수 글리프 목록을 적용하는지 여부
     * @param type1 embedded Type 1 program when present / 제공한 경우 내장 Type 1 프로그램
     * @param trueType embedded TrueType program when present / 제공한 경우 내장 TrueType 프로그램
     * @param cff embedded CFF1 program when present / 제공한 경우 내장 CFF1 프로그램
     * @param symbolicTrueType whether to try the built-in symbol mappings first / 내장 기호 매핑을 먼저 시도할지 여부
     * @param type3 content stream font if selected / 콘텐츠 스트림 글꼴을 선택한 경우의 글꼴
     * @param composite Type 0 descendant if selected / Type 0을 선택한 경우의 하위 글꼴
     * @param content shared page budget / 공유 쪽 한도
     * @param offset source position for diagnostics / 진단 원본 위치
     */
    private PdfFont(PdfFontEncoding encoding, PdfStandardFonts.Face standard, Font fallback, int first,
            double[] widths, double missingWidth, boolean dingbats, PdfType1Program type1, PdfTrueTypeFont trueType,
            PdfCffProgram cff, boolean symbolicTrueType, PdfType3Font type3, PdfCidFont composite, PdfContent content, long offset) {
        this.encoding = encoding;
        this.standard = standard;
        this.fallback = fallback;
        this.first = first;
        this.widths = widths;
        this.missingWidth = missingWidth;
        this.dingbats = dingbats;
        this.type1 = type1;
        this.trueType = trueType;
        this.cff = cff;
        this.symbolicTrueType = symbolicTrueType;
        this.type3 = type3;
        this.composite = composite;
        this.content = content;
        this.offset = offset;
    }

    /** Loads a font dictionary from the page or form resource scope. / 쪽 또는 폼 리소스 범위에서 글꼴 사전을 읽는다.
     * @param file open document / 열린 문서
     * @param resource direct or indirect font dictionary / 직접 또는 간접 글꼴 사전
     * @param content shared page budget / 공유 쪽 한도
     * @param offset content operator position / 콘텐츠 연산자 위치
     * @return ready font / 준비한 글꼴
     * @throws IOException on missing or unsupported font data / 글꼴 자료 누락 또는 미지원 시
     */
    static PdfFont read(PdfFile file, PdfObject resource, PdfContent content, long offset) throws IOException {
        Map<String, PdfObject> entries = PdfCatalog.dictionary(file.resolve(resource), "font resource");
        PdfFont font = read(file, entries, content, offset);
        font.unicodeEntry = entries.get("ToUnicode");
        font.unicodeSource = file;
        return font;
    }

    /** Selects a drawing and metrics strategy for the given font dictionary. / 주어진 글꼴 사전의 그리기와 메트릭 처리 방식을 선택한다.
     * @param file open PDF / 열린 PDF
     * @param entries resolved font dictionary / 해석한 글꼴 사전
     * @param content shared page budget / 공유 쪽 한도
     * @param offset source position / 원본 위치
     * @return font with drawing data / 그리기 자료가 있는 글꼴
     * @throws IOException on invalid or unavailable font data / 글꼴 자료 오류 또는 누락 시
     */
    private static PdfFont read(PdfFile file, Map<String, PdfObject> entries, PdfContent content, long offset) throws IOException {
        PdfObject type = file.resolve(entries.get("Subtype"));
        if (type == null || type.type != PdfObject.Type.NAME) {
            throw PdfLexer.error("Expected PDF font subtype", offset);
        }
        String subtype = type.name();
        if ("Type3".equals(subtype)) {
            PdfType3Font type3 = new PdfType3Font(file, entries, offset);
            return new PdfFont(null, null, null, 0, null, Double.NaN, false, null, null, null, false, type3, null, content, offset);
        }
        if ("Type0".equals(subtype)) {
            PdfCidFont composite = new PdfCidFont(file, entries, content, offset);
            return new PdfFont(null, null, null, 0, null, Double.NaN, false, null, null, null, false, null, composite, content, offset);
        }
        if (!"Type1".equals(subtype) && !"MMType1".equals(subtype) && !"TrueType".equals(subtype)) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF font subtype /" + subtype);
        }
        PdfObject base = file.resolve(entries.get("BaseFont"));
        if (base == null || base.type != PdfObject.Type.NAME) {
            throw PdfLexer.error("Expected PDF BaseFont name", offset);
        }
        String name = withoutSubset(base.name());
        PdfStandardFonts.Face standard = PdfStandardFonts.face(name);
        PdfObject descriptor = file.resolve(entries.get("FontDescriptor"));
        int flags = 0;
        double missingWidth = Double.NaN;
        PdfType1Program type1 = null;
        PdfTrueTypeFont trueType = null;
        PdfCffProgram cff = null;
        if (!PdfCatalog.missing(descriptor)) {
            Map<String, PdfObject> meta = PdfCatalog.dictionary(descriptor, "font descriptor");
            PdfObject flag = file.resolve(meta.get("Flags"));
            if (!PdfCatalog.missing(flag)) {
                if (flag.type != PdfObject.Type.INTEGER || flag.integerValue() < 0 || flag.integerValue() > Integer.MAX_VALUE) {
                    throw PdfLexer.error("Invalid PDF font Flags", offset);
                }
                flags = (int) flag.integerValue();
            }
            PdfObject missing = file.resolve(meta.get("MissingWidth"));
            if (!PdfCatalog.missing(missing)) {
                missingWidth = PdfColorSpace.numeric(missing, "font MissingWidth");
            }
            // 글꼴 하위 유형에 해당하는 내장 프로그램 스트림을 읽는다.
            if ("TrueType".equals(subtype)) {
                PdfObject program = meta.get("FontFile2");
                if (!PdfCatalog.missing(program)) {
                    trueType = PdfTrueTypeFont.read(file, program, content, offset);
                }
            } else {
                PdfObject program = meta.get("FontFile");
                if (!PdfCatalog.missing(program)) {
                    type1 = PdfType1Program.read(file, program, content, offset);
                }
            }
            PdfObject compact = meta.get("FontFile3");
            if (type1 == null && trueType == null && !PdfCatalog.missing(compact)) {
                PdfFontFile3 embedded = new PdfFontFile3(file, compact, subtype, name, content, offset);
                trueType = embedded.trueType;
                cff = embedded.cff;
            }
        }
        PdfObject explicit = file.resolve(entries.get("Widths"));
        double[] widths = null;
        int first = 0;
        if (!PdfCatalog.missing(explicit)) {
            first = code(file.resolve(entries.get("FirstChar")), "FirstChar", offset);
            int last = code(file.resolve(entries.get("LastChar")), "LastChar", offset);
            if (last < first) {
                throw PdfLexer.error("Reversed PDF font width interval", offset);
            }
            widths = PdfColorSpace.numbers(file, explicit, "font Widths", last - first + 1, null);
        }
        String[] inherent = type1 != null ? type1.encoding : cff == null ? null : cff.characters.encoding();
        if (inherent == null && standard != null) {
            inherent = standard.encoding();
        }
        PdfObject encodingEntry = entries.get("Encoding");
        PdfObject declaredEncoding = file.resolve(encodingEntry);
        boolean symbolic = (flags & 4) != 0 && (PdfCatalog.missing(declaredEncoding)
                || declaredEncoding.type != PdfObject.Type.NAME
                || !"MacRomanEncoding".equals(declaredEncoding.name()) && !"WinAnsiEncoding".equals(declaredEncoding.name()));
        PdfFontEncoding encoding = PdfFontEncoding.read(file, trueType != null && symbolic ? null : encodingEntry, inherent, offset);
        Font fallback = standard == null ? fallback(name, flags) : standard.fallback;
        return new PdfFont(encoding, standard, fallback, first, widths, missingWidth, "ZapfDingbats".equals(name),
                type1, trueType, cff, symbolic || PdfCatalog.missing(declaredEncoding), null, null, content, offset);
    }

    /** Validates an unsigned simple-font character index. / 부호 없는 단순 글꼴 문자 색인을 검증한다.
     * @param value indirect value after resolution / 해석한 간접 값
     * @param name dictionary entry name / 사전 항목 이름
     * @param offset content operator position / 콘텐츠 연산자 위치
     * @return index between 0 and 255 / 0에서 255 사이 색인
     * @throws PdfException on an invalid font code / 잘못된 글꼴 코드 시
     */
    static int code(PdfObject value, String name, long offset) throws PdfException {
        if (value == null || value.type != PdfObject.Type.INTEGER || value.integerValue() < 0 || value.integerValue() > 255) {
            throw PdfLexer.error("Invalid PDF font " + name, offset);
        }
        return (int) value.integerValue();
    }

    /** Removes a valid subset tag from a PDF font name. / PDF 글꼴 이름에서 올바른 서브셋 태그를 제거한다.
     * @param name PDF font name / PDF 글꼴 이름
     * @return base family name / 기본 계열 이름
     */
    static String withoutSubset(String name) {
        if (name.length() > 7 && name.charAt(6) == '+') {
            // 서브셋 접두어 자리에는 대문자 ASCII 여섯 개만 허용한다.
            for (int i = 0; i < 6; i++) {
                if (name.charAt(i) < 'A' || name.charAt(i) > 'Z') {
                    return name;
                }
            }
            return name.substring(7);
        }
        return name;
    }

    /** Selects a portable font family for a missing simple face. / 없는 단순 글꼴에 플랫폼 공용 글꼴 계열을 선택한다.
     * @param name resolved PDF BaseFont name / 해석한 PDF BaseFont 이름
     * @param flags font descriptor flags / 글꼴 설명자 플래그
     * @return logical fallback at 1000 units / 1,000 단위 논리 대체 글꼴
     */
    static Font fallback(String name, int flags) {
        String family = (flags & 1) != 0 || name.indexOf("Courier") >= 0 ? Font.MONOSPACED
                : (flags & 2) != 0 || name.indexOf("Times") >= 0 ? Font.SERIF : Font.SANS_SERIF;
        int style = name.indexOf("Bold") >= 0 || (flags & 0x40000) != 0 ? Font.BOLD : Font.PLAIN;
        if ((flags & 64) != 0 || name.indexOf("Italic") >= 0 || name.indexOf("Oblique") >= 0) {
            style |= Font.ITALIC;
        }
        Font requested = new Font(name, style, 1000);
        // Java의 기본 Dialog 반환은 요청 글꼴을 찾지 못했다는 의미일 수 있다.
        if (!Font.DIALOG.equals(requested.getFamily(Locale.ENGLISH)) || Font.DIALOG.equalsIgnoreCase(name)) {
            return requested;
        }
        return new Font(family, style, 1000);
    }

    /** Selects a normalized substitute while preserving the base font's advance. / 기본 글꼴의 전진값을 유지하며 정규화한 대체 글리프를 선택한다.
     * @param fallback selected Java logical face / 선택한 Java 논리 글꼴
     * @param text available Unicode text for this glyph / 이 글리프에 대응하는 사용 가능한 유니코드 텍스트
     * @param files host file fonts shared by the document / 문서에서 공유하는 호스트 파일 글꼴
     * @return replacement outline and the original logical advance / 대체 외곽선과 원래 논리 글꼴의 전진 폭
     */
    static Glyph logicalGlyph(Font fallback, String text, PdfFallbackFonts files) {
        String printable = text == null || text.length() == 0 ? "\uFFFD" : text;
        if (fallback.canDisplayUpTo(printable) >= 0) {
            Font logical = new Font(Font.DIALOG, fallback.getStyle(), fallback.getSize());
            // 시스템 선택 글꼴에 없는 문자는 논리 글꼴이 제공하는 글리프를 확인한다.
            if (logical.canDisplayUpTo(printable) < 0) {
                return javaGlyph(logical, printable);
            }
            Glyph original = javaGlyph(fallback, printable);
            Shape supplied = files.outline(fallback, logical, text);
            if (supplied != null) {
                return new Glyph(supplied, original.advance);
            }
            return original;
        }
        return javaGlyph(fallback, printable);
    }

    /** Returns a Java outline in upward, normalized PDF units. / Java 외곽선을 위 방향으로 정규화한 PDF 단위로 반환한다.
     * @param face Java font at 1000 design units / 설계 단위 1,000 크기의 Java 글꼴
     * @param text display text / 표시 텍스트
     * @return normalized shape and natural advance / 정규화한 외곽선과 기본 전진 폭
     */
    static Glyph javaGlyph(Font face, String text) {
        GlyphVector vector = face.createGlyphVector(DESIGN, text);
        return new Glyph(TO_PDF.createTransformedShape(vector.getOutline()), vector.getGlyphPosition(vector.getNumGlyphs()).getX() / 1000);
    }

    /** Reports whether the font advances vertically. / 글꼴이 세로로 전진하는지 확인한다.
     * @return true in vertical composite writing mode / 세로 복합 글꼴 쓰기 모드에서 true
     */
    boolean vertical() {
        return composite != null && composite.encoding.vertical;
    }

    /** Extracts the next code using the font's encoding width. / 글꼴의 인코딩 너비로 다음 코드를 읽는다.
     * @param codes original string bytes / 원래 문자열 바이트
     * @param start occupied byte index / 바이트가 있는 색인
     * @return input code and number of bytes consumed / 입력 코드와 소비한 바이트 수
     */
    PdfCMap.Code next(byte[] codes, int start) {
        return composite == null ? new PdfCMap.Code(codes[start] & 255, 1, true) : composite.encoding.next(codes, start);
    }

    /** Resolves one decoded simple or composite glyph. / 디코딩한 단순 또는 복합 글리프 하나를 해석한다.
     * @param code extracted source font code / 읽은 원본 글꼴 코드
     * @return selected glyph and writing metrics / 선택한 글리프와 쓰기 메트릭
     * @throws IOException if embedded glyph data is damaged / 내장 글리프 자료가 손상되었을 때
     */
    Glyph glyph(PdfCMap.Code code) throws IOException {
        return composite == null ? glyph((int) code.value) : composite.glyph(code, composite.hasOutlines() ? null : unicode(code));
    }

    /** Resolves the Unicode meaning of a code with ToUnicode taking precedence. / ToUnicode가 우선하는 원본 코드의 유니코드 의미를 해석한다.
     * @param code input code with its original byte length / 원래 바이트 길이가 있는 입력 코드
     * @return mapped Unicode text or null when unknown / 매핑한 유니코드 텍스트, 알 수 없으면 null
     * @throws IOException if a map read is interrupted or fails at the input layer / 매핑 해석 입력 실패 또는 작업 중단 시
     */
    String unicode(PdfCMap.Code code) throws IOException {
        if (!code.valid) {
            return null;
        }
        String explicit = explicitUnicode(code);
        if (explicit != null) {
            return explicit;
        }
        if (composite != null) {
            return composite.unicode(code);
        }
        String name = type3 == null ? encoding.name((int) code.value) : type3.name((int) code.value);
        String text = PdfGlyphNames.unicode(name, dingbats);
        return text.length() == 0 ? null : text;
    }

    /** Reads the explicit ToUnicode mapping on first use. / 처음 사용할 때 명시 ToUnicode 매핑을 읽는다.
     * @param code original valid font code / 원래 유효한 글꼴 코드
     * @return explicit mapping or null when absent or unreadable / 명시 매핑, 없거나 읽을 수 없으면 null
     * @throws IOException if reading the input fails or is interrupted / 입력 읽기 실패 또는 중단 시
     */
    private String explicitUnicode(PdfCMap.Code code) throws IOException {
        if (!PdfCatalog.missing(unicodeEntry)) {
            try {
                unicodeMap = PdfToUnicode.read(unicodeSource, unicodeEntry, content, offset);
            } catch (PdfException ignored) {
                // 손상한 문자 의미 매핑은 글리프 이름 또는 문자 모음으로 대체한다.
            }
            unicodeEntry = null;
        }
        return unicodeMap == null ? null : unicodeMap.lookup(code.value, code.length);
    }

    /** Retrieves the outline and exact normalized advance for one simple character code. / 단순 문자 코드 하나의 외곽선과 정확한 정규화 전진 폭을 읽는다.
     * @param code unsigned simple-font character code / 부호 없는 단순 글꼴 문자 코드
     * @return shape and text-space advance / 모양과 텍스트 공간 전진 폭
     * @throws IOException on missing glyph resources / 글리프 리소스 누락 시
     */
    Glyph glyph(int code) throws IOException {
        Glyph glyph = glyphs[code];
        if (glyph == null && type3 != null) {
            glyph = type3.glyph(code);
            glyphs[code] = glyph;
        }
        if (glyph == null) {
            String name = encoding.name(code);
            Glyph embedded = type1 == null ? null : PdfType1Outline.glyph(type1, name, content, offset);
            if (trueType != null) {
                int id = trueType.glyphId(code, name, symbolicTrueType);
                embedded = PdfTrueTypeOutline.glyph(trueType, id, content);
            }
            if (cff != null) {
                int id = cff.characters.named(name);
                embedded = PdfType2Outline.glyph(cff, Math.max(0, id), content);
            }
            boolean logical = embedded == null;
            if (logical) {
                String text = PdfGlyphNames.unicode(name, dingbats);
                if (text.length() == 0 || fallback.canDisplayUpTo(text) >= 0) {
                    String mapped = explicitUnicode(new PdfCMap.Code(code, 1, true));
                    if (mapped != null && mapped.length() != 0) {
                        text = mapped;
                    }
                }
                embedded = logicalGlyph(fallback, text, content.fallbackFonts());
            }
            double advance;
            // 명시 폭을 먼저 사용하고 표준 AFM과 설명자 및 대체 폭을 차례로 확인한다.
            if (widths != null && code >= first && code - first < widths.length) {
                advance = widths[code - first] / 1000;
            } else if (standard != null && standard.width(name) >= 0) {
                advance = standard.width(name) / 1000.0;
            } else if (!Double.isNaN(missingWidth)) {
                advance = missingWidth / 1000;
            } else {
                advance = logical && (widths != null || standard != null) ? 0 : embedded.advance;
            }
            glyph = new Glyph(embedded.outline, advance);
            glyphs[code] = glyph;
        }
        return glyph;
    }

    /** Normalized glyph outline and advance, independent of PDF text positioning. / PDF 텍스트 위치와 독립된 정규화 글리프 외곽선과 폭. */
    static final class Glyph {
        /** Upward normalized outline ready for the text rendering matrix. / 텍스트 렌더링 행렬을 적용할 위 방향 정규 외곽선. */
        final Shape outline;
        /** Normalized horizontal advance from PDF widths. / PDF 폭의 정규화 가로 전진값. */
        final double advance;
        /** Horizontal component of a vertical writing origin. / 세로 쓰기 원점의 가로 성분. */
        final double originX;
        /** Vertical component of a vertical writing origin. / 세로 쓰기 원점의 세로 성분. */
        final double originY;
        /** Type 3 font for content-stream glyphs, otherwise null. / 콘텐츠 스트림 글리프의 Type 3 글꼴 또는 null. */
        final PdfType3Font type3;
        /** Optional Type 3 glyph content stream. / 선택 Type 3 글리프 콘텐츠 스트림. */
        final PdfFile.Indirect procedure;
        /** Declared Type 3 width in glyph rather than text space. / 글리프 공간에 선언한 Type 3 폭. */
        final double glyphWidth;

        /** Captures one font-space glyph. / 글꼴 공간의 글리프 하나를 저장한다.
         * @param outline normalized glyph shape / 정규화 글리프 모양
         * @param advance normalized advance / 정규화 전진값
         */
        Glyph(Shape outline, double advance) {
            this(outline, advance, 0, 0);
        }

        /** Captures an outline and its writing-mode-specific metrics. / 외곽선과 쓰기 모드별 메트릭을 저장한다.
         * @param outline normalized glyph shape / 정규화 글리프 모양
         * @param advance normalized writing advance / 정규화 쓰기 전진값
         * @param originX normalized writing origin x relative to horizontal origin / 가로 원점에 대한 정규화 쓰기 원점 x
         * @param originY normalized writing origin y relative to horizontal origin / 가로 원점에 대한 정규화 쓰기 원점 y
         */
        Glyph(Shape outline, double advance, double originX, double originY) {
            this.outline = outline;
            this.advance = advance;
            this.originX = originX;
            this.originY = originY;
            type3 = null;
            procedure = null;
            glyphWidth = 0;
        }

        /** Captures a Type 3 glyph with optional drawing instructions. / 선택 그리기 명령이 있는 Type 3 글리프를 저장한다.
         * @param advance normalized advance / 정규화 전진값
         * @param type3 Type 3 font providing the glyph / 글리프를 제공한 Type 3 글꼴
         * @param procedure optional drawing stream / 선택 그리기 스트림
         * @param glyphWidth declared glyph-space width / 선언한 글리프 공간 폭
         */
        Glyph(double advance, PdfType3Font type3, PdfFile.Indirect procedure, double glyphWidth) {
            outline = null;
            this.advance = advance;
            originX = 0;
            originY = 0;
            this.type3 = type3;
            this.procedure = procedure;
            this.glyphWidth = glyphWidth;
        }
    }
}
