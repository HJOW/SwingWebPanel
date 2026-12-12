package org.duckdns.hjow.swingwebpanel.pdf;

import org.duckdns.hjow.swingwebpanel.pdf.PdfJpxGeometry.Bounds;

/** Maps one JPEG 2000 tile into resolution, band, precinct and code-block coordinates. / JPEG 2000 타일 하나를 해상도·서브밴드·프리싱트·코드 블록 좌표로 나눈다. */
final class PdfJpxPacketGrid {
    /** Per-tile cap on precincts and code blocks before packet allocations. / 패킷 할당 전 타일당 프리싱트와 코드 블록의 상한. */
    private static final int MAX_GRID_ITEMS = 262144;
    /** Reference-grid tile rectangle. / 기준 격자의 타일 사각형. */
    final Bounds tile;
    /** Sample and resolution layout in component order. / 성분 순서대로 저장한 샘플과 해상도 배치. */
    final Component[] components;
    /** Number of tile precincts across all component resolutions. / 성분의 전체 해상도를 합한 타일 프리싱트 수. */
    final int precinctCount;
    /** Maximum number of resolution levels in a tile component. / 한 타일 성분의 해상도 단계 최댓값. */
    final int resolutionCount;

    /** Builds compact coordinate descriptors and checks prospective packet storage size. / 간결한 좌표 설명을 만들고 패킷 저장소의 예상 크기를 확인한다.
     * @param geometry frame sample grids / 프레임 샘플 격자
     * @param tileIndex tile in raster order / 래스터 순서의 타일
     * @param options resolved coding options / 계산한 부호화 설정
     * @throws PdfException if geometry or work requirements exceed their bounds / 영역 또는 작업량이 한도를 넘을 때
     */
    PdfJpxPacketGrid(PdfJpxGeometry geometry, int tileIndex, PdfJpxOptions.Effective options) throws PdfException {
        tile = geometry.tile(tileIndex);
        components = new Component[geometry.components.length];
        long budget = Math.min(MAX_GRID_ITEMS, Runtime.getRuntime().maxMemory() / 256);
        long precincts = 0;
        long blocks = 0;
        int levels = 0;
        // 기준 영역을 각 성분의 샘플 좌표로 바꾸고 낮은 해상도부터 분할한다.
        for (int c = 0; c < components.length; c++) {
            Component component = new Component(geometry.components[c], tile, options.styles[c].levels + 1);
            components[c] = component;
            levels = Math.max(levels, component.resolutions.length);
            // 이 성분의 해상도마다 프리싱트 시작 색인을 할당한다.
            for (int r = 0; r < component.resolutions.length; r++) {
                Resolution resolution = new Resolution(component.bounds, options.styles[c], r, (int) precincts);
                component.resolutions[r] = resolution;
                precincts += (long) resolution.columns * resolution.rows;
                // 보관할 패킷 상태와 블록을 큰 배열로 만들기 전에 전체 수를 제한한다.
                for (Band band : resolution.bands) {
                    blocks += (long) cells(band.bounds.left, band.bounds.right, resolution.blockX)
                            * cells(band.bounds.top, band.bounds.bottom, resolution.blockY);
                }
                if (precincts + blocks > budget) {
                    throw PdfLexer.limit("PDF JPEG 2000 precinct and code block count exceeds its limit", tileIndex);
                }
            }
        }
        precinctCount = (int) precincts;
        resolutionCount = levels;
    }

    /** Calculates how many aligned cells overlap a nonempty coordinate interval. / 비어 있지 않은 좌표 범위에 겹치는 정렬된 칸의 개수를 구한다.
     * @param first inclusive first coordinate / 포함하는 시작 좌표
     * @param end exclusive limit / 포함하지 않는 끝 좌표
     * @param shift cell size exponent / 칸 크기 지수
     * @return cell count / 칸 개수
     */
    private static int cells(int first, int end, int shift) {
        return first == end ? 0 : ceil(end, shift) - (first >> shift);
    }

    /** Rounds a signed coordinate up after dividing by a power of two. / 부호 있는 좌표를 2의 거듭제곱으로 나누고 올림한다.
     * @param value original coordinate with any band offset already subtracted / 서브밴드 차이를 뺀 원본 좌표
     * @param shift divisor exponent / 제수 지수
     * @return rounded coordinate / 올림한 좌표
     */
    private static int ceil(long value, int shift) {
        return (int) ((value + (1L << shift) - 1) >> shift);
    }

    /** Scales a sample rectangle with a possibly different high-pass offset per axis. / 축마다 다른 고주파 오프셋으로 샘플 사각형을 축소한다.
     * @param source component bounds / 성분 경계
     * @param shift divisor exponent / 제수 지수
     * @param x horizontal distance subtracted before dividing / 나누기 전에 빼는 가로 거리
     * @param y vertical distance subtracted before dividing / 나누기 전에 빼는 세로 거리
     * @return reduced bounds / 축소한 경계
     */
    private static Bounds reduce(Bounds source, int shift, long x, long y) {
        return new Bounds(ceil(source.left - x, shift), ceil(source.top - y, shift),
                ceil(source.right - x, shift), ceil(source.bottom - y, shift));
    }

    /** Holds one tile component's original sample bounds and reduced grids. / 타일 성분 하나의 원본 샘플 경계와 축소한 격자. */
    static final class Component {
        /** Sample periods and precision from SIZ. / SIZ의 샘플 주기와 정밀도. */
        final PdfJpxGeometry.Component sampling;
        /** Full-resolution bounds on this component's sample grid. / 이 성분의 샘플 격자에서 전체 해상도의 경계. */
        final Bounds bounds;
        /** Resolution descriptors in increasing resolution order. / 해상도 오름차순으로 저장한 해상도 구성. */
        final Resolution[] resolutions;

        /** Initializes the component coordinate system. / 성분 좌표계를 초기화한다.
         * @param sampling frame component description / 프레임 성분 설명
         * @param tile reference-grid tile bounds / 기준 격자의 타일 경계
         * @param count number of resolution levels / 해상도 단계 수
         */
        private Component(PdfJpxGeometry.Component sampling, Bounds tile, int count) {
            this.sampling = sampling;
            bounds = sampling.bounds(tile);
            resolutions = new Resolution[count];
        }
    }

    /** Describes one resolution and the precincts on its reduced sample grid. / 한 해상도와 축소 샘플 격자상의 프리싱트를 설명한다. */
    static final class Resolution {
        /** Bounds on the resolution's reduced sample grid. / 해상도의 축소 샘플 격자상 경계. */
        final Bounds bounds;
        /** Number of dyadic reductions from the full resolution. / 전체 해상도에서 2분의 1로 축소한 횟수. */
        final int reduction;
        /** Horizontal precinct size exponent at this resolution. / 이 해상도의 가로 프리싱트 크기 지수. */
        final int precinctX;
        /** Vertical precinct size exponent at this resolution. / 이 해상도의 세로 프리싱트 크기 지수. */
        final int precinctY;
        /** Horizontal block size exponent on the band grid. / 서브밴드 격자의 가로 블록 크기 지수. */
        final int blockX;
        /** Vertical block size exponent on the band grid. / 서브밴드 격자의 세로 블록 크기 지수. */
        final int blockY;
        /** Column index of the first precinct on the unclipped grid. / 자르기 전 격자에서 첫 프리싱트의 열 색인. */
        final int column;
        /** Row index of the first precinct on the unclipped grid. / 자르기 전 격자에서 첫 프리싱트의 행 색인. */
        final int row;
        /** Number of precinct columns intersecting this resolution. / 이 해상도와 겹치는 프리싱트 열 수. */
        final int columns;
        /** Number of precinct rows intersecting this resolution. / 이 해상도와 겹치는 프리싱트 행 수. */
        final int rows;
        /** First tile-wide precinct index for this resolution. / 이 해상도의 타일 전체 첫 프리싱트 색인. */
        final int firstPrecinct;
        /** LL or the three high-pass bands in packet order. / 패킷 순서의 LL 또는 고주파 서브밴드 세 개. */
        final Band[] bands;
        /** Extra sub-band reduction for resolutions above LL. / LL보다 높은 해상도에 적용하는 추가 서브밴드 축소량. */
        private final int bandShift;

        /** Calculates the resolution, precinct and band grids. / 해상도·프리싱트·서브밴드 격자를 계산한다.
         * @param component tile component bounds / 타일 성분 경계
         * @param style tile component coding style / 타일 성분 부호화 설정
         * @param level resolution index with LL at zero / LL이 0인 해상도 색인
         * @param firstPrecinct first available tile-wide precinct index / 타일 전체에서 다음으로 사용할 프리싱트 색인
         */
        private Resolution(Bounds component, PdfJpxOptions.Style style, int level, int firstPrecinct) {
            this.firstPrecinct = firstPrecinct;
            reduction = style.levels - level;
            bandShift = level == 0 ? 0 : 1;
            bounds = reduce(component, reduction, 0, 0);
            precinctX = style.precincts[level] & 15;
            precinctY = style.precincts[level] >>> 4;
            blockX = Math.min(style.logWidth, precinctX - bandShift);
            blockY = Math.min(style.logHeight, precinctY - bandShift);
            column = bounds.left >> precinctX;
            row = bounds.top >> precinctY;
            columns = cells(bounds.left, bounds.right, precinctX);
            rows = cells(bounds.top, bounds.bottom, precinctY);
            if (level == 0) {
                bands = new Band[] { new Band(0, 0, bounds) };
            } else {
                bands = new Band[3];
                long offset = 1L << reduction;
                // 고주파 축에서만 축소 전 샘플 원점을 한 위상만큼 옮긴다.
                for (int i = 0; i < bands.length; i++) {
                    int orientation = i + 1;
                    bands[i] = new Band(orientation, 3 * (level - 1) + orientation,
                            reduce(component, reduction + 1, (orientation & 1) * offset, (orientation >>> 1) * offset));
                }
            }
        }

        /** Counts all precinct packets for any one quality layer at this resolution. / 이 해상도에서 한 품질 계층의 전체 프리싱트 패킷 수를 구한다.
         * @return number of precincts in raster order / 래스터 순서의 프리싱트 수
         */
        int precincts() {
            return columns * rows;
        }

        /** Locates the band-domain code blocks within a precinct of this resolution. / 이 해상도의 프리싱트 안에서 서브밴드 영역의 코드 블록을 찾는다.
         * @param precinct zero-based raster index within this resolution / 이 해상도 안의 0부터 시작하는 래스터 색인
         * @param band one of this resolution's sub-bands / 이 해상도의 서브밴드 하나
         * @return clipped block grid, possibly empty / 잘라낸 블록 격자, 비어 있을 수 있음
         */
        Blocks blocks(int precinct, Band band) {
            int px = precinctX - bandShift;
            int py = precinctY - bandShift;
            int x = (column + precinct % columns) << px;
            int y = (row + precinct / columns) << py;
            return new Blocks(band.bounds, x, y, x + (1 << px), y + (1 << py), blockX, blockY);
        }
    }

    /** Identifies a sub-band and its coefficient rectangle. / 서브밴드와 계수 사각형을 식별한다. */
    static final class Band {
        /** LL, HL, LH or HH represented by 0, 1, 2 or 3. / LL·HL·LH·HH를 나타내는 0·1·2·3. */
        final int orientation;
        /** Index in the component's explicit quantization order. / 성분의 명시적인 양자화 순서상 색인. */
        final int stepIndex;
        /** Bounds of coefficients on the band's own coordinate grid. / 서브밴드 자체 좌표 격자의 계수 경계. */
        final Bounds bounds;

        /** Stores a sub-band's identity and coordinates. / 서브밴드의 식별 값과 좌표를 저장한다.
         * @param orientation band orientation code / 서브밴드 방향 코드
         * @param stepIndex quantization sub-band index / 양자화 서브밴드 색인
         * @param bounds band sample bounds / 서브밴드 샘플 경계
         */
        private Band(int orientation, int stepIndex, Bounds bounds) {
            this.orientation = orientation;
            this.stepIndex = stepIndex;
            this.bounds = bounds;
        }
    }

    /** An aligned code-block grid clipped to one band and precinct. / 서브밴드와 프리싱트 하나로 잘라낸 정렬된 코드 블록 격자. */
    static final class Blocks {
        /** Intersection of this precinct and the band's coefficient bounds. / 이 프리싱트와 서브밴드 계수 경계의 교차 범위. */
        final Bounds bounds;
        /** Code-block column count for tag trees. / 태그 트리용 코드 블록 열 수. */
        final int columns;
        /** Code-block row count for tag trees. / 태그 트리용 코드 블록 행 수. */
        final int rows;
        /** Horizontal exponent of aligned code-block cells. / 정렬된 코드 블록 칸의 가로 지수. */
        private final int shiftX;
        /** Vertical exponent of aligned code-block cells. / 정렬된 코드 블록 칸의 세로 지수. */
        private final int shiftY;

        /** Clips the precinct to the sub-band and counts overlapping blocks. / 프리싱트를 서브밴드로 잘라 겹치는 블록을 센다.
         * @param band sub-band bounds / 서브밴드 경계
         * @param left precinct start column / 프리싱트 시작 열
         * @param top precinct start row / 프리싱트 시작 행
         * @param right exclusive precinct end column / 포함하지 않는 프리싱트 끝 열
         * @param bottom exclusive precinct end row / 포함하지 않는 프리싱트 끝 행
         * @param shiftX horizontal block size exponent / 가로 블록 크기 지수
         * @param shiftY vertical block size exponent / 세로 블록 크기 지수
         */
        private Blocks(Bounds band, int left, int top, int right, int bottom, int shiftX, int shiftY) {
            int x0 = Math.max(band.left, left);
            int y0 = Math.max(band.top, top);
            bounds = new Bounds(x0, y0, Math.max(x0, Math.min(band.right, right)), Math.max(y0, Math.min(band.bottom, bottom)));
            columns = cells(bounds.left, bounds.right, shiftX);
            rows = cells(bounds.top, bounds.bottom, shiftY);
            this.shiftX = shiftX;
            this.shiftY = shiftY;
        }

        /** Intersects the requested code block with the precinct's band bounds. / 요청한 코드 블록을 프리싱트의 서브밴드 경계와 교차한다.
         * @param column block column relative to this precinct / 이 프리싱트 기준의 블록 열
         * @param row block row relative to this precinct / 이 프리싱트 기준의 블록 행
         * @return sample bounds for the block / 블록의 샘플 경계
         */
        Bounds block(int column, int row) {
            int x = ((bounds.left >> shiftX) + column) << shiftX;
            int y = ((bounds.top >> shiftY) + row) << shiftY;
            return new Bounds(Math.max(bounds.left, x), Math.max(bounds.top, y),
                    Math.min(bounds.right, x + (1 << shiftX)), Math.min(bounds.bottom, y + (1 << shiftY)));
        }
    }
}
