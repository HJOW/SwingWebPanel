package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Lists the packet coordinates for one JPEG 2000 tile in its declared order. / JPEG 2000 타일 하나의 패킷 좌표를 선언된 순서로 나열한다. */
final class PdfJpxProgression {
    /** Upper bound on scheduled packets for an individual tile. / 한 타일에서 순서를 계산하는 패킷 수 상한. */
    private static final int MAX_PACKETS = 2 * 1024 * 1024;
    /** Upper bound on explicitly declared progression volumes per tile. / 타일당 명시한 진행 볼륨 수 상한. */
    private static final int MAX_VOLUMES = 1024;
    /** Upper bound on candidate visits, including those suppressed by overlapping volumes. / 볼륨의 겹침으로 건너뛰는 후보를 포함한 순회 횟수 상한. */
    private static final int MAX_VISITS = 16 * MAX_PACKETS;
    /** Tile layout with all component resolutions. / 모든 성분 해상도가 있는 타일 배치. */
    private final PdfJpxPacketGrid grid;
    /** Number of quality layers in the tile. / 타일의 품질 계층 수. */
    private final int layers;
    /** Precinct descriptors in tile-wide grid order. / 타일 전체 격자 순서대로 보관한 프리싱트 구성. */
    private final Precinct[] precincts;
    /** Ordered packets stored as tile-wide precinct index times layer count plus layer. / 타일 전체 프리싱트 색인에 계층 수를 곱하고 계층을 더한 패킷 순서. */
    private final int[] packets;
    /** Number of declared packets available at the start of each tile part. / 타일 부분마다 시작까지 선언한 패킷 수. */
    private final int[] available;
    /** Next unlisted quality layer at each tile-wide precinct index. / 타일 전체의 각 프리싱트에서 아직 기록하지 않은 다음 품질 계층. */
    private final short[] nextLayer;
    /** Precincts sorted on demand by RPCL, PCRL and CPRL. / 필요할 때 RPCL·PCRL·CPRL 순서로 정렬한 프리싱트. */
    private final Precinct[][] spatialOrders = new Precinct[3][];
    /** Number of ordered packets written. / 순서를 계산해 쓴 패킷 수. */
    private int size;
    /** Number of progression volumes already applied. / 적용한 진행 볼륨 수. */
    private int volumes;
    /** Number of candidate visits while applying progressions. / 진행 순서를 적용하며 순회한 후보 수. */
    private int visits;

    /** Generates a tile order using the default COD progression style. / COD 기본 진행 방식으로 타일의 패킷 순서를 만든다.
     * @param grid tile packet coordinates / 타일 패킷 좌표
     * @param coding COD packet progression and layer count / COD 포맷의 패킷 진행 순서와 계층 수
     * @throws PdfException if the packet count is excessive or sampling violates the progression / 패킷 수가 지나치게 많거나 샘플 간격이 진행 규칙을 위반할 때
     */
    PdfJpxProgression(PdfJpxPacketGrid grid, PdfJpxOptions.Coding coding) throws PdfException {
        this(grid, coding, 0);
        append(defaultVolume(coding));
    }

    /** Builds the progression using main and tile-part declarations when present. / 주 머리부나 타일 부분에 진행 선언이 있으면 이를 적용해 순서를 만든다.
     * @param grid tile packet coordinates / 타일 패킷 좌표
     * @param tile tile coding and parts / 타일 부호화 설정과 부분 목록
     * @param main auxiliary segments from the main header / 주 머리부 추가 세그먼트
     * @throws PdfException on invalid markers, placement, or work limits / 마커·배치 오류 또는 작업 한도 초과 시
     */
    PdfJpxProgression(PdfJpxPacketGrid grid, PdfJpxCodestream.Tile tile, List<PdfJpxCodestream.Segment> main)
            throws PdfException {
        this(grid, tile.options.coding, tile.parts.size());
        PdfJpxCursor imageOrder = progression(main);
        boolean tileOrder = progression(tile.parts.get(0).segments) != null;
        // 첫 타일 부분의 POC가 있을 때만 이 타일의 POC 계열을 사용한다.
        if (!tileOrder) {
            if (imageOrder == null) {
                append(defaultVolume(tile.options.coding));
            } else {
                apply(imageOrder);
            }
        }
        // 각 타일 부분까지 선언한 패킷 수를 기록해 앞부분이 다음 선언을 앞질러 쓰지 않도록 한다.
        for (int i = 0; i < tile.parts.size(); i++) {
            PdfJpxCursor changes = progression(tile.parts.get(i).segments);
            if (changes != null) {
                if (!tileOrder) {
                    throw PdfLexer.error("PDF JPEG 2000 tile POC must begin in its first part", changes.position());
                }
                apply(changes);
            }
            available[i] = size;
        }
    }

    /** Sets up storage and common precinct coordinates before choosing the packet order. / 패킷 순서를 선택하기 전에 저장소와 공통 프리싱트 좌표를 만든다.
     * @param grid tile packet coordinates / 타일 패킷 좌표
     * @param coding COD packet progression and layer count / COD의 패킷 진행 및 계층 수
     * @param parts number of tile-part availability boundaries to keep / 보존할 타일 부분별 사용 가능 경계 수
     * @throws PdfException when the packet count exceeds its limit / 패킷 수가 한도를 넘을 때
     */
    private PdfJpxProgression(PdfJpxPacketGrid grid, PdfJpxOptions.Coding coding, int parts) throws PdfException {
        this.grid = grid;
        layers = coding.layers;
        long count = (long) grid.precinctCount * layers;
        if (count > Math.min(MAX_PACKETS, Runtime.getRuntime().maxMemory() / 32)) {
            throw PdfLexer.limit("PDF JPEG 2000 packet count exceeds its limit", 0);
        }
        precincts = new Precinct[grid.precinctCount];
        packets = new int[(int) count];
        available = new int[parts];
        nextLayer = new short[grid.precinctCount];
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
    }

    /** Applies a decoded progression volume without duplicating packets. / 패킷을 중복하지 않고 해석한 진행 볼륨을 적용한다.
     * @param volume validated progression range and order / 검증한 진행 범위와 순서
     * @throws PdfException on incompatible sampling or excessive progression work / 샘플 간격 불일치 또는 과도한 진행 작업 시
     */
    private void append(Volume volume) throws PdfException {
        switch (volume.order) {
            case 0:
                // LRCP는 계층, 해상도 순으로 성분의 래스터 프리싱트를 순회한다.
                for (int l = 0; l < volume.layerLimit; l++) {
                    for (int r = volume.firstLevel; r < volume.levelLimit; r++) {
                        raster(l, r, volume);
                    }
                }
                break;
            case 1:
                // RLCP는 해상도를 먼저 고른 다음 계층을 순회한다.
                for (int r = volume.firstLevel; r < volume.levelLimit; r++) {
                    for (int l = 0; l < volume.layerLimit; l++) {
                        raster(l, r, volume);
                    }
                }
                break;
            default:
                spatial(volume);
                break;
        }
    }

    /** Gets the number of available packet locations in the tile. / 타일의 계산된 패킷 위치 수를 얻는다.
     * @return packet count / 패킷 수
     */
    int size() {
        return size;
    }

    /** Reports whether a default progression requires all declared packets. / 기본 진행이 선언된 모든 패킷을 요구하는지 알려준다.
     * @return true if there is no POC whose last progression volume can be incomplete / 마지막 진행 볼륨이 불완전할 수 있는 POC가 없으면 true
     */
    boolean completeRequired() {
        return volumes == 0;
    }

    /** Gets the exclusive packet index permitted by progressions declared through this tile part. / 이 타일 부분까지 선언한 진행에서 허용하는 제외 패킷 색인을 얻는다.
     * @param part part index within the tile / 타일 안의 부분 색인
     * @return number of packets declared through this part / 이 부분까지 선언한 패킷 수
     */
    int available(int part) {
        return available[part];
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
     * @param volume current progression volume / 현재 진행 볼륨
     * @throws PdfException if candidate packet visits exceed the work limit / 후보 패킷 순회가 작업량 한도를 넘을 때
     */
    private void raster(int layer, int level, Volume volume) throws PdfException {
        charge(volume.componentLimit - volume.firstComponent);
        // 지정한 해상도를 가진 성분만 선택한다.
        for (int c = volume.firstComponent; c < volume.componentLimit; c++) {
            PdfJpxPacketGrid.Component component = grid.components[c];
            if (level >= component.resolutions.length) {
                continue;
            }
            PdfJpxPacketGrid.Resolution resolution = component.resolutions[level];
            charge(resolution.precincts());
            // 성분 안에서 행 우선 프리싱트 순서를 유지한다.
            for (int i = 0; i < resolution.precincts(); i++) {
                int id = resolution.firstPrecinct + i;
                if (nextLayer[id] == layer) {
                    packets[size++] = id * layers + layer;
                    nextLayer[id]++;
                }
            }
        }
    }

    /** Visits precincts ordered by their reference-image position and any leading dimension. / 기준 이미지 위치와 우선할 차원에 따라 프리싱트를 방문한다.
     * @param volume RPCL, PCRL or CPRL progression volume / RPCL·PCRL·CPRL 진행 볼륨
     * @throws PdfException on non-power-of-two sampling where spatial progression requires dyadic grids / 공간 진행이 2의 거듭제곱 격자를 요구하는데 샘플 간격이 다를 때
     */
    private void spatial(Volume volume) throws PdfException {
        int order = volume.order;
        Precinct[] ordered = spatialOrders[order - 2];
        if (ordered == null) {
            validateSpatialSampling(order);
            ordered = precincts.clone();
            Arrays.sort(ordered, new SpatialOrder(order));
            spatialOrders[order - 2] = ordered;
        }
        charge(ordered.length);
        // 볼륨에 포함된 프리싱트에서 낮은 미방문 계층부터 방문한다.
        for (Precinct precinct : ordered) {
            if (precinct.component < volume.firstComponent || precinct.component >= volume.componentLimit
                    || precinct.level < volume.firstLevel || precinct.level >= volume.levelLimit) {
                continue;
            }
            int id = precinct.resolution.firstPrecinct + precinct.index;
            int start = id * layers;
            // 앞 볼륨에 없었던 계층을 이 볼륨의 상한까지 추가한다.
            for (int l = nextLayer[id]; l < volume.layerLimit; l++) {
                packets[size++] = start + l;
            }
            nextLayer[id] = (short) Math.max(nextLayer[id], volume.layerLimit);
        }
    }

    /** Verifies component sample periods for position-based orders. / 위치 기반 진행의 성분 샘플 주기를 검사한다.
     * @param order spatial progression code / 공간 진행 코드
     * @throws PdfException for nondyadic periods when comparing positions across components / 성분 간 위치를 비교할 때 샘플 간격이 2의 거듭제곱이 아니면 발생
     */
    private void validateSpatialSampling(int order) throws PdfException {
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
    }

    /** Counts candidate work even if a progression repeats a previously scheduled range. / 앞서 예약한 범위를 다시 순회하는 경우도 후보 작업량에 포함한다.
     * @param count candidate positions visited / 순회한 후보 위치 수
     * @throws PdfException on excessive work / 과도한 작업 시
     */
    private void charge(int count) throws PdfException {
        visits += count;
        if (visits > MAX_VISITS) {
            throw PdfLexer.limit("PDF JPEG 2000 progression exceeds its work limit", 0);
        }
    }

    /** Creates the full range when the tile declares no progression changes. / 타일에 진행 변경 선언이 없을 때 전체 범위를 만든다.
     * @param coding default header coding options / 머리부 기본 부호화 옵션
     * @return volume spanning all layers, resolutions and components / 모든 계층·해상도·성분을 포함하는 볼륨
     */
    private Volume defaultVolume(PdfJpxOptions.Coding coding) {
        return new Volume(0, grid.resolutionCount, 0, grid.components.length, layers, coding.progression);
    }

    /** Finds the one POC in a header and returns its bounded payload. / 머리부의 유일한 POC를 찾아 범위가 제한된 본문을 반환한다.
     * @param segments supplemental segments for a main or tile-part header / 주 또는 타일 부분 머리부의 추가 세그먼트
     * @return independent POC cursor, or null if there is none / 독립 POC 커서, 없으면 null
     * @throws PdfException on a duplicate POC / POC가 중복일 때
     */
    private static PdfJpxCursor progression(List<PdfJpxCodestream.Segment> segments) throws PdfException {
        PdfJpxCursor found = null;
        // 한 머리부 안의 두 번째 POC는 거부한다.
        for (PdfJpxCodestream.Segment segment : segments) {
            if (segment.code == 0xFF5F) {
                if (found != null) {
                    throw PdfLexer.error("Duplicate PDF JPEG 2000 POC marker", segment.fields.position());
                }
                found = segment.fields.copy();
            }
        }
        return found;
    }

    /** Reads and applies the progression volumes from a POC segment. / POC 세그먼트에서 진행 볼륨을 읽어 적용한다.
     * @param changes exact POC payload / 정확한 POC 본문
     * @throws PdfException if a progression range or length is invalid or work exceeds its limit / 진행 범위나 길이가 잘못되었거나 작업량을 초과할 때
     */
    private void apply(PdfJpxCursor changes) throws PdfException {
        boolean wide = grid.components.length > 256;
        int length = wide ? 9 : 7;
        if (changes.remaining() == 0 || changes.remaining() % length != 0) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 POC length", changes.position());
        }
        // 마커에 적힌 순서대로 진행 볼륨을 읽어 앞 볼륨 뒤에 붙인다.
        while (changes.remaining() != 0) {
            int start = changes.position();
            if (++volumes > MAX_VOLUMES) {
                throw PdfLexer.limit("Too many PDF JPEG 2000 progression volumes", start);
            }
            int firstLevel = changes.u8();
            int firstComponent = wide ? changes.u16() : changes.u8();
            int layerLimit = changes.u16();
            int levelLimit = changes.u8();
            int componentLimit = wide ? changes.u16() : changes.u8();
            int order = changes.u8();
            if (!wide && componentLimit == 0) {
                componentLimit = 256;
            }
            if (levelLimit <= firstLevel || levelLimit > 33 || layerLimit == 0 || componentLimit <= firstComponent
                    || componentLimit > grid.components.length || order > 4) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 POC range or progression", start);
            }
            append(new Volume(firstLevel, Math.min(levelLimit, grid.resolutionCount), firstComponent, componentLimit,
                    Math.min(layerLimit, layers), order));
        }
    }

    /** Range limits for one default or explicit progression. / 하나의 기본 또는 명시 진행 범위 한계. */
    private static final class Volume {
        /** First included resolution index. / 포함하는 첫 해상도 색인. */
        final int firstLevel;
        /** Exclusive resolution limit. / 포함하지 않는 해상도 상한. */
        final int levelLimit;
        /** First included component index. / 포함하는 첫 성분 색인. */
        final int firstComponent;
        /** Exclusive component limit. / 포함하지 않는 성분 상한. */
        final int componentLimit;
        /** Exclusive layer limit for each precinct. / 각 프리싱트에서 포함하지 않는 계층 상한. */
        final int layerLimit;
        /** Progression style code. / 진행 방식 코드. */
        final int order;

        /** Keeps the decoded progression bounds. / 해석한 진행 범위를 저장한다.
         * @param firstLevel first included resolution / 포함하는 첫 해상도
         * @param levelLimit exclusive resolution upper bound / 포함하지 않는 해상도 상한
         * @param firstComponent first included component / 포함하는 첫 성분
         * @param componentLimit exclusive component upper bound / 포함하지 않는 성분 상한
         * @param layerLimit exclusive quality layer upper bound / 포함하지 않는 품질 계층 상한
         * @param order packet progression style / 패킷 진행 방식
         */
        Volume(int firstLevel, int levelLimit, int firstComponent, int componentLimit, int layerLimit, int order) {
            this.firstLevel = firstLevel;
            this.levelLimit = levelLimit;
            this.firstComponent = firstComponent;
            this.componentLimit = componentLimit;
            this.layerLimit = layerLimit;
            this.order = order;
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
