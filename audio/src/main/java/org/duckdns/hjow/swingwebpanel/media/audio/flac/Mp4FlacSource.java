package org.duckdns.hjow.swingwebpanel.media.audio.flac;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.Bytes;
import org.duckdns.hjow.swingwebpanel.media.audio.mp4.Mp4File;
import org.duckdns.hjow.swingwebpanel.media.audio.mp4.Mp4Track;
import org.duckdns.hjow.swingwebpanel.media.encryption.MediaKeySource;
import org.duckdns.hjow.swingwebpanel.media.encryption.SampleEncryption;

/**
 * Decodes and seeks a FLAC track using its ISO base media sample table and edit window.
 * ISO 기본 미디어 샘플 표와 편집 범위를 사용해 FLAC 트랙을 복호하고 탐색한다.
 */
final class Mp4FlacSource extends FlacPcmSource {

    /** Maximum encoded size of one FLAC frame. / FLAC 프레임 하나의 최대 인코딩 크기. */
    private static final int MAX_FRAME_BYTES = 0xFFFFFF;

    /** Track with packet offsets and lengths. / 패킷의 위치와 길이가 있는 트랙. */
    private final Mp4Track track;
    /** Key lookup provided by the player, when present. / 있을 경우 재생기가 전달한 키 조회. */
    private final MediaKeySource keys;

    /** Starting PCM frame of each packet and the end of the last packet. / 패킷마다 첫 PCM 프레임 및 마지막 패킷 뒤 위치. */
    private final long[] starts;

    /** First presented PCM frame. / 처음 재생할 PCM 프레임. */
    private final long first;

    /** Exclusive end of presentation. / 재생할 PCM 프레임 범위의 끝. */
    private final long end;

    /** Index of the next encoded packet. / 다음 인코딩 패킷의 인덱스. */
    private int packet;

    /** Opens the first audio track as FLAC. / 첫 오디오 트랙을 FLAC으로 연다.
     * @param data owned input after successful opening / 열기에 성공하면 소유하는 입력
     * @return the PCM source / PCM 소스
     * @throws MediaException for malformed or incompatible input / 손상되었거나 호환되지 않는 입력이면 발생 */
    static Mp4FlacSource open(ByteSource data) throws MediaException {
        return open(data, Mp4File.parseSource(data).firstAudioTrack(), null);
    }

    /** Opens a chosen ISO base media audio track. / 선택한 ISO 기본 미디어 오디오 트랙을 연다.
     * @param data encoded input / 인코딩 입력
     * @param track selected track / 선택 트랙
     * @param keys optional source of decryption keys / 선택적인 복호 키의 공급원
     * @return FLAC PCM source / FLAC PCM 소스
     * @throws MediaException if the track is malformed or incomplete / 트랙이 손상되거나 불완전하면 */
    static Mp4FlacSource open(ByteSource data, Mp4Track track, MediaKeySource keys) throws MediaException {
        if (track == null || !"fLaC".equals(track.getFormat())) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "the MP4 file has no FLAC audio track");
        }
        FlacStreamInfo info = streamInfo(track.getConfig());
        int samples = track.getSampleCount();
        if (samples == 0 || track.getTimescale() < 1) {
            throw new MediaException(MediaException.Kind.CORRUPT, "the FLAC track has no sample timeline");
        }
        long[] starts = new long[samples + 1];
        long ticks = 0;
        double framesPerTick = (double) info.sampleRate / track.getTimescale();
        // 누적 틱을 PCM 프레임 위치로 바꾸어 패킷별 반올림 오차가 쌓이지 않게 한다.
        for (int i = 0; i < samples; i++) {
            ticks += track.getDuration(i);
            starts[i + 1] = Math.round(ticks * framesPerTick);
            long blockSize = starts[i + 1] - starts[i];
            if (blockSize < 1 || blockSize > info.maxBlock) {
                throw new MediaException(MediaException.Kind.CORRUPT, "invalid MP4 FLAC sample duration");
            }
        }
        long length = starts[samples];
        long first = Math.min(length, Math.max(0L, Math.round(track.getEditStart() * framesPerTick)));
        long editLength = Math.round(track.getEditDurationInMediaUnits() * framesPerTick);
        long end = editLength > 0 ? first + Math.min(editLength, length - first) : length;
        return new Mp4FlacSource(data, info, track, starts, first, end, keys);
    }

    /** Validates the metadata blocks and obtains the mandatory STREAMINFO. / 메타데이터 블록을 검사하고 필수 STREAMINFO를 얻는다.
     * @param config metadata inside dfLa / dfLa 안의 메타데이터
     * @return stream parameters / 스트림 파라미터
     * @throws MediaException for a damaged block / 블록이 손상되었으면 발생 */
    private static FlacStreamInfo streamInfo(byte[] config) throws MediaException {
        if (config.length < 4 + FlacStreamInfo.SIZE || (config[0] & 0x7F) != 0 || Bytes.be24(config, 1) != FlacStreamInfo.SIZE) {
            throw new MediaException(MediaException.Kind.CORRUPT, "missing FLAC STREAMINFO in dfLa");
        }
        int start = 0;
        // 마지막 플래그와 각 메타데이터 본문의 경계가 실제 상자 길이와 일치해야 한다.
        while (start <= config.length - 4) {
            int flags = config[start] & 255;
            int size = Bytes.be24(config, start + 1);
            int type = flags & 0x7F;
            if (size > config.length - start - 4 || type == 127 || (start > 0 && type == 0)) {
                break;
            }
            start += size + 4;
            if ((flags & 0x80) != 0 && start == config.length) {
                return new FlacStreamInfo(config, 4);
            }
            if ((flags & 0x80) != 0) {
                break;
            }
        }
        throw new MediaException(MediaException.Kind.CORRUPT, "invalid FLAC metadata in dfLa");
    }

    /** Creates the source with its presentation window. / 재생 범위가 있는 소스를 만든다.
     * @param data encoded input / 인코딩 입력
     * @param info stream parameters / 스트림 파라미터
     * @param track sample table / 샘플 표
     * @param starts PCM frame index / PCM 프레임 색인
     * @param first first presented frame / 처음 재생할 프레임
     * @param end exclusive end frame / 재생할 프레임의 끝
     * @param keys optional source of decryption keys / 선택적인 복호 키의 공급원 */
    private Mp4FlacSource(ByteSource data, FlacStreamInfo info, Mp4Track track, long[] starts, long first, long end,
            MediaKeySource keys) {
        super(data, info, end - first);
        this.track = track;
        this.starts = starts;
        this.first = first;
        this.end = end;
        this.keys = keys;
        seekTo(0);
    }

    /** Decodes a complete packet and applies the presentation window. / 온전한 패킷 하나를 복호하고 재생 구간을 적용한다.
     * @return decoded header or null at the end / 복호한 헤더 또는 끝이면 null
     * @throws MediaException if the frame does not match its sample entry / 프레임이 샘플 항목과 일치하지 않으면 발생 */
    FlacFrameDecoder.Header nextFrame() throws MediaException {
        long position = starts[packet];
        if (position >= end) {
            return null;
        }
        long offset = track.getOffset(packet);
        int size = track.getSize(packet);
        if (size > MAX_FRAME_BYTES) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "MP4 FLAC frame exceeds the encoded block limit");
        }
        if (size < 1 || !Bytes.has(data, offset, size)) {
            throw new MediaException(MediaException.Kind.CORRUPT, "invalid MP4 FLAC packet extent");
        }
        byte[] encoded = Bytes.copy(data, offset, size);
        SampleEncryption protection = track.protectionAt(packet);
        // 필요한 키가 없으면 패킷 위치를 그대로 두어 같은 표본을 다시 읽을 수 있게 한다.
        if (protection != null) {
            byte[] key = keys == null ? null : keys.keyFor(protection.keyId());
            try {
                encoded = protection.decrypt(encoded, key);
            } finally {
                if (key != null) {
                    Arrays.fill(key, (byte) 0);
                }
            }
        }
        try {
            FlacFrameDecoder.Header header = decoder.parseHeader(encoded, 0, size);
            long next = starts[packet + 1];
            // MP4의 샘플 하나에는 스트림 구성 및 샘플 길이와 맞는 프레임 하나가 있어야 한다.
            if (header == null || header.sampleRate != info.sampleRate || header.bps != info.bitsPerSample
                    || header.blockSize != next - position || decoder.decodeFrame(encoded, 0, size, header) != size) {
                throw new MediaException(MediaException.Kind.CORRUPT, "MP4 sample does not match its FLAC frame");
            }
            int skip = (int) Math.max(0, first - position);
            header.blockSize = (int) (Math.min(next, end) - position) - skip;
            // 편집 시작점이 패킷 중간이면 채널별 앞부분을 잘라 같은 PCM 버퍼를 사용한다.
            if (skip > 0) {
                for (long[] channel : decoder.samples) {
                    System.arraycopy(channel, skip, channel, 0, header.blockSize);
                }
            }
            packet++;
            return header;
        } catch (FlacFrameDecoder.Truncated truncated) {
            throw new MediaException(MediaException.Kind.CORRUPT, "truncated MP4 FLAC frame", truncated);
        }
    }

    /** Reports support for sample-table seeking. / 샘플 표를 사용한 탐색을 지원한다.
     * @return true / 참 */
    protected boolean canSeek() {
        return true;
    }

    /** Finds the packet at or before the requested position. / 요청 위치를 포함하거나 앞서는 패킷을 찾는다.
     * @param frame frame relative to the edit start / 편집 시작점 기준 프레임
     * @return first frame available from the selected packet / 선택한 패킷에서 읽을 수 있는 첫 프레임 */
    protected long seekTo(long frame) {
        long absolute = first + frame;
        int found = Arrays.binarySearch(starts, absolute);
        packet = found >= 0 ? found : -found - 2;
        return Math.max(0, starts[packet] - first);
    }
}
