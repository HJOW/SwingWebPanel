package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Resolves the single irreversible component transform allowed in baseline JPX. / 기본 JPX가 허용하는 단일 비가역 성분 변환을 해석한다. */
final class PdfJpxMct {
    /** Component bit depth definition marker. / 성분 정밀도 정의 마커. */
    static final int CBD = 0xFF78;
    /** Multiple component transform array marker. / 다성분 변환 배열 마커. */
    static final int MCT = 0xFF74;
    /** Multiple component collection marker. / 다성분 모음 마커. */
    static final int MCC = 0xFF75;
    /** Multiple component ordering marker. / 다성분 순서 마커. */
    static final int MCO = 0xFF77;
    /** Decoder limit for the number of native components. / 디코더가 허용하는 원래 성분 수의 한도. */
    private static final int MAX_COMPONENTS = 32;
    /** Largest transform payload with one double for each pair of components. / 성분의 각 쌍마다 배정밀도 값 하나인 변환 본문의 최대 크기. */
    private static final int MAX_SERIES_BYTES = MAX_COMPONENTS * MAX_COMPONENTS * 8;
    /** Ordering is absent and may be inherited. / 순서 선언이 없어 상속할 수 있다. */
    private static final int INHERITED = -2;
    /** The header explicitly specifies no transform stages. / 머리부가 변환 단계 없음을 명시한다. */
    private static final int DISABLED = -1;

    /** Input codestream indices in matrix column order. / 행렬 열 순서의 입력 코드스트림 색인. */
    final int[] inputs;
    /** Reconstructed component indices in matrix row order. / 행렬 행 순서의 복원 성분 색인. */
    final int[] outputs;
    /** Inverse transform coefficients in row-major order, or null for identity. / 행 우선 역변환 계수 또는 항등이면 null. */
    final double[] matrix;
    /** Additive inverse offsets in output order, or null for zeros. / 출력 순서의 역변환 가산값 또는 모두 0이면 null. */
    final double[] offsets;

    /** Stores a component transform resolved from its active marker series. / 적용한 마커 일련번호를 해석한 성분 변환을 보관한다.
     * @param inputs components selected for the inverse operation / 역연산으로 선택한 성분
     * @param outputs destination components in result order / 결과 순서의 대상 성분
     * @param matrix row-major inverse coefficients or null / 행 우선 역계수 또는 null
     * @param offsets output offsets or null / 출력 이동값 또는 null
     */
    private PdfJpxMct(int[] inputs, int[] outputs, double[] matrix, double[] offsets) {
        this.inputs = inputs;
        this.outputs = outputs;
        this.matrix = matrix;
        this.offsets = offsets;
    }

    /** Reads the CBD bit depth and sign fields without changing the coded SIZ component layout. / 부호화 SIZ 성분 배치를 바꾸지 않고 CBD 정밀도와 부호 필드를 읽는다.
     * @param data CBD payload / CBD 본문
     * @return reconstructed depth fields in output component order / 출력 성분 순서의 복원 정밀도 필드
     * @throws PdfException for malformed or excessive declarations / 선언이 올바르지 않거나 과도할 때
     */
    private static int[] depths(PdfJpxCursor data) throws PdfException {
        int field = data.u16();
        int count = field & 32767;
        boolean uniform = (field & 32768) != 0;
        if (count == 0 || count > MAX_COMPONENTS || data.remaining() != (uniform ? 1 : count)) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 reconstructed depth count", data.position());
        }
        int[] result = new int[count];
        int depth = 0;
        // 공통이면 처음의 값을 유지하고 아니면 출력 성분마다 읽는다.
        for (int i = 0; i < count; i++) {
            if (!uniform || i == 0) {
                depth = data.u8();
                if ((depth & 127) >= 38) {
                    throw PdfLexer.error("Invalid PDF JPEG 2000 reconstructed component depth", data.position() - 1);
                }
            }
            result[i] = depth;
        }
        return result;
    }

    /** Reads one input or output component collection. / 입력 또는 출력 성분 모음을 읽는다.
     * @param data MCC fields before the count and indices / 개수와 색인 앞에 놓인 MCC 필드
     * @param components number of components admitted by SIZ or CBD / SIZ 또는 CBD가 허용한 성분 수
     * @param input whether every component index must be represented / 모든 성분 색인을 나타내야 하는 입력인지 여부
     * @return indices in their declared order / 선언 순서의 색인
     * @throws PdfException on invalid counts, indices or output duplicates / 개수·색인 오류 또는 출력 중복 시
     */
    private static int[] collection(PdfJpxCursor data, int components, boolean input) throws PdfException {
        int field = data.u16();
        int length = field & 32767;
        boolean wide = (field & 32768) != 0;
        if (length == 0 || length > MAX_COMPONENTS || input && length < components) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 collection component count", data.position());
        }
        boolean[] mentioned = new boolean[components];
        int covered = 0;
        int[] indices = new int[length];
        // 원래 필드 순서는 행렬에 사용하는 행 또는 열의 순서가 된다.
        for (int i = 0; i < length; i++) {
            int index = wide ? data.u16() : data.u8();
            if (index >= components || !input && mentioned[index]) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 collection component index", data.position());
            }
            if (!mentioned[index]) {
                covered++;
                mentioned[index] = true;
            }
            indices[i] = index;
        }
        if (input && covered != components) {
            throw PdfLexer.error("Missing PDF JPEG 2000 transform input component", data.position());
        }
        return indices;
    }

    /** Stores the Part 2 declarations at one codestream header level. / 한 코드스트림 머리부 단계에서 2부 선언을 보관한다. */
    static final class Header {
        /** Complete or continued transform arrays, keyed by kind and ID. / 종류와 식별자로 찾는 전체 또는 연속 변환 배열. */
        private final Map<Integer, Series> arrays = new HashMap<Integer, Series>();
        /** Complete or continued component collections keyed by ID. / 식별자로 찾는 전체 또는 연속 성분 모음. */
        private final Map<Integer, Series> collections = new HashMap<Integer, Series>();
        /** Effective output depths declared only in the main header. / 주 머리부에서만 선언한 적용 출력 정밀도. */
        final int[] outputDepths;
        /** Selected collection index, disabled, or inherited. / 선택한 모음 색인, 비활성 또는 상속. */
        private int stage = INHERITED;

        /** Reads transform markers in their original header order. / 원래 머리부 순서로 변환 마커를 읽는다.
         * @param markers bounded supplemental marker segments / 경계를 제한한 보조 마커 세그먼트
         * @throws PdfException on duplicate, truncated or inconsistent syntax / 구문이 중복되거나 잘리거나 불일치할 때
         */
        Header(List<PdfJpxCodestream.Segment> markers) throws PdfException {
            int[] declared = null;
            // 다른 처리 단계에서 사용할 원래 마커 커서는 독립적으로 복제한다.
            for (PdfJpxCodestream.Segment marker : markers) {
                if (marker.code == MCT) {
                    readArray(marker.fields.copy());
                } else if (marker.code == MCC) {
                    readCollection(marker.fields.copy());
                } else if (marker.code == MCO) {
                    readOrder(marker.fields.copy());
                } else if (marker.code == CBD) {
                    if (declared != null) {
                        throw PdfLexer.error("Duplicate PDF JPEG 2000 CBD marker", marker.fields.position());
                    }
                    declared = depths(marker.fields.copy());
                }
            }
            outputDepths = declared;
        }

        /** Resolves tile declarations before defaults and compiles one irreversible collection. / 기본값보다 타일 선언을 먼저 해석하고 비가역 모음 한 개를 구성한다.
         * @param defaults main header to inherit from, or null for the main header / 상속할 주 머리부, 주 머리부 자체이면 null
         * @param inputs number of coded components / 부호화 성분 수
         * @param outputs number of reconstructed components / 복원 성분 수
         * @return effective transform or null if none is applied / 사용할 변환 또는 변환이 없으면 null
         * @throws PdfException for missing definitions or transforms outside the baseline profile / 정의가 빠졌거나 기본 집합 밖의 변환을 지정했을 때
         */
        PdfJpxMct resolve(Header defaults, int inputs, int outputs) throws PdfException {
            int selected = stage == INHERITED && defaults != null ? defaults.stage : stage;
            if (selected < 0) {
                return null;
            }
            Series series = find(collections, defaults == null ? null : defaults.collections, selected);
            if (series == null) {
                throw PdfLexer.error("Missing PDF JPEG 2000 transform collection", 0);
            }
            PdfJpxCursor fields = series.payload();
            if (fields.u16() != 1 || fields.u8() != 1) {
                throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "PDF JPEG 2000 requires one decorrelation collection");
            }
            int[] sources = collection(fields, inputs, true);
            int[] destinations = collection(fields, outputs, false);
            int types = fields.u8();
            int offsetIndex = fields.u8();
            int matrixIndex = fields.u8();
            if (types != 0) {
                throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "PDF JPEG 2000 requires irreversible component transforms");
            }
            if (fields.remaining() != 0) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 transform collection length", fields.position());
            }
            double[] matrix = array(defaults, matrixIndex, 1, sources.length * destinations.length);
            double[] offsets = array(defaults, offsetIndex, 2, destinations.length);
            return new PdfJpxMct(sources, destinations, matrix, offsets);
        }

        /** Reads one MCT fragment and uses its array kind and ID as the lookup key. / MCT 조각을 읽고 배열 종류와 식별자를 조회 키로 사용한다.
         * @param fields coded MCT segment body / 부호화 MCT 세그먼트 본문
         * @throws PdfException on invalid index, element representation or sequence / 색인·원소 표현 또는 순서가 올바르지 않을 때
         */
        private void readArray(PdfJpxCursor fields) throws PdfException {
            int sequence = fields.u16();
            int type = fields.u16();
            int index = type & 255;
            int kind = type >>> 8 & 3;
            if (index == 0 || kind == 3 || type >>> 12 != 0) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 transform array type", fields.position());
            }
            append(arrays, type & 1023, type >>> 10, sequence, fields);
        }

        /** Reads one MCC fragment and associates it with its collection ID. / MCC 조각을 읽어 모음 식별자와 연결한다.
         * @param fields coded MCC segment body / 부호화 MCC 세그먼트 본문
         * @throws PdfException on invalid segmentation / 조각 배치가 올바르지 않을 때
         */
        private void readCollection(PdfJpxCursor fields) throws PdfException {
            int sequence = fields.u16();
            int index = fields.u8();
            append(collections, index, 0, sequence, fields);
        }

        /** Reads a declaration of zero stages or one baseline stage. / 단계 없음 또는 기본 단계 한 개를 선언하는 필드를 읽는다.
         * @param fields coded MCO segment body / 부호화 MCO 세그먼트 본문
         * @throws PdfException for unsupported stages, inconsistent length or duplicate marker / 단계 미지원, 길이 불일치 또는 마커 중복 시
         */
        private void readOrder(PdfJpxCursor fields) throws PdfException {
            int count = fields.u8();
            if (stage != INHERITED || fields.remaining() != count) {
                throw PdfLexer.error("Invalid or duplicate PDF JPEG 2000 MCO marker", fields.position());
            }
            if (count > 1) {
                throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Multiple PDF JPEG 2000 transform stages");
            }
            stage = count == 0 ? DISABLED : fields.u8();
        }

        /** Resolves and decodes transform coefficients in the declared element format. / 선언한 원소 형식으로 변환 계수를 찾아 해석한다.
         * @param defaults optional main header declarations / 선택 주 머리부 선언
         * @param index array index, zero for an implicit array / 배열 색인, 암묵 배열이면 0
         * @param kind decorrelation or offset array kind code / 비상관 또는 오프셋 배열 종류 부호
         * @param count expected element count / 기대 원소 수
         * @return coefficients, or null for the implicit array / 계수 또는 암묵 배열이면 null
         * @throws PdfException for invalid array declarations or coefficients / 배열 선언 또는 계수가 올바르지 않을 때
         */
        private double[] array(Header defaults, int index, int kind, int count) throws PdfException {
            if (index == 0) {
                return null;
            }
            Series data = find(arrays, defaults == null ? null : defaults.arrays, kind << 8 | index);
            if (data == null) {
                throw PdfLexer.error("Missing PDF JPEG 2000 transform array", 0);
            }
            PdfJpxCursor values = data.payload();
            int size = data.type == 0 ? 2 : data.type == 3 ? 8 : 4;
            if (values.remaining() != count * size) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 transform array length", values.position());
            }
            double[] result = new double[count];
            // 인코딩 유형에 맞춰 부호 있는 정수 또는 IEEE 754 실수를 읽는다.
            for (int i = 0; i < count; i++) {
                double value;
                if (data.type == 0) {
                    value = (short) values.u16();
                } else if (data.type == 1) {
                    value = (int) values.u32();
                } else if (data.type == 2) {
                    value = Float.intBitsToFloat((int) values.u32());
                } else {
                    value = Double.longBitsToDouble(values.u32() << 32 | values.u32());
                }
                if (Double.isNaN(value) || Double.isInfinite(value)) {
                    throw PdfLexer.error("Non-finite PDF JPEG 2000 transform coefficient", values.position());
                }
                result[i] = value;
            }
            return result;
        }

        /** Finds a series in the local header before looking at main defaults. / 주 기본값을 보기 전에 현재 머리부에서 일련번호 묶음을 찾는다.
         * @param local local series / 현재 머리부 일련번호 묶음들
         * @param defaults optional inherited series / 선택 상속 일련번호 묶음들
         * @param id type and index key / 유형과 색인 키
         * @return matched series or null / 찾은 일련번호 묶음 또는 null
         */
        private static Series find(Map<Integer, Series> local, Map<Integer, Series> defaults, int id) {
            Integer key = Integer.valueOf(id);
            Series series = local.get(key);
            return series == null && defaults != null ? defaults.get(key) : series;
        }

        /** Adds a bounded marker fragment to its declared series. / 제한한 마커 조각을 선언된 일련번호 묶음에 추가한다.
         * @param seriesById one kind of marker series in this header / 이 머리부에서 한 종류의 마커 일련번호 묶음
         * @param id series lookup key / 일련번호 묶음 조회 키
         * @param type element format if assembling array data / 배열을 조립할 때 원소 표현 형식
         * @param sequence zero-based index of this marker / 이 마커의 0부터 세는 색인
         * @param fields body following the index and selector / 색인과 선택자 뒤의 본문
         * @throws PdfException on duplicate or missing fragments / 조각이 중복되거나 빠졌을 때
         */
        private static void append(Map<Integer, Series> seriesById, int id, int type, int sequence, PdfJpxCursor fields)
                throws PdfException {
            Integer key = Integer.valueOf(id);
            Series series = seriesById.get(key);
            if (sequence == 0 && series == null) {
                series = new Series(type, fields.u16());
                seriesById.put(key, series);
            }
            if (series == null || series.type != type || sequence != series.fragments.size() || sequence > series.last) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 transform segment sequence", fields.position());
            }
            series.add(fields);
        }
    }

    /** Reassembles the payload of an MCT or MCC marker series. / MCT 또는 MCC 마커의 연속 조각 본문을 조립한다. */
    private static final class Series {
        /** Coefficient element format when this is an array. / 배열일 때 계수 원소 형식. */
        final int type;
        /** Declared final zero-based fragment index. / 선언한 0부터 세는 마지막 조각 색인. */
        final int last;
        /** Original bounded fragments in series order. / 일련번호 순서로 둔 구간별 원래 조각. */
        final List<PdfJpxCursor> fragments = new ArrayList<PdfJpxCursor>();
        /** Running payload byte total. / 누적 본문 바이트 수. */
        private int bytes;

        /** Starts a sequence established by its initial segment. / 첫 세그먼트로 정한 일련번호 묶음을 시작한다.
         * @param type coefficient element format, or zero for MCC / 계수 원소 형식 또는 MCC에서는 0
         * @param last index of the final segment / 마지막 세그먼트 색인
         */
        Series(int type, int last) {
            this.type = type;
            this.last = last;
        }

        /** Adds a fragment if its complete payload still fits the decoder limit. / 전체 본문이 디코더 한도 안인 경우 조각을 추가한다.
         * @param part bounded payload fragment / 경계를 제한한 본문 조각
         * @throws PdfException if the series is too large / 연속 조각이 너무 클 때
         */
        void add(PdfJpxCursor part) throws PdfException {
            if (fragments.size() == MAX_SERIES_BYTES || part.remaining() > MAX_SERIES_BYTES - bytes) {
                throw PdfLexer.limit("PDF JPEG 2000 transform array exceeds its byte limit", part.position());
            }
            fragments.add(part);
            bytes += part.remaining();
        }

        /** Returns the complete payload in marker-sequence order. / 마커 일련번호 순서의 전체 본문을 반환한다.
         * @return independently readable full payload / 독립적으로 읽을 수 있는 전체 본문
         * @throws PdfException when the series is incomplete / 일련번호 묶음에 빠진 조각이 있을 때
         */
        PdfJpxCursor payload() throws PdfException {
            if (fragments.size() != last + 1) {
                throw PdfLexer.error("Incomplete PDF JPEG 2000 transform marker series", fragments.get(0).position());
            }
            if (last == 0) {
                return fragments.get(0).copy();
            }
            byte[] combined = new byte[bytes];
            int offset = 0;
            // 세그먼트 경계와 무관하게 매개변수 바이트를 붙인다.
            for (PdfJpxCursor fragment : fragments) {
                int length = fragment.remaining();
                fragment.copy().transferTo(combined, offset, length);
                offset += length;
            }
            return new PdfJpxCursor(combined);
        }
    }
}
