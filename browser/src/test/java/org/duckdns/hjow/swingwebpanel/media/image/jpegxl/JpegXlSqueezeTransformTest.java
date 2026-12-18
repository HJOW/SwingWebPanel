package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import java.util.Arrays;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.jpegxl.JpegXlModularTransform.Plane;
import org.duckdns.hjow.swingwebpanel.media.image.jpegxl.JpegXlModularTransform.Planes;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks JPEG XL squeeze placement and reconstruction in both directions.
 * <p>
 * 양방향 JPEG XL 스퀴즈 배치와 재구성을 검증한다.
 */
public final class JpegXlSqueezeTransformTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXlSqueezeTransformTest() {
    }

    /** Restores a 5-by-3 plane with odd edges and both residual placements. / 홀수 경계 및 두 잔차 배치를 갖는 5×3 평면을 복원한다. */
    public void testExplicitOddSqueezes() throws MediaException {
        Planes planes = new Planes();
        planes.items.add(new Plane(5, 3, 0, 0));
        JpegXlSqueezeTransform transform = JpegXlSqueezeTransform.read(new JpegXlBits(new byte[] {0x45, 0, 1}));
        transform.prepare(planes);
        Check.equal(3, planes.items.size(), "two residual planes");
        planes.items.get(0).samples = new int[] {10, 20, 30, 10, 20, 30};
        planes.items.get(1).samples = new int[] {0, 0, 0};
        planes.items.get(2).samples = new int[] {1, 6, 1, 6, 1, 6};
        transform.reverse(planes, null);
        Check.equal(1, planes.items.size(), "original plane count");
        Plane plane = planes.items.get(0);
        Check.equal(5, plane.width, "odd width");
        Check.equal(3, plane.height, "odd height");
        int[] row = {10, 10, 20, 20, 30};
        // 복원한 모든 표본을 기대 행과 비교한다.
        for (int index = 0; index < plane.samples.length; index++) {
            Check.equal(row[index % row.length], plane.samples[index], "restored odd row");
        }
    }

    /** Restores several constant planes from an implicit progressive preview layout. / 암시 점진 미리보기 배치에서 상수 평면 여러 개를 복원한다. */
    public void testDefaultSqueezes() throws MediaException {
        Planes planes = new Planes();
        // 세 채널의 평면을 만든다.
        for (int channel = 0; channel < 3; channel++) {
            planes.items.add(new Plane(16, 9, 0, 0));
        }
        JpegXlSqueezeTransform transform = JpegXlSqueezeTransform.read(new JpegXlBits(new byte[] {0}));
        transform.prepare(planes);
        Check.isTrue(planes.items.size() > 3 && planes.items.get(0).width == 8, "default preview and residuals");
        // 평면마다 입력 표본을 채운다.
        for (int channel = 0; channel < planes.items.size(); channel++) {
            Plane plane = planes.items.get(channel);
            plane.allocate();
            if (channel < 3) {
                Arrays.fill(plane.samples, 42);
            }
        }
        transform.reverse(planes, null);
        Check.equal(3, planes.items.size(), "default colors restored");
        // 복원한 평면마다 크기를 확인한다.
        for (Plane plane : planes.items) {
            Check.equal(16, plane.width, "restored width");
            Check.equal(9, plane.height, "restored height");
            // 모든 표본이 상수로 남는지 확인한다.
            for (int sample : plane.samples) {
                Check.equal(42, sample, "constant through both directions");
            }
        }
    }
}
