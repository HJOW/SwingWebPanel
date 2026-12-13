package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Reads JPEG 2000 container declarations for color, palettes and image channels. / 색·팔레트·이미지 채널의 JPEG 2000 컨테이너 선언을 읽는다. */
final class PdfJpxMetadata {
    /** Box type for a color specification. / 색 명세 상자 유형. */
    private static final int COLR = PdfJpxContainer.code("colr");
    /** Box type for a palette table. / 팔레트 표 상자 유형. */
    private static final int PCLR = PdfJpxContainer.code("pclr");
    /** Box type for mapping color channels to codestream samples. / 색 채널을 코드스트림 샘플에 대응하는 상자 유형. */
    private static final int CMAP = PdfJpxContainer.code("cmap");
    /** Box type for assigning color and opacity roles to channels. / 채널에 색과 불투명도 역할을 지정하는 상자 유형. */
    private static final int CDEF = PdfJpxContainer.code("cdef");
    /** Box type for the opacity mode of a JPX layer. / JPX 계층의 불투명도 방식 상자 유형. */
    static final int OPCT = PdfJpxContainer.code("opct");
    /** Number of possible channels before assigning output color roles. / 출력 색 역할을 정하기 전 허용하는 채널 수. */
    private static final int MAX_CHANNELS = 256;
    /** Number of possible channel associations admitted in a box. / 한 상자에서 허용하는 채널 연관 수. */
    private static final int MAX_DEFINITIONS = 1024;
    /** Number of alternate color descriptions retained for fallback. / 대체 선택을 위해 보관하는 색 선언 수. */
    private static final int MAX_COLORS = 64;
    /** Color order sorted by greater signed precedence and then better approximation. / 부호 있는 높은 우선순위와 더 좋은 근사 등급 순으로 정렬하는 색 순서. */
    private static final Comparator<ColorSpec> PRIORITY = new Comparator<ColorSpec>() {
        /** Compares two color description priorities. / 두 색 선언의 우선순위를 비교한다.
         * @param first first color description / 첫 색 선언
         * @param second second color description / 두 번째 색 선언
         * @return negative for the preferred color description / 첫 색 선언을 먼저 사용할 경우 음수
         */
        public int compare(ColorSpec first, ColorSpec second) {
            int difference = second.precedence - first.precedence;
            return difference != 0 ? difference : first.approximation - second.approximation;
        }
    };

    /** Available color descriptions in preference order after validation. / 검증 뒤 우선순서로 놓인 사용 가능한 색 선언. */
    final List<ColorSpec> colors = new ArrayList<ColorSpec>();
    /** Palette indexed by channel mappings, or null when absent. / 채널 매핑에서 사용하는 팔레트, 없으면 null. */
    Palette palette;
    /** Channel mapping entries, or null for direct component order. / 채널 매핑 항목, 성분 순서에 직접 대응하면 null. */
    Mapping[] mappings;
    /** Explicit channel roles and associations, or null when absent. / 명시한 채널 역할과 연관, 없으면 null. */
    Definition[] definitions;
    /** Layer opacity mode, or null when using explicit channel roles. / 계층 불투명도 방식, 명시 채널 역할을 사용하면 null. */
    Opacity opacity;

    /** Starts an empty metadata scope for a codestream or a layer. / 코드스트림이나 계층의 빈 메타데이터 범위를 시작한다. */
    PdfJpxMetadata() {
    }

    /** Reads one recognized metadata box and leaves unknown types to their enclosing scope. / 알려진 메타데이터 상자 하나를 읽고 모르는 유형은 바깥 범위에 맡긴다.
     * @param type four-character box type code / 네 글자 상자 유형 부호
     * @param data bounded box body cursor / 제한한 상자 본문 커서
     * @throws PdfException on malformed, repeated or excessive metadata / 메타데이터 오류·중복 또는 한도 초과 시
     */
    void read(int type, PdfJpxCursor data) throws PdfException {
        if (type == COLR) {
            if (colors.size() == MAX_COLORS) {
                throw PdfLexer.limit("Too many PDF JPEG 2000 colour descriptions", data.position());
            }
            colors.add(new ColorSpec(data));
        } else if (type == PCLR) {
            unique(palette, data);
            palette = new Palette(data);
        } else if (type == CMAP) {
            unique(mappings, data);
            mappings = readMappings(data);
        } else if (type == CDEF) {
            unique(definitions, data);
            definitions = readDefinitions(data);
        } else if (type == OPCT) {
            unique(opacity, data);
            opacity = new Opacity(data);
        }
    }

    /** Validates links between boxes and orders each usable color description. / 상자 간 연결을 검증하고 사용 가능한 색 선언의 순서를 정한다.
     * @param components component count from the codestream or image header / 코드스트림이나 이미지 머리부의 성분 수
     * @throws PdfException on invalid component, palette, or channel links / 성분·팔레트·채널 연결이 잘못되었을 때
     */
    void validate(int components) throws PdfException {
        int channels = components;
        if (mappings == null) {
            if (palette != null) {
                throw PdfLexer.error("Missing PDF JPEG 2000 palette component mapping", 0);
            }
        } else {
            channels = mappings.length;
            // 각 채널은 유효한 성분 하나와 선택 팔레트 열만 가리킨다.
            for (Mapping mapping : mappings) {
                if (mapping.component >= components || (mapping.column >= 0
                        && (palette == null || mapping.column >= palette.depths.length))) {
                    throw PdfLexer.error("Invalid PDF JPEG 2000 component or palette index", 0);
                }
            }
        }
        if (definitions != null) {
            // 채널 정의의 색인은 원본 성분이 아니라 매핑 결과에 맞춘다.
            for (Definition definition : definitions) {
                if (definition.channel >= channels) {
                    throw PdfLexer.error("Invalid PDF JPEG 2000 channel definition index", 0);
                }
            }
        }
        Collections.sort(colors, PRIORITY);
    }

    /** A JPX layer's final alpha channel or chroma-key declaration. / JPX 계층의 마지막 알파 채널 또는 색 키 선언. */
    static final class Opacity {
        /** Straight alpha, premultiplied alpha or chroma key as encoded by JPX. / JPX가 부호화한 직선 알파·사전 곱셈 알파·색 키. */
        final int mode;
        /** Raw key values, deferred until the mapped channel depths are known. / 매핑된 채널 정밀도를 알 때까지 보관하는 원래 키 값. */
        final PdfJpxCursor key;

        /** Reads the layer's opacity type and retains optional key values. / 계층의 불투명도 유형을 읽고 선택 키 값을 보관한다.
         * @param data complete opacity declaration payload / 전체 불투명도 선언 본문
         * @throws PdfException on an invalid mode or payload / 방식이나 본문이 올바르지 않을 때
         */
        private Opacity(PdfJpxCursor data) throws PdfException {
            mode = data.u8();
            if (mode > 2 || (mode == 2 ? data.remaining() < 2 : data.remaining() != 0)) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 layer opacity box", data.position());
            }
            key = mode == 2 ? data.copy() : null;
        }
    }

    /** Checks that a singleton metadata box has not appeared in this scope. / 단일 메타데이터 상자가 이 범위에 이미 나타나지 않았는지 확인한다.
     * @param previous previous box contents or null / 앞 상자 내용 또는 null
     * @param data current box fields / 현재 상자 필드
     * @throws PdfException when the box already appeared / 상자가 이미 있을 때
     */
    private static void unique(Object previous, PdfJpxCursor data) throws PdfException {
        if (previous != null) {
            throw PdfLexer.error("Duplicate PDF JPEG 2000 palette or channel box", data.position());
        }
    }

    /** Reads component and palette mapping entries at fixed four-byte intervals. / 고정 4바이트 간격으로 성분과 팔레트 매핑 항목을 읽는다.
     * @param data complete cmap body / 전체 cmap 본문
     * @return array of output channel mappings / 출력 채널 매핑 배열
     * @throws PdfException on malformed or excessive mappings / 잘못되거나 과도한 매핑 시
     */
    private static Mapping[] readMappings(PdfJpxCursor data) throws PdfException {
        int count = data.remaining() / 4;
        if (count == 0 || count > MAX_CHANNELS || data.remaining() != count * 4) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 component mapping size", data.position());
        }
        Mapping[] result = new Mapping[count];
        // MTYP에 따라 직접 대응과 팔레트 조회를 구분한다.
        for (int i = 0; i < count; i++) {
            int component = data.u16();
            int mode = data.u8();
            int column = data.u8();
            if (mode > 1 || (mode == 0 && column != 0)) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 component mapping mode", data.position() - 2);
            }
            result[i] = new Mapping(component, mode == 1 ? column : -1);
        }
        return result;
    }

    /** Reads the color and opacity association records of a channel box. / 채널 상자의 색 및 불투명도 연관 레코드를 읽는다.
     * @param data complete cdef body / 전체 cdef 본문
     * @return array with one entry per declared role / 선언된 역할마다 한 항목을 가진 배열
     * @throws PdfException on invalid type, length or count / 유형·길이 또는 개수 오류 시
     */
    private static Definition[] readDefinitions(PdfJpxCursor data) throws PdfException {
        int count = data.u16();
        if (count == 0 || count > MAX_DEFINITIONS || data.remaining() != count * 6) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 channel definition size", data.position());
        }
        Definition[] result = new Definition[count];
        // 채널 색인, 역할, 연관을 한 행씩 읽는다.
        for (int i = 0; i < count; i++) {
            int channel = data.u16();
            int role = data.u16();
            int association = data.u16();
            if (role > 2 && role != 65535) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 channel definition type", data.position() - 4);
            }
            result[i] = new Definition(channel, role, association);
        }
        return result;
    }

    /** A declared color space and any enumeration or ICC parameters. / 선언한 색 공간과 선택 열거형·ICC 매개변수. */
    static final class ColorSpec {
        /** Specification method, including enumeration and ICC. / 열거형과 ICC를 포함한 명세 방식. */
        final int method;
        /** Signed preference among equivalent color definitions. / 동등한 색 선언 사이에서의 부호 있는 우선순위. */
        final int precedence;
        /** Approximation rank, where the smaller number is preferred. / 더 작은 번호를 우선하는 근사 등급. */
        final int approximation;
        /** Enumerated space identifier, or minus one for other methods. / 열거형 색 공간 식별자, 다른 방식은 -1. */
        final int enumeration;
        /** Parameters of an enumerated space or profile payload, kept as a bounded cursor. / 크기를 제한한 커서로 보관한 열거 공간 매개변수 또는 프로파일 본문. */
        final PdfJpxCursor payload;

        /** Reads a color specification without converting the optional profile yet. / 선택 프로파일의 변환은 나중에 하고 색 명세를 읽는다.
         * @param data complete colr body / 전체 colr 본문
         * @throws PdfException on truncated color specification fields / 색 명세 필드가 잘렸을 때
         */
        private ColorSpec(PdfJpxCursor data) throws PdfException {
            method = data.u8();
            precedence = (byte) data.u8();
            approximation = data.u8();
            enumeration = method == 1 ? (int) data.u32() : -1;
            payload = data.copy();
        }
    }

    /** A palette containing signed or unsigned values with a depth per column. / 열마다 깊이가 있는 부호 있는 또는 부호 없는 값을 담은 팔레트. */
    static final class Palette {
        /** Precision and signedness fields in SIZ-compatible form. / SIZ와 같은 형식의 정밀도·부호 필드. */
        final int[] depths;
        /** Palette rows, with one sample for each column. / 열마다 샘플을 하나씩 담는 팔레트 행. */
        final long[][] entries;

        /** Reads a palette with byte padding and sign extension in each column. / 열마다 바이트 패딩과 부호 확장을 적용해 팔레트를 읽는다.
         * @param data complete pclr body / 전체 pclr 본문
         * @throws PdfException if dimensions, sample depth or padded bytes are invalid / 치수·샘플 깊이 또는 패딩 바이트가 잘못되었을 때
         */
        private Palette(PdfJpxCursor data) throws PdfException {
            int rows = data.u16();
            int columns = data.u8();
            if (rows == 0 || rows > 1024 || columns == 0) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 palette dimensions", data.position());
            }
            depths = new int[columns];
            int rowBytes = 0;
            // 팔레트 값에 앞서 모든 열의 크기와 부호를 읽는다.
            for (int c = 0; c < columns; c++) {
                int depth = data.u8();
                int bits = (depth & 127) + 1;
                if (bits > 38) {
                    throw PdfLexer.error("Invalid PDF JPEG 2000 palette precision", data.position() - 1);
                }
                depths[c] = depth;
                rowBytes += (bits + 7) / 8;
            }
            if (data.remaining() != rows * rowBytes) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 palette data length", data.position());
            }
            entries = new long[rows][columns];
            // 각 팔레트 행은 열의 샘플들을 원래 순서로 담는다.
            for (int r = 0; r < rows; r++) {
                // 열마다 해당 정밀도에 맞는 바이트를 읽는다.
                for (int c = 0; c < columns; c++) {
                    entries[r][c] = sample(data, depths[c]);
                }
            }
        }

        /** Reads one byte-aligned palette sample and extends its sign when needed. / 바이트에 정렬한 팔레트 샘플 하나를 읽고 필요하면 부호를 확장한다.
         * @param data palette sample byte cursor / 팔레트 샘플 바이트 커서
         * @param depth depth and sign field / 깊이와 부호 필드
         * @return signed or unsigned sample value / 부호 있거나 없는 샘플 값
         * @throws PdfException if sample padding or length is invalid / 샘플 패딩 또는 길이가 잘못되었을 때
         */
        private static long sample(PdfJpxCursor data, int depth) throws PdfException {
            int bits = (depth & 127) + 1;
            int length = (bits + 7) / 8;
            long value = 0;
            // 필요한 바이트를 상위부터 합쳐 최대 38비트를 복원한다.
            for (int i = 0; i < length; i++) {
                value = value << 8 | data.u8();
            }
            long limit = 1L << bits;
            if (value >= limit) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 palette sample padding", data.position() - length);
            }
            return (depth & 128) != 0 && value >= (limit >>> 1) ? value - limit : value;
        }
    }

    /** A direct component channel or component-indexed palette column. / 성분을 직접 읽는 채널 또는 성분 색인을 사용한 팔레트 열. */
    static final class Mapping {
        /** Codestream component furnishing the samples or indices. / 샘플 또는 색인을 제공하는 코드스트림 성분. */
        final int component;
        /** Palette column index or negative for a direct mapping. / 팔레트 열 색인, 직접 매핑이면 음수. */
        final int column;

        /** Stores a channel mapping entry. / 채널 매핑 항목을 보관한다.
         * @param component codestream component index / 코드스트림 성분 색인
         * @param column palette column or negative / 팔레트 열 또는 음수
         */
        private Mapping(int component, int column) {
            this.component = component;
            this.column = column;
        }
    }

    /** Assigns color, opacity, or unspecific roles to one mapped channel. / 매핑한 채널 하나의 색·불투명도 또는 미지정 역할을 지정한다. */
    static final class Definition {
        /** Index among mapped channels. / 매핑된 채널 사이의 색인. */
        final int channel;
        /** Zero for color, one for opacity, two for premultiplied, 65535 if unspecified. / 색은 0, 불투명도는 1, 사전 곱셈은 2, 미지정은 65535. */
        final int role;
        /** One-based color association, zero for all, 65535 for no specific association. / 1부터 세는 색 연관, 전체는 0, 개별 연관이 없으면 65535. */
        final int association;

        /** Stores channel roles without losing additional associations for the same channel. / 같은 채널의 추가 연관을 잃지 않고 채널 역할을 보관한다.
         * @param channel mapped channel index / 매핑한 채널 색인
         * @param role type of channel interpretation / 채널 해석 유형
         * @param association color association index / 색 연관 색인
         */
        private Definition(int channel, int role, int association) {
            this.channel = channel;
            this.role = role;
            this.association = association;
        }
    }
}
