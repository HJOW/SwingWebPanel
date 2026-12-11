package org.duckdns.hjow.swingwebpanel.layout;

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
        ByteBuffer original = ByteBuffer.wrap(ttf);
        int count = original.getShort(4) & 0xffff;
        int oldDirectoryEnd = 12 + count * 16;
        int mathStart = (ttf.length + 19) & ~3;
        int mathLength = 10 + CONSTANTS_SIZE;
        byte[] data = new byte[mathStart + mathLength];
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
        result.putShort(constants + mathLength - 12, (short) 60);
        result.putInt(newEntry, mathTag);
        result.putInt(newEntry + 4, checksum(result, mathStart, mathLength));
        result.putInt(newEntry + 8, mathStart);
        result.putInt(newEntry + 12, mathLength);
        result.putInt(head + 8, 0xb1b0afba - checksum(result, 0, data.length));
        return data;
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
