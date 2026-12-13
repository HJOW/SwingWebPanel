package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.ArrayList;
import java.util.List;

/** Separates JPEG 2000 headers from bounded, ordered tile-part payloads. / JPEG 2000 머리부와 구간이 정해진 타일 부분 데이터를 순서대로 분리한다. */
final class PdfJpxCodestream {
    /** Start of tile-part marker. / 타일 부분 시작 마커. */
    private static final int SOT = 0xFF90;
    /** Start of tile-part data marker. / 타일 부분 데이터 시작 마커. */
    private static final int SOD = 0xFF93;
    /** End of codestream marker. / 코드스트림 끝 마커. */
    private static final int EOC = 0xFFD9;
    /** Upper bound for tile-part objects across all tiles. / 모든 타일의 타일 부분 객체 상한. */
    private static final int MAX_PARTS = 32768;
    /** Upper bound for retained header segments across the stream. / 코드스트림에 보관하는 머리부 세그먼트 상한. */
    private static final int MAX_SEGMENTS = 32768;

    /** Frame dimensions and component grids. / 프레임 치수와 성분 격자. */
    final PdfJpxGeometry geometry;
    /** Main header supplemental marker segments in stream order. / 코드스트림 순서대로 모은 주 머리부의 추가 마커 세그먼트. */
    final List<Segment> mainSegments = new ArrayList<Segment>();
    /** Tiles indexed by SIZ raster order. / SIZ 래스터 순서로 찾는 타일. */
    final Tile[] tiles;
    /** Optional paired horizontal and vertical CRG fractions, packed by component. / 성분별로 묶은 선택 가로·세로 CRG 분수. */
    int[] registration;
    /** Main header defaults for the Part 2 transform, if advertised. / 선언한 경우 2부 변환의 주 머리부 기본값. */
    private PdfJpxMct.Header defaultTransform;
    /** Number of stored supplemental segments used to bound memory. / 메모리 사용을 제한하는 보관 추가 세그먼트 수. */
    private int segmentCount;
    /** Whether packet headers are packed in main-header PPM segments. / 패킷 머리부를 주 머리부의 PPM 세그먼트에 모았는지 여부. */
    private boolean mainPackedHeaders;

    /** Prepares storage for the complete set of expected tiles. / 예상하는 타일 전체의 저장소를 준비한다.
     * @param geometry parsed SIZ frame / 해석한 SIZ 프레임
     */
    private PdfJpxCodestream(PdfJpxGeometry geometry) {
        this.geometry = geometry;
        tiles = new Tile[geometry.across * geometry.down];
    }

    /** Reads the main header and every tile part from a raw or boxed JPEG 2000 source. / 원시 또는 상자형 JPEG 2000에서 주 머리부와 모든 타일 부분을 읽는다.
     * @param container parsed source with one codestream / 코드스트림 하나가 있는 해석한 원본
     * @return framed codestream with coding options for every tile / 모든 타일의 부호화 옵션이 있는 구간별 코드스트림
     * @throws PdfException on invalid markers, inconsistent tile parts, or resource limits / 마커 오류·타일 부분 불일치 또는 자원 한도 초과 시
     */
    static PdfJpxCodestream read(PdfJpxContainer container) throws PdfException {
        PdfJpxCursor input = container.codestream();
        PdfJpxGeometry geometry = PdfJpxGeometry.read(input, container);
        PdfJpxCodestream result = new PdfJpxCodestream(geometry);
        PdfJpxOptions main = new PdfJpxOptions(geometry.components.length);
        result.header(input, SOT, main, result.mainSegments);
        PdfJpxOptions.Effective defaults = main.resolve(null);
        result.requireMctCapability(defaults);
        if (geometry.hasMct()) {
            result.defaultTransform = new PdfJpxMct.Header(result.mainSegments);
        }
        int sequence = 0;
        // 코드스트림 순서로 타일 부분을 읽되 각 타일의 별도 순서를 유지한다.
        while (nextMarker(input) != EOC) {
            if (sequence == MAX_PARTS) {
                throw PdfLexer.limit("Too many PDF JPEG 2000 tile parts", input.position());
            }
            result.part(input, main, defaults, sequence++);
        }
        input.u16();
        if (input.remaining() != 0) {
            throw PdfLexer.error("Unexpected data after PDF JPEG 2000 EOC", input.position());
        }
        // 모든 타일이 있고 선언한 부분 수와 읽은 수가 같은지 확인한다.
        for (Tile tile : result.tiles) {
            if (tile == null || (tile.declaredParts != 0 && tile.declaredParts != tile.parts.size())) {
                throw PdfLexer.error("Missing PDF JPEG 2000 tile parts", input.position());
            }
        }
        return result;
    }

    /** Reads one SOT header and its complete tile part. / SOT 머리부 한 개와 해당 타일 부분 전체를 읽는다.
     * @param input shared codestream cursor / 공유 코드스트림 커서
     * @param main main coding and quantization options / 주 부호화·양자화 옵션
     * @param defaults resolved default tile options / 계산한 기본 타일 옵션
     * @param sequence zero-based part index in the codestream / 0부터 세는 코드스트림 타일 부분 번호
     * @throws PdfException if the part boundary, tile index or sequence is invalid / 부분 경계나 타일 색인·순서가 잘못되었을 때
     */
    private void part(PdfJpxCursor input, PdfJpxOptions main, PdfJpxOptions.Effective defaults, int sequence)
            throws PdfException {
        int start = input.position();
        if (input.u16() != SOT || input.u16() != 10) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 SOT marker or length", start);
        }
        int tileIndex = input.u16();
        long length = input.u32();
        int index = input.u8();
        int declared = input.u8();
        if (tileIndex >= tiles.length || index == 255 || (declared != 0 && index >= declared)) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 tile or tile part index", start);
        }
        Tile tile = tiles[tileIndex];
        if (tile == null) {
            tile = new Tile();
            tiles[tileIndex] = tile;
        }
        if (index != tile.parts.size() || (tile.declaredParts != 0 &&
                (index >= tile.declaredParts || (declared != 0 && tile.declaredParts != declared)))) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 tile part sequence", start);
        }
        if (declared != 0) {
            tile.declaredParts = declared;
        }
        // Psot가 0이면 마지막 EOC 두 바이트를 제외한 전체 구간을 사용한다.
        long bytes = length == 0 ? input.remaining() - 2 : length - 12;
        if (bytes < 2 || bytes > input.remaining() - 2) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 tile part length", start);
        }
        PdfJpxCursor contents = input.take((int) bytes);
        if (length == 0 && input.peek16() != EOC) {
            throw PdfLexer.error("Missing PDF JPEG 2000 EOC after unbounded tile part", input.position());
        }
        List<Segment> markers = new ArrayList<Segment>();
        PdfJpxOptions setup = index == 0 ? new PdfJpxOptions(geometry.components.length) : null;
        boolean overrides = header(contents, SOD, setup, markers);
        contents.u16();
        if (length == 0) {
            checkLastPart(contents.copy());
        }
        if (index == 0) {
            tile.options = overrides ? setup.resolve(main) : defaults;
            requireMctCapability(tile.options);
            if (tile.options.coding.arrayTransform) {
                if (defaultTransform.outputDepths == null) {
                    throw PdfLexer.error("Missing PDF JPEG 2000 CBD marker", start);
                }
                tile.transform = new PdfJpxMct.Header(markers).resolve(defaultTransform, geometry.components.length,
                        defaultTransform.outputDepths.length);
            }
        }
        tile.parts.add(new Part(sequence, contents, markers));
    }

    /** Checks that an unspecified tile-part length cannot hide another boundary. / 길이가 지정되지 않은 타일 부분에서 다른 경계가 숨지 않았는지 확인한다.
     * @param input independent cursor after SOD and before the terminal EOC / SOD 뒤와 마지막 EOC 사이의 독립 커서
     * @throws PdfException if a premature SOT/EOC or malformed SOP is found / 이른 SOT·EOC나 잘못된 SOP가 발견되었을 때
     */
    private static void checkLastPart(PdfJpxCursor input) throws PdfException {
        // SOP의 순번 바이트는 산술 데이터와 달라 마커처럼 보일 수 있다.
        while (input.remaining() >= 2) {
            int candidate = input.peek16();
            if (candidate == SOT || candidate == EOC) {
                throw PdfLexer.error("PDF JPEG 2000 zero length tile part must be last", input.position());
            }
            if (candidate == 0xFF91) {
                input.u16();
                if (input.u16() != 4) {
                    throw PdfLexer.error("Invalid PDF JPEG 2000 SOP length", input.position() - 2);
                }
                input.u16();
            } else {
                input.u8();
            }
        }
    }

    /** Reads the segments preceding the supplied header delimiter. / 주어진 머리부 구분 마커까지 세그먼트를 읽는다.
     * @param input cursor restricted to the containing stream or tile part / 스트림 또는 타일 부분으로 제한한 커서
     * @param end next delimiter, consumed by the caller / 호출자가 읽을 다음 구분 마커
     * @param options coding parameters, or null in later parts of a tile / 부호화 매개변수, 타일의 뒤 부분에서는 null
     * @param retained marker segments needed by later decoding stages / 디코딩 후속 단계가 사용할 마커 세그먼트
     * @return whether this header defines any coding options / 이 머리부에 부호화 옵션이 있는지 여부
     * @throws PdfException on malformed, unsupported or misplaced markers / 마커가 잘못되었거나 미지원이거나 위치가 잘못되었을 때
     */
    private boolean header(PdfJpxCursor input, int end, PdfJpxOptions options, List<Segment> retained) throws PdfException {
        boolean overrides = false;
        boolean main = end == SOT;
        // 각 마커의 길이만큼만 제한 구간을 열어 뒤 마커와 혼동하지 않는다.
        for (int code = nextMarker(input); code != end; code = nextMarker(input)) {
            int start = input.position();
            input.u16();
            if (code >= 0xFF30 && code <= 0xFF3F) {
                continue;
            }
            if (code < 0xFF50 || code >= 0xFF90 || code == 0xFF51) {
                throw PdfLexer.error("Unexpected PDF JPEG 2000 header marker", start);
            }
            PdfJpxCursor fields = input.take(input.u16() - 2);
            if (options != null && options.read(code, fields)) {
                overrides = true;
                continue;
            }
            switch (code) {
                case 0xFF64: // 주석의 내용은 화소 복원에 필요하지 않다.
                    break;
                case 0xFF63: // 성분 등록은 한 번만 읽고 렌더링에서 적용한다.
                    if (!main || registration != null || fields.remaining() != 4 * geometry.components.length) {
                        throw PdfLexer.error("Invalid PDF JPEG 2000 component registration marker", start);
                    }
                    registration = new int[geometry.components.length];
                    // 성분마다 한 쌍인 16비트 분수를 정수 하나에 보관한다.
                    for (int i = 0; i < registration.length; i++) {
                        registration[i] = (int) fields.u32();
                    }
                    break;
                case 0xFF55: case 0xFF57: case 0xFF60: // TLM, PLM, PPM
                    if (!main) {
                        throw PdfLexer.error("Main PDF JPEG 2000 marker in tile header", start);
                    }
                    if (code == 0xFF60) {
                        mainPackedHeaders = true;
                    }
                    retain(retained, code, fields);
                    break;
                case 0xFF58: case 0xFF61: // PLT, PPT
                    if (main) {
                        throw PdfLexer.error("Tile PDF JPEG 2000 marker in main header", start);
                    }
                    if (code == 0xFF61 && mainPackedHeaders) {
                        throw PdfLexer.error("Mixed PDF JPEG 2000 PPM and PPT markers", start);
                    }
                    retain(retained, code, fields);
                    break;
                case 0xFF52: case 0xFF53: case 0xFF5C: case 0xFF5D: case 0xFF5E:
                    throw PdfLexer.error("PDF JPEG 2000 parameter in later tile part", start);
                case 0xFF5F: // POC
                    retain(retained, code, fields);
                    break;
                case PdfJpxMct.CBD:
                    if (!main) {
                        throw PdfLexer.error("PDF JPEG 2000 CBD outside the main header", start);
                    }
                    // CBD와 배열 변환 선언은 모두 Rsiz의 기능 비트를 요구한다.
                case PdfJpxMct.MCT: case PdfJpxMct.MCC: case PdfJpxMct.MCO:
                    if (!geometry.hasMct() || options == null) {
                        throw PdfLexer.error("Misplaced or undeclared PDF JPEG 2000 multiple component marker", start);
                    }
                    retain(retained, code, fields);
                    break;
                case PdfJpxNlt.MARKER:
                    if (!geometry.hasNlt() || options == null) {
                        throw PdfLexer.error("Misplaced or undeclared PDF JPEG 2000 non-linearity marker", start);
                    }
                    retain(retained, code, fields);
                    break;
                default:
                    throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE,
                            "Unsupported PDF JPEG 2000 header marker: " + Integer.toHexString(code));
            }
        }
        return overrides;
    }

    /** Returns the pre-NLT output depth declarations if CBD was supplied. / CBD가 제공되면 NLT 전의 출력 정밀도 선언을 반환한다.
     * @return packed output depth fields or null / 출력 정밀도 필드 또는 null
     */
    int[] outputDepths() {
        return defaultTransform == null ? null : defaultTransform.outputDepths;
    }

    /** Verifies a tile can select the array transform only when advertised by SIZ. / SIZ가 선언한 경우에만 타일이 배열 변환을 선택하는지 확인한다.
     * @param options effective tile options / 적용할 타일 설정
     * @throws PdfException when COD selects an unadvertised transform / COD가 선언하지 않은 변환을 선택할 때
     */
    private void requireMctCapability(PdfJpxOptions.Effective options) throws PdfException {
        if (options.coding.arrayTransform && !geometry.hasMct()) {
            throw PdfLexer.error("Undeclared PDF JPEG 2000 array component transform", 0);
        }
    }

    /** Records bounded auxiliary fields for a later packet or component decoder. / 후속 패킷 또는 성분 디코더에 구간을 제한한 추가 필드를 보관한다.
     * @param list header where the segment appeared / 세그먼트가 나온 머리부
     * @param code segment marker number / 세그먼트의 마커 번호
     * @param fields bounded marker parameters / 구간을 제한한 마커 매개변수
     * @throws PdfException on excessive header metadata / 머리부 메타데이터가 너무 많을 때
     */
    private void retain(List<Segment> list, int code, PdfJpxCursor fields) throws PdfException {
        if (segmentCount++ == MAX_SEGMENTS) {
            throw PdfLexer.limit("Too many PDF JPEG 2000 header segments", fields.position());
        }
        list.add(new Segment(code, fields));
    }

    /** Finds the next marker, allowing marker fill bytes outside packet data. / 패킷 데이터 밖에서 마커 채움 바이트를 허용하며 다음 마커를 찾는다.
     * @param input current header cursor / 현재 머리부 커서
     * @return marker without consuming its two bytes / 두 바이트를 소비하지 않고 찾은 마커
     * @throws PdfException if the marker is truncated / 마커가 잘렸을 때
     */
    private static int nextMarker(PdfJpxCursor input) throws PdfException {
        // 연속된 FF는 마지막 바이트만 마커의 첫 바이트로 남긴다.
        while (input.peek16() == 0xFFFF) {
            input.u8();
        }
        return input.peek16();
    }

    /** Stores effective options and the parts of one tile. / 한 타일의 최종 설정과 각 부분을 보관한다. */
    static final class Tile {
        /** Tile-level settings inherited and overridden by its first part. / 첫 부분에서 상속하고 재정의한 타일 설정. */
        PdfJpxOptions.Effective options;
        /** Resolved Part 2 component transform for this tile, or null when absent. / 이 타일의 적용 2부 성분 변환, 없으면 null. */
        PdfJpxMct transform;
        /** Consecutive parts of this tile even if interleaved with other tiles. / 다른 타일과 교차하더라도 순서대로 모은 이 타일의 부분. */
        final List<Part> parts = new ArrayList<Part>();
        /** Number of expected parts if declared in any SOT, otherwise zero. / SOT에 선언되면 예상 부분 수, 아니면 0. */
        private int declaredParts;
    }

    /** Stores the byte ranges for one tile part and its supplemental markers. / 타일 부분 한 개의 바이트 구간과 추가 마커를 보관한다. */
    static final class Part {
        /** Part number in the entire stream, used for main packed packet headers. / 주 머리부의 모아 둔 패킷 머리부를 찾는 데 쓰는 전체 스트림의 부분 번호. */
        final int sequence;
        /** Encoded packets within this tile part. / 이 타일 부분에 포함된 인코딩 패킷. */
        final PdfJpxCursor packets;
        /** Supplemental markers in this part's header. / 이 부분의 머리부에 있는 추가 마커. */
        final List<Segment> segments;

        /** Stores the part's byte ranges and position in the stream. / 이 부분의 바이트 구간과 스트림 내 위치를 보관한다.
         * @param sequence zero-based part order across all tiles / 모든 타일에서 0부터 세는 부분 순서
         * @param packets bounded packet data / 구간을 제한한 패킷 데이터
         * @param segments supplemental marker segments / 추가 마커 세그먼트
         */
        private Part(int sequence, PdfJpxCursor packets, List<Segment> segments) {
            this.sequence = sequence;
            this.packets = packets;
            this.segments = segments;
        }
    }

    /** Holds the untouched body of one supplemental marker. / 추가 마커 한 개의 원래 본문을 보관한다. */
    static final class Segment {
        /** Two-byte marker number. / 두 바이트 마커 번호. */
        final int code;
        /** Bounded marker body excluding the marker and length. / 마커와 길이를 제외한 구간이 제한된 마커 본문. */
        final PdfJpxCursor fields;

        /** Stores the body without copying its bytes. / 본문 바이트를 복사하지 않고 보관한다.
         * @param code marker number / 마커 번호
         * @param fields bounded marker body / 구간을 제한한 마커 본문
         */
        private Segment(int code, PdfJpxCursor fields) {
            this.code = code;
            this.fields = fields;
        }
    }
}
