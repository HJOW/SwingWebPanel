package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Map;

/** Describes a transparency group used as a graphics-state soft mask. / 그래픽 상태 소프트 마스크로 사용하는 투명도 그룹을 설명한다. */
final class PdfSoftMask {
    /** Form stream providing mask samples. / 마스크 샘플을 제공하는 폼 스트림. */
    final PdfFile.Indirect form;
    /** Form entries including the bounding box and mapping. / 경계 상자와 매핑을 포함한 폼 항목. */
    final Map<String, PdfObject> entries;
    /** Group attributes of the form. / 폼의 그룹 속성. */
    final PdfTransparencyGroup group;
    /** Graphics setup captured at establishment, with the previous mask omitted. / 설정 순간에 보관한 그래픽 구성과 제거한 이전 마스크. */
    final PdfGraphicsState initial;
    /** Transfer function applied to a normalized mask sample, or null for Identity. / 정규화한 마스크 샘플에 적용하는 전달 함수 또는 Identity이면 null. */
    final PdfFunction transfer;
    /** Whether the mask derives its value from CIE or device luminosity. / CIE 또는 장치 명도로 마스크 값을 얻는지 여부. */
    final boolean luminosity;
    /** Explicit backdrop components of a luminosity mask, or null for the initial colour. / 명도 마스크의 명시 배경 성분 또는 초기 색이면 null. */
    private final PdfObject backdrop;

    /** Binds a validated form and the graphics state at the time of gs. / 검증한 폼과 gs 호출 시점의 그래픽 상태를 연결한다.
     * @param form mask form stream / 마스크 폼 스트림
     * @param entries form dictionary / 폼 사전
     * @param group transparency attributes / 투명도 속성
     * @param initial graphics state captured at establishment / 설정 순간에 보관한 그래픽 상태
     * @param transfer scalar transfer, or null for Identity / 스칼라 전달 함수 또는 Identity이면 null
     * @param luminosity whether to use group luminosity / 그룹 명도를 사용할지 여부
     * @param backdrop optional background process components / 선택 배경 프로세스 성분
     */
    private PdfSoftMask(PdfFile.Indirect form, Map<String, PdfObject> entries, PdfTransparencyGroup group,
            PdfGraphicsState initial, PdfFunction transfer, boolean luminosity, PdfObject backdrop) {
        this.form = form;
        this.entries = entries;
        this.group = group;
        this.initial = new PdfGraphicsState(initial);
        this.initial.softMask = null;
        this.initial.clip = null;
        this.transfer = transfer;
        this.luminosity = luminosity;
        this.backdrop = backdrop;
    }

    /** Resolves a mask resource or the name None. / 마스크 리소스 또는 None 이름을 해석한다.
     * @param file open document / 열린 문서
     * @param value resolved soft-mask value / 해석한 소프트 마스크 값
     * @param state graphics state at the time of gs / gs 호출 시점의 그래픽 상태
     * @param offset operator source location / 연산자 원본 위치
     * @return validated mask or null for None / 검증한 마스크 또는 None이면 null
     * @throws IOException on invalid or out-of-scope mask data / 마스크 데이터 오류 또는 미지원 범위 시
     */
    static PdfSoftMask read(PdfFile file, PdfObject value, PdfGraphicsState state, long offset) throws IOException {
        if (value.type == PdfObject.Type.NAME && "None".equals(value.name())) {
            return null;
        }
        Map<String, PdfObject> dictionary = PdfCatalog.dictionary(value, "soft mask");
        PdfObject type = file.resolve(dictionary.get("Type"));
        if (!PdfCatalog.missing(type) && !named(type, "Mask")) {
            throw PdfLexer.error("Invalid PDF soft-mask Type", offset);
        }
        PdfObject method = file.resolve(dictionary.get("S"));
        boolean luminosity = named(method, "Luminosity");
        if (!luminosity && !named(method, "Alpha")) {
            throw PdfLexer.error("Invalid PDF soft-mask subtype", offset);
        }
        PdfObject source = dictionary.get("G");
        PdfFile.Indirect form = source != null && source.type == PdfObject.Type.REFERENCE ? file.object(source.reference()) : null;
        if (form == null || form.streamOffset < 0) {
            throw PdfLexer.error("Invalid PDF soft-mask form reference", offset);
        }
        Map<String, PdfObject> entries = PdfCatalog.dictionary(form.value, "soft-mask form");
        if (!named(file.resolve(entries.get("Subtype")), "Form")) {
            throw PdfLexer.error("PDF soft-mask G must name a Form XObject", offset);
        }
        PdfTransparencyGroup group = PdfTransparencyGroup.read(file, entries.get("Group"), offset);
        if (group == null) {
            throw PdfLexer.error("PDF soft-mask form requires a transparency group", offset);
        }
        if (luminosity && PdfCatalog.missing(group.colorSpace)) {
            throw PdfLexer.error("PDF luminosity mask requires an explicit group colour space", offset);
        }
        PdfObject conversion = file.resolve(dictionary.get("TR"));
        PdfFunction transfer = null;
        if (!PdfCatalog.missing(conversion) && !named(conversion, "Identity")) {
            transfer = PdfFunction.read(file, dictionary.get("TR"));
            if (transfer.domain.length != 2 || transfer.domain[0] > 0 || transfer.domain[1] < 1 || transfer.outputCount != 1) {
                throw PdfLexer.error("PDF soft-mask transfer function must map one unit input to a scalar", offset);
            }
        }
        PdfObject backdrop = luminosity ? file.resolve(dictionary.get("BC")) : null;
        return new PdfSoftMask(form, entries, group, state, transfer, luminosity, backdrop);
    }

    /** Resolves opaque backdrop components for a luminosity mask. / 명도 마스크의 불투명 배경 성분을 해석한다.
     * @param file open document / 열린 문서
     * @param space resolved group process space / 해석한 그룹 프로세스 공간
     * @param offset source operator position / 원본 연산자 위치
     * @return background process components or null in an alpha mask / 배경 프로세스 성분, 알파 마스크에서는 null
     * @throws IOException on invalid component values or count / 성분 값 또는 개수 오류 시
     */
    double[] backdrop(PdfFile file, PdfColorSpace space, long offset) throws IOException {
        if (!luminosity) {
            return null;
        }
        double[] values = PdfColorSpace.numbers(file, backdrop, "soft mask BC", space.components, space.initialComponents());
        // 명시된 배경은 프로세스 공간의 각 성분 범위를 지켜야 한다.
        for (int i = 0; i < values.length; i++) {
            if (values[i] != space.component(values, i)) {
                throw PdfLexer.error("PDF soft-mask backdrop component out of range", offset);
            }
        }
        return values;
    }

    /** Tests a resolved PDF name. / 해석한 PDF 이름을 검사한다.
     * @param object resolved PDF value / 해석한 PDF 값
     * @param name required name / 필요한 이름
     * @return whether the value is the requested name / 값이 요구한 이름인지 여부
     */
    private static boolean named(PdfObject object, String name) {
        return object != null && object.type == PdfObject.Type.NAME && name.equals(object.name());
    }

    /** Evaluates the mask transfer and packs its clamped byte. / 마스크 전달 함수를 평가하고 범위를 맞춘 바이트로 저장한다.
     * @param value alpha or luminosity input / 알파 또는 명도 입력
     * @param output scratch scalar function output / 작업용 스칼라 함수 출력
     * @return unsigned mask sample in 0 to 255 / 0~255의 부호 없는 마스크 샘플
     * @throws PdfException if transfer evaluation fails / 전달 함수 평가 실패 시
     */
    int sample(double value, double[] output) throws PdfException {
        if (transfer != null) {
            transfer.evaluate(value, output);
            value = output[0];
        }
        return Math.round(PdfDeviceColor.unit(value) * 255);
    }

    /** Retains cropped samples and one constant for all surrounding pixels. / 잘라 낸 샘플과 주변 화소의 상수 하나를 보관한다. */
    static final class Samples {
        /** Sampled mask area, if it intersects the mark. / 표시와 교차하는 경우 샘플링한 마스크 영역. */
        private final PdfTransparencyGroup.Layer area;
        /** Transfer result where the mask group has no coverage. / 마스크 그룹의 피복이 없는 구간의 전달 함수 결과. */
        private final int outside;

        /** Stores an optional sample area and its outside value. / 선택 샘플 영역과 바깥 값을 보관한다.
         * @param area optional sampled group area / 선택 샘플 그룹 영역
         * @param outside value outside the group box / 그룹 상자 바깥의 값
         */
        Samples(PdfTransparencyGroup.Layer area, int outside) {
            this.area = area;
            this.outside = outside;
        }

        /** Returns the mask scalar in the receiving mark's coordinates. / 받는 표시의 좌표로 마스크 스칼라를 반환한다.
         * @param x mark column / 표시 열
         * @param y mark row / 표시 행
         * @return normalized sample / 정규화한 샘플
         */
        double at(int x, int y) {
            return (area == null ? outside : area.maskSample(x, y, outside)) / 255.0;
        }

        /** Releases the retained mask group layer. / 보관한 마스크 그룹 계층을 해제한다. */
        void dispose() {
            if (area != null) {
                area.dispose();
            }
        }
    }
}
