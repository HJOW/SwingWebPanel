package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.JpegDecoder;

/** Adapts JPEG component decoding to PDF's DCT filter and exact stream boundary. / JPEG 성분 해석을 PDF DCT 필터와 정확한 스트림 경계에 연결한다. */
final class PdfJpeg {
    /** Prevents instantiation of the DCT filter adapter. / DCT 필터 연결기의 인스턴스 생성을 막는다. */
    private PdfJpeg() {
    }

    /** Decodes one complete JPEG frame to uncoloured component bytes for subsequent PDF processing. / 완전한 JPEG 프레임 하나를 후속 PDF 처리용 원본 성분 바이트로 해석한다.
     * @param source encoded stream region / 인코딩 스트림 구간
     * @param parameters DCT filter parameters / DCT 필터 매개변수
     * @param image validated PDF image layout / 검증한 PDF 이미지 배치
     * @return interleaved decoded components / 교차 배치한 디코딩 성분
     * @throws IOException after malformed input, cancellation or unsupported JPEG / 입력 오류·중단·JPEG 미지원 시
     */
    static byte[] decode(PdfFilters.Source source, PdfObject parameters, PdfImage image) throws IOException {
        if (image.precision() != 8) {
            throw PdfLexer.error("PDF DCT requires eight bits per component", source.start);
        }
        PdfObject declared = PdfCatalog.missing(parameters) ? null : parameters.entries().get("ColorTransform");
        int flag = -1;
        if (!PdfCatalog.missing(declared)) {
            long transform = PdfPredictor.parameter(parameters, "ColorTransform", -1);
            // APP14가 없을 때만 기존 디코더가 명시한 변환 값의 범위를 검증한다.
            flag = transform == 0 || transform == 1 ? (int) transform : 2;
        }
        int end = endOfImage(source);
        byte[] encoded = source.start == 0 && end == source.data.length ? source.data : Arrays.copyOfRange(source.data, source.start, end);
        try {
            byte[] data = JpegDecoder.decodeComponents(encoded, image.width, image.height, image.components(), flag);
            source.consumed = end;
            return data;
        } catch (MediaException error) {
            if (error.getKind() == MediaException.Kind.CANCELLED) {
                PdfInput.checkInterrupted();
            }
            PdfException.Kind kind = PdfException.Kind.INVALID_FORMAT;
            if (error.getKind() == MediaException.Kind.TOO_LARGE) {
                kind = PdfException.Kind.LIMIT_EXCEEDED;
            } else if (error.getKind() == MediaException.Kind.UNSUPPORTED_FORMAT) {
                kind = PdfException.Kind.UNSUPPORTED_FEATURE;
            }
            PdfException failure = new PdfException(kind, "PDF DCT decoding failed: " + error.getMessage());
            failure.initCause(error);
            throw failure;
        }
    }

    /** Finds EOI after complete segments and entropy-coded scans, ignoring stuffed bytes and metadata payloads. / 세그먼트와 엔트로피 부호화 스캔을 따라 EOI를 찾으며 채움 바이트와 메타데이터 내용을 건너뛴다.
     * @param source encoded region containing the JPEG member / JPEG 멤버를 포함하는 인코딩 구간
     * @return first byte after EOI / EOI 뒤 첫 바이트 위치
     * @throws IOException if JPEG framing is incomplete or cancelled / JPEG 프레이밍 잘림 또는 중단 시
     */
    private static int endOfImage(PdfFilters.Source source) throws IOException {
        byte[] data = source.data;
        int position = source.start;
        if (position + 2 > source.end || data[position] != (byte) 0xFF || data[position + 1] != (byte) 0xD8) {
            throw PdfLexer.error("Missing PDF JPEG start marker", position);
        }
        position += 2;
        boolean scan = false;
        boolean sawScan = false;
        int checkedAt = position;
        // 마커가 지정한 본문을 건너뛰고, 스캔 안에서는 스터핑하지 않은 마커만 해석한다.
        while (position < source.end) {
            if (position >= checkedAt) {
                PdfInput.checkInterrupted();
                checkedAt = position + 4096;
            }
            if (data[position++] != (byte) 0xFF) {
                if (!scan) {
                    throw PdfLexer.error("Expected PDF JPEG marker", position - 1);
                }
                continue;
            }
            // 마커 앞의 연속 FF 채움 바이트를 건너뛴다.
            while (position < source.end && data[position] == (byte) 0xFF) {
                if ((position++ & 4095) == 0) {
                    PdfInput.checkInterrupted();
                }
            }
            if (position == source.end) {
                break;
            }
            int marker = data[position++] & 255;
            if (marker == 0xD9 && sawScan) {
                return position;
            }
            if ((scan && (marker == 0 || (marker >= 0xD0 && marker <= 0xD7))) || marker == 0x01) {
                continue;
            }
            if (marker < 0xC0 || (marker >= 0xD0 && marker <= 0xD9) || position + 2 > source.end) {
                throw PdfLexer.error("Invalid PDF JPEG marker", position - 1);
            }
            int length = (data[position] & 255) * 256 + (data[position + 1] & 255);
            if (length < 2 || length > source.end - position) {
                throw PdfLexer.error("Truncated PDF JPEG segment", position);
            }
            position += length;
            scan = marker == 0xDA;
            sawScan |= scan;
        }
        throw PdfLexer.error("Missing PDF JPEG end marker", position);
    }
}
