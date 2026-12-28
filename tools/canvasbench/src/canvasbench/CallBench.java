package canvasbench;

import java.util.Arrays;
import java.util.zip.CRC32;
import org.duckdns.hjow.swingwebpanel.js.host.canvas.CanvasFont;
import org.duckdns.hjow.swingwebpanel.js.host.canvas.CanvasImage;
import org.duckdns.hjow.swingwebpanel.js.host.canvas.CanvasSurface;
import org.duckdns.hjow.swingwebpanel.js.host.canvas.Context2D;

/**
 * Measures the cost of single canvas calls on a 1280x720 surface (plan item P67-01). Every case also prints a CRC of the
 * pixels after a fixed number of calls, so that two builds of the product can be compared pixel by pixel.
 * <p>
 * 1280x720 캔버스에서 호출 하나의 비용을 잰다(계획 항목 P67-01). 사례마다 정해진 횟수만큼 호출한 뒤의 화소 CRC 도 출력하므로
 * 제품의 두 빌드를 화소 단위로 비교할 수 있다.
 */
final class CallBench {

    /**
     * Width of the measured surface.
     * <p>
     * 측정하는 캔버스의 너비.
     */
    private static final int WIDTH = 1280;

    /**
     * Height of the measured surface.
     * <p>
     * 측정하는 캔버스의 높이.
     */
    private static final int HEIGHT = 720;

    /**
     * Number of calls before the pixels are hashed.
     * <p>
     * 화소의 해시를 구하기 전에 하는 호출 수.
     */
    private static final int HASH_CALLS = 37;

    /**
     * Length of one measured run in nanoseconds.
     * <p>
     * 측정 한 번의 길이(나노초).
     */
    private final long runNanos;

    /**
     * Number of measured runs per case.
     * <p>
     * 사례마다 하는 측정 수.
     */
    private final int runs;

    /**
     * Only cases whose name contains this text run (null for all).
     * <p>
     * 이름에 이 글이 있는 사례만 실행한다(null 이면 전부).
     */
    private final String filter;

    /**
     * The surface of the running case.
     * <p>
     * 실행 중인 사례의 캔버스.
     */
    private CanvasSurface surface;

    /**
     * The context of the running case.
     * <p>
     * 실행 중인 사례의 컨텍스트.
     */
    private Context2D ctx;

    /**
     * One measured operation.
     * <p>
     * 측정하는 연산 하나.
     */
    private abstract static class Case {

        /**
         * Name printed for the case.
         * <p>
         * 출력하는 사례 이름.
         */
        final String name;

        /**
         * Creates a case.
         * <p>
         * 사례를 만든다.
         *
         * @param name the name / 이름
         */
        Case(String name) {
            this.name = name;
        }

        /**
         * Prepares the state of the context.
         * <p>
         * 컨텍스트의 상태를 준비한다.
         *
         * @param c the context / 컨텍스트
         */
        void prepare(Context2D c) {
        }

        /**
         * Performs one call.
         * <p>
         * 호출을 한 번 한다.
         *
         * @param c the context / 컨텍스트
         * @param i number of the call / 호출 번호
         */
        abstract void call(Context2D c, int i);
    }

    /**
     * Creates the benchmark.
     * <p>
     * 벤치마크를 만든다.
     *
     * @param runMillis length of one run / 측정 한 번의 길이(ms)
     * @param runs      number of runs / 측정 수
     * @param filter    name filter or null / 이름 거르개 또는 null
     */
    CallBench(int runMillis, int runs, String filter) {
        this.runNanos = runMillis * 1000000L;
        this.runs = runs;
        this.filter = filter;
    }

    /**
     * Creates a 32x32 or larger test picture.
     * <p>
     * 32x32 이상의 시험 그림을 만든다.
     *
     * @param size  edge length / 한 변의 길이
     * @param alpha true for a picture with translucent pixels / 반투명 화소가 있는 그림이면 true
     * @return the picture / 그림
     */
    private static CanvasImage picture(int size, boolean alpha) {
        int[] px = new int[size * size];
        // 위치에 따라 달라지는 색을 화소마다 넣는다.
        for (int i = 0; i < px.length; i++) {
            int x = i % size;
            int y = i / size;
            int a = alpha ? (x * 255 / (size - 1)) : 255;
            px[i] = (a << 24) | ((x * 7 & 0xFF) << 16) | ((y * 5 & 0xFF) << 8) | ((x * y) & 0xFF);
        }
        return new CanvasImage(size, size, px, true);
    }

    /**
     * Runs every case.
     * <p>
     * 모든 사례를 실행한다.
     */
    void run() {
        Case[] cases = cases();
        // 사례를 차례로 잰다.
        for (int i = 0; i < cases.length; i++) {
            if (filter == null || cases[i].name.indexOf(filter) >= 0) {
                measure(cases[i]);
            }
        }
    }

    /**
     * Gives the case a new surface with a painted background.
     * <p>
     * 배경을 칠한 새 캔버스를 사례에 준다.
     *
     * @param c the case / 사례
     */
    private void reset(Case c) {
        surface = new CanvasSurface(WIDTH, HEIGHT, null);
        ctx = surface.getContext();
        ctx.setFillStyle(Integer.valueOf(0xFF336699));
        ctx.fillRect(0, 0, WIDTH, HEIGHT);
        ctx.setFillStyle(Integer.valueOf(0xFFE0C040));
        ctx.setStrokeStyle(Integer.valueOf(0xFF102030));
        c.prepare(ctx);
    }

    /**
     * Hashes the pixels after a fixed number of calls.
     * <p>
     * 정해진 횟수만큼 호출한 뒤의 화소 해시를 구한다.
     *
     * @param c the case / 사례
     * @return the CRC / CRC 값
     */
    private long hash(Case c) {
        reset(c);
        // 측정과 같은 호출을 정해진 횟수만큼 한다.
        for (int i = 0; i < HASH_CALLS; i++) {
            c.call(ctx, i);
        }
        int[] px = surface.image(false).getPixels();
        CRC32 crc = new CRC32();
        // 화소마다 네 바이트를 넣는다.
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            crc.update(p >>> 24);
            crc.update(p >> 16 & 0xFF);
            crc.update(p >> 8 & 0xFF);
            crc.update(p & 0xFF);
        }
        return crc.getValue();
    }

    /**
     * Measures one case and prints its line.
     * <p>
     * 사례 하나를 재고 결과 줄을 출력한다.
     *
     * @param c the case / 사례
     */
    private void measure(Case c) {
        long crc = hash(c);
        reset(c);
        int calls = 1;
        int number = 0;
        // 예열하며 한 번의 측정에 필요한 호출 수를 정한다.
        for (int round = 0; round < 4; round++) {
            long begin = System.nanoTime();
            int done = 0;
            // 측정 한 번의 길이만큼 호출한다.
            while (System.nanoTime() - begin < runNanos) {
                c.call(ctx, number++);
                done++;
            }
            calls = Math.max(1, done);
        }
        double[] micros = new double[runs];
        // 정한 호출 수로 여러 번 잰다.
        for (int r = 0; r < runs; r++) {
            long begin = System.nanoTime();
            // 같은 호출을 되풀이한다.
            for (int i = 0; i < calls; i++) {
                c.call(ctx, number++);
            }
            micros[r] = (System.nanoTime() - begin) / 1000.0 / calls;
        }
        Arrays.sort(micros);
        System.out.println("call|" + c.name + "|median_us=" + CanvasBench.decimal(micros[runs / 2]) + "|min_us=" + CanvasBench.decimal(micros[0])
                + "|max_us=" + CanvasBench.decimal(micros[runs - 1]) + "|crc=" + Long.toHexString(crc));
    }

    /**
     * Lists the cases.
     * <p>
     * 사례 목록을 만든다.
     *
     * @return the cases / 사례들
     */
    private Case[] cases() {
        final CanvasImage opaque = picture(32, false);
        final CanvasImage translucent = picture(32, true);
        final CanvasImage large = picture(64, true);
        final CanvasImage sheet = picture(256, true);
        final CanvasSurface source = new CanvasSurface(32, 32, null);
        source.getContext().drawImage(opaque, 0, 0, 32, 32, 0, 0, 32, 32);
        return new Case[] {
            new Case("fillRect-40x30") {
                void call(Context2D c, int i) {
                    c.fillRect(100 + i % 50, 100, 40, 30);
                }
            },
            new Case("fillRect-40x30-translated") {
                void prepare(Context2D c) {
                    c.translate(17, 9);
                }

                void call(Context2D c, int i) {
                    c.fillRect(100 + i % 50, 100, 40, 30);
                }
            },
            new Case("fillRect-40x30-fraction") {
                void call(Context2D c, int i) {
                    c.fillRect(100.5 + i % 50, 100.25, 40, 30);
                }
            },
            new Case("fillRect-40x30-translucent") {
                void prepare(Context2D c) {
                    c.setFillStyle(Integer.valueOf(0x80FF2010));
                }

                void call(Context2D c, int i) {
                    c.fillRect(100 + i % 50, 100, 40, 30);
                }
            },
            new Case("fillRect-full") {
                void call(Context2D c, int i) {
                    c.fillRect(0, 0, WIDTH, HEIGHT);
                }
            },
            new Case("clearRect-40x30") {
                void call(Context2D c, int i) {
                    c.clearRect(100 + i % 50, 100, 40, 30);
                }
            },
            new Case("clearRect-full") {
                void call(Context2D c, int i) {
                    c.clearRect(0, 0, WIDTH, HEIGHT);
                }
            },
            new Case("drawImage-32-opaque") {
                void call(Context2D c, int i) {
                    c.drawImage(opaque, 0, 0, 32, 32, 200 + i % 50, 50, 32, 32);
                }
            },
            new Case("drawImage-32-translucent") {
                void call(Context2D c, int i) {
                    c.drawImage(translucent, 0, 0, 32, 32, 200 + i % 50, 50, 32, 32);
                }
            },
            new Case("drawImage-32-from-sheet") {
                void call(Context2D c, int i) {
                    c.drawImage(sheet, 32 * (i % 8), 64, 32, 32, 200 + i % 50, 50, 32, 32);
                }
            },
            new Case("drawImage-32-from-canvas") {
                void call(Context2D c, int i) {
                    c.drawImage(source.image(false), 0, 0, 32, 32, 200 + i % 50, 50, 32, 32);
                }
            },
            new Case("drawImage-32-fraction") {
                void call(Context2D c, int i) {
                    c.drawImage(translucent, 0, 0, 32, 32, 200.5 + i % 50, 50.25, 32, 32);
                }
            },
            new Case("drawImage-32-to-48") {
                void call(Context2D c, int i) {
                    c.drawImage(translucent, 0, 0, 32, 32, 200 + i % 50, 50, 48, 48);
                }
            },
            new Case("fillText-same") {
                void call(Context2D c, int i) {
                    c.fillText("Score: 1234", 300, 200, Double.NaN);
                }
            },
            new Case("fillText-20-texts") {
                void call(Context2D c, int i) {
                    c.fillText("Line number " + i % 20, 300, 200 + 12 * (i % 20), Double.NaN);
                }
            },
            new Case("fillText-counter") {
                void call(Context2D c, int i) {
                    c.fillText("Score: " + i, 300, 200, Double.NaN);
                }
            },
            new Case("fillText-20px") {
                void prepare(Context2D c) {
                    c.setFont(CanvasFont.parse("20px sans-serif", 16));
                }

                void call(Context2D c, int i) {
                    c.fillText("Score: 1234", 300, 200, Double.NaN);
                }
            },
            new Case("measureText-same") {
                void call(Context2D c, int i) {
                    c.measureText("Score: 1234");
                }
            },
            new Case("fill-circle-r20") {
                void call(Context2D c, int i) {
                    c.beginPath();
                    c.arc(400 + i % 50, 300, 20, 0, Math.PI * 2, false);
                    c.fill(false);
                }
            },
            new Case("stroke-line") {
                void prepare(Context2D c) {
                    c.setLineWidth(2);
                }

                void call(Context2D c, int i) {
                    c.beginPath();
                    c.moveTo(500 + i % 50, 300);
                    c.lineTo(600 + i % 50, 360);
                    c.stroke();
                }
            },
            new Case("drawImage-64-lighter") {
                void prepare(Context2D c) {
                    c.setGlobalCompositeOperation("lighter");
                }

                void call(Context2D c, int i) {
                    c.drawImage(large, 0, 0, 64, 64, 200 + i % 50, 50, 64, 64);
                }
            },
            new Case("drawImage-64-multiply") {
                void prepare(Context2D c) {
                    c.setGlobalCompositeOperation("multiply");
                }

                void call(Context2D c, int i) {
                    c.drawImage(large, 0, 0, 64, 64, 200 + i % 50, 50, 64, 64);
                }
            },
            new Case("drawImage-64-luminosity") {
                void prepare(Context2D c) {
                    c.setGlobalCompositeOperation("luminosity");
                }

                void call(Context2D c, int i) {
                    c.drawImage(large, 0, 0, 64, 64, 200 + i % 50, 50, 64, 64);
                }
            },
            new Case("fillRect-mask-clip") {
                void prepare(Context2D c) {
                    c.beginPath();
                    c.arc(200, 200, 80, 0, Math.PI * 2, false);
                    c.clip(false);
                }

                void call(Context2D c, int i) {
                    c.fillRect(150 + i % 20, 150, 60, 60);
                }
            },
            new Case("shadow-blur-20") {
                void prepare(Context2D c) {
                    c.setShadowColor(0x80000000);
                    c.setShadowBlur(20);
                    c.setShadowOffsetX(5);
                }

                void call(Context2D c, int i) {
                    c.fillRect(300 + i % 50, 300, 200, 100);
                }
            },
            new Case("getImageData-full") {
                void call(Context2D c, int i) {
                    c.getImageData(0, 0, WIDTH, HEIGHT);
                }
            },
            new Case("putImageData-full") {
                /** Pixels to put. / 넣을 화소. */
                private byte[] data;

                void prepare(Context2D c) {
                    c.fillRect(20, 20, 300, 200);
                    data = c.getImageData(0, 0, WIDTH, HEIGHT).data;
                }

                void call(Context2D c, int i) {
                    c.putImageData(data, WIDTH, HEIGHT, 0, 0, 0, 0, WIDTH, HEIGHT);
                }
            },
            new Case("save-restore") {
                void call(Context2D c, int i) {
                    c.save();
                    c.translate(1, 0);
                    c.restore();
                }
            },
            new Case("snapshot") {
                void call(Context2D c, int i) {
                    c.fillRect(i % 50, 0, 1, 1);
                    surface.snapshot();
                }
            }
        };
    }
}
