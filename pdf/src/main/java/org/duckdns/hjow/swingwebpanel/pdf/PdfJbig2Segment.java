package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.TreeMap;

/** Describes one bounded segment in a PDF-embedded JBIG2 page or global stream. / PDF 내장 JBIG2의 쪽 또는 전역 스트림에서 한도를 정한 세그먼트 하나를 나타낸다. */
final class PdfJbig2Segment {
    /** The immediate generic region may declare an unknown data length. / 즉시 일반 영역은 데이터 길이를 미지정으로 선언할 수 있다. */
    static final int IMMEDIATE_GENERIC = 38;
    /** Page information starts the logical page sequence. / 쪽 정보는 논리적인 쪽 순서를 시작한다. */
    static final int PAGE_INFORMATION = 48;
    /** End of a stripe, stored in the image stream. / 이미지 스트림에 있는 줄무늬의 끝. */
    static final int END_STRIPE = 50;
    /** Advisory global or page profile list. / 권고 전역 또는 쪽 프로필 목록. */
    static final int PROFILES = 52;
    /** An extension segment can refer to any other segment type. / 확장 세그먼트는 다른 모든 세그먼트 유형을 참조할 수 있다. */
    static final int EXTENSION = 62;
    /** Length sentinel and maximum four-byte unsigned value. / 길이 미지정 표시 및 부호 없는 4바이트의 최대값. */
    private static final long UNKNOWN = 0xffffffffL;
    /** Maximum number of segment objects for one image and its global stream. / 이미지와 전역 스트림의 최대 세그먼트 수. */
    private static final int MAX_SEGMENTS = 8192;
    /** Combined count of references for the entire graph. / 전체 그래프를 합친 최대 참조 수. */
    private static final int MAX_REFERENCES = 65536;

    /** Unsigned segment number used to order references and rendering. / 참조와 렌더링 순서에 쓰는 부호 없는 세그먼트 번호. */
    final long number;
    /** Segment type in the low six header flag bits. / 머리부 플래그 하위 6비트의 세그먼트 유형. */
    final int type;
    /** Page association, or zero for global segments. / 쪽 연관 번호, 전역 세그먼트는 0. */
    final long page;
    /** Declared references in field order, bound when both inputs have been read. / 두 입력을 읽은 뒤 연결한 원래 필드 순서의 참조 목록. */
    final PdfJbig2Segment[] references;
    /** Actual row count declared by a streaming segment, or negative for a known length. / 스트리밍 세그먼트에 선언한 실제 행 수, 길이를 지정했으면 음수. */
    final long rows;
    /** Data range excluding any appended streaming row count. / 스트리밍 행 수 꼬리 필드를 뺀 데이터 구간. */
    private final Cursor payload;
    /** Numbers of referenced segments before binding. / 연결 전 참조 세그먼트의 번호. */
    private long[] referenceNumbers;
    /** Whether a non-extension segment already used this intermediate bitmap. / 확장이 아닌 세그먼트가 이 중간 비트맵을 이미 사용했는지 여부. */
    private boolean usedIntermediate;

    /** Records a segment distinctly from the directory of resolved references. / 참조 목록을 연결하기 전에 세그먼트를 개별 저장한다.
     * @param number segment number / 세그먼트 번호
     * @param type segment kind / 세그먼트 종류
     * @param page page association or zero / 쪽 연관 번호 또는 0
     * @param referenceNumbers unsigned identifiers / 부호 없는 식별자
     * @param rows actual streaming row count or negative / 실제 스트리밍 행 수 또는 음수
     * @param payload bounded segment data / 범위가 있는 세그먼트 데이터
     */
    private PdfJbig2Segment(long number, int type, long page, long[] referenceNumbers, long rows, Cursor payload) {
        this.number = number;
        this.type = type;
        this.page = page;
        this.referenceNumbers = referenceNumbers;
        this.references = new PdfJbig2Segment[referenceNumbers.length];
        this.rows = rows;
        this.payload = payload;
    }

    /** Returns a fresh reading position over this segment's immutable data. / 이 세그먼트의 불변 데이터에 대한 새 읽기 위치를 반환한다.
     * @return segment data cursor / 세그먼트 데이터 커서
     */
    Cursor data() {
        return new Cursor(payload.bytes, payload.position, payload.end);
    }

    /** Indicates that this region is decoded for a later refinement instead of direct painting. / 직접 그리기 대신 이후 개선에 쓰도록 해석하는 영역인지 반환한다.
     * @return whether the segment holds an intermediate bitmap / 세그먼트가 중간 비트맵을 담는지 여부
     */
    boolean isIntermediate() {
        return isIntermediate(type);
    }

    /** Indicates that a later refinement will use this bitmap. / 이후 개선이 이 비트맵을 사용하는지 반환한다.
     * @return whether the intermediate bitmap must be retained / 중간 비트맵을 유지해야 하는지 여부
     */
    boolean needsAuxiliaryBitmap() {
        return usedIntermediate;
    }

    /** Collects the separate PDF streams and validates references in segment number order. / 개별 PDF 스트림을 모으고 세그먼트 번호 순서로 참조를 검증한다.
     * @param pageBytes PDF image's page-associated segments / PDF 이미지의 쪽 연관 세그먼트
     * @param globals optional globals stream bytes / 선택 전역 스트림 바이트
     * @return all segments in decoding order / 디코딩 순서의 모든 세그먼트
     * @throws IOException on invalid framing, references or limits / 프레이밍·참조 오류 또는 한도 초과 시
     */
    static PdfJbig2Segment[] read(byte[] pageBytes, byte[] globals) throws IOException {
        Directory directory = new Directory();
        if (globals != null) {
            directory.parse(globals, true);
        }
        directory.parse(pageBytes, false);
        return directory.bind();
    }

    /** Tracks headers by unsigned number before validating the complete embedded graph. / 전체 내장 참조 그래프를 검증하기 전에 부호 없는 번호로 머리부를 추적한다. */
    private static final class Directory {
        /** Segments in implementation-independent number order. / 구현과 무관한 번호 순서의 세그먼트. */
        private final TreeMap<Long, PdfJbig2Segment> segments = new TreeMap<Long, PdfJbig2Segment>();
        /** Number of reference fields that may still be read. / 남은 참조 필드 수 한도. */
        private int referencesLeft = MAX_REFERENCES;
        /** The image stream's single nonzero page number, when encountered. / 읽었을 때의 이미지 스트림 내 유일한 0이 아닌 쪽 번호. */
        private long pageNumber;

        /** Starts an empty directory for one PDF image. / PDF 이미지 하나의 빈 목록을 시작한다. */
        Directory() {
        }

        /** Walks segment headers and reserves their bounded payloads without copying. / 세그먼트 머리부를 순회하고 본문을 복사 없이 한정한다.
         * @param bytes embedded segments without a file header / 파일 머리부가 없는 내장 세그먼트
         * @param global whether these are unassociated segments / 쪽이 지정되지 않은 세그먼트인지 여부
         * @throws IOException on invalid framing, excessive work or cancellation / 프레이밍 오류·과도한 작업 또는 중단 시
         */
        void parse(byte[] bytes, boolean global) throws IOException {
            Cursor input = new Cursor(bytes, 0, bytes.length);
            // 본문 길이만큼 건너뛰며 다음 머리부 위치를 구한다.
            while (input.remaining() != 0) {
                PdfInput.checkInterrupted();
                int start = input.position;
                if (segments.size() == MAX_SEGMENTS) {
                    throw PdfLexer.limit("Too many PDF JBIG2 segments", start);
                }
                long number = input.read(4);
                int flags = (int) input.read(1);
                int type = flags & 63;
                long[] refs = readReferences(input, number);
                long page = input.read((flags & 64) == 0 ? 1 : 4);
                validatePage(type, page, global, start);
                long length = input.read(4);
                long rows = -1;
                Cursor payload;
                if (length == UNKNOWN && type == IMMEDIATE_GENERIC) {
                    int size = streamingLength(input);
                    payload = input.take(size);
                    rows = input.read(4);
                    Cursor region = new Cursor(bytes, payload.position, payload.end);
                    region.skip(4);
                    if (rows > region.read(4)) {
                        throw PdfLexer.error("PDF JBIG2 streaming row count exceeds the declared height", input.position - 4);
                    }
                } else {
                    if (length > input.remaining()) {
                        throw PdfLexer.error("Invalid PDF JBIG2 segment length", input.position - 4);
                    }
                    payload = input.take((int) length);
                }
                PdfJbig2Segment segment = new PdfJbig2Segment(number, type, page, refs, rows, payload);
                if (segments.put(Long.valueOf(number), segment) != null) {
                    throw PdfLexer.error("Duplicate PDF JBIG2 segment number", start);
                }
            }
        }

        /** Reads the short or extended referred-to segment fields. / 짧거나 확장한 참조 세그먼트 필드를 읽는다.
         * @param input cursor at the referred-to count / 참조 수 필드에 놓인 커서
         * @param number current unsigned segment number / 현재 부호 없는 세그먼트 번호
         * @return identifiers in the same order as encoded / 원래 순서의 식별자
         * @throws PdfException on an incorrect count or reference / 수 또는 참조 오류 시
         */
        private long[] readReferences(Cursor input, long number) throws PdfException {
            int marker = (int) input.read(1);
            int count = marker >>> 5;
            boolean extended = count == 7;
            if (extended) {
                count = ((marker & 31) << 24) | (int) input.read(3);
            } else if (count > 4) {
                throw PdfLexer.error("Invalid PDF JBIG2 referred-to segment count", input.position - 1);
            }
            if (count > referencesLeft) {
                throw PdfLexer.limit("Too many PDF JBIG2 segment references", input.position);
            }
            referencesLeft -= count;
            if (extended) {
                input.skip((count + 8) / 8);
            }
            long[] refs = new long[count];
            int bytes = number <= 256 ? 1 : number <= 65536 ? 2 : 4;
            // 참조 번호 필드의 너비는 현재 세그먼트 번호가 결정한다.
            for (int i = 0; i < count; i++) {
                refs[i] = input.read(bytes);
                if (refs[i] >= number) {
                    throw PdfLexer.error("PDF JBIG2 reference must have a lower segment number", input.position - bytes);
                }
            }
            return refs;
        }

        /** Checks that the PDF stream contains only its respective segment group. / PDF 스트림이 각각에 속하는 세그먼트만 담고 있는지 확인한다.
         * @param type segment kind / 세그먼트 종류
         * @param page declared unsigned page association / 선언한 부호 없는 쪽 연관 번호
         * @param global whether this is the globals stream / 전역 세그먼트 스트림인지 여부
         * @param offset segment header offset / 세그먼트 머리부 위치
         * @throws PdfException on a reserved kind, standalone marker or inconsistent page / 예약 종류·독립 파일 표식 또는 쪽 불일치 시
         */
        private void validatePage(int type, long page, boolean global, int offset) throws PdfException {
            if (type == 49 || type == 51) {
                throw PdfLexer.error("Standalone end segment in PDF JBIG2 data", offset);
            }
            if (type != 0 && type != 16 && type != PAGE_INFORMATION && type != END_STRIPE && type != PROFILES && type != 53
                    && type != EXTENSION && !isRegion(type)) {
                throw PdfLexer.error("Reserved PDF JBIG2 segment type " + type, offset);
            }
            if ((global && (page != 0 || isRegion(type) || type == PAGE_INFORMATION || type == END_STRIPE))
                    || (!global && (page == 0 || pageNumber != 0 && pageNumber != page))) {
                throw PdfLexer.error("Invalid PDF JBIG2 segment page association", offset);
            }
            if (!global) {
                pageNumber = page;
            }
        }

        /** Resolves lower-numbered references and checks the page information position. / 작은 번호의 참조를 연결하고 쪽 정보의 위치를 확인한다.
         * @return complete ordered segment directory / 완전히 연결한 세그먼트 순서
         * @throws IOException on missing references or page information / 참조나 쪽 정보 누락 시
         */
        PdfJbig2Segment[] bind() throws IOException {
            boolean foundPage = false;
            boolean globalProfiles = false;
            boolean pageProfiles = false;
            // 내장 스트림의 물리 배치와 별개로 번호 순서대로 쪽 정보를 확인한다.
            for (PdfJbig2Segment segment : segments.values()) {
                PdfInput.checkInterrupted();
                if (segment.page != 0 && segment.type == PAGE_INFORMATION) {
                    if (foundPage) {
                        throw PdfLexer.error("Duplicate PDF JBIG2 page information", segment.payload.position);
                    }
                    foundPage = true;
                } else if (segment.page != 0 && !foundPage) {
                    throw PdfLexer.error("Missing PDF JBIG2 page information before page segments", segment.payload.position);
                }
                // 프로필이 있다면 전역 프로필이 가장 먼저 선언되고 쪽의 목록은 하나만 이어질 수 있다.
                if (segment.type == PROFILES) {
                    if (segment.page == 0 && segment == segments.firstEntry().getValue()) {
                        globalProfiles = true;
                    } else if (segment.page != 0 && globalProfiles && !pageProfiles) {
                        pageProfiles = true;
                    } else {
                        throw PdfLexer.error("Invalid PDF JBIG2 profile segment placement", segment.payload.position);
                    }
                }
                segment.bindReferences(segments);
            }
            if (!foundPage) {
                throw PdfLexer.error("Missing PDF JBIG2 page information", 0);
            }
            return segments.values().toArray(new PdfJbig2Segment[segments.size()]);
        }
    }

    /** Resolves references and checks the T.88 reference kind and cardinality constraints. / 참조를 연결하고 T.88의 참조 종류 및 개수 제약을 확인한다.
     * @param segments complete segment directory / 전체 세그먼트 목록
     * @throws PdfException when a reference is unavailable or inappropriate / 참조가 없거나 적합하지 않을 때
     */
    private void bindReferences(TreeMap<Long, PdfJbig2Segment> segments) throws PdfException {
        int tables = 0;
        // 기존 참조 번호 순서대로 사전, 표 및 중간 영역을 연결한다.
        for (int i = 0; i < references.length; i++) {
            PdfJbig2Segment target = segments.get(Long.valueOf(referenceNumbers[i]));
            if (target == null || target.page != 0 && target.page != page) {
                throw PdfLexer.error("Missing or inaccessible PDF JBIG2 segment reference", payload.position);
            }
            if (!acceptsReference(type, target.type)) {
                throw PdfLexer.error("Incompatible PDF JBIG2 segment reference type", payload.position);
            }
            if (type != EXTENSION && isIntermediate(target.type)) {
                if (target.usedIntermediate) {
                    throw PdfLexer.error("Repeated reference to an intermediate PDF JBIG2 region", payload.position);
                }
                target.usedIntermediate = true;
            }
            if (target.type == 53) {
                tables++;
            }
            references[i] = target;
        }
        if (type == 0 && tables > 4 || isText(type) && tables > 8 || isHalftone(type) && references.length != 1
                || type == 40 && references.length != 1 || (type == 42 || type == 43) && references.length > 1) {
            throw PdfLexer.error("Invalid PDF JBIG2 segment reference count for type " + type, payload.position);
        }
        referenceNumbers = null;
    }

    /** Indicates whether the given target has a valid type for the referring segment. / 참조를 받는 대상이 현재 세그먼트에 적합한 종류인지 반환한다.
     * @param type referring segment type / 참조하는 세그먼트 유형
     * @param target target segment type / 대상 세그먼트 유형
     * @return true if this type pairing can be used / 이 유형 조합을 쓸 수 있으면 true
     */
    private static boolean acceptsReference(int type, int target) {
        if (type == 0 || isText(type)) {
            return target == 0 || target == 53;
        }
        if (isHalftone(type)) {
            return target == 16;
        }
        if (type == 40 || type == 42 || type == 43) {
            return isIntermediate(target);
        }
        return type == EXTENSION;
    }

    /** Recognizes bitmap region types without including dictionaries. / 사전을 제외한 비트맵 영역 유형인지 확인한다.
     * @param type segment type / 세그먼트 유형
     * @return whether it encodes a bitmap region / 비트맵 영역을 부호화하는지 여부
     */
    private static boolean isRegion(int type) {
        return isText(type) || isHalftone(type) || type == 36 || type == 38 || type == 39 || type == 40 || type == 42 || type == 43;
    }

    /** Recognizes symbol placement regions. / 심벌 배치 영역인지 확인한다.
     * @param type segment type / 세그먼트 유형
     * @return whether it encodes text / 문자 영역을 부호화하는지 여부
     */
    private static boolean isText(int type) {
        return type == 4 || type == 6 || type == 7;
    }

    /** Recognizes pattern placement regions. / 패턴 배치 영역인지 확인한다.
     * @param type segment type / 세그먼트 유형
     * @return whether it encodes halftone / 하프톤을 부호화하는지 여부
     */
    private static boolean isHalftone(int type) {
        return type == 20 || type == 22 || type == 23;
    }

    /** Recognizes region bitmaps that are only input to other segments. / 다른 세그먼트의 입력이 되는 중간 영역 비트맵인지 확인한다.
     * @param type segment type / 세그먼트 유형
     * @return whether it is an intermediate region / 중간 영역인지 여부
     */
    private static boolean isIntermediate(int type) {
        return type == 4 || type == 20 || type == 36 || type == 40;
    }

    /** Locates a streaming segment terminator beyond the header and adaptive coordinates. / 머리부와 적응 좌표 뒤의 스트리밍 세그먼트 종료 표식을 찾는다.
     * @param input cursor at the start of the segment data / 세그먼트 데이터 시작점의 커서
     * @return segment byte count through the marker, before the four-byte row count / 종료 표식까지의 세그먼트 바이트 수, 4바이트 행 수 필드 제외
     * @throws IOException on missing termination or cancellation / 종료 누락 또는 작업 중단 시
     */
    private static int streamingLength(Cursor input) throws IOException {
        if (input.remaining() < 24) {
            throw PdfLexer.error("Truncated streaming PDF JBIG2 generic region", input.position);
        }
        int flags = input.bytes[input.position + 17] & 255;
        boolean mmr = (flags & 1) != 0;
        int begin = input.position + 18 + (mmr ? 0 : (flags & 6) == 0 ? 8 : 2);
        int marker = mmr ? 0 : 0xffac;
        // 적응 좌표 바이트를 건너뛴 뒤 데이터에서 허용되지 않는 종료 코드와 행 수의 위치를 검사한다.
        for (int i = begin; i <= input.end - 6; i++) {
            if ((i & 4095) == 0) {
                PdfInput.checkInterrupted();
            }
            int code = (input.bytes[i] & 255) << 8 | input.bytes[i + 1] & 255;
            if (code == marker) {
                return i + 2 - input.position;
            }
        }
        throw PdfLexer.error("Missing streaming PDF JBIG2 generic region terminator", input.position);
    }

    /** Reads big-endian fields within an immutable JBIG2 data range. / 불변 JBIG2 데이터 구간 안에서 상위 바이트 우선 필드를 읽는다. */
    static final class Cursor {
        /** Shared bytes owned by the enclosing image decoder. / 이미지 디코더가 소유하는 공유 바이트 배열. */
        final byte[] bytes;
        /** Next address in the shared bytes. / 공유 바이트 배열의 다음 주소. */
        int position;
        /** First address past this range. / 이 구간 끝의 다음 주소. */
        final int end;

        /** Opens a previously validated interval over the encoded bytes. / 검증한 인코딩 바이트 구간을 읽을 수 있게 한다.
         * @param bytes shared encoded bytes / 공유하는 인코딩 바이트
         * @param start first available offset / 첫 사용 가능 위치
         * @param end exclusive end offset / 제외하는 끝 위치
         */
        private Cursor(byte[] bytes, int start, int end) {
            this.bytes = bytes;
            this.position = start;
            this.end = end;
        }

        /** Measures the unconsumed portion of the range. / 이 구간에서 소비하지 않은 크기를 구한다.
         * @return bytes currently available / 현재 사용할 수 있는 바이트 수
         */
        int remaining() {
            return end - position;
        }

        /** Reads an unsigned big-endian field and advances its exact length. / 부호 없는 상위 바이트 우선 필드를 읽고 길이만큼 이동한다.
         * @param count bytes in the field, from one through four / 필드의 바이트 수, 1부터 4까지
         * @return unsigned value as a long / long의 부호 없는 값
         * @throws PdfException if the field is truncated / 필드가 잘렸을 때
         */
        long read(int count) throws PdfException {
            require(count);
            long value = PdfBits.unsigned(bytes, (long) position * 8, count * 8);
            position += count;
            return value;
        }

        /** Discards a bounded number of bytes. / 범위 안에서 바이트를 건너뛴다.
         * @param count number of bytes to skip / 건너뛸 바이트 수
         * @throws PdfException if the range is truncated / 구간이 잘렸을 때
         */
        void skip(int count) throws PdfException {
            require(count);
            position += count;
        }

        /** Reserves bytes as a child interval and moves to the first following byte. / 바이트를 자식 구간으로 예약하고 첫 다음 바이트로 이동한다.
         * @param count child interval length / 자식 구간 길이
         * @return bounded interval sharing the source / 원본을 공유하는 한정 구간
         * @throws PdfException if the interval is truncated / 구간이 잘렸을 때
         */
        Cursor take(int count) throws PdfException {
            require(count);
            Cursor slice = new Cursor(bytes, position, position + count);
            position += count;
            return slice;
        }

        /** Checks bounds before reading or advancing. / 읽거나 이동하기 전에 구간 경계를 검사한다.
         * @param count required bytes / 필요한 바이트 수
         * @throws PdfException if this range cannot supply the bytes / 이 구간에서 바이트를 제공하지 못할 때
         */
        private void require(int count) throws PdfException {
            if (count < 0 || count > remaining()) {
                throw PdfLexer.error("Truncated PDF JBIG2 segment data", position);
            }
        }
    }
}
