package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJpxGeometry.Bounds;

/** Resolves JPEG 2000 mapped color and opacity channels into sample accessors. / JPEG 2000에 매핑한 색과 불투명도 채널을 샘플 접근 대상으로 해석한다. */
final class PdfJpxChannels {
    /** Color channels in association order, or in their original order when not associated. / 연관 순서 또는 연관이 없을 때 원래 순서의 색 채널. */
    final Channel[] colors;
    /** Explicit opacity associations on the mapped channels. / 매핑한 채널의 명시 불투명도 연관. */
    private final List<OpacityAssociation> opacity = new ArrayList<OpacityAssociation>();
    /** A native transparent color, or null without chroma keying. / 원래 값으로 표현한 투명색, 색 키가 없으면 null. */
    private final long[] chromaKey;

    /** Associates component indices with direct samples or palette columns and puts colors in order. / 성분 색인에 직접 샘플 또는 팔레트 열을 연결하고 색 순서를 정한다.
     * @param image reconstructed codestream sample planes / 복원한 코드스트림 샘플 평면
     * @param metadata validated container channel metadata / 검증한 컨테이너 채널 메타데이터
     * @throws PdfException if color roles are missing or inconsistent / 색 역할이 없거나 불일치할 때
     */
    PdfJpxChannels(PdfJpxImage image, PdfJpxMetadata metadata) throws PdfException {
        PdfJpxMetadata.Mapping[] mappings = metadata.mappings;
        Channel[] channels = new Channel[mappings == null ? image.components.length : mappings.length];
        // 채널마다 원래 성분의 격자와 선택 팔레트 열을 남긴다.
        for (int i = 0; i < channels.length; i++) {
            PdfJpxMetadata.Mapping mapping = mappings == null ? null : mappings[i];
            int component = mapping == null ? i : mapping.component;
            int column = mapping == null ? -1 : mapping.column;
            channels[i] = new Channel(image.components[component], metadata.palette, column);
        }
        PdfJpxMetadata.Opacity layerOpacity = metadata.opacity;
        if (layerOpacity != null && layerOpacity.key == null) {
            if (channels.length < 2) {
                throw PdfLexer.error("Missing PDF JPEG 2000 colour channel before opacity", 0);
            }
            int alpha = channels.length - 1;
            colors = Arrays.copyOf(channels, alpha);
            opacity.add(new OpacityAssociation(channels[alpha], layerOpacity.mode == 1, 0));
        } else {
            colors = metadata.definitions == null ? channels : orderColors(channels, metadata.definitions);
        }
        chromaKey = layerOpacity != null && layerOpacity.key != null ? readKey(layerOpacity.key.copy()) : null;
    }

    /** Tests for a fully transparent native color at this pixel. / 이 화소가 완전히 투명한 원래 색인지 확인한다.
     * @param x reference column / 기준 열
     * @param y reference row / 기준 행
     * @return whether the native samples match every chroma-key value / 원래 샘플이 모든 색 키 값과 일치하는지 여부
     */
    boolean matchesChromaKey(int x, int y) {
        if (chromaKey == null) {
            return false;
        }
        // 색 키는 정규화하기 전 각 채널의 원래 정수에 대해 비교한다.
        for (int c = 0; c < colors.length; c++) {
            if (colors[c].sample(x, y) != chromaKey[c]) {
                return false;
            }
        }
        return true;
    }

    /** Reads color-key values using each mapped channel's precision and sign. / 매핑한 채널마다 정밀도와 부호를 적용해 색 키 값을 읽는다.
     * @param input chroma-key bytes beginning with the channel count / 채널 수로 시작하는 색 키 바이트
     * @return one native value per color channel / 색 채널마다 원래 값 하나
     * @throws PdfException on invalid count, width or sign padding / 수·너비 또는 부호 패딩이 올바르지 않을 때
     */
    private long[] readKey(PdfJpxCursor input) throws PdfException {
        if (input.u8() != colors.length) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 chroma-key channel count", input.position());
        }
        long[] values = new long[colors.length];
        // 채널마다 바이트 정렬 길이와 부호 패딩이 다를 수 있다.
        for (int c = 0; c < colors.length; c++) {
            Channel channel = colors[c];
            int bytes = (channel.precision + 7) / 8;
            long encoded = 0;
            // 가장 높은 바이트부터 읽어 원래 정밀도와 패딩을 보존한다.
            for (int i = 0; i < bytes; i++) {
                encoded = encoded << 8 | input.u8();
            }
            long range = 1L << channel.precision;
            long sample = encoded & (range - 1);
            if (channel.signed && sample >= range / 2) {
                sample -= range;
            }
            if ((sample & ((1L << (bytes * 8)) - 1)) != encoded) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 chroma-key sign padding", input.position() - bytes);
            }
            values[c] = sample;
        }
        if (input.remaining() != 0) {
            throw PdfLexer.error("Excess PDF JPEG 2000 chroma-key data", input.position());
        }
        return values;
    }

    /** Finds explicitly declared color components and opacity groups. / 명시적으로 선언된 색 성분과 불투명도 그룹을 찾는다.
     * @param channels channel order from component mapping / 성분 매핑의 채널 순서
     * @param definitions color and opacity associations / 색 및 불투명도 연관
     * @return color channels in interpretation order / 해석 순서의 색 채널
     * @throws PdfException on ambiguous colors or no declared color channel / 색을 하나로 정할 수 없거나 선언한 색 채널이 없을 때
     */
    private Channel[] orderColors(Channel[] channels, PdfJpxMetadata.Definition[] definitions) throws PdfException {
        Map<Integer, Channel> numbered = new TreeMap<Integer, Channel>();
        boolean[] mentioned = new boolean[channels.length];
        boolean[] unassociated = new boolean[channels.length];
        // 색 번호 선언을 정돈하고 불투명도 선언은 성분별 연관을 유지한다.
        for (PdfJpxMetadata.Definition definition : definitions) {
            int index = definition.channel;
            Channel channel = channels[index];
            mentioned[index] = true;
            if (definition.role == 0) {
                if (definition.association == 0 || definition.association == 65535) {
                    unassociated[index] = true;
                } else {
                    Channel prior = numbered.put(Integer.valueOf(definition.association), channel);
                    if (prior != null && prior != channel) {
                        throw PdfLexer.error("Ambiguous PDF JPEG 2000 colour channel association", 0);
                    }
                }
            } else if (definition.role == 1 || definition.role == 2) {
                opacity.add(new OpacityAssociation(channel, definition.role == 2, definition.association));
            }
        }
        List<Channel> result = new ArrayList<Channel>(numbered.values());
        // 번호가 없는 일반 채널은 매핑 순서대로 추가한다.
        for (int i = 0; i < channels.length; i++) {
            if ((!mentioned[i] || unassociated[i]) && !result.contains(channels[i])) {
                result.add(channels[i]);
            }
        }
        if (result.isEmpty() || result.size() > channels.length) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 number of colour channels", 0);
        }
        return result.toArray(new Channel[result.size()]);
    }

    /** Finds a single unsigned opacity channel covering all colors for PDF SMaskInData. / PDF SMaskInData에 사용하도록 전체 색을 포함하는 부호 없는 불투명도 채널 하나를 찾는다.
     * @return single opacity plane and interpretation, or null if none is declared / 불투명도 평면 하나와 해석, 선언이 없으면 null
     * @throws PdfException if opacity factors differ by color or do not apply to all colors / 불투명도가 색마다 다르거나 모든 색에 적용되지 않을 때
     */
    OpacityAssociation wholeOpacity() throws PdfException {
        if (opacity.isEmpty()) {
            return null;
        }
        OpacityAssociation first = opacity.get(0);
        if (first.channel.signed) {
            throw PdfLexer.error("Signed PDF JPEG 2000 opacity channel", 0);
        }
        boolean whole = false;
        boolean[] covered = new boolean[colors.length];
        // 여러 연관 레코드를 하나의 물리 채널에서 나온 선택으로 통합한다.
        for (OpacityAssociation association : opacity) {
            if (association.channel != first.channel || association.premultiplied != first.premultiplied) {
                throw PdfLexer.error("PDF JPEG 2000 requires one opacity channel for all colours", 0);
            }
            if (association.color == 0) {
                whole = true;
            } else if (association.color <= covered.length) {
                covered[association.color - 1] = true;
            } else {
                throw PdfLexer.error("Invalid PDF JPEG 2000 opacity channel association", 0);
            }
        }
        if (!whole) {
            // 전체 연관이 없으면 각 색에 동일한 채널이 명시되어 있어야 한다.
            for (boolean color : covered) {
                if (!color) {
                    throw PdfLexer.error("PDF JPEG 2000 opacity channel does not cover all colours", 0);
                }
            }
        }
        return first;
    }

    /** Samples one mapped channel in the reference geometry. / 기준 영역에서 매핑한 채널 하나의 샘플을 읽는다. */
    static final class Channel {
        /** Source samples or palette indices. / 원본 샘플 또는 팔레트 색인. */
        final PdfJpxImage.Component source;
        /** Palette table used by this channel if any. / 이 채널이 사용하는 선택 팔레트 표. */
        private final PdfJpxMetadata.Palette palette;
        /** Palette column to fetch, or negative for direct samples. / 조회할 팔레트 열, 직접 샘플이면 음수. */
        private final int column;
        /** Effective depth after applying component mapping. / 성분 매핑 적용 뒤의 최종 깊이. */
        final int precision;
        /** Effective signedness after applying component mapping. / 성분 매핑 적용 뒤의 최종 부호. */
        final boolean signed;
        /** Minimum representable sample. / 표현 가능한 최솟값. */
        final long minimum;
        /** Maximum representable sample. / 표현 가능한 최댓값. */
        final long maximum;

        /** Sets up direct or palette sampling and its exact numeric domain. / 직접 또는 팔레트 샘플링과 정확한 수치 정의역을 설정한다.
         * @param source underlying component plane / 바탕 성분 평면
         * @param palette optional mapped palette / 선택 매핑 팔레트
         * @param column palette column or negative for direct sampling / 팔레트 열, 직접 샘플링이면 음수
         */
        private Channel(PdfJpxImage.Component source, PdfJpxMetadata.Palette palette, int column) {
            this.source = source;
            this.palette = palette;
            this.column = column;
            int depth = column < 0 ? (source.sampling.signed ? 128 : 0) | (source.sampling.precision - 1) : palette.depths[column];
            precision = (depth & 127) + 1;
            signed = (depth & 128) != 0;
            long pivot = 1L << (precision - 1);
            minimum = signed ? -pivot : 0;
            maximum = signed ? pivot - 1 : 2 * pivot - 1;
        }

        /** Gets a channel value at an absolute reference-grid pixel. / 절대 기준 격자 화소에서 채널 값을 얻는다.
         * @param x reference column / 기준 열
         * @param y reference row / 기준 행
         * @return exact integer sample after palette lookup if requested / 필요한 팔레트 조회 뒤의 정확한 정수 샘플
         */
        long sample(int x, int y) {
            Bounds bounds = source.bounds;
            long raw;
            if (source.samples.length == 0) {
                // 표본점이 하나도 없는 매우 작은 저해상도 성분의 기본값은 중립 레벨이다.
                raw = source.sampling.signed ? 0 : 1L << (source.sampling.precision - 1);
            } else {
                int column = gridPosition(x, source.sampling.horizontal, source.horizontalOffset, bounds.left, bounds.right);
                int row = gridPosition(y, source.sampling.vertical, source.verticalOffset, bounds.top, bounds.bottom);
                raw = source.samples[(row - bounds.top) * bounds.width() + column - bounds.left];
            }
            if (column >= 0) {
                int index = (int) Math.max(0, Math.min(palette.entries.length - 1, raw));
                return palette.entries[index][column];
            }
            return raw;
        }

        /** Maps a reference coordinate to the registered native sample grid. / 기준 좌표를 등록된 원래 샘플 격자에 대응한다.
         * @param reference absolute reference coordinate / 절대 기준 좌표
         * @param step distance between native samples / 원래 샘플 사이의 거리
         * @param offset registration fraction of one native step / 원래 한 간격의 등록 분수
         * @param start first native coordinate / 첫 원래 좌표
         * @param end exclusive end of the native grid / 원래 격자의 마지막 다음 좌표
         * @return coordinate clamped to the available samples / 사용 가능한 샘플 범위로 제한한 좌표
         */
        private static int gridPosition(int reference, int step, int offset, int start, int end) {
            int coordinate = offset == 0 ? reference / step : (int) ((((long) reference << 16) / step - offset) >> 16);
            return Math.max(start, Math.min(end - 1, coordinate));
        }

        /** Maps a native signed or unsigned sample to the full normalized range. / 원래 부호 또는 비부호 샘플을 전체 정규화 범위로 변환한다.
         * @param sample native sample within the representation range / 표현 범위 안의 원래 샘플
         * @return normalized value between zero and one / 0~1 사이의 정규화한 값
         */
        double fraction(long sample) {
            return (sample - minimum) / (double) (maximum - minimum);
        }
    }

    /** One mapping between an opacity channel and its corresponding color channels. / 불투명도 채널과 대응하는 색 채널 사이의 매핑. */
    static final class OpacityAssociation {
        /** Unsigned opacity sample channel. / 부호 없는 불투명도 샘플 채널. */
        final Channel channel;
        /** Whether associated colors were premultiplied by this opacity channel. / 연관 색에 이 불투명도 채널 값을 미리 곱했는지 여부. */
        final boolean premultiplied;
        /** One-based color index, or zero when applying to the whole image. / 1부터 세는 색 색인, 전체 이미지에 적용할 때 0. */
        private final int color;

        /** Stores the opacity source and interpretation for one association. / 연관 하나의 불투명도 원본과 해석을 보관한다.
         * @param channel opacity channel source / 불투명도 채널의 원본
         * @param premultiplied whether colors were multiplied / 색에 미리 곱했는지 여부
         * @param color color association number / 색 연관 번호
         */
        private OpacityAssociation(Channel channel, boolean premultiplied, int color) {
            this.channel = channel;
            this.premultiplied = premultiplied;
            this.color = color;
        }
    }
}
