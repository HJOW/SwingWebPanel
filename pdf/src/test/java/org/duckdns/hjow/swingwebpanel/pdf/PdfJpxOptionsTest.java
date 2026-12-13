package org.duckdns.hjow.swingwebpanel.pdf;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG 2000 coding and quantization settings. / JPEG 2000 부호화·양자화 설정을 검사한다. */
public final class PdfJpxOptionsTest {
    /** Creates the coding parameter tests. / 부호화 매개변수 시험을 만든다. */
    public PdfJpxOptionsTest() {
    }

    /** Checks header flags, precinct order, and all quantization representations. / 머리부 플래그·프리싱트 순서와 모든 양자화 표현을 검사한다.
     * @throws PdfException if valid marker fields cannot be read / 유효한 마커 필드를 읽지 못했을 때
     */
    public void testMarkerFields() throws PdfException {
        PdfJpxOptions options = new PdfJpxOptions(3);
        marker(options, 0xFF52, 7, 4, 0, 5, 1, 1, 0xA4, 3, 63, 1, 0, 0x54);
        marker(options, 0xFF5C, 0x40, 0x43, 0x48, 0x50, 0x58);
        marker(options, 0xFF53, 1, 0, 0, 4, 4, 0, 0);
        marker(options, 0xFF5D, 1, 0x61, 0x4C, 0x91);
        marker(options, 0xFF53, 2, 0, 0, 4, 4, 0, 0);
        marker(options, 0xFF5D, 2, 0x22, 0x47, 0x05);
        PdfJpxOptions.Effective resolved = options.resolve(null);
        Check.equal(7, resolved.coding.flags, "SOP, EPH and precincts");
        Check.equal(4, resolved.coding.progression, "CPRL progression");
        Check.equal(5, resolved.coding.layers, "quality layers");
        Check.isTrue(resolved.coding.colorTransform, "component transform");
        Check.equal(6, resolved.styles[0].logWidth, "block width uses low nibble plus two");
        Check.equal(5, resolved.styles[0].logHeight, "block height plus two");
        Check.equal(63, resolved.styles[0].blockFlags, "all six code block flags");
        Check.equal(0, resolved.styles[0].precincts[0], "unit precinct possible at the LL resolution");
        Check.equal(0x54, resolved.styles[0].precincts[1], "precinct exponents at resolution 1");
        Check.equal(255, resolved.styles[1].precincts[0], "the absent precinct has both exponents 15");
        Check.equal(2, resolved.quantizations[0].guard, "guard bits");
        Check.equal(0x4000, resolved.quantizations[0].steps[0], "reversible exponent in aligned word");
        Check.equal(1, resolved.quantizations[1].mode, "derived quantization mode");
        Check.equal(0x4C91, resolved.quantizations[1].steps[0], "derived step retains exponent and mantissa");
        Check.equal(2, resolved.quantizations[2].mode, "expounded quantization mode");
        Check.equal(0x4705, resolved.quantizations[2].steps[0], "expounded step retains exponent and mantissa");
        Check.isTrue(!options.read(0xFF64, new PdfJpxCursor(new byte[0])), "other header markers handled by the caller");
    }

    /** Checks that tile-wide options replace main component overrides and tile component options take precedence. / 타일 공통값이 주 머리부의 성분별 값을 대체하고 타일 성분별 값이 우선하는지 검사한다.
     * @throws PdfException if valid marker fields cannot be read / 유효한 마커 필드를 읽지 못했을 때
     */
    public void testEffectiveOptionsForTile() throws PdfException {
        PdfJpxOptions main = new PdfJpxOptions(2);
        marker(main, 0xFF52, 0, 0, 0, 1, 0, 0, 2, 2, 0, 1);
        marker(main, 0xFF53, 1, 0, 0, 3, 3, 0, 1);
        marker(main, 0xFF5C, 0x40, 0x30);
        marker(main, 0xFF5D, 1, 0x40, 0x38);
        PdfJpxOptions tile = new PdfJpxOptions(2);
        Check.equal(5, tile.resolve(main).styles[1].logWidth, "component style inherited from main header");
        Check.equal(0x3800, tile.resolve(main).quantizations[1].steps[0], "component step inherited from main header");
        marker(tile, 0xFF52, 0, 2, 0, 2, 0, 0, 4, 4, 0, 1);
        marker(tile, 0xFF5C, 0x40, 0x40);
        marker(tile, 0xFF53, 0, 0, 0, 5, 3, 0, 1);
        marker(tile, 0xFF5D, 0, 0x40, 0x48);
        PdfJpxOptions.Effective resolved = tile.resolve(main);
        Check.equal(2, resolved.coding.progression, "tile progression");
        Check.equal(6, resolved.styles[1].logWidth, "tile default replaces main component style");
        Check.equal(7, resolved.styles[0].logWidth, "tile component style replaces tile default");
        Check.equal(0x4000, resolved.quantizations[1].steps[0], "tile default replaces main component quantization");
        Check.equal(0x4800, resolved.quantizations[0].steps[0], "tile component quantization replaces tile default");
    }

    /** Applies Maxshift declarations independently of common coding and quantization. / 공통 부호화·양자화와 별개로 Maxshift 선언을 적용한다.
     * @throws PdfException if valid component declarations fail / 유효한 성분 선언을 읽지 못했을 때
     */
    public void testRegionOfInterestOptions() throws PdfException {
        PdfJpxOptions main = new PdfJpxOptions(2);
        marker(main, 0xFF52, 0, 0, 0, 1, 0, 0, 2, 2, 0, 1);
        marker(main, 0xFF5C, 0x40, 0x30);
        marker(main, 0xFF5E, 0, 0, 255);
        marker(main, 0xFF5E, 1, 0, 11);
        PdfJpxOptions tile = new PdfJpxOptions(2);
        marker(tile, 0xFF52, 0, 2, 0, 1, 0, 0, 2, 2, 0, 1);
        marker(tile, 0xFF5E, 1, 0, 0);
        PdfJpxOptions.Effective result = tile.resolve(main);
        Check.equal(255, result.shifts[0], "tile COD does not override main RGN");
        Check.equal(0, result.shifts[1], "zero explicitly overrides the main component shift");
        reject(tile, "Invalid or duplicate PDF JPEG 2000 RGN", 0xFF5E, 1, 0, 9);
        reject(tile, "Invalid or duplicate PDF JPEG 2000 RGN", 0xFF5E, 0, 1, 9);
        reject(tile, "component index", 0xFF5E, 2, 0, 9);
    }

    /** Rejects malformed lengths, indexes, flags, duplicates and incomplete effective settings. / 잘못된 길이·색인·플래그·중복과 부족한 최종 설정을 거부한다.
     * @throws PdfException on an unexpected setup error / 시험 준비 중 예상 밖 오류 시
     */
    public void testInvalidParameters() throws PdfException {
        PdfJpxOptions options = new PdfJpxOptions(1);
        reject(options, "COD flags", 0xFF52, 0, 0, 0, 0, 0);
        reject(options, "quality layer count", 0xFF52, 0, 0, 1, 1, 0);
        reject(options, "precinct exponent", 0xFF52, 1, 0, 0, 1, 0, 1, 2, 2, 0, 1, 0x11, 0x10);
        reject(options, "component index", 0xFF53, 1);
        reject(options, "coding style", 0xFF53, 0, 0, 0, 6, 6, 0, 1);
        reject(options, "quantization settings", 0xFF5C, 0x41, 0, 1, 0, 2);
        reject(options, "quantization settings", 0xFF5C, 0x42, 0);
        reject(new PdfJpxOptions(1), "segment length", 0xFF52, 0, 0, 0, 1, 0, 0, 2, 2, 0, 1, 0);
        marker(options, 0xFF52, 0, 0, 0, 1, 0, 1, 2, 2, 0, 1);
        marker(options, 0xFF5C, 0x40, 0x40);
        reject(options, "Duplicate", 0xFF5C, 0x40, 0x40);
        try {
            options.resolve(null);
            Check.fail("Accepted missing decomposition quantization steps");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "quantization steps", "one step is too few for four sub-bands");
        }
    }

    /** Checks that a marker with exact payload bytes is read. / 정확한 본문 바이트를 가진 마커를 읽었는지 확인한다.
     * @param options current header parameters / 현재 머리부 매개변수
     * @param code marker number / 마커 번호
     * @param bytes unsigned payload bytes / 부호 없는 본문 바이트
     * @throws PdfException if the payload cannot be read / 본문을 읽지 못했을 때
     */
    private static void marker(PdfJpxOptions options, int code, int... bytes) throws PdfException {
        byte[] payload = new byte[bytes.length];
        // 상수를 순서대로 시험용 바이트 배열에 담는다.
        for (int i = 0; i < bytes.length; i++) {
            payload[i] = (byte) bytes[i];
        }
        Check.isTrue(options.read(code, new PdfJpxCursor(payload)), "recognized marker " + code);
    }

    /** Checks the failure diagnostic of a marker with an invalid payload. / 잘못된 본문을 가진 마커의 진단을 검사한다.
     * @param options current header parameters / 현재 머리부 매개변수
     * @param message expected diagnostic fragment / 기대 진단 일부
     * @param code marker number / 마커 번호
     * @param bytes unsigned payload bytes / 부호 없는 본문 바이트
     */
    private static void reject(PdfJpxOptions options, String message, int code, int... bytes) {
        try {
            marker(options, code, bytes);
            Check.fail("Accepted invalid JPEG 2000 marker " + code);
        } catch (PdfException error) {
            Check.contains(error.getMessage(), message, "JPEG 2000 coding parameter diagnostic");
        }
    }
}
