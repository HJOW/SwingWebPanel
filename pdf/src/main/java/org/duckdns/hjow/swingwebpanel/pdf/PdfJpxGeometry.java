package org.duckdns.hjow.swingwebpanel.pdf;

/** Reference, tile and component sample grids declared in JPEG 2000 SIZ. / JPEG 2000 SIZ가 선언한 기준·타일·성분 샘플 격자. */
final class PdfJpxGeometry {
    /** Marker that starts the entire codestream. / 코드스트림 전체의 시작 표식. */
    private static final int SOC = 0xFF4F;
    /** Marker for reference-grid and component dimensions. / 기준 격자와 성분 치수 마커. */
    private static final int SIZ = 0xFF51;
    /** Maximum width or height of the displayed rectangle. / 표시할 사각형의 최대 너비 또는 높이. */
    private static final int MAX_SIDE = 32768;
    /** Upper limit on the number of image and component samples. / 이미지와 성분 샘플 수의 상한. */
    private static final long MAX_SAMPLES = 8L * 1024 * 1024;
    /** Upper limit on the number of image tiles. / 이미지 타일 수의 상한. */
    private static final int MAX_TILES = 16384;
    /** Upper limit on component count. / 성분 수의 상한. */
    private static final int MAX_COMPONENTS = 32;
    /** Largest supported reference coordinate before postprocessing. / 후처리 전에 지원하는 가장 큰 기준 좌표. */
    private static final int MAX_COORDINATE = 1 << 29;
    /** Part 2 and multiple component transform capabilities in Rsiz. / Rsiz의 2부 및 다성분 변환 기능 비트. */
    private static final int MCT_CAPABILITY = 0x8100;
    /** Part 2 and non-linear point transform capabilities in Rsiz. / Rsiz의 2부 및 비선형 점 변환 기능 비트. */
    private static final int NLT_CAPABILITY = 0x8200;

    /** Advertised codestream capabilities or profile. / 코드스트림이 선언한 기능 또는 프로파일. */
    final int capabilities;
    /** Exact nonnegative image region on the reference grid. / 기준 격자에서 0 이상인 정확한 이미지 구역. */
    final Bounds image;
    /** Horizontal tile grid origin, at or before the image origin. / 이미지 원점 또는 그 앞의 가로 타일 격자 원점. */
    final int tileX;
    /** Vertical tile grid origin, at or before the image origin. / 이미지 원점 또는 그 앞의 세로 타일 격자 원점. */
    final int tileY;
    /** Horizontal spacing of the tile partition. / 타일 분할의 가로 간격. */
    final int tileWidth;
    /** Vertical spacing of the tile partition. / 타일 분할의 세로 간격. */
    final int tileHeight;
    /** Number of horizontal tiles in the image grid. / 이미지 격자의 가로 타일 수. */
    final int across;
    /** Number of vertical tiles in the image grid. / 이미지 격자의 세로 타일 수. */
    final int down;
    /** Component coding information in SIZ order. / SIZ 순서의 성분 부호화 정보. */
    final Component[] components;

    /** Checks whether Rsiz advertises Part 2 multiple component transforms. / Rsiz가 2부 다성분 변환을 선언했는지 확인한다.
     * @return true when the Part 2 and multiple component bits are set / 2부와 다성분 비트가 설정되면 true
     */
    boolean hasMct() {
        return (capabilities & MCT_CAPABILITY) == MCT_CAPABILITY;
    }

    /** Checks whether Rsiz advertises Part 2 non-linear point transforms. / Rsiz가 2부 비선형 점 변환을 선언했는지 확인한다.
     * @return true when the Part 2 and non-linear bits are set / 2부와 비선형 비트가 설정되면 true
     */
    boolean hasNlt() {
        return (capabilities & NLT_CAPABILITY) == NLT_CAPABILITY;
    }

    /** Stores a validated reference grid and its sampling layout. / 검증한 기준 격자와 샘플 격자를 저장한다.
     * @param capabilities SIZ Rsiz value / SIZ Rsiz 값
     * @param image exact display extent in reference coordinates / 기준 좌표의 정확한 표시 범위
     * @param tileX horizontal tile origin / 가로 타일 원점
     * @param tileY vertical tile origin / 세로 타일 원점
     * @param tileWidth tile grid column spacing / 타일 격자의 열 간격
     * @param tileHeight tile grid row spacing / 타일 격자의 행 간격
     * @param components component layout / 성분 배치
     */
    private PdfJpxGeometry(int capabilities, Bounds image, int tileX, int tileY, int tileWidth, int tileHeight, Component[] components) {
        this.capabilities = capabilities;
        this.image = image;
        this.tileX = tileX;
        this.tileY = tileY;
        this.tileWidth = tileWidth;
        this.tileHeight = tileHeight;
        this.components = components;
        across = ceilDivide(image.right - tileX, tileWidth);
        down = ceilDivide(image.bottom - tileY, tileHeight);
    }

    /** Reads SOC and SIZ and positions the cursor at the following main-header marker. / SOC와 SIZ를 읽고 커서를 다음 주 머리부 마커에 둔다.
     * @param source codestream cursor ready to read SOC / SOC를 읽을 수 있는 코드스트림 커서
     * @param container optional enclosing image dimensions and component depths / 선택 바깥 이미지 치수와 성분 비트 수
     * @return validated image geometry / 검증한 이미지 영역
     * @throws PdfException if SIZ is invalid, too large or inconsistent with its container / SIZ 형식·크기 오류 또는 컨테이너와 충돌 시
     */
    static PdfJpxGeometry read(PdfJpxCursor source, PdfJpxContainer container) throws PdfException {
        int start = source.position();
        if (source.u16() != SOC || source.u16() != SIZ) {
            throw PdfLexer.error("Missing PDF JPEG 2000 SOC or SIZ marker", start);
        }
        PdfJpxCursor fields = source.take(source.u16() - 2);
        int capabilities = fields.u16();
        int xmax = coordinate(fields);
        int ymax = coordinate(fields);
        int xmin = coordinate(fields);
        int ymin = coordinate(fields);
        int tileWidth = coordinate(fields);
        int tileHeight = coordinate(fields);
        int tileX = coordinate(fields);
        int tileY = coordinate(fields);
        int count = fields.u16();
        Bounds image = new Bounds(xmin, ymin, xmax, ymax);
        long pixels = (long) image.width() * image.height();
        long budget = Math.min(MAX_SAMPLES, Runtime.getRuntime().maxMemory() / 12);
        if (xmax <= xmin || ymax <= ymin || tileWidth == 0 || tileHeight == 0 || tileX > xmin || tileY > ymin
                || xmin - tileX >= tileWidth || ymin - tileY >= tileHeight || count == 0 || fields.remaining() != 3 * count) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 SIZ geometry", start);
        }
        if (image.width() > MAX_SIDE || image.height() > MAX_SIDE || pixels > budget || count > MAX_COMPONENTS) {
            throw PdfLexer.limit("PDF JPEG 2000 SIZ image exceeds its sample limits", start);
        }
        boolean transformed = (capabilities & MCT_CAPABILITY) == MCT_CAPABILITY
                || (capabilities & NLT_CAPABILITY) == NLT_CAPABILITY;
        if (container.componentBits != null && (container.width != image.width() || container.height != image.height()
                || !transformed && container.componentBits.length != count)) {
            throw PdfLexer.error("PDF JPEG 2000 SIZ disagrees with its image header", start);
        }
        Component[] components = new Component[count];
        long total = 0;
        // 각 성분의 서브샘플링 구역을 따로 계산하고 합계를 메모리 할당 전에 검사한다.
        for (int i = 0; i < count; i++) {
            int depth = fields.u8();
            int sx = fields.u8();
            int sy = fields.u8();
            if ((depth & 127) >= 38 || sx == 0 || sy == 0) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 SIZ component", fields.position() - 3);
            }
            if (!transformed && container.componentBits != null && container.componentBits[i] != depth) {
                throw PdfLexer.error("PDF JPEG 2000 SIZ component depth disagrees with its image header", fields.position() - 3);
            }
            Component component = new Component((depth & 127) + 1, (depth & 128) != 0, sx, sy);
            Bounds samples = component.bounds(image);
            total += (long) samples.width() * samples.height();
            if (total > budget) {
                throw PdfLexer.limit("PDF JPEG 2000 component samples exceed their memory budget", start);
            }
            components[i] = component;
        }
        PdfJpxGeometry result = new PdfJpxGeometry(capabilities, image, tileX, tileY, tileWidth, tileHeight, components);
        if ((long) result.across * result.down > MAX_TILES) {
            throw PdfLexer.limit("PDF JPEG 2000 tile grid exceeds its limit", start);
        }
        return result;
    }

    /** Intersects a tile cell with the image on the reference grid. / 기준 격자에서 타일 칸과 이미지의 교차 범위를 얻는다.
     * @param index row-major tile number / 행 우선 타일 번호
     * @return visible portion of the requested tile / 요청한 타일의 표시 범위
     * @throws PdfException if the tile number is out of bounds / 타일 번호가 범위를 벗어날 때
     */
    Bounds tile(int index) throws PdfException {
        if (index < 0 || index >= across * down) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 tile index", 0);
        }
        int left = tileX + (index % across) * tileWidth;
        int top = tileY + (index / across) * tileHeight;
        return new Bounds(Math.max(image.left, left), Math.max(image.top, top), Math.min(image.right, left + tileWidth),
                Math.min(image.bottom, top + tileHeight));
    }

    /** Reads a positive or zero reference coordinate before using integer geometry. / 정수 영역 계산에 쓰기 전에 0 이상인 기준 좌표를 읽는다.
     * @param fields bounded SIZ fields / 구간을 제한한 SIZ 필드
     * @return coordinate as a bounded integer / 크기를 제한한 정수 좌표
     * @throws PdfException on truncation or an excessive coordinate / 잘림 또는 좌표 한도 초과 시
     */
    private static int coordinate(PdfJpxCursor fields) throws PdfException {
        long value = fields.u32();
        if (value > MAX_COORDINATE) {
            throw PdfLexer.limit("PDF JPEG 2000 reference coordinate exceeds its limit", fields.position() - 4);
        }
        return (int) value;
    }

    /** Divides a nonnegative reference coordinate and rounds up to its sample boundary. / 0 이상의 기준 좌표를 나눈 뒤 샘플 경계로 올림한다.
     * @param value nonnegative coordinate / 0 이상인 좌표
     * @param step positive grid spacing / 양의 격자 간격
     * @return smallest grid index at or after the coordinate / 좌표와 같거나 뒤에 있는 가장 작은 격자 색인
     */
    private static int ceilDivide(int value, int step) {
        return (value + step - 1) / step;
    }

    /** An integer rectangle whose right and bottom edges are exclusive. / 오른쪽과 아래쪽 경계를 제외하는 정수 사각형. */
    static final class Bounds {
        /** First horizontal coordinate. / 첫 가로 좌표. */
        final int left;
        /** First vertical coordinate. / 첫 세로 좌표. */
        final int top;
        /** Exclusive horizontal bound. / 포함하지 않는 가로 경계. */
        final int right;
        /** Exclusive vertical bound. / 포함하지 않는 세로 경계. */
        final int bottom;

        /** Records reference or sample grid coordinates. / 기준 격자 또는 샘플 격자 좌표를 보관한다.
         * @param left first x coordinate / 첫 x 좌표
         * @param top first y coordinate / 첫 y 좌표
         * @param right exclusive x boundary / 포함하지 않는 x 경계
         * @param bottom exclusive y boundary / 포함하지 않는 y 경계
         */
        Bounds(int left, int top, int right, int bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        /** Gets the horizontal span. / 가로 길이를 얻는다.
         * @return coordinate width / 좌표 너비
         */
        int width() {
            return right - left;
        }

        /** Gets the vertical span. / 세로 길이를 얻는다.
         * @return coordinate height / 좌표 높이
         */
        int height() {
            return bottom - top;
        }
    }

    /** Sample precision and spacing for a JPEG 2000 image component. / JPEG 2000 이미지 성분의 샘플 정밀도와 간격. */
    static final class Component {
        /** Source bit depth. / 원본 비트 깊이. */
        final int precision;
        /** True for signed coded samples. / 부호 있는 샘플이면 true. */
        final boolean signed;
        /** Horizontal sampling period on the reference grid. / 기준 격자의 가로 샘플링 주기. */
        final int horizontal;
        /** Vertical sampling period on the reference grid. / 기준 격자의 세로 샘플링 주기. */
        final int vertical;

        /** Records SIZ sample precision and periods. / SIZ 샘플 정밀도와 주기를 보관한다.
         * @param precision number of bits per sample / 샘플당 비트 수
         * @param signed whether source coding is signed / 원본 부호가 있는지 여부
         * @param horizontal horizontal sampling period / 가로 샘플링 주기
         * @param vertical vertical sampling period / 세로 샘플링 주기
         */
        Component(int precision, boolean signed, int horizontal, int vertical) {
            this.precision = precision;
            this.signed = signed;
            this.horizontal = horizontal;
            this.vertical = vertical;
        }

        /** Returns the least sample in the component domain. / 성분 정의역의 최소 샘플을 반환한다.
         * @return representable minimum / 표현 가능한 최솟값
         */
        long minimum() {
            return signed ? -(1L << (precision - 1)) : 0;
        }

        /** Returns the greatest sample in the component domain. / 성분 정의역의 최대 샘플을 반환한다.
         * @return representable maximum / 표현 가능한 최댓값
         */
        long maximum() {
            return (1L << (signed ? precision - 1 : precision)) - 1;
        }

        /** Converts a reference-grid rectangle into this component's sample indices. / 기준 격자의 사각형을 이 성분의 샘플 색인으로 바꾼다.
         * @param bounds reference-grid rectangle / 기준 격자 사각형
         * @return sample-grid rectangle / 샘플 격자 사각형
         */
        Bounds bounds(Bounds bounds) {
            return new Bounds(ceilDivide(bounds.left, horizontal), ceilDivide(bounds.top, vertical), ceilDivide(bounds.right, horizontal),
                    ceilDivide(bounds.bottom, vertical));
        }
    }
}
