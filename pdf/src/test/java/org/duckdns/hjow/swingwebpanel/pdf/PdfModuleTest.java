package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.File;
import java.util.Enumeration;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies that the PDF JAR and the browser JAR are separate. / PDF JAR와 브라우저 JAR의 경계를 확인한다. */
public final class PdfModuleTest {

    /** Class entry prefix owned by the PDF module. / PDF 모듈의 클래스 항목 접두사. */
    private static final String PDF_PACKAGE = "org/duckdns/hjow/swingwebpanel/pdf/";

    /** Creates the module test suite. / 모듈 시험 모음을 만든다. */
    public PdfModuleTest() {
    }

    /**
     * Checks the PDF JAR contents and failure API on the actual test runtime.
     * PDF JAR의 내용과 실행 환경의 실패 API를 확인한다.
     * @throws Exception if the artifact cannot be read / 산출물을 읽을 수 없을 때
     */
    public void testPdfArtifactAndFailureType() throws Exception {
        File file = new File(System.getProperty("swp.jar"));
        JarFile jar = new JarFile(file);
        try {
            Check.equal("SwingWebPanel PDF", jar.getManifest().getMainAttributes().getValue("Implementation-Title"),
                    "module title");
            Check.notNull(jar.getJarEntry(PDF_PACKAGE + "PdfException.class"), "PDF class is packaged");
            Enumeration<JarEntry> entries = jar.entries();
            // JAR에 브라우저·시험·서드파티 클래스가 섞였는지 확인한다.
            while (entries.hasMoreElements()) {
                String path = entries.nextElement().getName();
                if (path.endsWith(".class")) {
                    Check.isTrue(path.startsWith(PDF_PACKAGE) && !path.endsWith("Test.class"), path);
                }
            }
        } finally {
            jar.close();
        }
        PdfException failure = new PdfException(PdfException.Kind.INVALID_FORMAT, "missing PDF header");
        Check.equal(PdfException.Kind.INVALID_FORMAT, failure.getKind(), "reader failure category");
        Check.equal("missing PDF header", failure.getMessage(), "reader diagnostic");
    }

    /**
     * Checks that adding the optional module does not package PDF classes in the browser.
     * 선택 모듈을 추가해도 PDF 클래스가 브라우저 JAR에 들어가지 않는지 확인한다.
     * @throws Exception if the artifact cannot be read / 산출물을 읽을 수 없을 때
     */
    public void testBrowserArtifactRemainsIndependent() throws Exception {
        File artifact = new File(SwingWebPanel.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        JarFile jar = new JarFile(artifact);
        try {
            Check.notNull(jar.getJarEntry("org/duckdns/hjow/swingwebpanel/SwingWebPanel.class"), "browser class");
            Enumeration<JarEntry> entries = jar.entries();
            // 브라우저 산출물 안의 클래스와 리소스에서 PDF 패키지의 항목을 찾는다.
            while (entries.hasMoreElements()) {
                String path = entries.nextElement().getName();
                Check.isFalse(path.startsWith(PDF_PACKAGE), path);
            }
        } finally {
            jar.close();
        }
    }
}
