package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.io.ByteArrayOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks that every shipped IANA transition and footer is readable in the Java 6 runtime. / 배포한 IANA 전환과 끝 데이터를 모두 Java 6 실행 환경에서 읽을 수 있는지 확인한다. */
public final class TzifRulesTest {
    /** Constructs the Java 6 time zone test suite. / Java 6 시간대 시험 모음을 만든다. */
    public TzifRulesTest() {
    }

    /** Decodes each file and samples both explicit and recurring zone periods. / 모든 파일을 복호하고 명시·반복 시간대 구간을 표본화한다. */
    public void testEveryBundledZone() throws Exception {
        ZipInputStream zip = new ZipInputStream(IntlTimeZone.class.getResourceAsStream("tzif-2026c.zip"));
        int names = 0;
        try {
            ZipEntry entry;
            byte[] chunk = new byte[2048];
            while ((entry = zip.getNextEntry()) != null) { // 배포 자료의 모든 이름을 훑고 전환 자료를 복호한다.
                ByteArrayOutputStream data = new ByteArrayOutputStream();
                int size;
                while ((size = zip.read(chunk)) >= 0) { // TZif 항목 하나의 헤더와 자료를 그대로 읽는다.
                    data.write(chunk, 0, size);
                }
                TzifRules rules = TzifRules.read(data.toByteArray());
                Check.isTrue(Math.abs(rules.type(0).offset) <= 86400, entry.getName() + " historical offset");
                Check.isTrue(Math.abs(rules.type(4102444800000.0).offset) <= 86400, entry.getName() + " recurring offset");
                names++;
            }
        } finally {
            zip.close();
        }
        Check.isTrue(names >= 590, "the IANA archive contains named zones and links");
    }
}
