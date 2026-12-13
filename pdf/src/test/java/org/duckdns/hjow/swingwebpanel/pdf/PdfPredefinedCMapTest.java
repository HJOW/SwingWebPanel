package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.File;
import java.io.IOException;
import java.util.Enumeration;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies installed Adobe CMap resources and known East Asian encodings. / 설치한 Adobe CMap 리소스와 알려진 동아시아 인코딩을 검증한다. */
public final class PdfPredefinedCMapTest {
    /** Artifact directory containing Adobe CMaps and their licence. / Adobe CMap과 라이선스를 포함한 산출물 디렉터리. */
    private static final String RESOURCE_PATH = "org/duckdns/hjow/swingwebpanel/pdf/cmap/adobe/";

    /** Creates installed CMap tests. / 설치 CMap 시험을 만든다. */
    public PdfPredefinedCMapTest() {
    }

    /** Checks real Unicode and regional-code examples, including a vertical override. / 세로 덮어쓰기를 포함한 실제 유니코드와 지역 코드 예제를 확인한다.
     * @throws IOException when a bundled CMap cannot be read / 동봉 CMap을 읽을 수 없을 때
     */
    public void testEastAsianGlyphMappings() throws IOException {
        code("UniGB-UTF16-H", 4162, 0x4E, 0x00);
        code("UniCNS-UTF16-H", 595, 0x4E, 0x00);
        code("UniJIS-UTF16-H", 1200, 0x4E, 0x00);
        code("UniKS-UTF16-H", 1086, 0xAC, 0x00);
        code("KSC-EUC-H", 1086, 0xB0, 0xA1);
        code("B5pc-H", 595, 0xA4, 0x40);
        code("GB-EUC-H", 940, 0xB0, 0xA1);
        code("90ms-RKSJ-H", 634, 0x81, 0x41);
        code("90ms-RKSJ-V", 7887, 0x81, 0x41);
        code("90ms-RKSJ-V", 633, 0x81, 0x40);
        code("Identity-H", 0x12FE, 0x12, 0xFE);
        code("Identity-V", 0x12FE, 0x12, 0xFE);
        Check.isTrue(map("Identity-V").vertical, "identity vertical mode");
        Check.isTrue(map("90ms-RKSJ-V").vertical, "predefined vertical mode");
        Check.isTrue(!map("90ms-RKSJ-H").vertical, "predefined horizontal mode");
    }

    /** Opens every bundled map and checks that the original licensing documents are present. / 동봉 매핑을 모두 열고 원본 라이선스와 판본 문서를 확인한다.
     * @throws IOException if the artifact or a map is unreadable / 산출물 또는 매핑을 읽을 수 없을 때
     */
    public void testAllBundledCMapsCanBeRead() throws IOException {
        JarFile jar = new JarFile(new File(System.getProperty("swp.jar")));
        try {
            Check.isTrue(jar.getJarEntry(RESOURCE_PATH + "LICENSE.md") != null, "Adobe licence in the PDF artifact");
            Check.isTrue(jar.getJarEntry(RESOURCE_PATH + "VERSIONS.txt") != null, "Adobe map versions in the PDF artifact");
            int loaded = 0;
            Enumeration<JarEntry> entries = jar.entries();
            // 실제 배포 JAR 열거에서 Adobe 자료를 읽어 전부 파싱한다.
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String path = entry.getName();
                if (path.startsWith(RESOURCE_PATH) && !entry.isDirectory()) {
                    String name = path.substring(RESOURCE_PATH.length());
                    if (name.indexOf('.') < 0) {
                        PdfCMap decoded = map(name);
                        if (name.endsWith("-V")) {
                            Check.isTrue(decoded.vertical, "vertical bundled CMap " + name);
                        }
                        loaded++;
                    }
                }
            }
            Check.equal(167, loaded, "all four Adobe character collections are bundled");
        } finally {
            jar.close();
        }
    }

    /** Matches the glyph identifier of an exact encoded character. / 정확히 부호화한 문자의 글리프 식별자를 비교한다.
     * @param name predefined encoding name / 사전 정의 인코딩 이름
     * @param expected Adobe collection CID / Adobe 문자 모음 CID
     * @param bytes byte values from most significant to least significant / 상위부터 하위 순서의 바이트 값
     * @throws IOException if the map is unreadable / 매핑을 읽을 수 없을 때
     */
    private static void code(String name, int expected, int... bytes) throws IOException {
        byte[] encoded = new byte[bytes.length];
        // 시험 코드의 부호 없는 바이트 값을 원본 문자열로 묶는다.
        for (int i = 0; i < bytes.length; i++) {
            encoded[i] = (byte) bytes[i];
        }
        PdfCMap map = map(name);
        PdfCMap.Code code = map.next(encoded, 0);
        Check.isTrue(code.valid, name + " recognized code");
        Check.equal(bytes.length, code.length, name + " consumed code width");
        Check.equal(expected, map.cid(code), name + " Adobe CID");
    }

    /** Resolves a predefined map without a PDF containing the name. / 이름이 든 PDF 없이 사전 정의 매핑을 해석한다.
     * @param name PDF CMap name / PDF CMap 이름
     * @return resolved CMap / 해석한 CMap
     * @throws IOException if the map is unreadable / 매핑을 읽을 수 없을 때
     */
    private static PdfCMap map(String name) throws IOException {
        return PdfCMap.read(null, new PdfObject(PdfObject.Type.NAME, name), null, 0);
    }
}
