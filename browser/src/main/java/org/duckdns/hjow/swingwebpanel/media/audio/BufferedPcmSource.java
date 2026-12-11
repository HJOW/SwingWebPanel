package org.duckdns.hjow.swingwebpanel.media.audio;

/**
 * A PCM source that can report how much input can be decoded without waiting for network bytes.
 * <p>네트워크 바이트를 기다리지 않고 디코딩할 수 있는 입력의 양을 보고하는 PCM 원천.
 */
public interface BufferedPcmSource extends PcmSource {
    /** Returns the number of available frames from the start of the resource. / 리소스 처음부터 사용할 수 있는 프레임 수를 반환한다. */
    long getBufferedFrames();

    /** Returns the next PCM frame to deliver. / 다음으로 전달할 PCM 프레임 위치를 반환한다. */
    long getPosition();

    /** Returns the number of frames to buffer before beginning the next decode block. / 다음 디코딩 블록을 시작할 때 필요한 프레임 수를 반환한다. */
    int getDecodeBlockFrames();
}
