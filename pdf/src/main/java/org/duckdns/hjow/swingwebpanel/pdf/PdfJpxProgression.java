package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.Arrays;
import java.util.Comparator;

/** Lists the packet coordinates for one JPEG 2000 tile in its declared order. / JPEG 2000 타일 하나의 패킷 좌표를 선언된 순서로 나열한다. */
final class PdfJpxProgression {
    /** Upper bound on scheduled packets for an individual tile. / 한 타일에서 순서를 계산하는 패킷 수 상한. */
    private static final int MAX_PACKETS = 2 * 1024 * 1024;
    /** Tile layout with all component resolutions. / 모든 성분 해상도가 있는 타일 배치. */
    private final PdfJpxPacketGrid grid;
    /** Number of quality layers in the tile. / 타일의 품질 계층 수. */
    private final int layers;
    /** Precinct descriptors in tile-wide grid order. / 타일 전체 격자 순서대로 보관한 프리싱트 구성. */
    private final Precinct[] precincts;
    /** Ordered packets stored as tile-wide precinct index times layer count plus layer. / 타일 전체 프리싱트 색인에 계층 수를 곱하고 계층을 더한 패킷 순서. */
    private final int[] packets;
    /** Number of ordered packets written. / 순서를 계산해 쓴 패킷 수. */
    private int size;

    /** Generates a tile order using the default COD progression style. / COD 기본 진행 방식으로 타일의 패킷 순서를 만든다.
     * @param grid tile packet coordinates / 타일 패킷 좌표
     * @param coding COD packet progression and layer count / COD 포맷의 패킷 진행 순서와 계층 수
     * @throws PdfException if the packet count is excessive or sampling violates the progression / 패킷 수가 지나치게 많거나 샘플 간격이 진행 규칙을 위반할 때
     */
    PdfJpxProgression(PdfJpxPacketGrid grid, PdfJpxOptions.Coding coding) throws PdfException {
        this.grid = grid;
        layers = coding.layers;
        long count = (long) grid.precinctCount * layers;
        if (count > Math.min(MAX_PACKETS, Runtime.getRuntime().maxMemory() / 32)) {
            throw PdfLexer.limit("PDF JPEG 2000 packet count exceeds its limit", 0);
        }
        precincts = new Precinct[grid.precinctCount];
        packets = new int[(int) count];
        // 프리싱트마다 기준 격자에 대응하는 첫 위치와 소속을 저장한다.
        for (int c = 0; c < grid.components.length; c++) {
            PdfJpxPacketGrid.Component component = grid.components[c];
            // 해상도마다 축소 단계와 프리싱트 폭을 반영한다.
            for (int r = 0; r < component.resolutions.length; r++) {
                PdfJpxPacketGrid.Resolution resolution = component.resolutions[r];
                long dx = (long) component.sampling.horizontal << (resolution.reduction + resolution.precinctX);
                long dy = (long) component.sampling.vertical << (resolution.reduction + resolution.precinctY);
                // 격자 칸의 시작점이 타일보다 앞서면 타일 경계에서 시작한다.
                for (int i = 0; i < resolution.precincts(); i++) {
                    int x = (int) Math.max(grid.tile.left, (resolution.column + i % resolution.columns) * dx);
                    int y = (int) Math.max(grid.tile.top, (resolution.row + i / resolution.columns) * dy);
                    precincts[resolution.firstPrecinct + i] = new Precinct(c, r, i, x, y, resolution);
                }
            }
        }
        switch (coding.progression) {
            case 0:
                // LRCP는 계층, 해상도 순으로 성분의 래스터 프리싱트를 순회한다.
                for (int l = 0; l < layers; l++) {
                    for (int r = 0; r < grid.resolutionCount; r++) {
                        raster(l, r);
                    }
                }
                break;
            case 1:
                // RLCP는 해상도를 먼저 고른 다음 계층을 순회한다.
                for (int r = 0; r < grid.resolutionCount; r++) {
                    for (int l = 0; l < layers; l++) {
                        raster(l, r);
                    }
                }
                break;
            default:
                spatial(coding.progression);
                break;
        }
    }

    /** Gets the number of available packet locations in the tile. / 타일의 계산된 패킷 위치 수를 얻는다.
     * @return packet count / 패킷 수
     */
    int size() {
        return size;
    }

    /** Looks up the precinct for an ordered packet. / 순서가 정해진 패킷의 프리싱트를 찾는다.
     * @param number packet index in this tile's codestream order / 이 타일의 코드스트림 순서로 매긴 패킷 색인
     * @return packet's precinct / 패킷의 프리싱트
     */
    Precinct precinct(int number) {
        return precincts[packets[number] / layers];
    }

    /** Looks up the quality layer for an ordered packet. / 순서가 정해진 패킷의 품질 계층을 찾는다.
     * @param number packet index in this tile's codestream order / 이 타일의 코드스트림 순서로 매긴 패킷 색인
     * @return packet's layer / 패킷의 계층
     */
    int layer(int number) {
        return packets[number] % layers;
    }

    /** Visits components and their precincts for one layer and resolution. / 한 계층과 해상도에 해당하는 성분과 프리싱트를 방문한다.
     * @param layer current quality layer / 현재 품질 계층
     * @param level current resolution level / 현재 해상도 단계
     */
    private void raster(int layer, int level) {
        // 지정한 해상도를 가진 성분만 선택한다.
        for (PdfJpxPacketGrid.Component component : grid.components) {
            if (level >= component.resolutions.length) {
                continue;
            }
            PdfJpxPacketGrid.Resolution resolution = component.resolutions[level];
            // 성분 안에서 행 우선 프리싱트 순서를 유지한다.
            for (int i = 0; i < resolution.precincts(); i++) {
                packets[size++] = (resolution.firstPrecinct + i) * layers + layer;
            }
        }
    }

    /** Visits precincts ordered by their reference-image position and any leading dimension. / 기준 이미지 위치와 우선할 차원에 따라 프리싱트를 방문한다.
     * @param order RPCL, PCRL or CPRL order from COD / COD의 RPCL·PCRL·CPRL 진행 순서
     * @throws PdfException on non-power-of-two sampling where spatial progression requires dyadic grids / 공간 진행이 2의 거듭제곱 격자를 요구하는데 샘플 간격이 다를 때
     */
    private void spatial(int order) throws PdfException {
        if (order != 4) {
            // 여러 성분에 걸쳐 위치를 비교하는 RPCL·PCRL에서는 2진 샘플 격자여야 한다.
            for (PdfJpxPacketGrid.Component component : grid.components) {
                int x = component.sampling.horizontal;
                int y = component.sampling.vertical;
                if ((x & (x - 1)) != 0 || (y & (y - 1)) != 0) {
                    throw PdfLexer.error("Invalid sampling for PDF JPEG 2000 spatial progression", 0);
                }
            }
        }
        Precinct[] ordered = precincts.clone();
        Arrays.sort(ordered, new SpatialOrder(order));
        // 같은 공간 위치에 해당하는 각 프리싱트에서 낮은 계층부터 방문한다.
        for (Precinct precinct : ordered) {
            int start = (precinct.resolution.firstPrecinct + precinct.index) * layers;
            // 한 프리싱트에 속한 품질 계층을 차례대로 추가한다.
            for (int l = 0; l < layers; l++) {
                packets[size++] = start + l;
            }
        }
    }

    /** Identifies one precinct's component, resolution and raster position. / 한 프리싱트의 성분·해상도·래스터 위치를 식별한다. */
    static final class Precinct {
        /** Component index. / 성분 색인. */
        final int component;
        /** Resolution index. / 해상도 색인. */
        final int level;
        /** Raster index within the component resolution. / 성분 해상도 안의 래스터 색인. */
        final int index;
        /** First horizontal position on the tile reference grid. / 타일 기준 격자의 첫 가로 위치. */
        final int x;
        /** First vertical position on the tile reference grid. / 타일 기준 격자의 첫 세로 위치. */
        final int y;
        /** Resolution containing the precinct. / 프리싱트를 포함하는 해상도. */
        final PdfJpxPacketGrid.Resolution resolution;

        /** Records the precinct's coordinate dimensions. / 프리싱트의 각 차원 좌표를 저장한다.
         * @param component component index / 성분 색인
         * @param level resolution index / 해상도 색인
         * @param index precinct raster index / 프리싱트 래스터 색인
         * @param x horizontal spatial coordinate / 가로 공간 좌표
         * @param y vertical spatial coordinate / 세로 공간 좌표
         * @param resolution owning resolution / 이 프리싱트가 속한 해상도
         */
        private Precinct(int component, int level, int index, int x, int y, PdfJpxPacketGrid.Resolution resolution) {
            this.component = component;
            this.level = level;
            this.index = index;
            this.x = x;
            this.y = y;
            this.resolution = resolution;
        }
    }

    /** Sorts positions on the common reference grid for the three spatial progressions. / 세 공간 진행 방식에서 공통 기준 격자의 위치를 정렬한다. */
    private static final class SpatialOrder implements Comparator<Precinct> {
        /** Leading dimension or position-first progression code. / 첫 차원 또는 위치 우선 진행 코드. */
        private final int order;

        /** Selects the requested dimension priorities. / 요청한 차원의 우선순위를 고른다.
         * @param order spatial progression code / 공간 진행 코드
         */
        SpatialOrder(int order) {
            this.order = order;
        }

        /** Compares reference position and component and resolution priorities. / 기준 위치와 성분·해상도 우선순위를 비교한다.
         * @param first first precinct / 첫 프리싱트
         * @param second second precinct / 두 번째 프리싱트
         * @return negative, zero or positive according to the comparison / 비교에 따른 음수·0·양수
         */
        public int compare(Precinct first, Precinct second) {
            if (order == 2 && first.level != second.level) {
                return first.level - second.level;
            }
            if (order == 4 && first.component != second.component) {
                return first.component - second.component;
            }
            if (first.y != second.y) {
                return first.y - second.y;
            }
            if (first.x != second.x) {
                return first.x - second.x;
            }
            if (first.component != second.component) {
                return first.component - second.component;
            }
            return first.level - second.level;
        }
    }
}
