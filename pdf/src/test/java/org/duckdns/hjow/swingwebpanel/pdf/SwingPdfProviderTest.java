package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.content.PdfProvider;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the browser-owned PDF contract with the actual optional provider. / 실제 선택 공급자로 브라우저 소유 PDF 계약을 검증한다. */
public final class SwingPdfProviderTest {
    /** Creates the optional provider test suite. / 선택 공급자 시험 모음을 만든다. */
    public SwingPdfProviderTest() {
    }

    /** Tests loading the optional module on the normal browser component. / 일반 브라우저 컴포넌트에서 선택 모듈 로딩을 시험한다. */
    public void testOptionalModuleEnabledState() {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            Check.isTrue(SwingWebPanel.isPdfModuleAvailable(), "optional provider loaded by class name");
            Check.isTrue(!panel.isPdfModuleEnabled(), "module is initially disabled");
            panel.setPdfModuleEnabled(true);
            Check.isTrue(panel.isPdfModuleEnabled(), "module enabled on demand");
            panel.setPdfModuleEnabled(false);
            Check.isTrue(!panel.isPdfModuleEnabled(), "module is disabled for future loads");
        } finally {
            panel.dispose();
        }
    }

    /** Checks opening a spooled source without taking ownership of its file. / 스풀 파일 소유권을 가져오지 않고 원본을 여는지 확인한다.
     * @throws IOException on an input or rendering failure / 입력 또는 그리기 실패 시
     */
    public void testProviderPageAndSpoolOwnership() throws IOException {
        File file = File.createTempFile("swingwebpanel-provider-", ".pdf");
        MediaData data = null;
        try {
            FileOutputStream output = new FileOutputStream(file);
            try {
                output.write(PdfRenderCorpusTest.corpus());
            } finally {
                output.close();
            }
            data = MediaData.ofTemporaryFile(file);
            PdfProvider.Document document = new SwingPdfProvider().open(data, null);
            try {
                Check.equal(20, document.getPageCount(), "document page count received through provider");
                Check.equal("1", document.getPageLabel(0), "provider page label");
                Check.equal(new Dimension(745, 588), document.getPageSize(1), "rotated crop size");
                BufferedImage page = document.render(0, 1);
                try {
                    PdfTextRenderingTest.near(page, 94, 698, Color.BLUE, "provider raster contains the stamp");
                } finally {
                    page.flush();
                }
                Check.equal(20, document.printBook().getNumberOfPages(), "original print book through provider");
            } finally {
                document.close();
            }
            Check.isTrue(file.exists() && !data.isReleased(), "the snapshot continues to own its spool");
        } finally {
            if (data != null) {
                data.release();
            } else {
                file.delete();
            }
        }
        Check.isTrue(!file.exists(), "browser-owned spool file released");
    }

    /** Exposes a stable password prompt signal and reuses the same encoded response. / 안정적인 암호 입력 신호를 제공하고 같은 인코딩 응답을 다시 사용한다.
     * @throws IOException on an unexpected load failure / 예상하지 못한 로드 실패 시
     */
    public void testProviderPasswordSignal() throws IOException {
        MediaData data = MediaData.of(PdfAesSecurityTest.document(6, -4));
        PdfProvider provider = new SwingPdfProvider();
        try {
            try {
                provider.open(data, null).close();
                Check.fail("encrypted source should require a password");
            } catch (PdfProvider.PasswordRequired e) {
                Check.isTrue(e.getCause() instanceof PdfException, "provider keeps the source diagnostic");
            }
            PdfProvider.Document document = provider.open(data, "gold-owner".toCharArray());
            try {
                Check.equal(1, document.getPageCount(), "retry opens the same encoded source");
            } finally {
                document.close();
            }
        } finally {
            data.release();
        }
    }
}
