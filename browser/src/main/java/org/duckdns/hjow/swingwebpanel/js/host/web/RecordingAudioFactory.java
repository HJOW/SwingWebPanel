package org.duckdns.hjow.swingwebpanel.js.host.web;

/** Supplies audio encoders to the shared MediaRecorder session. / 공용 MediaRecorder 세션에 오디오 인코더를 제공한다. */
interface RecordingAudioFactory {
    /** Creates the selected codec for one track. / 트랙 하나의 선택 코덱을 만든다. */
    Encoder open(boolean flac, int rate, int channels);

    /** Encodes captured PCM for a single recording track. / 녹음 트랙 하나의 캡처 PCM을 인코딩한다. */
    interface Encoder {
        /** Returns PCM frames per full input block. / 완전한 입력 블록당 PCM 프레임 수를 반환한다. */
        int blockFrames();

        /** Returns the container codec headers. / 컨테이너 코덱 헤더를 반환한다. */
        byte[][] headers();

        /** Encodes one block or drains the overlap with zero frames. / 블록을 인코딩하거나 0 프레임으로 남은 겹침을 출력한다. */
        byte[] encode(short[] samples, int frames);
    }
}
