package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ElementType;

/** Describes ES 3 sized texture storage and permitted transfer layouts.
 * ES 3의 크기 지정 텍스처 저장 형식과 허용하는 전송 배치를 기술한다. */
final class WebGLFormats {
    /** Storage, format, transfer type and component count.
     * 저장 형식, 외부 형식, 전송 형식, 성분 수 순서다. */
    private static final int[][] FORMATS = {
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
            case 0x1406: return ElementType.FLOAT32;
            case 0x8368: case 0x8c3b: case 0x8c3e: return ElementType.UINT32;
            default: return ElementType.UINT16;
        }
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
        if (row[1] != format || dom && type == 0x1400) return 0;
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

    /** Identifies 32-bit floating point component storage. / 32비트 실수 성분 저장 여부를 확인한다.
     * @param storage internal format / 내부 형식
     * @return true for 32-bit floats / 32비트 실수이면 참 */
    static boolean fullFloat(int storage) {
        int[] row = find(storage);
        return row != null && row[2] == 0x1406;
    }
}
