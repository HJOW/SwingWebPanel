package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.util.Map;

/** Resolves a Type 3 glyph's scoped content stream and text-space advance. / Type 3 글리프의 독립 범위 콘텐츠 스트림과 텍스트 공간 전진값을 해석한다. */
final class PdfType3Font {
    /** Owning document for resolving glyph stream references. / 글리프 스트림 참조를 해석할 문서. */
    private final PdfFile file;
    /** Glyph-name mapping from the required encoding. / 필수 인코딩의 글리프 이름 매핑. */
    private final PdfFontEncoding encoding;
    /** Glyph name to CharProcs stream reference map. / 글리프 이름에서 CharProcs 스트림 참조로의 매핑. */
    private final Map<String, PdfObject> procedures;
    /** Code at the start of the PDF width array. / PDF 폭 배열의 시작 코드. */
    private final int first;
    /** Widths in the glyph coordinate system. / 글리프 좌표계의 폭. */
    private final double[] widths;
    /** Font definition location for diagnostics. / 진단에 사용할 글꼴 정의 위치. */
    private final long offset;
    /** Optional glyph resource dictionary, otherwise uses the page scope. / 선택 글리프 리소스 사전, 없으면 쪽 범위를 사용한다. */
    final PdfObject resources;
    /** Conversion from raw glyph coordinates to normalized text space. / 원시 글리프 좌표에서 정규화한 텍스트 공간으로의 변환. */
    final AffineTransform matrix;
    /** Declared boundary in glyph coordinates, or null when unspecified. / 글리프 좌표의 선언 경계 또는 지정하지 않으면 null. */
    final Rectangle2D bounds;

    /** Loads the required Type 3 font dictionary entries without decoding glyph streams. / 글리프 스트림을 디코딩하지 않고 필수 Type 3 글꼴 사전 항목을 읽는다.
     * @param file owning PDF / 원본 PDF
     * @param entries Type 3 font dictionary / Type 3 글꼴 사전
     * @param offset operator source position / 연산자 원본 위치
     * @throws IOException when required font data is missing or invalid / 필수 글꼴 자료가 누락되거나 잘못됐을 때
     */
    PdfType3Font(PdfFile file, Map<String, PdfObject> entries, long offset) throws IOException {
        this.file = file;
        this.offset = offset;
        first = PdfFont.code(file.resolve(entries.get("FirstChar")), "FirstChar", offset);
        int last = PdfFont.code(file.resolve(entries.get("LastChar")), "LastChar", offset);
        if (last < first) {
            throw PdfLexer.error("Reversed PDF Type 3 font width interval", offset);
        }
        widths = PdfColorSpace.numbers(file, file.resolve(entries.get("Widths")), "Type 3 Widths", last - first + 1, null);
        double[] box = PdfColorSpace.numbers(file, file.resolve(entries.get("FontBBox")), "Type 3 FontBBox", 4, null);
        bounds = box[0] == 0 && box[1] == 0 && box[2] == 0 && box[3] == 0 ? null
                : new Rectangle2D.Double(Math.min(box[0], box[2]), Math.min(box[1], box[3]), Math.abs(box[2] - box[0]), Math.abs(box[3] - box[1]));
        matrix = new AffineTransform(PdfColorSpace.numbers(file, file.resolve(entries.get("FontMatrix")), "Type 3 FontMatrix", 6, null));
        PdfObject defined = file.resolve(entries.get("Encoding"));
        if (PdfCatalog.missing(defined)) {
            throw PdfLexer.error("Missing PDF Type 3 Encoding", offset);
        }
        encoding = PdfFontEncoding.read(file, defined, new String[256], offset);
        procedures = PdfCatalog.dictionary(file.resolve(entries.get("CharProcs")), "Type 3 CharProcs");
        resources = file.resolve(entries.get("Resources"));
        if (!PdfCatalog.missing(resources)) {
            PdfCatalog.dictionary(resources, "Type 3 Resources");
        }
    }

    /** Finds a glyph procedure and projects its declared width into horizontal text space. / 글리프 제작 명령을 찾고 선언 폭을 가로 텍스트 공간에 투영한다.
     * @param code unsigned raw glyph code / 부호 없는 원시 글리프 코드
     * @return glyph with optional stream and normalized horizontal advance / 선택 스트림과 정규화한 가로 전진값이 있는 글리프
     * @throws IOException on an invalid CharProcs reference / CharProcs 참조가 잘못됐을 때
     */
    PdfFont.Glyph glyph(int code) throws IOException {
        String name = name(code);
        PdfObject reference = name == null ? null : procedures.get(name);
        PdfFile.Indirect stream = null;
        // 대응하는 이름이 없는 코드는 폭을 유지하되 그리기 스트림을 실행하지 않는다.
        if (!PdfCatalog.missing(reference)) {
            stream = reference.type == PdfObject.Type.REFERENCE ? file.object(reference.reference()) : null;
            if (stream == null || stream.streamOffset < 0) {
                throw PdfLexer.error("Expected PDF Type 3 CharProcs stream /" + name, offset);
            }
        }
        double width = code >= first && code - first < widths.length ? widths[code - first] : 0;
        return new PdfFont.Glyph(width * matrix.getScaleX(), this, stream, width);
    }

    /** Returns the glyph name used for this character code. / 이 문자 코드에서 사용하는 글리프 이름을 반환한다.
     * @param code unsigned Type 3 font code / 부호 없는 Type 3 글꼴 코드
     * @return encoded glyph name or null / 부호화한 글리프 이름 또는 null
     */
    String name(int code) {
        return encoding.name(code);
    }
}
