package org.duckdns.hjow.swingwebpanel.pdf;

/** Decodes JPEG 2000 and JBIG2 MQ arithmetic decisions from one bounded segment. / 범위가 정해진 한 세그먼트에서 JPEG 2000과 JBIG2의 MQ 산술 부호를 해석한다. */
final class PdfMqDecoder {
    /** T.800 Table C.2 and T.88 Table E.1: Qe, next MPS, next LPS, and polarity switch. / T.800 표 C.2와 T.88 표 E.1의 Qe, 다음 MPS, 다음 LPS, 극성 전환 값. */
    private static final int[][] STATES = {
        { 0x5601,  1,  1, 1 },
        { 0x3401,  2,  6, 0 },
        { 0x1801,  3,  9, 0 },
        { 0x0AC1,  4, 12, 0 },
        { 0x0521,  5, 29, 0 },
        { 0x0221, 38, 33, 0 },
        { 0x5601,  7,  6, 1 },
        { 0x5401,  8, 14, 0 },
        { 0x4801,  9, 14, 0 },
        { 0x3801, 10, 14, 0 },
        { 0x3001, 11, 17, 0 },
        { 0x2401, 12, 18, 0 },
        { 0x1C01, 13, 20, 0 },
        { 0x1601, 29, 21, 0 },
        { 0x5601, 15, 14, 1 },
        { 0x5401, 16, 14, 0 },
        { 0x5101, 17, 15, 0 },
        { 0x4801, 18, 16, 0 },
        { 0x3801, 19, 17, 0 },
        { 0x3401, 20, 18, 0 },
        { 0x3001, 21, 19, 0 },
        { 0x2801, 22, 19, 0 },
        { 0x2401, 23, 20, 0 },
        { 0x2201, 24, 21, 0 },
        { 0x1C01, 25, 22, 0 },
        { 0x1801, 26, 23, 0 },
        { 0x1601, 27, 24, 0 },
        { 0x1401, 28, 25, 0 },
        { 0x1201, 29, 26, 0 },
        { 0x1101, 30, 27, 0 },
        { 0x0AC1, 31, 28, 0 },
        { 0x09C1, 32, 29, 0 },
        { 0x08A1, 33, 30, 0 },
        { 0x0521, 34, 31, 0 },
        { 0x0441, 35, 32, 0 },
        { 0x02A1, 36, 33, 0 },
        { 0x0221, 37, 34, 0 },
        { 0x0141, 38, 35, 0 },
        { 0x0111, 39, 36, 0 },
        { 0x0085, 40, 37, 0 },
        { 0x0049, 41, 38, 0 },
        { 0x0025, 42, 39, 0 },
        { 0x0015, 43, 40, 0 },
        { 0x0009, 44, 41, 0 },
        { 0x0005, 45, 42, 0 },
        { 0x0001, 45, 43, 0 },
        { 0x5601, 46, 46, 0 },
    };

    /** Compressed bytes owned by the decoder's caller. / 디코더 호출자가 소유한 압축 바이트. */
    private final byte[] data;
    /** First byte outside the arithmetic segment. / 산술 세그먼트 밖의 첫 바이트. */
    private final int end;
    /** Position of the current B byte, or end while using virtual bytes. / 현재 B 바이트 위치, 가상 바이트 사용 중에는 구간 끝. */
    private int position;
    /** Width of the current arithmetic interval. / 현재 산술 구간의 너비. */
    private int interval = 0x8000;
    /** Code offset from the interval base, with unread bits in its low half. / 현재 구간 시작에서의 부호 위치와 하위 절반의 읽지 않은 비트. */
    private int code;
    /** Number of new bits available until another byte is needed. / 다음 바이트를 읽을 때까지 쓸 수 있는 새 비트 수. */
    private int bits;
    /** First terminating marker's absolute offset if encountered, otherwise negative. / 처음 만난 종료 마커의 절대 위치, 아직 없으면 음수. */
    private int marker = -1;
    /** Number of virtual padding bytes supplied to the arithmetic registers. / 산술 레지스터에 공급한 가상 채움 바이트 수. */
    private int padding;

    /** Initializes interval and code registers with at most two segment bytes. / 구간과 부호 레지스터를 세그먼트의 최대 두 바이트로 초기화한다.
     * @param data encoded data buffer / 부호화 데이터 버퍼
     * @param offset first byte of the segment / 세그먼트의 첫 바이트
     * @param length available segment bytes / 사용할 수 있는 세그먼트 바이트 수
     * @throws PdfException if the segment would escape the buffer / 세그먼트가 버퍼를 벗어날 때
     */
    PdfMqDecoder(byte[] data, int offset, int length) throws PdfException {
        if (offset < 0 || length < 0 || offset > data.length - length) {
            throw PdfLexer.error("Invalid PDF MQ arithmetic segment bounds", offset);
        }
        this.data = data;
        position = offset;
        end = offset + length;
        code = (position == end ? 0xFF : data[position] & 255) << 16;
        byteIn();
        code <<= 7;
        bits -= 7;
    }

    /** Decodes one decision and updates only the requested context. / 결정 하나를 복원해 요청한 문맥만 갱신한다.
     * @param contexts caller-owned context bytes carrying the state index above the MPS bit / MPS 비트 위에 상태 색인을 담은 호출자 소유 문맥 바이트
     * @param context index into the caller's context array / 호출자 문맥 배열의 색인
     * @return decoded decision, zero or one / 복원한 결정인 0 또는 1
     */
    int decode(byte[] contexts, int context) {
        int state = contexts[context] & 255;
        int mps = state & 1;
        int[] entry = STATES[state >>> 1];
        int qe = entry[0];
        interval -= qe;
        boolean lessProbable;
        if ((code >>> 16) < qe) {
            // 낮은 부분 구간이 더 크면 명목상 LPS 위치가 MPS를 뜻한다.
            lessProbable = interval >= qe;
            interval = qe;
        } else {
            code -= qe << 16;
            if (interval >= 0x8000) {
                return mps;
            }
            lessProbable = interval < qe;
        }
        if (lessProbable) {
            contexts[context] = (byte) (entry[2] << 1 | mps ^ entry[3]);
        } else {
            contexts[context] = (byte) (entry[1] << 1 | mps);
        }
        // 산술 구간의 폭을 복구하며 부호 레지스터에 새 데이터를 밀어 넣는다.
        do {
            if (bits == 0) {
                byteIn();
            }
            interval <<= 1;
            code <<= 1;
            bits--;
        } while (interval < 0x8000);
        return lessProbable ? mps ^ 1 : mps;
    }

    /** Reports the terminating marker if decoding reached it. / 디코딩 중 도달한 종료 마커를 보고한다.
     * @return absolute marker prefix offset, or negative if no marker was encountered / 마커 접두부의 절대 위치, 발견하지 않았으면 음수
     */
    int markerOffset() {
        return marker;
    }

    /** Reports the current input byte position for the caller's segment checks. / 호출자가 세그먼트를 확인하도록 현재 입력 바이트 위치를 반환한다.
     * @return absolute B position, or segment end after exhausting the source / B의 절대 위치, 원본을 다 읽으면 구간 끝
     */
    int position() {
        return position;
    }

    /** Reports how many virtual bytes were supplied after the physical input. / 실제 입력 뒤에 가상 바이트를 몇 번 공급했는지 반환한다.
     * @return virtual padding byte count / 가상 채움 바이트 수
     */
    int paddingBytes() {
        return padding;
    }

    /** Checks the byte consumption boundary of a predictably terminated codeword. / 예측 가능하게 종료한 부호어의 바이트 소비 경계를 검사한다.
     * @throws PdfException if trailing bytes or virtual extension exceed the termination allowance / 남은 바이트나 가상 연장이 종료 허용 범위를 초과할 때
     */
    void verifyTermination() throws PdfException {
        // 끝 바이트 주변의 한 바이트 선행 읽기와 뒤의 합성 종료 마커를 제외해 검사한다.
        if (end - position > 2 || padding > 3) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 predictable MQ termination", position);
        }
    }

    /** Loads the next arithmetic byte with seven bits after a physical 0xFF. / 실제 0xFF 뒤에서는 일곱 비트로 다음 산술 바이트를 읽는다. */
    private void byteIn() {
        // 구간 끝과 종료 마커 뒤에는 실제 바이트 대신 1 비트를 공급한다.
        if (position == end) {
            padding++;
            code += 0xFF00;
            bits = 8;
        } else if ((data[position] & 255) == 0xFF) {
            int next = position + 1;
            if (next == end) {
                position = end;
                padding++;
                code += 0xFF00;
                bits = 8;
            } else if ((data[next] & 255) > 0x8F) {
                marker = position;
                padding++;
                code += 0xFF00;
                bits = 8;
            } else {
                position = next;
                code += (data[position] & 255) << 9;
                bits = 7;
            }
        } else {
            position++;
            if (position == end) {
                padding++;
            }
            code += (position == end ? 0xFF : data[position] & 255) << 8;
            bits = 8;
        }
    }
}
