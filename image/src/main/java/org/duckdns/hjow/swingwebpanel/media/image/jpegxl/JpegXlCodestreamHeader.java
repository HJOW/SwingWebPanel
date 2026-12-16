package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Reads the codestream metadata up to the ICC entropy or first frame header. / 코드스트림 메타데이터를 ICC 엔트로피 또는 첫 프레임 헤더 직전까지 읽는다. */
final class JpegXlCodestreamHeader {
    /** Dimensions, channels, encoding and tone mapping. / 크기·채널·색 부호화·톤 매핑. */
    final JpegXlImageMetadata image;
    /** Optional custom color transform and upsampling data. / 선택 사용자 지정 색 변환 및 업샘플링 자료. */
    final JpegXlTransformData transform;
    /** Number of predictive ICC symbols, or zero when an embedded profile is absent. / 예측 ICC 기호 수. 내장 프로파일이 없으면 0. */
    final long iccSymbols;
    /** Offset in bits of the next section. / 다음 절의 비트 단위 위치. */
    final long nextBit;

    /** Records decoded fields and the precise boundary of their successor. / 해석한 필드와 다음 절의 정확한 경계를 기록한다. */
    private JpegXlCodestreamHeader(JpegXlImageMetadata image, JpegXlTransformData transform, long iccSymbols, long nextBit) {
        this.image = image;
        this.transform = transform;
        this.iccSymbols = iccSymbols;
        this.nextBit = nextBit;
    }

    /** Reads the transform bundle and, when present, the uncoded ICC symbol count. / 변환 번들과 ICC가 있을 때 엔트로피 이전의 기호 수를 읽는다. */
    static JpegXlCodestreamHeader read(JpegXlBits bits, JpegXlLevel level, DecodeLimits limits) throws MediaException {
        JpegXlImageMetadata image = JpegXlImageMetadata.read(bits, level, limits);
        JpegXlTransformData transform = JpegXlTransformData.read(bits, image.xyb);
        long symbols = 0;
        if (image.color.icc) {
            // 길이는 압축 바이트 수가 아니라 다음 엔트로피 섹션에서 풀어야 할 기호 수다.
            symbols = bits.readU64();
            if (symbols == 0) {
                throw new MediaException(MediaException.Kind.CORRUPT, "empty JPEG XL ICC stream");
            }
            if (symbols < 0 || symbols > Math.min(limits.getMaxBytes(), 268435456L)) {
                throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XL ICC symbol limit exceeded");
            }
        } else {
            bits.alignZero();
        }
        return new JpegXlCodestreamHeader(image, transform, symbols, bits.position());
    }

    /** Restores an embedded profile and advances to the next byte-aligned frame. / 내장 프로파일을 복원하고 다음 바이트 정렬 프레임으로 이동한다. */
    byte[] readProfile(JpegXlBits bits, DecodeLimits limits) throws MediaException {
        if (iccSymbols == 0) {
            return null;
        }
        byte[] result = JpegXlIccProfile.decode(JpegXlIcc.readPrediction(bits, (int) iccSymbols), limits.getMaxBytes());
        bits.alignZero();
        return result;
    }

    /** Moves from the aligned preview boundary to the first full-size frame, if a preview is present. / 미리보기가 있으면 정렬된 미리보기 경계에서 첫 전체 크기 프레임으로 이동한다. */
    void skipPreview(JpegXlBits bits, DecodeLimits limits) throws MediaException {
        if (image.header.preview != null) {
            JpegXlFrameHeader preview = JpegXlFrameHeader.read(bits, image, true, limits);
            JpegXlFrameGroups.read(bits, preview).skipPayload(bits);
        }
    }
}
