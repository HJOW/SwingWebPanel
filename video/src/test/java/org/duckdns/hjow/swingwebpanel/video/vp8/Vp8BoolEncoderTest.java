package org.duckdns.hjow.swingwebpanel.video.vp8;

import java.util.Random;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8BoolDecoder;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks VP8 arithmetic encoding against the existing frame reader. / 기존 프레임 리더와 VP8 산술 부호화를 대조한다. */
public final class Vp8BoolEncoderTest {
    /** Creates the encoder tests. / 부호화 시험을 생성한다. */
    public Vp8BoolEncoderTest() {
    }

    /** Round-trips biased symbols including code growth and carry propagation. / 크기 증가와 올림 전파를 포함한 치우친 확률 기호를 왕복한다. */
    public void testWeightedSymbolsAndCarry() {
        Random random = new Random(6386);
        int[] probabilities = new int[24000];
        int[] expected = new int[probabilities.length];
        Vp8BoolEncoder encoder = new Vp8BoolEncoder();
        for (int i = 0; i < expected.length; i++) { // 드문 극단값과 일반 확률을 함께 사용해 바이트 경계를 넘는다.
            probabilities[i] = i % 19 == 0 ? 255 : i % 23 == 0 ? 1 : random.nextInt(255) + 1;
            expected[i] = random.nextInt(2);
            encoder.write(expected[i], probabilities[i]);
        }
        byte[] data = encoder.finish();
        Vp8BoolDecoder decoder = new Vp8BoolDecoder(data, 0, data.length);
        for (int i = 0; i < expected.length; i++) { // 각 위치에서 부호화 때 사용한 확률로 원래 기호를 복구한다.
            Check.equal(expected[i], decoder.getBit(probabilities[i]), "arithmetic symbol " + i);
        }
        Check.isTrue(!decoder.isOverrun(), "the partition includes enough termination bits");
    }

    /** Checks literal widths and exact boundaries after neighboring decisions. / 인접 결정을 거친 리터럴 폭과 정확한 경계를 확인한다. */
    public void testLiterals() {
        Vp8BoolEncoder encoder = new Vp8BoolEncoder();
        encoder.write(0, 250);
        encoder.literal(31, 5);
        encoder.literal(0, 2);
        encoder.literal(0x4c82dec0, 32);
        encoder.write(1, 252);
        byte[] data = encoder.finish();
        Vp8BoolDecoder decoder = new Vp8BoolDecoder(data, 0, data.length);
        Check.equal(0, decoder.getBit(250), "initial decision");
        Check.equal(31, decoder.getLiteral(5), "five-bit literal");
        Check.equal(0, decoder.getLiteral(2), "two-bit literal");
        Check.equal(0x4c82dec0, decoder.getLiteral(32), "32-bit literal");
        Check.equal(1, decoder.getBit(252), "tail decision");
    }
}
