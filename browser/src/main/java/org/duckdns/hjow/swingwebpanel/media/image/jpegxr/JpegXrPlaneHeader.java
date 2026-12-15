package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Internal colour layout and plane-wide quantizers (T.832 §8.4).
 * T.832 8.4절의 내부 색 배치와 평면 공용 양자화 지수. */
final class JpegXrPlaneHeader {
    /** Internal colour format identifier. / 내부 색 형식 번호. */
    int color;
    /** Whether output formatting scales sample values. / 출력 형식 처리에서 표본값 크기를 조정하는지 여부. */
    boolean scaled;
    /** Number of encoded frequency bands from one to four. / 1부터 4까지의 부호화 주파수 밴드 개수. */
    int bands;
    /** Number of coded colour components. / 부호화 색 성분 개수. */
    int components;
    /** Horizontal chroma sample position. / 가로 색차 표본 위치. */
    int chromaX;
    /** Vertical chroma sample position. / 세로 색차 표본 위치. */
    int chromaY;
    /** Output left-shift for supported integer depths. / 해당 정수 깊이의 출력 왼쪽 시프트 수. */
    int outputShift;
    /** Number of mantissa bits for 32-bit float output. / 32비트 부동소수점 출력에 쓸 가수 비트 수. */
    int mantissaBits;
    /** Signed exponent bias for 32-bit float output. / 32비트 부동소수점 출력에 쓸 부호 있는 지수 바이어스. */
    int exponentBias;
    /** DC quantizers per component, or null when supplied per tile. / 성분별 DC 양자화 지수. 타일에 있으면 null. */
    int[] dc;
    /** Low-pass quantizers per component, or null for absent or tile values. / 성분별 저역 지수. 없거나 타일에 있으면 null. */
    int[] lowpass;
    /** High-pass quantizers per component, or null for absent or tile values. / 성분별 고역 지수. 없거나 타일에 있으면 null. */
    int[] highpass;

    /** Creates the plane record filled by the parser. / 파서가 채울 평면 레코드를 만든다. */
    private JpegXrPlaneHeader() {
    }

    /** Returns the component's horizontal sampling denominator relative to luma. / 휘도에 대한 성분의 가로 표본 간격 비율을 반환한다.
     * @param component component index / 성분 번호
     * @return one for full resolution or two for half resolution / 전체 해상도면 1, 절반이면 2 */
    int sampleIntervalX(int component) {
        return component > 0 && (color == 1 || color == 2) ? 2 : 1;
    }

    /** Returns the component's vertical sampling denominator relative to luma. / 휘도에 대한 성분의 세로 표본 간격 비율을 반환한다.
     * @param component component index / 성분 번호
     * @return one for full resolution or two for half resolution / 전체 해상도면 1, 절반이면 2 */
    int sampleIntervalY(int component) {
        return component > 0 && color == 1 ? 2 : 1;
    }

    /** Reads a primary or alpha plane header and consumes its alignment bits. / 기본·알파 평면 헤더와 마지막 정렬 비트를 읽는다.
     * @param bits current coded stream position / 부호화 스트림의 현재 위치
     * @param outputDepth image header output bit depth / 이미지 헤더의 출력 비트 깊이 번호
     * @param alpha whether this plane carries only alpha / 알파 평면인지 여부
     * @return the plane structure / 평면 구조
     * @throws MediaException for malformed syntax or a truncated field / 형식 오류 또는 필드 잘림 시 발생 */
    static JpegXrPlaneHeader read(JpegXrBits bits, int outputDepth, boolean alpha) throws MediaException {
        JpegXrPlaneHeader plane = new JpegXrPlaneHeader();
        plane.color = bits.read(3);
        plane.scaled = bits.flag();
        int bandCode = bits.read(4);
        if (bandCode > 3 || alpha && plane.color != 0) {
            throw corrupt("invalid image plane format or bands");
        }
        plane.bands = 4 - bandCode;
        plane.readComponents(bits);
        // 정수 깊이는 출력 시프트를, 단정도 부동소수점은 가수 비트 수와 지수 편향을 가진다.
        if (outputDepth == 2 || outputDepth == 3 || outputDepth == 6) {
            plane.outputShift = bits.read(8);
        } else if (outputDepth == 7) {
            plane.mantissaBits = bits.read(8);
            plane.exponentBias = (byte) bits.read(8);
            // 단정도 부동소수점의 가수 필드에는 최대 23비트가 들어간다.
            if (plane.mantissaBits > 23) {
                throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: invalid float mantissa length");
            }
        }
        if (bits.flag()) {
            plane.dc = quantizers(bits, plane.components);
        }
        if (plane.bands > 1) {
            bits.read(1);
            if (bits.flag()) {
                plane.lowpass = quantizers(bits, plane.components);
            }
        }
        if (plane.bands > 2) {
            bits.read(1);
            if (bits.flag()) {
                plane.highpass = quantizers(bits, plane.components);
            }
        }
        int padding = (8 - (int) (bits.bitPosition() & 7)) & 7;
        if (padding > 0 && bits.read(padding) != 0) {
            throw corrupt("nonzero image plane alignment bits");
        }
        return plane;
    }

    /** Reads component counts and chroma locations for the selected internal format. / 내부 형식의 성분 개수와 색차 위치를 읽는다.
     * @param bits stream before the component fields / 성분 필드 앞에 놓인 스트림
     * @throws MediaException for an invalid mode or truncated input / 모드 오류 또는 입력 잘림 시 발생 */
    private void readComponents(JpegXrBits bits) throws MediaException {
        switch (color) {
        case 0:
            components = 1;
            break;
        case 1:
        case 2:
        case 3:
            components = 3;
            int positions = bits.read(8);
            if (color != 3) {
                chromaX = centering((positions >>> 4) & 7);
            }
            if (color == 1) {
                chromaY = centering(positions & 7);
            }
            break;
        case 4:
            components = 4;
            break;
        case 6:
            int minusOne = bits.read(4);
            if (minusOne == 15) {
                components = bits.read(12) + 16;
            } else {
                bits.read(4);
                components = minusOne + 1;
            }
            break;
        default:
            throw corrupt("reserved internal colour format");
        }
    }

    /** Maps reserved chroma positions to the unspecified position. / 예약 색차 위치를 지정하지 않은 값으로 바꾼다.
     * @param value encoded position / 부호화 위치
     * @return value after applying the reserved value rule / 예약 값 규칙을 적용한 위치 */
    private static int centering(int value) {
        return value > 4 ? 7 : value;
    }

    /** Expands a uniform, grouped or independent quantizer set by component. / 일괄·그룹·개별 양자화 지수 집합을 성분별로 확장한다.
     * @param bits stream before the quantizer set / 지수 집합 앞에 놓인 스트림
     * @param components number of components in the plane / 평면의 성분 수
     * @return one quantizer value per component / 성분당 지수 값 하나
     * @throws MediaException for reserved mode or truncation / 예약 모드 또는 잘림이면 발생 */
    static int[] quantizers(JpegXrBits bits, int components) throws MediaException {
        int mode = components == 1 ? 0 : bits.read(2);
        int[] values = new int[components];
        switch (mode) {
        case 0:
            Arrays.fill(values, bits.read(8));
            break;
        case 1:
            values[0] = bits.read(8);
            Arrays.fill(values, 1, values.length, bits.read(8));
            break;
        case 2:
            // 개별 모드는 각 성분 값을 따로 저장한다.
            for (int i = 0; i < components; i++) {
                values[i] = bits.read(8);
            }
            break;
        default:
            throw corrupt("reserved quantizer component mode");
        }
        return values;
    }

    /** Creates a classified failure for an invalid plane header. / 잘못된 평면 헤더의 실패 종류를 만든다.
     * @param message explanation / 설명
     * @return corrupt stream exception / 손상된 스트림 예외 */
    private static MediaException corrupt(String message) {
        return new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: " + message);
    }
}
