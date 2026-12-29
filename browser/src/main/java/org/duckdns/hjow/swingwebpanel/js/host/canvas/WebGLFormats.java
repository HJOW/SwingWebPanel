package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ElementType;

/** Describes ES 3 sized texture storage and permitted transfer layouts.
 * ES 3의 크기 지정 텍스처 저장 형식과 허용하는 전송 배치를 기술한다. */
final class WebGLFormats {
    /** Storage, format, transfer type and component count.
     * 저장 형식, 외부 형식, 전송 형식, 성분 수 순서다. */
    private static final int[][] FORMATS = {
        { 0x81a5, 0x1902, 0x1403, 1 }, { 0x81a6, 0x1902, 0x1405, 1 },
        { 0x8cac, 0x1902, 0x1406, 1 }, { 0x88f0, 0x84f9, 0x84fa, 1 },
        { 0x8cad, 0x84f9, 0x8dad, 2 },
        { 0x8231, 0x8d94, 0x1400, 1 }, { 0x8232, 0x8d94, 0x1401, 1 },
        { 0x8233, 0x8d94, 0x1402, 1 }, { 0x8234, 0x8d94, 0x1403, 1 },
        { 0x8235, 0x8d94, 0x1404, 1 }, { 0x8236, 0x8d94, 0x1405, 1 },
        { 0x8237, 0x8228, 0x1400, 2 }, { 0x8238, 0x8228, 0x1401, 2 },
        { 0x8239, 0x8228, 0x1402, 2 }, { 0x823a, 0x8228, 0x1403, 2 },
        { 0x823b, 0x8228, 0x1404, 2 }, { 0x823c, 0x8228, 0x1405, 2 },
        { 0x8d8f, 0x8d98, 0x1400, 3 }, { 0x8d7d, 0x8d98, 0x1401, 3 },
        { 0x8d89, 0x8d98, 0x1402, 3 }, { 0x8d77, 0x8d98, 0x1403, 3 },
        { 0x8d83, 0x8d98, 0x1404, 3 }, { 0x8d71, 0x8d98, 0x1405, 3 },
        { 0x8d8e, 0x8d99, 0x1400, 4 }, { 0x8d7c, 0x8d99, 0x1401, 4 },
        { 0x8d88, 0x8d99, 0x1402, 4 }, { 0x8d76, 0x8d99, 0x1403, 4 },
        { 0x8d82, 0x8d99, 0x1404, 4 }, { 0x8d70, 0x8d99, 0x1405, 4 },
        { 0x906f, 0x8d99, 0x8368, 1 },
        { 0x8d62, 0x1907, 0x8363, 1 }, { 0x8056, 0x1908, 0x8033, 1 },
        { 0x8057, 0x1908, 0x8034, 1 }, { 0x8059, 0x1908, 0x8368, 1 },
        { 0x8c3a, 0x1907, 0x8c3b, 1 }, { 0x8c3d, 0x1907, 0x8c3e, 1 },
        { 0x8229, 0x1903, 0x1401, 1 }, { 0x822b, 0x8227, 0x1401, 2 },
        { 0x8051, 0x1907, 0x1401, 3 }, { 0x8058, 0x1908, 0x1401, 4 },
        { 0x8c41, 0x1907, 0x1401, 3 }, { 0x8c43, 0x1908, 0x1401, 4 },
        { 0x8f94, 0x1903, 0x1400, 1 }, { 0x8f95, 0x8227, 0x1400, 2 },
        { 0x8f96, 0x1907, 0x1400, 3 }, { 0x8f97, 0x1908, 0x1400, 4 },
        { 0x822d, 0x1903, 0x140b, 1 }, { 0x822f, 0x8227, 0x140b, 2 },
        { 0x881b, 0x1907, 0x140b, 3 }, { 0x881a, 0x1908, 0x140b, 4 },
        { 0x822e, 0x1903, 0x1406, 1 }, { 0x8230, 0x8227, 0x1406, 2 },
        { 0x8815, 0x1907, 0x1406, 3 }, { 0x8814, 0x1908, 0x1406, 4 }
    };

    /** Prevents construction. / 인스턴스를 만들지 않는다. */
    private WebGLFormats() { }

    /** Finds a storage descriptor. / 저장 형식 설명을 찾는다.
     * @param storage internal format / 내부 형식
     * @return matching row or null / 해당 행 또는 null */
    static int[] find(int storage) {
        // 작은 고정 표에서 저장 형식이 같은 행을 찾는다.
        for (int[] row : FORMATS) if (row[0] == storage) return row;
        return null;
    }

    /** Maps a component representation to an array element type.
     * 성분 표현에 해당하는 배열 원소 종류를 구한다.
     * @param type transfer type / 전송 형식
     * @return expected element kind / 필요한 원소 종류 */
    static ElementType element(int type) {
        switch (type) {
            case 0x1400: return ElementType.INT8;
            case 0x1401: return ElementType.UINT8;
            case 0x1402: return ElementType.INT16;
            case 0x1404: return ElementType.INT32;
            case 0x1405: return ElementType.UINT32;
            case 0x1406: return ElementType.FLOAT32;
            case 0x84fa: case 0x8dad: case 0x8368: case 0x8c3b: case 0x8c3e: return ElementType.UINT32;
            default: return ElementType.UINT16;
        }
    }

    /** Tests external transfer enums independently of the internal storage combination.
     * 내부 저장 형식과의 조합에 앞서 외부 전송 열거값을 확인한다.
     * @param format external components / 외부 성분
     * @param type element representation / 원소 표현
     * @return true for recognized enums / 알려진 열거값이면 참 */
    static boolean transfer(int format, int type) {
        boolean components = format == 0x1906 || format == 0x1909 || format == 0x190a;
        boolean element = false;
        // 저장소 전용 식별자를 외부 성분 배열로 잘못 받지 않는다.
        for (int[] row : FORMATS) {
            if (row[1] == format) components = true;
            if (row[2] == type) element = true;
        }
        return components && element;
    }

    /** Returns a validated pixel size, allowing full precision input to half-float storage.
     * 반정밀도 저장소에 단정밀도 입력을 허용하여 화소 크기를 검사한다.
     * @param storage internal format / 내부 형식
     * @param format external format / 외부 형식
     * @param type transfer type / 전송 형식
     * @param dom DOM image upload / DOM 이미지 업로드
     * @return bytes per pixel, zero for mismatch or minus one if unknown / 화소당 바이트, 불일치 시 0, 미등록 시 -1 */
    static int bytes(int storage, int format, int type, boolean dom) {
        int[] row = find(storage);
        if (row == null) return -1;
        if (row[1] != format || dom && (type == 0x1400 || integer(storage) != 0 && type != 0x1401)) return 0;
        if (dom && depth(storage)) return 0;
        if (storage == 0x81a5 && type == 0x1405) return 4;
        // 일부 압축 저장 형식은 성분을 펼친 바이트나 실수 입력도 받는다.
        if (storage == 0x8d62 && type == 0x1401) return 3;
        if ((storage == 0x8056 || storage == 0x8057) && type == 0x1401) return 4;
        if (storage == 0x8057 && type == 0x8368 && !dom) return 4;
        if (storage == 0x8c3a || storage == 0x8c3d) {
            if (type == 0x1406) return 12;
            if (type == 0x140b) return 6;
            if (type == 0x8c3e && dom) return 0;
        }
        if (row[2] != type && !(row[2] == 0x140b && type == 0x1406)) return 0;
        return row[3] * element(type).getSize();
    }

    /** Tests for a depth or depth-stencil storage format. / 깊이 또는 깊이·스텐실 저장 형식인지 검사한다.
     * @param storage internal format / 내부 형식
     * @return true for depth data / 깊이 자료면 참 */
    static boolean depth(int storage) {
        return storage == 0x81a5 || storage == 0x81a6 || storage == 0x8cac || storage == 0x88f0 || storage == 0x8cad;
    }

    /** Maps GLSL sampler types to binding slots plus one.
     * GLSL 샘플러 형식을 바인딩 슬롯 번호에 1을 더한 값으로 변환한다.
     * @param type active uniform type / 활성 uniform 형식
     * @return slot plus one or zero for other uniforms / 슬롯 번호에 1을 더한 값, 그 외에는 0 */
    static int sampler(int type) {
        switch (type) {
            case 0x8b5e: case 0x8b62: case 0x8dca: case 0x8dd2: return 1;
            case 0x8b60: case 0x8dc5: case 0x8dcc: case 0x8dd4: return 2;
            case 0x8b5f: case 0x8dcb: case 0x8dd3: return 3;
            case 0x8dc1: case 0x8dc4: case 0x8dcf: case 0x8dd7: return 4;
            default: return 0;
        }
    }

    /** Returns integer component kind for a storage format.
     * 저장 형식의 정수 성분 종류를 구한다.
     * @param storage internal format / 내부 형식
     * @return 1 for signed, 2 for unsigned or 0 / 부호 있으면 1, 없으면 2, 나머지 0 */
    static int integer(int storage) {
        int[] row = find(storage);
        if (row == null || row[1] != 0x8d94 && row[1] != 0x8228 && row[1] != 0x8d98 && row[1] != 0x8d99) return 0;
        return (row[2] & 1) != 0 || storage == 0x906f ? 2 : 1;
    }

    /** Reserves enough bytes for the driver representation.
     * 장치 표현을 담도록 충분한 바이트를 예약한다.
     * @param storage internal format / 내부 형식
     * @return conservative bytes per pixel / 여유를 둔 화소당 바이트 */
    static int reserve(int storage) {
        int[] row = find(storage);
        return row == null ? 4 : Math.max(4, (row[3] == 3 ? 4 : row[3]) * element(row[2]).getSize());
    }

    /** Identifies 32-bit floating point component storage. / 32비트 실수 성분 저장 여부를 확인한다.
     * @param storage internal format / 내부 형식
     * @return true for 32-bit floats / 32비트 실수이면 참 */
    static boolean fullFloat(int storage) {
        int[] row = find(storage);
        return row != null && row[2] == 0x1406;
    }
}
