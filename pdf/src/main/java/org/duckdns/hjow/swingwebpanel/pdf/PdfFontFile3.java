package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Map;

/** Dispatches PDF FontFile3 streams to the appropriate CFF1 or TrueType decoder. / PDF FontFile3 스트림을 해당 CFF1 또는 TrueType 디코더에 연결한다. */
final class PdfFontFile3 {
    /** Maximum decoded bytes for one embedded program. / 내장 프로그램 하나의 최대 디코딩 바이트. */
    private static final int MAX_BYTES = 8 * 1024 * 1024;
    /** Embedded CFF1 program, present for CFF outlines. / CFF 외곽선이면 내장 CFF1 프로그램. */
    final PdfCffProgram cff;
    /** Embedded TrueType program, present for glyf outlines. / glyf 외곽선이면 내장 TrueType 프로그램. */
    final PdfTrueTypeFont trueType;

    /** Opens a compact or sfnt-wrapped font stream. / 압축 또는 sfnt로 감싼 글꼴 스트림을 연다.
     * @param file source PDF / 원본 PDF
     * @param reference FontFile3 stream reference / FontFile3 스트림 참조
     * @param subtype PDF font dictionary subtype / PDF 글꼴 사전 하위 유형
     * @param name expected PostScript name without a PDF subset prefix / PDF 서브셋 접두부 없는 기대 PostScript 이름
     * @param content shared page font allowance / 공유 쪽 글꼴 한도
     * @param offset position of the selection operator / 선택 연산자 위치
     * @throws IOException when the program is damaged or unsupported / 프로그램이 손상되거나 미지원일 때
     */
    PdfFontFile3(PdfFile file, PdfObject reference, String subtype, String name, PdfContent content, long offset) throws IOException {
        PdfFile.Indirect stream = reference.type == PdfObject.Type.REFERENCE ? file.object(reference.reference()) : null;
        if (stream == null || stream.streamOffset < 0) {
            throw PdfLexer.error("Expected PDF FontFile3 stream", offset);
        }
        Map<String, PdfObject> dictionary = PdfCatalog.dictionary(stream.value, "FontFile3");
        PdfObject format = file.resolve(dictionary.get("Subtype"));
        if (format == null || format.type != PdfObject.Type.NAME) {
            throw PdfLexer.error("Missing PDF FontFile3 stream subtype", stream.streamOffset);
        }
        boolean type1 = "Type1".equals(subtype) || "MMType1".equals(subtype);
        boolean cid1 = "CIDFontType0".equals(subtype);
        boolean glyf = "TrueType".equals(subtype) || "CIDFontType2".equals(subtype);
        String kind = format.name();
        if (!("Type1C".equals(kind) && type1 || "CIDFontType0C".equals(kind) && cid1
                || "OpenType".equals(kind) && (glyf || type1 || cid1))) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF FontFile3 /" + kind + " for /" + subtype);
        }
        byte[] bytes = file.decodedStream(stream, MAX_BYTES);
        content.chargeFontBytes(bytes.length, stream.streamOffset);
        // OpenType은 sfnt 내부 표를 선택하고 압축 형식은 직접 CFF 표로 해석한다.
        if ("OpenType".equals(kind)) {
            PdfSfnt sfnt = new PdfSfnt(bytes, stream.streamOffset);
            if (glyf) {
                trueType = new PdfTrueTypeFont(sfnt);
                cff = null;
            } else {
                if (sfnt.table("CFF ") == null && sfnt.table("CFF2") != null) {
                    throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF OpenType CFF2 table");
                }
                sfnt.required("cmap");
                cff = new PdfCffProgram(sfnt.required("CFF "), name);
                trueType = null;
            }
        } else {
            cff = new PdfCffProgram(PdfSfnt.Table.wrap(bytes, stream.streamOffset), name);
            trueType = null;
        }
        if (type1 && cff != null && cff.cidKeyed) {
            throw PdfLexer.error("CID-keyed PDF CFF requires a CIDFont", stream.streamOffset);
        }
    }
}
