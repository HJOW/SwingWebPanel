package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.Font;
import java.nio.ByteBuffer;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Exercises OpenType MATH constants and bounded subtable parsing.
 * OpenType MATH 상수와 범위가 제한된 부표 읽기를 시험한다.
 */
public final class MathFontDataTest {

    /** Byte position of the head table. head 표의 바이트 위치. */
    private static final int HEAD = 44;
    /** Byte position of the MATH table. MATH 표의 바이트 위치. */
    private static final int MATH = 64;
    /** Byte position of MathConstants in the fixture. 시험 자료에서 MathConstants의 바이트 위치. */
    private static final int CONSTANTS = MATH + 10;
    /** Size of the MathConstants table. MathConstants 표의 크기. */
    private static final int CONSTANTS_SIZE = 214;

    /** Verifies record order, signed design units, unsigned size and script scales. 레코드 순서, 부호 있는 디자인 단위, 부호 없는 크기와 첨자 배율을 확인한다. */
    public void testConstantsAndScale() {
        ByteBuffer buffer = fixture();
        buffer.putShort(CONSTANTS, (short) 80);
        buffer.putShort(CONSTANTS + 2, (short) 59);
        buffer.putShort(CONSTANTS + 6, (short) 0x9000);
        buffer.putShort(CONSTANTS + 8 + 4, (short) 500);
        buffer.putShort(CONSTANTS + 8 + 4 * 34, (short) 95);
        buffer.putShort(CONSTANTS + 8 + 4 * 50, (short) -600);
        buffer.putShort(CONSTANTS + CONSTANTS_SIZE - 2, (short) 67);
        MathFontData data = MathFontData.read(buffer.array());
        Check.notNull(data, "MathConstants table is readable");
        Check.near(0.80, data.scriptScale(false), 0, "first script scale");
        Check.near(0.59, data.scriptScale(true), 0, "second script scale");
        Check.near(368.64, data.displayOperatorMinHeight(20), 0.01, "display height is unsigned");
        Check.near(5, data.value(MathFontData.Metric.AXIS_HEIGHT, 20), 0, "axis converts design units to pixels");
        Check.near(0.95, data.value(MathFontData.Metric.FRACTION_RULE_THICKNESS, 20), 0.01, "fraction rule offset and scaling");
        Check.near(-6, data.value(MathFontData.Metric.RADICAL_KERN_AFTER_DEGREE, 20), 0, "degree kern keeps its sign");
        Check.near(0.67, data.radicalDegreeRaise(), 0, "degree rise is a percentage");
    }

    /** Verifies fallback for bad sizes, table versions and offsets. 잘못된 크기, 판본과 오프셋의 대체 경로를 확인한다. */
    public void testMalformedBindings() {
        ByteBuffer buffer = fixture();
        Check.isTrue(Double.isNaN(MathFontData.read(buffer.array()).scriptScale(false)), "zero scale is not usable");
        buffer.putInt(40, 10 + CONSTANTS_SIZE - 1);
        Check.isNull(MathFontData.read(buffer.array()), "truncated constants are rejected within the table boundary");
        buffer.putInt(40, 10 + CONSTANTS_SIZE);
        buffer.putShort(MATH + 4, (short) 4);
        Check.isNull(MathFontData.read(buffer.array()), "a constant offset cannot be inside the header");
        buffer.putShort(MATH + 4, (short) 10);
        buffer.putShort(MATH, (short) 2);
        Check.isNull(MathFontData.read(buffer.array()), "unknown major versions fall back");
        buffer.putShort(MATH, (short) 1);
        buffer.putShort(HEAD + 18, (short) 0);
        Check.isNull(MathFontData.read(buffer.array()), "invalid head units fall back");
        Check.isNull(MathFontData.read(new byte[5]), "an incomplete directory falls back");
    }

    /** Checks variant policy and truncated construction data. 변형 선택과 잘린 변형 레코드를 확인한다. */
    public void testVariantSelectionAndBounds() {
        int start = CONSTANTS + CONSTANTS_SIZE;
        ByteBuffer buffer = ByteBuffer.allocate(start + 34);
        buffer.put(fixture().array());
        buffer.putInt(40, buffer.capacity() - MATH);
        buffer.putShort(MATH + 8, (short) (start - MATH));
        buffer.putShort(start + 2, (short) 12);
        buffer.putShort(start + 6, (short) 1);
        buffer.putShort(start + 10, (short) 18);
        buffer.putShort(start + 12, (short) 1);
        buffer.putShort(start + 14, (short) 1);
        buffer.putShort(start + 16, (short) 17);
        buffer.putShort(start + 20, (short) 3);
        buffer.putShort(start + 22, (short) 17);
        buffer.putShort(start + 24, (short) 512);
        buffer.putShort(start + 26, (short) 21);
        buffer.putShort(start + 28, (short) 1024);
        buffer.putShort(start + 30, (short) 51);
        buffer.putShort(start + 32, (short) 2304);
        MathFontData data = MathFontData.read(buffer.array());
        Check.equal(17, data.variant(17, false, 5, 20, false), "a normal stretch may use the base glyph");
        Check.equal(21, data.variant(17, false, 5, 20, true), "display uses a matching non-base glyph");
        Check.equal(51, data.variant(17, false, 30, 20, true), "display falls back to the largest size");
        Check.equal(-1, data.variant(17, false, 30, 20, false), "an unsatisfied stretch permits assembly");
        Check.equal(-1, data.variant(17, true, 5, 20, true), "horizontal coverage is independent");
        buffer.putInt(40, buffer.capacity() - MATH - 1);
        Check.equal(-1, MathFontData.read(buffer.array()).variant(17, false, 5, 20, true), "truncated variant data is unavailable");
    }

    /** Checks signed per-glyph metrics, coverage formats and missing values. 글리프별 부호 있는 치수, 커버리지 형식과 없는 값을 확인한다. */
    public void testGlyphInfoCoverageAndBounds() {
        int info = CONSTANTS + CONSTANTS_SIZE;
        ByteBuffer buffer = ByteBuffer.allocate(info + 48);
        buffer.put(fixture().array());
        buffer.putInt(40, buffer.capacity() - MATH);
        buffer.putShort(MATH + 6, (short) (info - MATH));
        buffer.putShort(info, (short) 8);
        buffer.putShort(info + 2, (short) 24);
        int italic = info + 8;
        buffer.putShort(italic, (short) 8);
        buffer.putShort(italic + 2, (short) 1);
        buffer.putShort(italic + 4, (short) -250);
        buffer.putShort(italic + 8, (short) 1);
        buffer.putShort(italic + 10, (short) 1);
        buffer.putShort(italic + 12, (short) 17);
        int accent = info + 24;
        buffer.putShort(accent, (short) 12);
        buffer.putShort(accent + 2, (short) 2);
        buffer.putShort(accent + 8, (short) 500);
        buffer.putShort(accent + 12, (short) 2);
        buffer.putShort(accent + 14, (short) 1);
        buffer.putShort(accent + 16, (short) 18);
        buffer.putShort(accent + 18, (short) 19);
        MathFontData data = MathFontData.read(buffer.array());
        Check.near(-2.5, data.italicCorrection(17, 20), 0, "signed correction for coverage format 1");
        Check.near(0, data.italicCorrection(18, 20), 0, "missing italic correction");
        Check.near(0, data.topAccent(18, 20), 0, "a recorded zero is an attachment");
        Check.near(5, data.topAccent(19, 20), 0, "second index in coverage format 2");
        Check.isTrue(Double.isNaN(data.topAccent(20, 20)), "no attachment for a missing glyph");
        buffer.putShort(accent, (short) 8);
        Check.isTrue(Double.isNaN(data.topAccent(18, 20)), "coverage offset cannot point into its records");
        buffer.putShort(accent, (short) 12);
        buffer.putInt(40, accent + 21 - MATH);
        Check.isTrue(Double.isNaN(MathFontData.read(buffer.array()).topAccent(18, 20)), "truncated coverage");
    }

    /** Checks part bounds, minimum overlap and growth. 부품 범위, 최소 겹침과 증가 길이를 확인한다. */
    public void testAssemblyBoundsAndConnectors() {
        ByteBuffer buffer = ByteBuffer.allocate(36);
        buffer.putShort(4, (short) 3);
        // 앞뒤 고정 부품 사이에 반복 부품 하나를 둔다.
        for (int at = 6; at < 36; at += 10) {
            buffer.putShort(at, (short) 7);
            buffer.putShort(at + 2, (short) 250);
            buffer.putShort(at + 4, (short) 250);
            buffer.putShort(at + 6, (short) 1000);
        }
        buffer.putShort(24, (short) 1);
        buffer.putShort(8, (short) 0);
        buffer.putShort(30, (short) 0);
        MathGlyphAssembly assembly = MathGlyphAssembly.read(buffer, 0, 125, 2000);
        Check.notNull(assembly, "three valid assembly parts");
        Check.isNull(assembly.shape(new Font("Serif", Font.PLAIN, 32), false, 1e9), "excessive repetition falls back");
        buffer.putShort(10, (short) 30);
        MathGlyphAssembly badConnector = MathGlyphAssembly.read(buffer, 0, 125, 2000);
        Check.isNull(badConnector.shape(new Font("Serif", Font.PLAIN, 32), false, 64), "internal connector shorter than the minimum overlap");
        buffer.putShort(10, (short) 250);
        buffer.putShort(24, (short) 0);
        Check.isNull(MathGlyphAssembly.read(buffer, 0, 125, 2000), "no part can extend the assembly");
        buffer.putShort(24, (short) 1);
        buffer.limit(35);
        Check.isNull(MathGlyphAssembly.read(buffer, 0, 125, 2000), "one truncated record");
    }

    /**
     * Builds a minimal sfnt directory and both relevant tables.
     * 최소 sfnt 디렉터리와 관련 표 두 개를 만든다.
     * @return the writable fixture / 쓸 수 있는 시험 자료
     */
    private static ByteBuffer fixture() {
        ByteBuffer b = ByteBuffer.allocate(CONSTANTS + CONSTANTS_SIZE);
        b.putInt(0, 0x00010000);
        b.putShort(4, (short) 2);
        b.putInt(12, 0x68656164);
        b.putInt(20, HEAD);
        b.putInt(24, MATH - HEAD);
        b.putInt(28, 0x4d415448);
        b.putInt(36, MATH);
        b.putInt(40, 10 + CONSTANTS_SIZE);
        b.putShort(HEAD + 18, (short) 2000);
        b.putShort(MATH, (short) 1);
        b.putShort(MATH + 4, (short) 10);
        return b;
    }

    /**
     * Adds a test MATH table to a real TrueType font held in memory.
     * 메모리의 실제 TrueType 글꼴에 시험용 MATH 표를 추가한다.
     * @param ttf font without the MATH table / MATH 표가 없는 글꼴
     * @return a font with a quarter-em axis and conspicuous rule and script metrics / 1/4em 축과 큰 선·첨자 치수를 지정한 글꼴
     */
    static byte[] fontWithMath(byte[] ttf) {
        return fontWithDisplayVariant(ttf, -1, -1);
    }

    /**
     * Adds test math metrics and an optional display glyph mapping.
     * 시험용 수식 치수와 선택적인 표시형 글리프 매핑을 추가한다.
     * @param ttf font without the MATH table / MATH 표가 없는 글꼴
     * @param baseGlyph original glyph ID, or -1 to omit variants / 원본 글리프 ID. 변형을 생략하면 -1
     * @param alternate display glyph ID / 표시형 글리프 ID
     * @return the sfnt with its new MATH table / 새 MATH 표를 담은 sfnt
     */
    static byte[] fontWithDisplayVariant(byte[] ttf, int baseGlyph, int alternate) {
        return fontWithGlyphData(ttf, baseGlyph, alternate, false, false, -1, -1);
    }

    /**
     * Adds a fixture with one assembly of three parts.
     * 부품 세 개로 이루어진 조립 기록이 있는 시험 글꼴을 만든다.
     * @param ttf font without the MATH table / MATH 표가 없는 글꼴
     * @param baseGlyph the original glyph ID / 원본 글리프 ID
     * @param partGlyph the glyph ID used by each part / 부품에 쓰는 글리프 ID
     * @param inline whether the construction uses the inline axis / 인라인 방향 기록인지 여부
     * @return the sfnt with its new MATH table / 새 MATH 표를 담은 sfnt
     */
    static byte[] fontWithAssembly(byte[] ttf, int baseGlyph, int partGlyph, boolean inline) {
        return fontWithGlyphData(ttf, baseGlyph, partGlyph, true, inline, -1, -1);
    }

    /**
     * Adds quarter-em corrections for a character and the display variant, and an accent attachment.
     * 한 문자와 표시형 변형에 1/4em 보정을, 또 다른 문자에 장식 접점을 추가한다.
     * @param ttf the original sfnt / 원래 sfnt
     * @param base the original operator glyph ID / 연산자 원본 글리프 ID
     * @param alternate the display variant glyph ID / 표시형 변형 글리프 ID
     * @param slanted the ordinary glyph ID with italic correction / 기울임 보정을 지정할 일반 글리프 ID
     * @param accent the accented glyph ID with an attachment at zero / 접점이 0인 장식 글리프 ID
     * @return modified sfnt / 변경한 sfnt
     */
    static byte[] fontWithPositioning(byte[] ttf, int base, int alternate, int slanted, int accent) {
        return fontWithGlyphData(ttf, base, alternate, false, false, slanted, accent);
    }

    /**
     * Writes a test MATH table and an optional glyph construction.
     * 시험용 MATH 표와 선택적인 글리프 변형·조립 기록을 쓴다.
     * @param ttf the original sfnt / 원래 sfnt
     * @param baseGlyph original glyph ID, or -1 to omit constructions / 원래 글리프 ID. 기록을 생략하면 -1
     * @param extraGlyph alternate or part glyph ID / 변형 또는 부품 글리프 ID
     * @param assembly whether to write three assembly parts / 조립 부품 세 개를 쓸지 여부
     * @param inline whether the construction is horizontal / 가로 방향 기록인지 여부
     * @param slanted the ordinary glyph ID with a correction, or -1 / 보정할 일반 글리프 ID. 없으면 -1
     * @param accent the glyph with a zero attachment, or -1 / 접점이 0인 장식 글리프 ID. 없으면 -1
     * @return the modified sfnt / 변경한 sfnt
     */
    private static byte[] fontWithGlyphData(byte[] ttf, int baseGlyph, int extraGlyph, boolean assembly, boolean inline, int slanted, int accent) {
        ByteBuffer original = ByteBuffer.wrap(ttf);
        int count = original.getShort(4) & 0xffff;
        int oldDirectoryEnd = 12 + count * 16;
        int mathStart = (ttf.length + 19) & ~3;
        int extraLength = assembly ? 58 : (baseGlyph < 0 ? 0 : 30);
        int mathLength = 10 + CONSTANTS_SIZE + extraLength + (slanted < 0 ? 0 : 42);
        int paddedLength = (mathLength + 3) & ~3;
        byte[] data = new byte[mathStart + paddedLength];
        System.arraycopy(ttf, 0, data, 0, 12);
        System.arraycopy(ttf, oldDirectoryEnd, data, oldDirectoryEnd + 16, ttf.length - oldDirectoryEnd);
        ByteBuffer result = ByteBuffer.wrap(data);
        int power = Integer.highestOneBit(count + 1);
        result.putShort(4, (short) (count + 1));
        result.putShort(6, (short) (16 * power));
        result.putShort(8, (short) Integer.numberOfTrailingZeros(power));
        result.putShort(10, (short) ((count + 1 - power) * 16));
        int mathTag = 0x4d415448;
        int newEntry = oldDirectoryEnd;
        int head = -1;
        // 앞선 디렉터리에 MATH 항목을 정렬 순서로 끼우고 기존 표의 위치를 16바이트 옮긴다.
        for (int i = 0; i < count; i++) {
            int old = 12 + i * 16;
            int tag = original.getInt(old);
            if (tag > mathTag && newEntry == oldDirectoryEnd) {
                newEntry = old;
            }
            int entry = old + (tag > mathTag ? 16 : 0);
            System.arraycopy(ttf, old, data, entry, 16);
            int offset = original.getInt(old + 8) + 16;
            result.putInt(entry + 8, offset);
            if (tag == 0x68656164) {
                head = offset;
            }
        }
        Check.isTrue(head >= 0, "the source fixture has a head table");
        int units = result.getShort(head + 18) & 0xffff;
        result.putInt(head + 8, 0);
        result.putShort(mathStart, (short) 1);
        result.putShort(mathStart + 4, (short) 10);
        int constants = mathStart + 10;
        result.putShort(constants, (short) 80);
        result.putShort(constants + 2, (short) 55);
        result.putShort(constants + 8 + 4 * 1, (short) (units / 4));
        result.putShort(constants + 8 + 4 * 7, (short) (3 * units / 4));
        result.putShort(constants + 8 + 4 * 34, (short) (units / 8));
        result.putShort(constants + 8 + 4 * 45, (short) (units / 8));
        result.putShort(constants + 8 + 4 * 47, (short) (units / 8));
        result.putShort(constants + CONSTANTS_SIZE - 2, (short) 60);
        if (baseGlyph >= 0) {
            // 동일한 글꼴 파일에 실제 기본 글리프와 대체 글리프를 가리키는 기록을 넣는다.
            int at = constants + CONSTANTS_SIZE;
            result.putShort(mathStart + 8, (short) (at - mathStart));
            result.putShort(constants + 6, (short) (3 * units / 4));
            result.putShort(at + (inline ? 4 : 2), (short) 12);
            result.putShort(at + (inline ? 8 : 6), (short) 1);
            result.putShort(at + 10, (short) 18);
            result.putShort(at + 12, (short) 1);
            result.putShort(at + 14, (short) 1);
            result.putShort(at + 16, (short) baseGlyph);
            if (assembly) {
                result.putShort(at, (short) (units / 16));
                result.putShort(at + 18, (short) 4);
                result.putShort(at + 26, (short) 3);
                // 첫 부품과 마지막 부품 사이에 같은 글리프를 반복하는 기록을 넣는다.
                for (int i = 0; i < 3; i++) {
                    int part = at + 28 + 10 * i;
                    result.putShort(part, (short) extraGlyph);
                    result.putShort(part + 2, (short) (i == 0 ? 0 : units / 8));
                    result.putShort(part + 4, (short) (i == 2 ? 0 : units / 8));
                    result.putShort(part + 6, (short) (units / 2));
                    result.putShort(part + 8, (short) (i == 1 ? 1 : 0));
                }
            } else {
                result.putShort(at + 20, (short) 2);
                result.putShort(at + 22, (short) baseGlyph);
                result.putShort(at + 24, (short) (units / 2));
                result.putShort(at + 26, (short) extraGlyph);
                result.putShort(at + 28, (short) units);
            }
        }
        if (slanted >= 0) {
            int info = constants + CONSTANTS_SIZE + extraLength;
            result.putShort(mathStart + 6, (short) (info - mathStart));
            writePositioning(result, info, extraGlyph, slanted, accent, units);
        }
        result.putInt(newEntry, mathTag);
        result.putInt(newEntry + 4, checksum(result, mathStart, paddedLength));
        result.putInt(newEntry + 8, mathStart);
        result.putInt(newEntry + 12, mathLength);
        result.putInt(head + 8, 0xb1b0afba - checksum(result, 0, data.length));
        return data;
    }

    /**
     * Writes two correction records and one top accent record.
     * 기울임 보정 두 개와 위쪽 장식 접점 하나를 기록한다.
     * @param table the sfnt buffer / sfnt 버퍼
     * @param at position of the MathGlyphInfo header / MathGlyphInfo 헤더 위치
     * @param alternate display variant ID / 표시형 변형 ID
     * @param slanted ordinary slanted glyph ID / 일반 기울임 글리프 ID
     * @param accent accent glyph ID / 장식 글리프 ID
     * @param units design units in one em / em당 디자인 단위
     */
    private static void writePositioning(ByteBuffer table, int at, int alternate, int slanted, int accent, int units) {
        table.putShort(at, (short) 8);
        table.putShort(at + 2, (short) 28);
        int italic = at + 8;
        table.putShort(italic, (short) 12);
        table.putShort(italic + 2, (short) 2);
        table.putShort(italic + 4, (short) (units / 4));
        table.putShort(italic + 8, (short) (units / 4));
        table.putShort(italic + 12, (short) 1);
        table.putShort(italic + 14, (short) 2);
        table.putShort(italic + 16, (short) Math.min(alternate, slanted));
        table.putShort(italic + 18, (short) Math.max(alternate, slanted));
        int top = at + 28;
        table.putShort(top, (short) 8);
        table.putShort(top + 2, (short) 1);
        table.putShort(top + 8, (short) 1);
        table.putShort(top + 10, (short) 1);
        table.putShort(top + 12, (short) accent);
    }

    /**
     * Sums aligned unsigned sfnt words modulo 2^32. 정렬된 sfnt 낱말을 2의 32제곱을 법으로 합한다.
     * @param data the buffer / 버퍼
     * @param start first byte to sum / 합할 첫 바이트
     * @param length number of bytes / 바이트 개수
     * @return the low 32 bits of the sum / 합의 하위 32비트
     */
    private static int checksum(ByteBuffer data, int start, int length) {
        int sum = 0;
        // 네 바이트 단위로 더하며 int 오버플로는 OpenType의 합산 방식이다.
        for (int i = start; i < start + length; i += 4) {
            sum += data.getInt(i);
        }
        return sum;
    }
}
