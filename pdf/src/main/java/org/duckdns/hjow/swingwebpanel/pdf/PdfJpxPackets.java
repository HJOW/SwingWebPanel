package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJpxGeometry.Bounds;

/** Reads JPEG 2000 packet contributions and maintains code-block state through their layers. / JPEG 2000 패킷 기여분을 읽고 각 계층에 걸쳐 코드 블록 상태를 유지한다. */
final class PdfJpxPackets {
    /** Maximum number of binary coding passes signalled for one block under Part 1. / Part 1의 한 블록에서 선언하는 이진 부호화 패스 수 상한. */
    private static final int MAX_PASSES = 164;
    /** Number of initial arithmetic passes before selective bypass starts. / 선택적 산술 우회가 시작되기 전의 첫 산술 패스 수. */
    private static final int INITIAL_MQ_PASSES = 10;
    /** Maximum candidate code-block visits in one tile. / 한 타일에서 후보 코드 블록을 방문하는 횟수 상한. */
    private static final int MAX_VISITS = 16 * 1024 * 1024;
    /** Absolute upper bound on stored packet contributions. / 저장할 패킷 기여분 수의 절대 상한. */
    private static final int MAX_CONTRIBUTIONS = 512 * 1024;
    /** Shared body for absent packets, which declare no bytes. / 바이트를 선언하지 않은 빈 패킷의 공용 본문. */
    private static final Body EMPTY_BODY = new Body();
    /** Optional packet sequence marker. / 선택 패킷 순번 마커. */
    private static final int SOP = 0xFF91;
    /** Packet header end marker. / 패킷 머리부 끝 마커. */
    private static final int EPH = 0xFF92;
    /** Component and band grid for the tile whose packets are read. / 패킷을 읽는 타일의 성분 및 서브밴드 격자. */
    final PdfJpxPacketGrid grid;
    /** Codestream coding options indexed by component. / 성분별 코드스트림 부호화 설정. */
    private final PdfJpxOptions.Effective options;
    /** Sparse state for the sub-bands of each tile-wide precinct. / 타일 전체 각 프리싱트의 필요한 서브밴드 상태. */
    final BandState[][] precincts;
    /** Contribution count budget as a function of the available heap. / 사용 가능한 힙에 따른 기여분 수 한도. */
    private final long contributionLimit;
    /** Number of candidate code-blocks checked for packet inclusion. / 패킷 포함 여부를 확인한 후보 코드 블록 수. */
    private int visits;
    /** Number of code-block length fields collected. / 수집한 코드 블록 길이 필드의 수. */
    private int contributions;

    /** Allocates state for an already bounded tile packet grid. / 크기를 제한한 타일 패킷 격자의 상태를 할당한다.
     * @param grid tile packet layout / 타일 패킷 배치
     * @param options effective coding settings for the tile / 타일의 최종 부호화 설정
     */
    PdfJpxPackets(PdfJpxPacketGrid grid, PdfJpxOptions.Effective options) {
        this.grid = grid;
        this.options = options;
        precincts = new BandState[grid.precinctCount][];
        contributionLimit = Math.min(MAX_CONTRIBUTIONS, Runtime.getRuntime().maxMemory() / 96);
    }

    /** Reads the complete packet data for one tile, using inline headers, PPM or PPT. / 인라인 머리부·PPM·PPT를 사용하여 타일 한 개의 전체 패킷 데이터를 읽는다.
     * @param stream image codestream / 이미지 코드스트림
     * @param tileIndex tile index in frame raster order / 프레임 래스터 순서의 타일 색인
     * @param mainHeaders assembled PPM groups, or null when they are absent / 조립한 PPM 모음, 없으면 null
     * @return tile grid and assembled codeword contributions / 타일 격자와 조립한 부호어 기여분
     * @throws PdfException on invalid coding, truncated or misordered packets / 부호화 오류 또는 패킷 잘림·순서 오류 시
     */
    static PdfJpxPackets readTile(PdfJpxCodestream stream, int tileIndex, PdfJpxPacketHeaders.Packed[] mainHeaders)
            throws PdfException {
        PdfJpxCodestream.Tile tile = stream.tiles[tileIndex];
        PdfJpxPacketGrid grid = new PdfJpxPacketGrid(stream.geometry, tileIndex, tile.options);
        PdfJpxPackets result = new PdfJpxPackets(grid, tile.options);
        PdfJpxProgression progression = new PdfJpxProgression(grid, tile, stream.mainSegments);
        PdfJpxPacketHeaders.TilePacked tileHeaders = mainHeaders == null ? PdfJpxPacketHeaders.tile(tile) : null;
        int count;
        if (tileHeaders != null) {
            count = result.readPpt(tile, progression, tileHeaders);
        } else {
            count = result.readInlineOrPpm(tile, progression, mainHeaders);
        }
        if (progression.completeRequired() && count != progression.size()) {
            throw PdfLexer.error("Missing PDF JPEG 2000 tile packets", tileIndex);
        }
        return result;
    }

    /** Reads independently bounded packet groups with inline or main-header packet headers. / 인라인 또는 주 머리부 패킷 머리부가 있는 구간별 패킷 모음을 읽는다.
     * @param tile tile parts with their encoded bytes / 인코딩 바이트를 가진 타일 부분
     * @param progression packet locations and availability / 패킷 위치와 선언 경계
     * @param mainHeaders assembled PPM groups, or null for inline / 조립한 PPM 모음, 인라인이면 null
     * @return number of packet contributions read / 읽은 패킷 기여분 수
     * @throws PdfException on missing or extra packet bytes or malformed markers / 패킷 바이트 누락·초과 또는 잘못된 마커 시
     */
    private int readInlineOrPpm(PdfJpxCodestream.Tile tile, PdfJpxProgression progression,
            PdfJpxPacketHeaders.Packed[] mainHeaders) throws PdfException {
        int number = 0;
        // 타일 부분마다 이 부분의 본문 및 머리부 구간만 사용한다.
        for (int i = 0; i < tile.parts.size(); i++) {
            PdfJpxCodestream.Part part = tile.parts.get(i);
            PdfJpxCursor data = part.packets.copy();
            PdfJpxPacketHeaders.Packed packed = mainHeaders == null ? null : mainHeaders[part.sequence];
            PdfJpxCursor cursor = packed == null ? data : packed.input.copy();
            PdfJpxPacketLengths lengths = PdfJpxPacketLengths.read(part.segments);
            // 인라인은 본문을 공유하고 PPM은 머리부 모음이 끝날 때 종료한다.
            while (cursor.remaining() != 0) {
                if (number == progression.available(i)) {
                    throw PdfLexer.error("Unexpected PDF JPEG 2000 packet before its progression", cursor.position());
                }
                int start = data.position();
                readSop(data, number);
                Body body = readHeader(cursor, progression, number, packed);
                body.consume(data);
                if (lengths != null) {
                    lengths.check(data.position() - start, start);
                }
                number++;
            }
            if (data.remaining() != 0) {
                throw PdfLexer.error("Extra PDF JPEG 2000 packet body bytes", data.position());
            }
            requirePltEnd(lengths, data.position());
        }
        return number;
    }

    /** Reads a tile whose headers may be announced in earlier PPT parts. / 패킷 머리부를 앞선 타일 부분에 PPT로 선언할 수 있는 타일을 읽는다.
     * @param tile tile parts with their encoded bytes / 인코딩 바이트를 가진 타일 부분
     * @param progression packet locations and availability / 패킷 위치와 선언 경계
     * @param packed assembled PPT bytes through all parts / 모든 타일 부분에서 조립한 PPT 바이트
     * @return number of packet contributions read / 읽은 패킷 기여분 수
     * @throws PdfException on inconsistent header availability or truncated packet data / 머리부 선언 시점 불일치 또는 패킷 데이터 잘림 시
     */
    private int readPpt(PdfJpxCodestream.Tile tile, PdfJpxProgression progression,
            PdfJpxPacketHeaders.TilePacked packed) throws PdfException {
        PdfJpxCursor headers = packed.bytes.input.copy();
        int[] following = followingSop(tile);
        Body pending = null;
        int number = 0;
        // PPT 선언 순서를 유지하며 각 타일 부분의 본문을 따로 소비한다.
        for (int i = 0; i < tile.parts.size(); i++) {
            PdfJpxCodestream.Part part = tile.parts.get(i);
            PdfJpxCursor data = part.packets.copy();
            PdfJpxPacketLengths lengths = PdfJpxPacketLengths.read(part.segments);
            // 앞 부분에서 미리 선언했어도 이 부분의 진행과 선언 범위 내에서만 읽는다.
            while (number < progression.available(i) && (pending != null || headers.position() < packed.through[i])
                    && (lengths == null || lengths.hasNext())) {
                if (lengths == null && data.remaining() == 0 && following[i] == (number & 65535)) {
                    break;
                }
                if (pending == null) {
                    int start = headers.position();
                    PdfJpxCursor bounded = headers.copy().take(packed.through[i] - start);
                    pending = readHeader(bounded, progression, number, packed.bytes);
                    headers.take(bounded.position() - start);
                }
                // 현재 부분이 끝났으면 미리 읽은 머리부를 다음 부분의 본문과 연결한다.
                if (lengths == null && data.remaining() == 0 && pending.length != 0) {
                    break;
                }
                int start = data.position();
                readSop(data, number);
                pending.consume(data);
                if (lengths != null) {
                    lengths.check(data.position() - start, start);
                }
                pending = null;
                number++;
            }
            if (data.remaining() != 0) {
                throw PdfLexer.error("Missing PDF JPEG 2000 PPT packet headers for tile part", data.position());
            }
            requirePltEnd(lengths, data.position());
        }
        if (pending != null || headers.remaining() != 0) {
            throw PdfLexer.error("Unused PDF JPEG 2000 PPT packet headers or missing packet body", headers.position());
        }
        return number;
    }

    /** Requires the packet lengths table to describe exactly the packets of this tile part. / 패킷 길이 표가 이 타일 부분의 패킷만 정확히 선언했는지 확인한다.
     * @param lengths optional PLT iterator / 선택 PLT 순회
     * @param offset byte position after the last packet / 마지막 패킷 이후의 바이트 위치
     * @throws PdfException if the PLT still declares more packets / PLT에 추가 패킷 선언이 남았을 때
     */
    private static void requirePltEnd(PdfJpxPacketLengths lengths, int offset) throws PdfException {
        if (lengths != null && lengths.hasNext()) {
            throw PdfLexer.error("Extra PDF JPEG 2000 PLT packet lengths", offset);
        }
    }

    /** Finds the sequence announced by a following part's first SOP, if any. / 다음 부분이 SOP로 알린 첫 패킷 순번을 찾는다.
     * @param tile tile with PPT-encoded packet headers / 패킷 머리부를 PPT에 저장한 타일
     * @return first SOP in the next nonempty part for each index, or negative / 각 색인 뒤의 비어 있지 않은 부분에 있는 첫 SOP, 없으면 음수
     * @throws PdfException on unexpected marker field truncation / 예상 밖 마커 필드 잘림 시
     */
    private static int[] followingSop(PdfJpxCodestream.Tile tile) throws PdfException {
        int[] result = new int[tile.parts.size()];
        int following = -1;
        // 뒤에서 앞으로 순회해 빈 타일 부분을 건너뛴 다음 SOP를 미리 구한다.
        for (int i = result.length - 1; i >= 0; i--) {
            result[i] = following;
            PdfJpxCursor data = tile.parts.get(i).packets.copy();
            if (data.remaining() != 0) {
                following = -1;
                if (data.remaining() >= 6 && data.u16() == SOP && data.u16() == 4) {
                    following = data.u16();
                }
            }
        }
        return result;
    }

    /** Reads the header and checks the required EPH location and packed source limits. / 머리부를 읽고 EPH 위치와 포장된 원본의 경계를 확인한다.
     * @param input current header source / 현재 머리부 원본
     * @param progression packet coordinate plan / 패킷 좌표 진행
     * @param number sequential packet number in the tile / 타일에서 순서를 매긴 패킷 번호
     * @param packed original packed marker boundaries or null for inline / 포장 마커의 원래 경계, 인라인이면 null
     * @return pending packet body / 대기 중인 패킷 본문
     * @throws PdfException if the header data or EPH is invalid / 머리부 데이터 또는 EPH가 잘못되었을 때
     */
    private Body readHeader(PdfJpxCursor input, PdfJpxProgression progression, int number, PdfJpxPacketHeaders.Packed packed)
            throws PdfException {
        int start = input.position();
        Body body = header(input, progression.precinct(number), progression.layer(number));
        if ((options.coding.flags & 4) != 0) {
            if (input.u16() != EPH) {
                throw PdfLexer.error("Missing PDF JPEG 2000 EPH marker", input.position() - 2);
            }
        } else if (input.remaining() >= 2 && input.peek16() == EPH) {
            throw PdfLexer.error("Unexpected PDF JPEG 2000 EPH marker", input.position());
        }
        if (packed != null) {
            packed.checkBoundary(start, input.position());
        }
        return body;
    }

    /** Reads an optional SOP when signalled by the tile coding flags. / 타일 부호화 플래그가 허용할 때 선택 SOP를 읽는다.
     * @param input tile packet body cursor / 타일 패킷 본문 커서
     * @param number tile-wide packet index / 타일 전체 패킷 색인
     * @throws PdfException if a present marker has an invalid location, length or sequence / 마커의 위치·길이·순번이 잘못되었을 때
     */
    private void readSop(PdfJpxCursor input, int number) throws PdfException {
        if (input.remaining() >= 2 && input.peek16() == SOP) {
            int start = input.position();
            input.u16();
            if ((options.coding.flags & 2) == 0 || input.u16() != 4 || input.u16() != (number & 65535)) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 SOP flags, length or sequence", start);
            }
        }
    }

    /** Reads an individual packet header and leaves the cursor byte-aligned. / 개별 패킷 머리부를 읽고 커서를 바이트 경계에 둔다.
     * @param input positioned at the packet header before its presence bit / 포함 비트 앞의 패킷 머리부 위치
     * @param precinct ordered packet precinct descriptor / 진행 순서에서 찾은 패킷 프리싱트 정보
     * @param layer current quality layer / 현재 품질 계층
     * @return pending body with lengths in code-block order / 코드 블록 순서로 길이를 담은 대기 본문
     * @throws PdfException on invalid or truncated header data / 머리부 데이터가 잘못되었거나 잘렸을 때
     */
    Body header(PdfJpxCursor input, PdfJpxProgression.Precinct precinct, int layer) throws PdfException {
        PdfJpxPacketBits bits = new PdfJpxPacketBits(input);
        if (bits.bit() == 0) {
            bits.align();
            return EMPTY_BODY;
        }
        Body body = new Body();
        PdfJpxPacketGrid.Resolution resolution = precinct.resolution;
        int id = resolution.firstPrecinct + precinct.index;
        BandState[] bands = precincts[id];
        if (bands == null) {
            bands = new BandState[resolution.bands.length];
            // 실제 패킷이 나타날 때만 이 프리싱트의 비어 있지 않은 서브밴드 상태를 만든다.
            for (int i = 0; i < bands.length; i++) {
                PdfJpxPacketGrid.Blocks grid = resolution.blocks(precinct.index, resolution.bands[i]);
                if (grid.columns != 0 && grid.rows != 0) {
                    bands[i] = new BandState(grid);
                }
            }
            precincts[id] = bands;
        }
        // 서브밴드가 선언된 순서대로 코드 블록 길이를 읽는다.
        int flags = options.styles[precinct.component].blockFlags;
        for (BandState band : bands) {
            if (band != null) {
                readBand(band, bits, layer, flags, body);
            }
        }
        bits.align();
        return body;
    }

    /** Reads the code-block contribution declarations for a single sub-band. / 한 서브밴드의 코드 블록 기여분 선언을 읽는다.
     * @param band code-block state and both tag trees / 코드 블록 상태와 두 태그 트리
     * @param bits current header reader / 현재 머리부 리더
     * @param layer packet layer / 패킷 계층
     * @param flags code-block style flags / 코드 블록 설정 플래그
     * @param body pending codeword lengths / 대기 중인 부호어 길이
     * @throws PdfException if the header is invalid or a work limit is exceeded / 머리부 오류 또는 작업량 한도 초과 시
     */
    private void readBand(BandState band, PdfJpxPacketBits bits, int layer, int flags, Body body) throws PdfException {
        if (band.blocks.length > MAX_VISITS - visits) {
            throw PdfLexer.limit("PDF JPEG 2000 code block visits exceed their work limit", 0);
        }
        visits += band.blocks.length;
        // 태그 트리의 리프를 가로 우선 순회하며 추가 코드 블록을 찾는다.
        for (int y = 0; y < band.grid.rows; y++) {
            for (int x = 0; x < band.grid.columns; x++) {
                int index = y * band.grid.columns + x;
                Block block = band.blocks[index];
                if (block == null) {
                    int first = band.inclusion.below(x, y, layer + 1, bits);
                    if (first < 0) {
                        continue;
                    }
                    int planes = band.zero.below(x, y, PdfJpxTagTree.PLANE_LIMIT, bits);
                    if (first != layer || planes < 0) {
                        throw PdfLexer.error("Invalid PDF JPEG 2000 code block tag tree value", 0);
                    }
                    block = new Block(band.grid.block(x, y), planes);
                    band.blocks[index] = block;
                } else if (bits.bit() == 0) {
                    continue;
                }
                readBlock(block, bits, flags, body);
            }
        }
    }

    /** Reads each codeword portion contributed by one included block. / 포함된 블록 하나의 부호어 조각을 각각 읽는다.
     * @param block block included by the packet / 패킷에 포함한 블록
     * @param bits current header bits / 현재 머리부 비트
     * @param flags code-block style used to delimit the codeword segments / 부호어 세그먼트 구분에 쓰는 코드 블록 설정
     * @param body packet body ranges to fill after completing the header / 머리부를 읽은 뒤 채울 패킷 본문 구간
     * @throws PdfException if a pass count, length or budget is invalid / 패스 수·길이 또는 자원 한도가 잘못되었을 때
     */
    private void readBlock(Block block, PdfJpxPacketBits bits, int flags, Body body) throws PdfException {
        int remaining = bits.passes();
        if (remaining > MAX_PASSES - block.passes) {
            throw PdfLexer.limit("PDF JPEG 2000 code block passes exceed their limit", 0);
        }
        block.lengthBits = bits.lengthBits(block.lengthBits);
        // 패킷에 여러 부호어가 들어 있으면 각 부호어에 대응하는 패스만 길이에 반영한다.
        while (remaining != 0) {
            if (++contributions > contributionLimit) {
                throw PdfLexer.limit("PDF JPEG 2000 code block contributions exceed their limit", 0);
            }
            Codeword word = block.nextCodeword(flags);
            int passes = Math.min(remaining, word.passLimit - word.passes);
            int length = bits.read(block.lengthBits + 31 - Integer.numberOfLeadingZeros(passes));
            block.passes += passes;
            word.passes += passes;
            remaining -= passes;
            body.add(word, length);
        }
    }

    /** Persists one precinct band's code blocks and tag trees. / 프리싱트의 한 서브밴드에서 코드 블록과 태그 트리를 유지한다. */
    static final class BandState {
        /** Bounds and code block dimensions of this band. / 이 서브밴드의 경계와 코드 블록 치수. */
        final PdfJpxPacketGrid.Blocks grid;
        /** Code-block data in raster order, null until first included. / 래스터 순서의 코드 블록 데이터, 처음 포함되기 전에는 null. */
        final Block[] blocks;
        /** Inclusion tag tree, with the leaf value equal to the first layer. / 리프에 처음 포함한 계층을 저장하는 포함 태그 트리. */
        private final PdfJpxTagTree inclusion;
        /** Initial zero bit-plane tag tree. / 최초 0 비트 평면 태그 트리. */
        private final PdfJpxTagTree zero;

        /** Starts the band state with two trees and sparse code blocks. / 태그 트리 두 개와 필요한 코드 블록으로 서브밴드 상태를 시작한다.
         * @param grid code-block layout for this band and precinct / 이 서브밴드와 프리싱트의 코드 블록 배치
         * @throws PdfException if tag tree dimensions exceed their limit / 태그 트리 치수가 한도를 넘을 때
         */
        private BandState(PdfJpxPacketGrid.Blocks grid) throws PdfException {
            this.grid = grid;
            inclusion = new PdfJpxTagTree(grid.columns, grid.rows);
            zero = new PdfJpxTagTree(grid.columns, grid.rows);
            blocks = new Block[grid.columns * grid.rows];
        }
    }

    /** Tracks coding passes and byte slices for one included code block. / 포함된 한 코드 블록의 부호화 패스와 바이트 구간을 추적한다. */
    static final class Block {
        /** Encoded coefficient rectangle for this code block. / 이 코드 블록의 부호화 계수 사각형. */
        final Bounds bounds;
        /** Number of leading zero bit planes. / 처음에 나타나는 0 비트 평면의 개수. */
        final int zeroPlanes;
        /** Cumulative coding pass count. / 누적 부호화 패스 수. */
        int passes;
        /** Length base used by subsequent packet headers. / 후속 패킷 머리부가 사용하는 길이 기준 비트 수. */
        int lengthBits = 3;
        /** MQ or raw codewords in coding-pass order. / 부호화 패스의 순서로 저장한 MQ 또는 원시 부호어. */
        final List<Codeword> codewords = new ArrayList<Codeword>(1);

        /** Starts a code block at its first inclusion. / 코드 블록이 처음 포함될 때 상태를 시작한다.
         * @param bounds clipped coefficient coordinates / 잘라낸 계수 좌표
         * @param zeroPlanes leading empty planes / 첫 빈 비트 평면 수
         */
        private Block(Bounds bounds, int zeroPlanes) {
            this.bounds = bounds;
            this.zeroPlanes = zeroPlanes;
        }

        /** Finds the current unfinished segment or starts a new one. / 아직 끝나지 않은 세그먼트를 찾거나 새로 시작한다.
         * @param flags block style with termination and bypass bits / 종료와 우회 비트를 가진 블록 설정
         * @return segment to receive the next coding passes / 다음 부호화 패스를 받을 세그먼트
         */
        private Codeword nextCodeword(int flags) {
            if (!codewords.isEmpty()) {
                Codeword last = codewords.get(codewords.size() - 1);
                if (last.passes < last.passLimit) {
                    return last;
                }
            }
            boolean bypass = (flags & 1) != 0;
            boolean raw = bypass && passes >= INITIAL_MQ_PASSES && passes % 3 != 0;
            int limit;
            if ((flags & 4) != 0) {
                limit = 1;
            } else if (!bypass) {
                limit = MAX_PASSES;
            } else if (passes == 0) {
                limit = INITIAL_MQ_PASSES;
            } else {
                // 우회 시작 뒤에는 유의성·크기 보정 원시 패스 두 개와 산술 정리 패스 한 개가 교대한다.
                limit = raw ? 2 : 1;
            }
            Codeword newWord = new Codeword(limit, raw);
            codewords.add(newWord);
            return newWord;
        }
    }

    /** Holds pieces of one arithmetic or raw codeword without copying packet data during parsing. / 해석 중 패킷 데이터를 복사하지 않고 산술 또는 원시 부호어 조각을 보관한다. */
    static final class Codeword {
        /** Number of coding passes described by this segment. / 이 세그먼트의 부호화 패스 수. */
        int passes;
        /** Maximum passes before the coder must start a new segment. / 부호기가 새 세그먼트를 시작하기 전의 최대 패스 수. */
        final int passLimit;
        /** True for literal bits decoded without the arithmetic model. / 산술 모델을 사용하지 않고 원시 비트를 읽으면 true. */
        final boolean raw;
        /** Total bytes in the segment. / 세그먼트의 전체 바이트 수. */
        private int length;
        /** Byte slices in contribution order. / 기여분 순서의 바이트 구간. */
        private final List<PdfJpxCursor> pieces = new ArrayList<PdfJpxCursor>(1);

        /** Creates a codeword for the selected number of passes and bit coding mode. / 지정한 패스 수와 비트 부호화 방식으로 부호어를 만든다.
         * @param passLimit maximum pass count in this segment / 이 세그먼트의 최대 패스 수
         * @param raw whether this segment uses literal bits / 이 세그먼트가 원시 비트를 사용하는지 여부
         */
        private Codeword(int passLimit, boolean raw) {
            this.passLimit = passLimit;
            this.raw = raw;
        }

        /** Appends one range of compressed bytes. / 압축 바이트 구간 하나를 추가한다.
         * @param input bounded body bytes for this codeword / 이 부호어에 할당한 본문 바이트 구간
         */
        private void add(PdfJpxCursor input) {
            pieces.add(input);
            length += input.remaining();
        }

        /** Copies the segment bytes into contiguous arithmetic decoder input. / 세그먼트 바이트를 연속된 산술 디코더 입력으로 복사한다.
         * @return complete encoded segment / 완성한 부호화 세그먼트
         * @throws PdfException on missing segment bytes / 세그먼트 바이트가 누락되었을 때
         */
        byte[] bytes() throws PdfException {
            byte[] data = new byte[length];
            int offset = 0;
            // 여러 계층에 나뉜 부호어 조각을 원래 바이트 순서로 이어 붙인다.
            for (PdfJpxCursor piece : pieces) {
                int count = piece.remaining();
                piece.copy().transferTo(data, offset, count);
                offset += count;
            }
            return data;
        }
    }

    /** Holds the ordered codeword lengths declared by a packet header. / 패킷 머리부가 선언한 부호어 길이를 순서대로 보관한다. */
    static final class Body {
        /** Pending contributions in their exact packet-body order. / 패킷 본문 순서로 저장한 대기 기여분. */
        private List<Contribution> contributions;
        /** Combined size of the declared codeword body. / 선언한 부호어 본문의 합계 크기. */
        int length;

        /** Records a codeword contribution with a checked byte length. / 길이를 검증한 부호어 기여분을 기록한다.
         * @param target codeword that receives the bytes / 바이트를 받을 부호어
         * @param count number of contributed bytes / 기여분 바이트 수
         * @throws PdfException on excessive packet body size / 패킷 본문 크기가 지나치게 클 때
         */
        private void add(Codeword target, int count) throws PdfException {
            if (count > PdfFilters.outputLimit() - length) {
                throw PdfLexer.limit("PDF JPEG 2000 packet body exceeds its byte limit", 0);
            }
            if (count != 0) {
                if (contributions == null) {
                    contributions = new ArrayList<Contribution>();
                }
                contributions.add(new Contribution(target, count));
                length += count;
            }
        }

        /** Consumes the exact packet bytes in codeword order. / 부호어 순서대로 필요한 패킷 바이트만 소비한다.
         * @param input at the beginning of the body / 본문 시작 위치
         * @throws PdfException when the packet bytes are truncated / 패킷 바이트가 잘렸을 때
         */
        void consume(PdfJpxCursor input) throws PdfException {
            if (contributions == null) {
                return;
            }
            PdfJpxCursor packet = input.take(length);
            // 선언한 길이만큼 잘라 각 부호어의 끝에 추가한다.
            for (Contribution contribution : contributions) {
                contribution.target.add(packet.take(contribution.length));
            }
        }
    }

    /** Declared byte count and destination for one codeword's packet contribution. / 패킷의 부호어 기여분 하나에 선언한 바이트 수와 대상. */
    private static final class Contribution {
        /** Target codeword. / 대상 부호어. */
        final Codeword target;
        /** Number of bytes to take from the packet body. / 패킷 본문에서 가져올 바이트 수. */
        final int length;

        /** Associates one portion of the packet body with its codeword. / 패킷 본문 한 부분을 해당 부호어와 연결한다.
         * @param target destination codeword / 대상 부호어
         * @param length declared byte count / 선언한 바이트 수
         */
        Contribution(Codeword target, int length) {
            this.target = target;
            this.length = length;
        }
    }
}
