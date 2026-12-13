package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJpxGeometry.Bounds;

/** Reads JPEG 2000 packet contributions and maintains code-block state through their layers. / JPEG 2000 패킷 기여분을 읽고 각 계층에 걸쳐 코드 블록 상태를 유지한다. */
final class PdfJpxPackets {
    /** Maximum number of binary coding passes signalled for one block under Part 1. / Part 1의 한 블록에서 선언하는 이진 부호화 패스 수 상한. */
    private static final int MAX_PASSES = 164;
    /** Maximum candidate code-block visits in one tile. / 한 타일에서 후보 코드 블록을 방문하는 횟수 상한. */
    private static final int MAX_VISITS = 16 * 1024 * 1024;
    /** Absolute upper bound on stored packet contributions. / 저장할 패킷 기여분 수의 절대 상한. */
    private static final int MAX_CONTRIBUTIONS = 512 * 1024;
    /** Shared body for absent packets, which declare no bytes. / 바이트를 선언하지 않은 빈 패킷의 공용 본문. */
    private static final Body EMPTY_BODY = new Body();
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
        this.options = options;
        precincts = new BandState[grid.precinctCount][];
        contributionLimit = Math.min(MAX_CONTRIBUTIONS, Runtime.getRuntime().maxMemory() / 96);
    }

    /** Reads an individual packet header and leaves the cursor byte-aligned. / 개별 패킷 머리부를 읽고 커서를 바이트 경계에 둔다.
     * @param input positioned at the packet header before its presence bit / 포함 비트 앞의 패킷 머리부 위치
     * @param precinct ordered packet precinct descriptor / 진행 순서에서 찾은 패킷 프리싱트 정보
     * @param layer current quality layer / 현재 품질 계층
     * @return pending body with lengths in code-block order / 코드 블록 순서로 길이를 담은 대기 본문
     * @throws PdfException on invalid or truncated header data / 머리부 데이터가 잘못되었거나 잘렸을 때
     */
    Body header(PdfJpxCursor input, PdfJpxProgression.Precinct precinct, int layer) throws PdfException {
        if ((options.styles[precinct.component].blockFlags & 5) != 0) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE,
                    "Unsupported PDF JPEG 2000 packet codeword segmentation");
        }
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
        for (BandState band : bands) {
            if (band != null) {
                readBand(band, bits, layer, body);
            }
        }
        bits.align();
        return body;
    }

    /** Reads the code-block contribution declarations for a single sub-band. / 한 서브밴드의 코드 블록 기여분 선언을 읽는다.
     * @param band code-block state and both tag trees / 코드 블록 상태와 두 태그 트리
     * @param bits current header reader / 현재 머리부 리더
     * @param layer packet layer / 패킷 계층
     * @param body pending codeword lengths / 대기 중인 부호어 길이
     * @throws PdfException if the header is invalid or a work limit is exceeded / 머리부 오류 또는 작업량 한도 초과 시
     */
    private void readBand(BandState band, PdfJpxPacketBits bits, int layer, Body body) throws PdfException {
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
                    int planes = band.zero.below(x, y, 256, bits);
                    if (first != layer || planes < 0) {
                        throw PdfLexer.error("Invalid PDF JPEG 2000 code block tag tree value", 0);
                    }
                    block = new Block(band.grid.block(x, y), planes);
                    band.blocks[index] = block;
                } else if (bits.bit() == 0) {
                    continue;
                }
                int passes = bits.passes();
                if (passes > MAX_PASSES - block.passes || ++contributions > contributionLimit) {
                    throw PdfLexer.limit("PDF JPEG 2000 code block contributions exceed their limit", 0);
                }
                block.lengthBits = bits.lengthBits(block.lengthBits);
                int length = bits.read(block.lengthBits + 31 - Integer.numberOfLeadingZeros(passes));
                block.passes += passes;
                block.codeword.passes += passes;
                body.add(block.codeword, length);
            }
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
        /** The arithmetic codeword continued across layers. / 계층을 넘어 이어지는 산술 부호어. */
        final Codeword codeword = new Codeword();

        /** Starts a code block at its first inclusion. / 코드 블록이 처음 포함될 때 상태를 시작한다.
         * @param bounds clipped coefficient coordinates / 잘라낸 계수 좌표
         * @param zeroPlanes leading empty planes / 첫 빈 비트 평면 수
         */
        private Block(Bounds bounds, int zeroPlanes) {
            this.bounds = bounds;
            this.zeroPlanes = zeroPlanes;
        }
    }

    /** Holds pieces of a continued arithmetic codeword without copying packet data during parsing. / 해석 중 패킷 데이터를 복사하지 않고 이어지는 산술 부호어 조각을 보관한다. */
    static final class Codeword {
        /** Number of coding passes described by this segment. / 이 세그먼트의 부호화 패스 수. */
        int passes;
        /** Total bytes in the segment. / 세그먼트의 전체 바이트 수. */
        private int length;
        /** Byte slices in contribution order. / 기여분 순서의 바이트 구간. */
        private final List<PdfJpxCursor> pieces = new ArrayList<PdfJpxCursor>();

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
