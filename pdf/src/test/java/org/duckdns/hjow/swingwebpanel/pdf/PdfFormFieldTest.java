package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies static PDF form values and inherited appearance properties. / 정적 PDF 양식 값과 상속 외형 속성을 검증한다. */
public final class PdfFormFieldTest {
    /** Creates the form metadata test suite. / 양식 메타데이터 시험 모음을 만든다. */
    public PdfFormFieldTest() {
    }

    /** Resolves nearest field values and choices and checks button-state precedence. / 가장 가까운 필드 값·선택지를 해석하고 단추 상태의 우선순위를 확인한다.
     * @throws IOException if a fixture cannot be parsed / 시험 자료를 해석할 수 없을 때
     */
    public void testInheritedFieldValuesAndAppearance() throws IOException {
        PdfFile file = PdfCatalogTest.document("<< /Type /Catalog /Pages 2 0 R /AcroForm << /DA (/Helv 9 Tf .25 g) /Q 2 >> >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 /MediaBox [0 0 40 40] >>",
                "<< /Type /Page /Annots [4 0 R 5 0 R 6 0 R 11 0 R] >>",
                "<< /Subtype /Widget /Rect [1 1 10 8] /Parent 7 0 R /V <FEFFC591C2DD> /Q 1 >>",
                "<< /Subtype /Widget /Rect [1 12 10 18] /Parent 9 0 R >>",
                "<< /Subtype /Widget /Rect [1 22 10 28] /Parent 10 0 R /AS /Off >>",
                "<< /Parent 8 0 R /V (parent) /Ff 4096 >>", "<< /FT /Tx /Q 2 >>",
                "<< /FT /Ch /V [(A) (B)] /Opt [[(A) <FEFFC120D0DD>] (B)] /DA (/Cour 7 Tf 0 1 0 rg) >>",
                "<< /FT /Btn /V /Yes /Ff 32768 >>", "<< /Subtype /Widget /Rect [14 22 22 28] /Parent 10 0 R >>");
        try {
            PdfCatalog catalog = new PdfCatalog(file);
            List<PdfAnnotations.Annotation> widgets = new PdfAnnotations(file, catalog).page(0);
            PdfFormField text = widgets.get(0).field;
            Check.equal("Tx", text.type, "grandparent provides the field type");
            Check.equal("양식", text.values.get(0), "widget value overrides inherited value");
            Check.equal(PdfFormField.MULTILINE, text.flags, "parent provides flags");
            Check.equal(1, text.alignment, "widget alignment overrides defaults");
            Check.equal("/Helv 9 Tf .25 g", new String(text.appearance, "US-ASCII"), "form-wide default appearance");
            PdfFormField choice = widgets.get(1).field;
            Check.equal("선택", choice.values.get(0), "choose label from the export/display pair");
            Check.equal("B", choice.values.get(1), "a plain option is its display text");
            Check.equal(2, choice.alignment, "form-wide default alignment");
            Check.equal("/Cour 7 Tf 0 1 0 rg", new String(choice.appearance, "US-ASCII"), "field-specific default appearance");
            Check.equal("Off", widgets.get(2).field.state, "widget AS precedes parent value");
            Check.equal("Yes", widgets.get(3).field.state, "inherited button state when AS is absent");
            Check.equal(PdfFormField.RADIO, widgets.get(3).field.flags, "inherited radio type");
        } finally {
            file.close();
        }
    }

    /** Checks that a circular field relationship has a format diagnostic. / 순환 필드 관계가 형식 진단을 내는지 확인한다.
     * @throws IOException on unexpected fixture failure / 예상하지 못한 시험 자료 오류 시
     */
    public void testFieldParentCycle() throws IOException {
        PdfFile file = PdfCatalogTest.document("<< /Type /Catalog /Pages 2 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 /MediaBox [0 0 40 40] >>", "<< /Type /Page /Annots [4 0 R] >>",
                "<< /Subtype /Widget /Rect [1 1 10 8] /Parent 5 0 R >>", "<< /FT /Tx /Parent 4 0 R /V (cycle) >>");
        try {
            PdfCatalog catalog = new PdfCatalog(file);
            PdfAnnotations.Annotation widget = new PdfAnnotations(file, catalog).page(0).get(0);
            Check.isNull(widget.field, "invalid field does not remove the widget annotation");
            try {
                PdfFormField.read(file, catalog, widget.entries);
                Check.fail("accepted cyclic field parents");
            } catch (PdfException e) {
                Check.contains(e.getMessage(), "Cyclic PDF form field", "form cycle diagnostic");
            }
        } finally {
            file.close();
        }
    }
}
