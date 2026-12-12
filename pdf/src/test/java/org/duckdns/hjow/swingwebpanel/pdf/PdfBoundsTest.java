package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.File;
import java.io.InterruptedIOException;
import java.io.RandomAccessFile;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Runs format and resource-bound probes, including on a 64 MiB Java 6 heap. / 64 MiB Java 6 힙에서도 파일 형식과 자원 한도를 시험한다. */
public final class PdfBoundsTest {

    /** Creates the resource limit tests. / 자원 한도 시험 모음을 만든다. */
    public PdfBoundsTest() {
    }

    /** Checks that a large damaged file is rejected before a repair search. / 큰 손상 파일을 복구 검색 전에 거부하는지 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testRecoverySearchLimitAndClose() throws Exception {
        File file = File.createTempFile("swingwebpanel-large-pdf-", ".pdf");
        try {
            RandomAccessFile sparse = new RandomAccessFile(file, "rw");
            try {
                sparse.writeBytes("%PDF-1.7\n");
                sparse.setLength(64L * 1024 * 1024 + 1);
            } finally {
                sparse.close();
            }
            // 같은 파일을 다시 열어도 같은 종류로 실패하고 파일 핸들을 해제해야 한다.
            for (int attempt = 0; attempt < 2; attempt++) {
                try {
                    PdfFile opened = PdfFile.open(file);
                    opened.close();
                    Check.fail("large damaged PDF passed the recovery limit");
                } catch (PdfException e) {
                    Check.equal(PdfException.Kind.LIMIT_EXCEEDED, e.getKind(), "classified recovery search limit");
                    Check.contains(e.getMessage(), "recovery search", "specific repair budget");
                }
            }
        } finally {
            Check.isTrue(file.delete(), "failed recovery released the file");
        }
    }

    /** Checks large lexical gaps and compressed output before allocation. / 큰 어휘 간격과 압축 해제 크기를 메모리 할당 전에 검사하는지 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testLexicalAndInflationLimits() throws Exception {
        byte[] gap = new byte[8 * 1024 * 1024 + 1];
        Arrays.fill(gap, (byte) ' ');
        PdfInput input = new PdfInput(gap);
        try {
            new PdfLexer(input, 0, input.length()).next();
            Check.fail("oversized lexical gap accepted");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.LIMIT_EXCEEDED, e.getKind(), "lexical gap category");
            Check.contains(e.getMessage(), "spacing", "lexical gap diagnostic");
        } finally {
            input.close();
        }
        byte[] compressed = PdfFiltersTest.deflate(new byte[2 * 1024 * 1024]);
        try {
            PdfFilters.decode(compressed, PdfFiltersTest.object("/FlateDecode"), null, 65536);
            Check.fail("oversized output accepted");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.LIMIT_EXCEEDED, e.getKind(), "decoded size category");
            Check.contains(e.getMessage(), "output budget", "decoded size diagnostic");
        }
    }

    /** Checks that interrupted reads and decodes propagate cancellation and preserve the interrupt flag. / 중단된 읽기와 해제 작업이 취소를 전달하고 인터럽트 상태를 보존하는지 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testInterruptionStopsPdfWork() throws Exception {
        PdfInput input = new PdfInput("[1 2 3]".getBytes("US-ASCII"));
        PdfObject filter = PdfFiltersTest.object("/FlateDecode");
        byte[] encoded = PdfFiltersTest.deflate(new byte[1024]);
        Thread.currentThread().interrupt();
        try {
            try {
                new PdfLexer(input, 1, input.length()).next();
                Check.fail("interrupted lexical work returned a token");
            } catch (InterruptedIOException e) {
                Check.isTrue(Thread.currentThread().isInterrupted(), "lexer retains interrupt flag");
            }
            try {
                PdfFilters.decode(encoded, filter, null, 1024);
                Check.fail("interrupted filter work decoded bytes");
            } catch (InterruptedIOException e) {
                Check.isTrue(Thread.currentThread().isInterrupted(), "filter retains interrupt flag");
            }
        } finally {
            Thread.interrupted();
            input.close();
        }
        Check.equal(1024, PdfFilters.decode(encoded, filter, null, 1024).length, "independent job still runs");
    }
}
