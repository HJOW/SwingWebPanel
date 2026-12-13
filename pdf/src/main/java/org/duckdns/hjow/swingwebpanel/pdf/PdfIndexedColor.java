package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.io.IOException;

/** Maps an integer PDF palette index to the components of a base colour space. / PDF 팔레트의 정수 색인을 기본 색 공간의 성분으로 대응시킨다. */
final class PdfIndexedColor extends PdfColorSpace {

    /** Base colour space used to interpret palette sample components. / 팔레트 샘플 성분을 해석하는 기본 색 공간. */
    private final PdfColorSpace base;
    /** Packed base colour component bytes. / 압축한 기본 색 성분 바이트. */
    private final byte[] lookup;
    /** Display conversions computed on demand for each index. / 요청 시 색인별로 구한 화면 변환 값. */
    private final Color[] palette;
    /** Tracks conversions whose result can be transparent. / 변환 결과가 투명일 수도 있는 색인의 계산 여부. */
    private final boolean[] converted;

    /** Creates a bounded palette from validated lookup bytes. / 검증한 참조표 바이트로 크기를 제한한 팔레트를 만든다.
     * @param base base colour space / 기본 색 공간
     * @param maximum maximum allowed index / 허용한 최대 색인
     * @param lookup bytes for all palette entries / 팔레트 전체 항목의 바이트
     */
    private PdfIndexedColor(PdfColorSpace base, int maximum, byte[] lookup) {
        super(new double[] { 0, maximum });
        this.base = base;
        this.lookup = lookup;
        palette = new Color[maximum + 1];
        converted = new boolean[maximum + 1];
    }

    /** Resolves a PDF lookup byte string or stream and checks its exact table size. / PDF 참조표 바이트 문자열 또는 스트림을 읽고 정확한 표 크기를 확인한다.
     * @param file open PDF file / 열린 PDF 파일
     * @param base resolved base space / 해석한 기본 색 공간
     * @param high maximum valid index / 유효한 최대 색인
     * @param lookup table string or reference / 참조표 문자열 또는 참조
     * @return ready-to-use indexed space / 사용할 수 있는 색인 공간
     * @throws IOException on invalid base, index or lookup bytes / 기본 공간·색인·참조표 바이트가 잘못되었을 때
     */
    static PdfIndexedColor read(PdfFile file, PdfColorSpace base, PdfObject high, PdfObject lookup) throws IOException {
        if (base instanceof PdfIndexedColor) {
            throw PdfLexer.error("PDF Indexed colour space cannot use an Indexed base", 0);
        }
        if (base instanceof PdfPattern.Space) {
            throw PdfLexer.error("PDF Indexed colour space cannot use a Pattern base", 0);
        }
        PdfObject maximum = file.resolve(high);
        if (maximum == null || maximum.type != PdfObject.Type.INTEGER || maximum.integerValue() < 0 || maximum.integerValue() > 255) {
            throw PdfLexer.error("PDF Indexed colour space hival must be an integer from 0 to 255", 0);
        }
        int size = (int) maximum.integerValue() + 1;
        int length = size * base.components;
        PdfObject value = file.resolve(lookup);
        byte[] bytes;
        if (value != null && value.type == PdfObject.Type.STRING) {
            bytes = value.stringBytes();
        } else {
            // PDF 스트림은 간접 객체의 바이트 구간을 확보한 뒤 필터를 적용해야 한다.
            if (lookup == null || lookup.type != PdfObject.Type.REFERENCE) {
                throw PdfLexer.error("Expected a PDF Indexed lookup string or stream", 0);
            }
            PdfFile.Indirect object = file.object(lookup.reference());
            if (object == null || object.streamOffset < 0) {
                throw PdfLexer.error("Expected a PDF Indexed lookup stream", 0);
            }
            bytes = file.decodedStream(object, length);
        }
        if (bytes.length != length) {
            throw PdfLexer.error("Incorrect PDF Indexed lookup length", 0);
        }
        return new PdfIndexedColor(base, size - 1, bytes);
    }

    /** Indicates that a palette cannot replace a device space directly. / 팔레트를 장치 공간의 기본 대체로 사용할 수 없음을 나타낸다.
     * @return false for Indexed / Indexed이면 false
     */
    boolean canReplaceDevice() {
        return false;
    }

    /** Exposes the continuous colour space for interpolating palette entries. / 팔레트 항목 보간에 쓰는 연속 색 공간을 반환한다.
     * @return base colour space / 기본 색 공간
     */
    PdfColorSpace base() {
        return base;
    }

    /** Resolves one index to components in the base space. / 색인 하나를 기본 색 공간의 성분으로 해석한다.
     * @param value interpolator's source index / 보간에 입력할 원본 색인
     * @return independently owned base components / 독립적으로 소유하는 기본 성분
     */
    double[] unpack(double value) {
        double[] components = new double[base.components];
        unpack(value, components);
        return components;
    }

    /** Expands a palette entry into a reusable base colour buffer. / 팔레트 항목을 재사용하는 기본 색 버퍼에 푼다.
     * @param value original palette index / 원래 팔레트 색인
     * @param components caller-owned buffer for base components / 호출자가 보유한 기본 색 성분 버퍼
     */
    void unpack(double value, double[] components) {
        int index = (int) Math.round(PdfFunction.clamp(value, ranges[0], ranges[1]));
        int offset = index * base.components;
        // 한 바이트씩 기본 색 공간의 실제 성분 범위에 대응시킨다.
        for (int i = 0; i < components.length; i++) {
            components[i] = PdfFunction.interpolate(lookup[offset + i] & 255, 0, 255, base.ranges[i * 2], base.ranges[i * 2 + 1]);
        }
    }

    /** Rounds and bounds the index, then converts a palette entry on its first use. / 색인을 반올림해 범위를 적용하고 처음 사용할 팔레트 항목을 변환한다.
     * @param values one palette index / 팔레트 색인 하나
     * @return display colour, possibly no mark if the base draws none / 표시 색 또는 기본 공간이 그리지 않을 때 표시 없음
     * @throws PdfException if base-space conversion fails / 기본 공간 변환 실패 시
     */
    synchronized Color rgb(double[] values) throws PdfException {
        int index = (int) Math.round(component(values, 0));
        if (!converted[index]) {
            palette[index] = base.rgb(unpack(index));
            converted[index] = true;
        }
        return palette[index];
    }
}
