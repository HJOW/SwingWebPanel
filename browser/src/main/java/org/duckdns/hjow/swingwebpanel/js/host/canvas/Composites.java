package org.duckdns.hjow.swingwebpanel.js.host.canvas;

/**
 * The compositing operators of <code>globalCompositeOperation</code>: the Porter-Duff operators (<code>source-over</code>,
 * <code>source-in</code>, <code>source-out</code>, <code>source-atop</code>, <code>destination-over</code>, <code>destination-in</code>,
 * <code>destination-out</code>, <code>destination-atop</code>, <code>xor</code>, <code>copy</code>), <code>lighter</code> (plus), the separable
 * blend modes (<code>multiply</code>, <code>screen</code>, <code>overlay</code>, <code>darken</code>, <code>lighten</code>,
 * <code>color-dodge</code>, <code>color-burn</code>, <code>hard-light</code>, <code>soft-light</code>, <code>difference</code>,
 * <code>exclusion</code>) and the non-separable ones (<code>hue</code>, <code>saturation</code>, <code>color</code>, <code>luminosity</code>),
 * computed pixel by pixel on non-premultiplied ARGB values with the formulas of the Compositing and Blending specification. All 26 operators of
 * the canvas specification are implemented.
 * <p>
 * <code>globalCompositeOperation</code> 의 합성 연산자: Porter-Duff 연산자(<code>source-over</code>, <code>source-in</code>, <code>source-out</code>,
 * <code>source-atop</code>, <code>destination-over</code>, <code>destination-in</code>, <code>destination-out</code>, <code>destination-atop</code>,
 * <code>xor</code>, <code>copy</code>), <code>lighter</code>(덧셈), 분리 가능한 블렌드 모드(<code>multiply</code>, <code>screen</code>,
 * <code>overlay</code>, <code>darken</code>, <code>lighten</code>, <code>color-dodge</code>, <code>color-burn</code>, <code>hard-light</code>,
 * <code>soft-light</code>, <code>difference</code>, <code>exclusion</code>)와 분리할 수 없는 모드(<code>hue</code>, <code>saturation</code>,
 * <code>color</code>, <code>luminosity</code>)를 Compositing and Blending 규격의 공식으로 알파를 곱하지 않은 ARGB 값에 화소별로 계산한다. 캔버스
 * 규격의 연산자 26 개를 모두 구현한다.
 */
public final class Composites {

    /**
     * The names of the operators; the index is the operator number.
     * <p>
     * 연산자의 이름. 위치가 연산자 번호이다.
     */
    private static final String[] NAMES = { "source-over", "source-in", "source-out", "source-atop", "destination-over", "destination-in",
        "destination-out", "destination-atop", "lighter", "copy", "xor", "multiply", "screen", "overlay", "darken", "lighten", "color-dodge",
        "color-burn", "hard-light", "soft-light", "difference", "exclusion", "hue", "saturation", "color", "luminosity" };

    /**
     * The operator <code>source-over</code>, the default.
     * <p>
     * 기본 연산자 <code>source-over</code>.
     */
    public static final int SOURCE_OVER = 0;

    /**
     * The operator <code>destination-out</code>, which <code>clearRect</code> uses.
     * <p>
     * <code>clearRect</code> 가 쓰는 연산자 <code>destination-out</code>.
     */
    public static final int DESTINATION_OUT = 6;

    /**
     * The operator <code>lighter</code>.
     * <p>
     * 연산자 <code>lighter</code>.
     */
    private static final int LIGHTER = 8;

    /**
     * The blend mode <code>multiply</code>.
     * <p>
     * 블렌드 모드 <code>multiply</code>.
     */
    private static final int MULTIPLY = 11;

    /**
     * The first blend mode number; the operators from here on are blend modes.
     * <p>
     * 첫 블렌드 모드 번호. 여기서부터는 블렌드 모드이다.
     */
    private static final int FIRST_BLEND = 11;

    /**
     * The first operator that mixes the three channels together.
     * <p>
     * 세 채널을 함께 섞는 첫 연산자.
     */
    private static final int FIRST_NON_SEPARABLE = 22;

    /**
     * The channel values 0..255 divided by 255.
     * <p>
     * 채널 값 0..255 를 255 로 나눈 값.
     */
    private static final double[] UNIT = new double[256];

    static {
        // 채널 값마다 나눈 값을 미리 구한다.
        for (int i = 0; i < UNIT.length; i++) {
            UNIT[i] = i / 255.0;
        }
    }

    /**
     * Private constructor: static helper class.
     * <p>
     * 비공개 생성자: 정적 도우미 클래스이다.
     */
    private Composites() {
    }

    /**
     * Finds the number of an operator by its name.
     * <p>
     * 이름으로 연산자 번호를 찾는다.
     *
     * @param name the operator name / 연산자 이름
     * @return the number, or -1 if the name is not an operator / 번호. 연산자 이름이 아니면 -1
     */
    public static int parse(String name) {
        // 이름 표를 훑어 같은 이름의 위치를 찾는다.
        for (int i = 0; i < NAMES.length; i++) {
            if (NAMES[i].equals(name)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Returns the name of an operator.
     * <p>
     * 연산자의 이름을 반환한다.
     *
     * @param op the operator number / 연산자 번호
     * @return the name / 이름
     */
    public static String name(int op) {
        return NAMES[op];
    }

    /**
     * Tells whether an operator changes pixels where the source is transparent, so that it must be applied to the whole clipped canvas and not
     * only to the area of the shape (<code>source-in</code>, <code>source-out</code>, <code>destination-in</code>,
     * <code>destination-atop</code> and <code>copy</code>).
     * <p>
     * 연산자가 원본이 투명한 곳의 화소도 바꾸는지, 즉 도형 영역뿐 아니라 클립된 캔버스 전체에 적용해야 하는지 알려 준다(<code>source-in</code>,
     * <code>source-out</code>, <code>destination-in</code>, <code>destination-atop</code>, <code>copy</code>).
     *
     * @param op the operator number / 연산자 번호
     * @return true if the operator affects the whole canvas / 캔버스 전체에 영향을 주면 true
     */
    public static boolean affectsWholeCanvas(int op) {
        return op == 1 || op == 2 || op == 5 || op == 7 || op == 9;
    }

    /**
     * Paints a source pixel over an opaque pixel (<code>source-over</code>). The exact value of a channel,
     * <code>(s * a + d * (255 - a)) / 255</code>, is never halfway between two integers because 255 is odd, so the integer rounding
     * gives the same value as the general calculation.
     * <p>
     * 불투명한 화소 위에 원본 화소를 칠한다(<code>source-over</code>). 채널의 정확한 값 <code>(s * a + d * (255 - a)) / 255</code> 는 255 가
     * 홀수이므로 두 정수의 한가운데에 오지 않아, 정수 반올림이 일반 계산과 같은 값을 준다.
     *
     * @param src the source pixel / 원본 화소
     * @param dst the opaque destination pixel / 불투명한 대상 화소
     * @return the resulting pixel / 결과 화소
     */
    private static int paintOnOpaque(int src, int dst) {
        int a = src >>> 24;
        int rest = 255 - a;
        int r = (((src >> 16) & 0xFF) * a + ((dst >> 16) & 0xFF) * rest + 127) / 255;
        int g = (((src >> 8) & 0xFF) * a + ((dst >> 8) & 0xFF) * rest + 127) / 255;
        int b = ((src & 0xFF) * a + (dst & 0xFF) * rest + 127) / 255;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /**
     * Adds a source pixel to an opaque pixel (<code>lighter</code>). The exact value of a channel, <code>d + s * a / 255</code>, is
     * never halfway between two integers because 255 is odd, so the integer rounding gives the same value as the general
     * calculation.
     * <p>
     * 불투명한 화소에 원본 화소를 더한다(<code>lighter</code>). 채널의 정확한 값 <code>d + s * a / 255</code> 는 255 가 홀수이므로 두 정수의
     * 한가운데에 오지 않아, 정수 반올림이 일반 계산과 같은 값을 준다.
     *
     * @param src the source pixel / 원본 화소
     * @param dst the opaque destination pixel / 불투명한 대상 화소
     * @return the resulting pixel / 결과 화소
     */
    private static int addToOpaque(int src, int dst) {
        int a = src >>> 24;
        int r = (((src >> 16) & 0xFF) * a + 127) / 255 + ((dst >> 16) & 0xFF);
        int g = (((src >> 8) & 0xFF) * a + 127) / 255 + ((dst >> 8) & 0xFF);
        int b = ((src & 0xFF) * a + 127) / 255 + (dst & 0xFF);
        return 0xFF000000 | ((r > 255 ? 255 : r) << 16) | ((g > 255 ? 255 : g) << 8) | (b > 255 ? 255 : b);
    }

    /**
     * Multiplies an opaque pixel with a source pixel (<code>multiply</code>). The exact value of a channel is
     * <code>d * (a * s + 255 * (255 - a)) / 65025</code>; the divisor is odd, so it is never halfway between two integers either.
     * <p>
     * 불투명한 화소에 원본 화소를 곱한다(<code>multiply</code>). 채널의 정확한 값은 <code>d * (a * s + 255 * (255 - a)) / 65025</code> 이며, 나누는
     * 수가 홀수이므로 이것도 두 정수의 한가운데에 오지 않는다.
     *
     * @param src the source pixel / 원본 화소
     * @param dst the opaque destination pixel / 불투명한 대상 화소
     * @return the resulting pixel / 결과 화소
     */
    private static int multiplyOpaque(int src, int dst) {
        int a = src >>> 24;
        int rest = 255 * (255 - a);
        int r = (((dst >> 16) & 0xFF) * (((src >> 16) & 0xFF) * a + rest) + 32512) / 65025;
        int g = (((dst >> 8) & 0xFF) * (((src >> 8) & 0xFF) * a + rest) + 32512) / 65025;
        int b = ((dst & 0xFF) * ((src & 0xFF) * a + rest) + 32512) / 65025;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /**
     * Composites one source pixel onto one destination pixel.
     * <p>
     * 원본 화소 하나를 대상 화소 하나에 합성한다.
     *
     * @param op  the operator number / 연산자 번호
     * @param src the source pixel, non-premultiplied ARGB / 원본 화소(알파를 곱하지 않은 ARGB)
     * @param dst the destination pixel, non-premultiplied ARGB / 대상 화소(알파를 곱하지 않은 ARGB)
     * @return the resulting pixel, non-premultiplied ARGB / 결과 화소(알파를 곱하지 않은 ARGB)
     */
    public static int apply(int op, int src, int dst) {
        // 투명한 대상 위에서는 원본이 그대로 남는 연산자이다.
        if ((dst >>> 24) == 0 && (op == SOURCE_OVER || op == 4 || op == LIGHTER || op > 9)) {
            return (src >>> 24) == 0 ? 0 : src;
        }
        // 자주 쓰는 세 연산자는 대상이 불투명하면 정수로 계산해도 결과가 같다.
        if (dst >>> 24 == 255) {
            if (op == SOURCE_OVER) {
                return paintOnOpaque(src, dst);
            } else if (op == LIGHTER) {
                return addToOpaque(src, dst);
            } else if (op == MULTIPLY) {
                return multiplyOpaque(src, dst);
            }
        }
        return general(op, src, dst);
    }

    /**
     * Calculates a composited pixel with the formulas of the specification. It is a method of its own so that the compiler can inline
     * the short paths of {@link #apply(int, int, int)}.
     * <p>
     * 규격의 식으로 합성한 화소를 계산한다. 컴파일러가 {@link #apply(int, int, int)} 의 짧은 경로를 인라인할 수 있도록 메서드를 나눈다.
     *
     * @param op  the operator number / 연산자 번호
     * @param src the source pixel / 원본 화소
     * @param dst the destination pixel / 대상 화소
     * @return the resulting pixel / 결과 화소
     */
    private static int general(int op, int src, int dst) {
        double as = UNIT[src >>> 24];
        double ab = UNIT[dst >>> 24];
        double sr = UNIT[(src >> 16) & 0xFF];
        double sg = UNIT[(src >> 8) & 0xFF];
        double sb = UNIT[src & 0xFF];
        double br = UNIT[(dst >> 16) & 0xFF];
        double bg = UNIT[(dst >> 8) & 0xFF];
        double bb = UNIT[dst & 0xFF];
        double ao;
        double r;
        double g;
        double b;
        if (op >= FIRST_BLEND) {
            // 블렌드 모드는 source-over 합성에 섞은 색 B(cb, cs)를 넣는다.
            if (op >= FIRST_NON_SEPARABLE) {
                return nonSeparable(op, as, ab, sr, sg, sb, br, bg, bb);
            }
            return blended(as, ab, sr, sg, sb, br, bg, bb, separable(op, br, sr), separable(op, bg, sg), separable(op, bb, sb));
        } else if (op == LIGHTER) {
            // lighter 는 알파를 곱한 값끼리 더하고 1 로 자른다.
            ao = Math.min(1, as + ab);
            r = Math.min(1, sr * as + br * ab);
            g = Math.min(1, sg * as + bg * ab);
            b = Math.min(1, sb * as + bb * ab);
        } else {
            double fa;
            double fb;
            switch (op) {
            case 1:
                fa = ab;
                fb = 0;
                break;
            case 2:
                fa = 1 - ab;
                fb = 0;
                break;
            case 3:
                fa = ab;
                fb = 1 - as;
                break;
            case 4:
                fa = 1 - ab;
                fb = 1;
                break;
            case 5:
                fa = 0;
                fb = as;
                break;
            case 6:
                fa = 0;
                fb = 1 - as;
                break;
            case 7:
                fa = 1 - ab;
                fb = as;
                break;
            case 9:
                fa = 1;
                fb = 0;
                break;
            case 10:
                fa = 1 - ab;
                fb = 1 - as;
                break;
            default:
                fa = 1;
                fb = 1 - as;
                break;
            }
            ao = as * fa + ab * fb;
            // 세 채널을 알파를 곱한 값으로 계산한다.
            r = sr * as * fa + br * ab * fb;
            g = sg * as * fa + bg * ab * fb;
            b = sb * as * fa + bb * ab * fb;
        }
        return pack(ao, r, g, b);
    }

    /**
     * Puts the mixed color of a blend mode into the source-over formula.
     * <p>
     * 블렌드 모드의 섞은 색을 source-over 식에 넣는다.
     *
     * @param as the alpha of the source / 원본의 알파
     * @param ab the alpha of the backdrop / 대상의 알파
     * @param sr the red channel of the source / 원본의 빨강
     * @param sg the green channel of the source / 원본의 초록
     * @param sb the blue channel of the source / 원본의 파랑
     * @param br the red channel of the backdrop / 대상의 빨강
     * @param bg the green channel of the backdrop / 대상의 초록
     * @param bb the blue channel of the backdrop / 대상의 파랑
     * @param mr the mixed red channel / 섞은 빨강
     * @param mg the mixed green channel / 섞은 초록
     * @param mb the mixed blue channel / 섞은 파랑
     * @return the resulting pixel / 결과 화소
     */
    private static int blended(double as, double ab, double sr, double sg, double sb, double br, double bg, double bb, double mr, double mg,
            double mb) {
        // 세 채널을 알파를 곱한 값으로 계산한다.
        double onlySource = as * (1 - ab);
        double both = as * ab;
        double onlyBackdrop = (1 - as) * ab;
        return pack(as + ab * (1 - as), onlySource * sr + both * mr + onlyBackdrop * br, onlySource * sg + both * mg + onlyBackdrop * bg,
                onlySource * sb + both * mb + onlyBackdrop * bb);
    }

    /**
     * Makes a pixel of premultiplied channels.
     * <p>
     * 알파를 곱한 채널로 화소를 만든다.
     *
     * @param ao the alpha / 알파
     * @param r  the red channel / 빨강
     * @param g  the green channel / 초록
     * @param b  the blue channel / 파랑
     * @return the pixel, non-premultiplied ARGB / 화소(알파를 곱하지 않은 ARGB)
     */
    private static int pack(double ao, double r, double g, double b) {
        if (ao <= 0) {
            return 0;
        }
        return (clamp(ao * 255) << 24) | (clamp(r / ao * 255) << 16) | (clamp(g / ao * 255) << 8) | clamp(b / ao * 255);
    }

    /**
     * Mixes a changed pixel with the old one by a coverage (the clip mask), in premultiplied space.
     * <p>
     * 바뀐 화소와 옛 화소를 덮는 비율(클립 마스크)로 섞는다. 알파를 곱한 공간에서 계산한다.
     *
     * @param old      the old pixel / 옛 화소
     * @param changed  the new pixel / 새 화소
     * @param coverage the coverage 0..255 / 비율 0..255
     * @return the mixed pixel / 섞은 화소
     */
    public static int mix(int old, int changed, int coverage) {
        if (coverage >= 255) {
            return changed;
        }
        if (coverage <= 0) {
            return old;
        }
        double m = coverage / 255.0;
        double ao = (old >>> 24) / 255.0;
        double an = (changed >>> 24) / 255.0;
        double a = ao * (1 - m) + an * m;
        if (a <= 0) {
            return 0;
        }
        int out = clamp(a * 255) << 24;
        // 세 채널을 알파를 곱한 값으로 섞은 뒤 알파로 나눈다.
        for (int shift = 16; shift >= 0; shift -= 8) {
            double co = ((old >> shift) & 0xFF) * ao * (1 - m) + ((changed >> shift) & 0xFF) * an * m;
            out |= clamp(co / a) << shift;
        }
        return out;
    }

    /**
     * Rounds and clamps a channel value to 0..255.
     * <p>
     * 채널 값을 반올림하고 0..255 로 자른다.
     *
     * @param v the value / 값
     * @return the integer / 정수
     */
    private static int clamp(double v) {
        // 음수는 어차피 0 이 되므로 내림 대신 0 쪽으로 자르는 형 변환을 쓴다.
        int i = (int) (v + 0.5);
        return i < 0 ? 0 : (i > 255 ? 255 : i);
    }

    /**
     * Computes a separable blend function for one channel.
     * <p>
     * 분리 가능한 블렌드 함수를 한 채널에 대해 계산한다.
     *
     * @param op the blend mode number / 블렌드 모드 번호
     * @param b  the backdrop channel / 배경 채널
     * @param s  the source channel / 원본 채널
     * @return the result / 결과
     */
    private static double separable(int op, double b, double s) {
        switch (op) {
        case 11:
            return b * s;
        case 12:
            return b + s - b * s;
        case 13:
            return separable(18, s, b);
        case 14:
            return Math.min(b, s);
        case 15:
            return Math.max(b, s);
        case 16:
            if (b == 0) {
                return 0;
            }
            return s >= 1 ? 1 : Math.min(1, b / (1 - s));
        case 17:
            if (b >= 1) {
                return 1;
            }
            return s <= 0 ? 0 : 1 - Math.min(1, (1 - b) / s);
        case 18:
            return s <= 0.5 ? b * (2 * s) : (b + (2 * s - 1) - b * (2 * s - 1));
        case 19:
            return softLight(b, s);
        case 20:
            return Math.abs(b - s);
        default:
            return b + s - 2 * b * s;
        }
    }

    /**
     * Computes the soft-light blend function of one channel.
     * <p>
     * soft-light 블렌드 함수를 한 채널에 대해 계산한다.
     *
     * @param b the backdrop channel / 배경 채널
     * @param s the source channel / 원본 채널
     * @return the result / 결과
     */
    private static double softLight(double b, double s) {
        if (s <= 0.5) {
            return b - (1 - 2 * s) * b * (1 - b);
        }
        double d = b <= 0.25 ? ((16 * b - 12) * b + 4) * b : Math.sqrt(b);
        return b + (2 * s - 1) * (d - b);
    }

    /**
     * Composites with one of the four modes that mix hue, saturation and luminosity.
     * <p>
     * 색상, 채도, 휘도를 섞는 네 모드 중 하나로 합성한다.
     *
     * @param op the operator number / 연산자 번호
     * @param as the alpha of the source / 원본의 알파
     * @param ab the alpha of the backdrop / 대상의 알파
     * @param sr the red channel of the source / 원본의 빨강
     * @param sg the green channel of the source / 원본의 초록
     * @param sb the blue channel of the source / 원본의 파랑
     * @param br the red channel of the backdrop / 대상의 빨강
     * @param bg the green channel of the backdrop / 대상의 초록
     * @param bb the blue channel of the backdrop / 대상의 파랑
     * @return the resulting pixel / 결과 화소
     */
    private static int nonSeparable(int op, double as, double ab, double sr, double sg, double sb, double br, double bg, double bb) {
        // hue(22)와 color(24)는 원본의 색을, saturation(23)과 luminosity(25)는 대상의 색을 바탕으로 한다.
        boolean source = op == 22 || op == 24;
        double r = source ? sr : br;
        double g = source ? sg : bg;
        double b = source ? sb : bb;
        // hue 와 saturation 은 다른 쪽의 채도를 준다.
        if (op <= 23) {
            double s = source ? sat(br, bg, bb) : sat(sr, sg, sb);
            // 가장 큰 채널과 가장 작은 채널의 위치. 같으면 앞의 채널이다.
            int max = g > r ? 1 : 0;
            max = b > (max == 0 ? r : g) ? 2 : max;
            int min = g < r ? 1 : 0;
            min = b < (min == 0 ? r : g) ? 2 : min;
            double cmax = max == 0 ? r : (max == 1 ? g : b);
            double cmin = min == 0 ? r : (min == 1 ? g : b);
            r = withSat(0, r, max, min, cmax, cmin, s);
            g = withSat(1, g, max, min, cmax, cmin, s);
            b = withSat(2, b, max, min, cmax, cmin, s);
        }
        // luminosity 만 원본의 휘도를, 나머지는 대상의 휘도를 준다.
        double d = (op == 25 ? lum(sr, sg, sb) : lum(br, bg, bb)) - lum(r, g, b);
        r += d;
        g += d;
        b += d;
        double l = lum(r, g, b);
        double n = Math.min(r, Math.min(g, b));
        double x = Math.max(r, Math.max(g, b));
        // 0 보다 작은 색을 휘도를 유지하며 안쪽으로 모은다.
        if (n < 0) {
            r = l + (r - l) * l / (l - n);
            g = l + (g - l) * l / (l - n);
            b = l + (b - l) * l / (l - n);
        }
        // 1 을 넘는 색도 같은 방식으로 안쪽으로 모은다.
        if (x > 1) {
            r = l + (r - l) * (1 - l) / (x - l);
            g = l + (g - l) * (1 - l) / (x - l);
            b = l + (b - l) * (1 - l) / (x - l);
        }
        return blended(as, ab, sr, sg, sb, br, bg, bb, r, g, b);
    }

    /**
     * Returns a channel of a color that gets a new saturation.
     * <p>
     * 채도를 바꾼 색의 채널 하나를 반환한다.
     *
     * @param channel the number of the channel / 채널 번호
     * @param c       the old value / 이전 값
     * @param max     the number of the largest channel / 가장 큰 채널의 번호
     * @param min     the number of the smallest channel / 가장 작은 채널의 번호
     * @param cmax    the largest value / 가장 큰 값
     * @param cmin    the smallest value / 가장 작은 값
     * @param s       the saturation / 채도
     * @return the new value / 새 값
     */
    private static double withSat(int channel, double c, int max, int min, double cmax, double cmin, double s) {
        // 회색이거나 가장 작은 채널이면 0 이다.
        if (max == min || channel == min) {
            return 0;
        }
        return channel == max ? s : (c - cmin) * s / (cmax - cmin);
    }

    /**
     * Computes the luminosity of a color.
     * <p>
     * 색의 휘도를 계산한다.
     *
     * @param r the red channel / 빨강
     * @param g the green channel / 초록
     * @param b the blue channel / 파랑
     * @return the luminosity / 휘도
     */
    private static double lum(double r, double g, double b) {
        return 0.3 * r + 0.59 * g + 0.11 * b;
    }

    /**
     * Computes the saturation of a color.
     * <p>
     * 색의 채도를 계산한다.
     *
     * @param r the red channel / 빨강
     * @param g the green channel / 초록
     * @param b the blue channel / 파랑
     * @return the saturation / 채도
     */
    private static double sat(double r, double g, double b) {
        return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
    }
}
