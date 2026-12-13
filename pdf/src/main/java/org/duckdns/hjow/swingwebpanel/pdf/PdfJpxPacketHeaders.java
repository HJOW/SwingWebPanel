package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Assembles JPEG 2000 packet headers relocated to PPM or PPT markers. / PPM 또는 PPT 마커로 옮긴 JPEG 2000 패킷 머리부를 조립한다. */
final class PdfJpxPacketHeaders {
    /** Absolute cap on the packed bytes buffered at once. / 한 번에 버퍼링하는 모아 둔 바이트의 절대 상한. */
    private static final int MAX_BYTES = 16 * 1024 * 1024;

    /** Prevents direct construction of the packed header helpers. / 모아 둔 머리부 도우미를 직접 생성하지 못하게 한다. */
    private PdfJpxPacketHeaders() {
    }

    /** Joins the PPM fragments and partitions them by codestream tile-part sequence. / PPM 조각을 붙이고 전체 코드스트림 타일 부분 순서로 나눈다.
     * @param stream codestream headers and tile-part order / 코드스트림 머리부 및 타일 부분 순서
     * @return packed headers indexed by part sequence, or null if PPM is absent / 타일 부분 순서대로 저장한 머리부, PPM이 없으면 null
     * @throws PdfException on duplicate markers, missing groups, or truncated packed bytes / 마커 중복·자료 누락 또는 모아 둔 바이트 잘림 시
     */
    static Packed[] main(PdfJpxCodestream stream) throws PdfException {
        Fragments fragments = new Fragments();
        if (!fragments.add(stream.mainSegments, 0xFF60)) {
            return null;
        }
        int partCount = 0;
        // PPM은 타일 번호와 무관하게 모든 타일 부분을 전체 순서로 가리킨다.
        for (PdfJpxCodestream.Tile tile : stream.tiles) {
            partCount += tile.parts.size();
        }
        Packed joined = fragments.join();
        Packed[] headers = new Packed[partCount];
        // 각 타일 부분에는 4바이트 크기와 해당 크기의 머리부가 온다.
        for (int i = 0; i < headers.length; i++) {
            int start = joined.input.position();
            long count = joined.input.u32();
            joined.checkBoundary(start, joined.input.position());
            if (count > joined.input.remaining()) {
                throw PdfLexer.error("Truncated PDF JPEG 2000 PPM packet headers", start);
            }
            headers[i] = new Packed(joined.input.take((int) count), joined.ends);
        }
        if (joined.input.remaining() != 0) {
            throw PdfLexer.error("Extra PDF JPEG 2000 PPM tile part groups", joined.input.position());
        }
        return headers;
    }

    /** Joins a tile's PPT fragments and records what earlier tile parts made available. / 타일의 PPT 조각을 붙이고 타일 각 부분까지 사용할 수 있는 위치를 기록한다.
     * @param tile tile parts in increasing tile-local order / 타일 안에서 오름차순으로 정렬한 타일 부분
     * @return packed headers for this tile, or null if PPT is absent / 이 타일에 모아 둔 머리부, PPT가 없으면 null
     * @throws PdfException on duplicate indexes or excessive packed data / 중복 색인 또는 과도한 데이터 시
     */
    static TilePacked tile(PdfJpxCodestream.Tile tile) throws PdfException {
        Fragments fragments = new Fragments();
        int[] through = new int[tile.parts.size()];
        boolean present = false;
        // 타일 부분마다 별개로 번호를 매긴 조각을 읽고 이후 사용 가능한 위치를 저장한다.
        for (int i = 0; i < through.length; i++) {
            present |= fragments.add(tile.parts.get(i).segments, 0xFF61);
            through[i] = fragments.length;
        }
        return present ? new TilePacked(fragments.join(), through) : null;
    }

    /** A packed byte range and original marker fragment boundaries. / 모아 둔 바이트 구간과 원래 마커 조각의 경계. */
    static final class Packed {
        /** Cursor over this header group. / 이 머리부 모음에 대한 커서. */
        final PdfJpxCursor input;
        /** Absolute exclusive byte offset of each original fragment. / 각 원래 조각에서 포함하지 않는 절대 끝 바이트 위치. */
        private final int[] ends;

        /** Associates a bounded header group with marker fragment boundaries. / 범위가 제한된 머리부 모음에 마커 조각 경계를 연결한다.
         * @param input bounded packed bytes / 범위가 제한된 머리부 바이트
         * @param ends absolute exclusive marker ends / 포함하지 않는 마커 끝의 절대 위치
         */
        private Packed(PdfJpxCursor input, int[] ends) {
            this.input = input;
            this.ends = ends;
        }

        /** Ensures that an individual header field did not cross a marker fragment boundary. / 머리부 필드 하나가 마커 조각 경계를 넘지 않았는지 확인한다.
         * @param start first field byte / 필드의 첫 바이트
         * @param end first byte past the field / 필드 이후의 첫 바이트
         * @throws PdfException if the field crosses a marker fragment / 필드가 마커 조각을 가로지를 때
         */
        void checkBoundary(int start, int end) throws PdfException {
            if (start == end) {
                return;
            }
            int fragment = Arrays.binarySearch(ends, start + 1);
            if (fragment < 0) {
                fragment = -fragment - 1;
            }
            if (fragment == ends.length || end > ends[fragment]) {
                throw PdfLexer.error("Split PDF JPEG 2000 packed packet header field", start);
            }
        }
    }

    /** Tile-local PPT headers and the latest byte announced before each part. / 타일 안의 PPT 머리부와 타일 부분마다 선언이 완료된 바이트 위치. */
    static final class TilePacked {
        /** Ordered header bytes, including headers announced before their tile parts. / 해당 타일 부분보다 먼저 선언한 머리부를 포함한 순서 있는 머리부 바이트. */
        final Packed bytes;
        /** Exclusive header ends available through each part's declarations. / 타일 부분마다 관련 선언을 포함해 사용할 수 있는 머리부의 끝 다음 위치. */
        final int[] through;

        /** Stores the joined headers and each tile part's availability. / 연결한 머리부와 타일 부분별 사용 가능한 위치를 저장한다.
         * @param bytes joined header fragments / 연결한 머리부 조각
         * @param through exclusive byte end per part / 부분별 바이트 끝 다음 위치
         */
        private TilePacked(Packed bytes, int[] through) {
            this.bytes = bytes;
            this.through = through;
        }
    }

    /** Collects sorted bounded byte fragments before copying them exactly once. / 범위가 제한된 바이트 조각을 순서대로 모아 한 번만 복사한다. */
    private static final class Fragments {
        /** Source byte ranges in header and marker index order. / 머리부와 마커 색인 순서대로 모은 원본 바이트 범위. */
        private final List<PdfJpxCursor> ranges = new ArrayList<PdfJpxCursor>();
        /** Total byte count to be joined. / 연결할 전체 바이트 수. */
        private int length;

        /** Adds one header's groups ordered by their unsigned marker indexes. / 한 머리부의 조각들을 부호 없는 마커 색인으로 정렬해 추가한다.
         * @param markers supplemental markers in one header / 한 머리부의 추가 마커
         * @param code PPM or PPT marker code / PPM 또는 PPT 마커 코드
         * @return whether this header contains the specified marker / 이 머리부에 지정한 마커가 있는지 여부
         * @throws PdfException on duplication, invalid data, or excessive size / 중복·잘못된 데이터 또는 과도한 크기일 때
         */
        boolean add(List<PdfJpxCodestream.Segment> markers, int code) throws PdfException {
            PdfJpxCursor[] matching = null;
            // 같은 머리부 안에서 색인 바이트를 읽어 조각의 순서를 정한다.
            for (PdfJpxCodestream.Segment marker : markers) {
                if (marker.code != code) {
                    continue;
                }
                if (matching == null) {
                    matching = new PdfJpxCursor[256];
                }
                PdfJpxCursor fields = marker.fields.copy();
                int index = fields.u8();
                if (matching[index] != null) {
                    throw PdfLexer.error("Duplicate PDF JPEG 2000 packed header index", fields.position() - 1);
                }
                int minimum = code == 0xFF60 ? 4 : 1;
                if (fields.remaining() < minimum) {
                    throw PdfLexer.error("Short PDF JPEG 2000 packed header fragment", fields.position());
                }
                matching[index] = fields;
            }
            if (matching == null) {
                return false;
            }
            long limit = Math.min(MAX_BYTES, Runtime.getRuntime().maxMemory() / 8);
            // 번호가 있는 조각만 오름차순으로 붙이고 총 바이트 수를 제한한다.
            for (PdfJpxCursor fields : matching) {
                if (fields != null) {
                    if (fields.remaining() > limit - length) {
                        throw PdfLexer.limit("PDF JPEG 2000 packed headers exceed their size limit", fields.position());
                    }
                    length += fields.remaining();
                    ranges.add(fields);
                }
            }
            return true;
        }

        /** Copies the sorted fragments and records their exclusive ends. / 정렬한 조각을 복사하고 각 조각의 끝 다음 위치를 기록한다.
         * @return joined byte range with preserved segment boundaries / 세그먼트 경계를 보존한 연결 바이트 구간
         * @throws PdfException on truncated input while copying / 복사 중 입력이 잘렸을 때
         */
        Packed join() throws PdfException {
            byte[] data = new byte[length];
            int[] ends = new int[ranges.size()];
            int at = 0;
            // 정렬한 범위를 그 크기만큼 복사하면서 원본 조각 경계를 추적한다.
            for (int i = 0; i < ends.length; i++) {
                PdfJpxCursor range = ranges.get(i);
                int count = range.remaining();
                range.transferTo(data, at, count);
                at += count;
                ends[i] = at;
            }
            return new Packed(new PdfJpxCursor(data), ends);
        }
    }
}
