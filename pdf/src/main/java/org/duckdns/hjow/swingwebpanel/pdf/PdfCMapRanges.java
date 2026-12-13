package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/** Indexes CMap character codes and CID intervals without expanding individual characters. / 문자를 하나씩 펼치지 않고 CMap 문자 코드와 CID 구간을 색인화한다. */
final class PdfCMapRanges {
    /** Maximum interval insertions for one mapping index, including split multidimensional rows. / 다차원 줄 분할을 포함해 매핑 색인 하나에 허용하는 최대 구간 삽입 횟수. */
    private static final int MAX_INSERTIONS = 65536;
    /** Disjoint lookup intervals keyed by byte count and unsigned character code. / 바이트 수와 부호 없는 문자 코드로 정렬한 서로 겹치지 않는 조회 구간. */
    private final NavigableMap<Long, Interval> intervals = new TreeMap<Long, Interval>();
    /** Optional work allowance shared with the page's other font programs. / 쪽의 다른 글꼴 프로그램과 공유하는 선택 작업 한도. */
    private final PdfContent content;
    /** Number of inserted intervals, including mappings replaced later. / 나중에 덮어쓴 부분을 포함한 삽입 구간 수. */
    private int added;

    /** Creates an empty range index with the supplied page allowance. / 제공한 쪽 예산으로 빈 범위 색인을 만든다.
     * @param content shared page font budget, if applicable / 해당하는 경우 공유 쪽 글꼴 한도
     */
    PdfCMapRanges(PdfContent content) {
        this.content = content;
    }

    /** Represents a fixed-length rectangular range across each byte. / 각 바이트에서 고정 길이 직사각형 범위를 나타낸다. */
    static final class Box {
        /** Number of bytes in each bound. / 각 경계 코드의 바이트 수. */
        final int length;
        /** Unsigned lower bound, most significant byte first. / 상위 바이트가 앞에 오는 부호 없는 하한. */
        final long low;
        /** Unsigned upper bound, most significant byte first. / 상위 바이트가 앞에 오는 부호 없는 상한. */
        final long high;

        /** Checks that each dimension has a nonnegative range. / 각 차원의 범위 크기가 음수가 아닌지 확인한다.
         * @param length shared byte width / 공통 바이트 너비
         * @param low unsigned lower code / 부호 없는 하한 코드
         * @param high unsigned upper code / 부호 없는 상한 코드
         * @param offset source position for errors / 오류 원본 위치
         * @throws PdfException if any dimension is reversed / 하나 이상의 차원에서 순서가 반대일 때
         */
        Box(int length, long low, long high, long offset) throws PdfException {
            this.length = length;
            this.low = low;
            this.high = high;
            // 수치 전체의 순서와 별도로 각 바이트 차원의 상하한을 확인한다.
            for (int shift = 0; shift < length * 8; shift += 8) {
                if ((low >>> shift & 255) > (high >>> shift & 255)) {
                    throw PdfLexer.error("Reversed PDF CMap byte range", offset);
                }
            }
        }

        /** Tests the complete or partial character code against this rectangular range. / 전체 또는 일부 문자 코드가 이 직사각형 범위에 속하는지 확인한다.
         * @param code leading bytes accumulated so far / 지금까지 누적한 선행 바이트
         * @param count number of supplied bytes / 제공한 바이트 수
         * @return true when every supplied byte is in range / 제공한 모든 바이트가 범위 안이면 true
         */
        boolean matches(long code, int count) {
            if (count > length) {
                return false;
            }
            int unused = (length - count) * 8;
            // 주어진 접두 바이트만 같은 위치의 경계와 비교한다.
            for (int shift = 0; shift < count * 8; shift += 8) {
                long value = code >>> shift & 255;
                if (value < (low >>> (unused + shift) & 255) || value > (high >>> (unused + shift) & 255)) {
                    return false;
                }
            }
            return true;
        }

        /** Detects intersecting ranges or overlapping code prefixes. / 교차 범위 또는 겹치는 코드 접두부를 찾는다.
         * @param other other rectangular code range / 다른 직사각형 코드 범위
         * @return whether a leading sequence belongs to both boxes / 선행 수열이 두 범위 모두에 속하는지 여부
         */
        boolean overlaps(Box other) {
            int common = Math.min(length, other.length);
            // 한 차원에서라도 떨어져 있으면 두 범위의 공통 접두부는 없다.
            for (int i = 1; i <= common; i++) {
                int shift = 8 * (length - i);
                int otherShift = 8 * (other.length - i);
                if ((high >>> shift & 255) < (other.low >>> otherShift & 255)
                        || (other.high >>> otherShift & 255) < (low >>> shift & 255)) {
                    return false;
                }
            }
            return true;
        }

        /** Counts all combinations inside the rectangular bounds. / 직사각형 경계 안의 모든 조합 수를 센다.
         * @return number of codes, up to 2 to the 32nd / 최대 2의 32제곱인 코드 수
         */
        long size() {
            long size = 1;
            // 같은 바이트 위치의 범위 길이를 곱한다.
            for (int shift = 0; shift < length * 8; shift += 8) {
                size *= (high >>> shift & 255) - (low >>> shift & 255) + 1;
            }
            return size;
        }
    }

    /** One consecutive block of character codes and their CID mapping. / 연속 문자 코드와 CID 매핑의 구간 하나. */
    private static final class Interval {
        /** Last length-tagged code included in this interval. / 이 구간에 포함하는 길이 표시 코드의 마지막 값. */
        final long last;
        /** CID for the first character in this interval. / 이 구간의 첫 문자에 해당하는 CID. */
        final int firstCid;
        /** Advance in CID per successive character, zero for notdef. / 연속 문자마다의 CID 전진값, notdef이면 0. */
        final int step;

        /** Creates one interval over already validated bounds. / 검증한 경계로 구간 하나를 만든다.
         * @param last last length-tagged code / 마지막 길이 표시 코드
         * @param firstCid initial CID / 초기 CID
         * @param step whether IDs advance / ID 전진 여부
         */
        Interval(long last, int firstCid, int step) {
            this.last = last;
            this.firstCid = firstCid;
            this.step = step;
        }

        /** Gets the CID for an offset within these bounds. / 이 경계 안의 오프셋에 해당하는 CID를 얻는다.
         * @param first first length-tagged code / 첫 길이 표시 코드
         * @param key request inside the interval / 구간 안의 조회 코드
         * @return selected CID / 선택한 CID
         */
        int cid(long first, long key) {
            return firstCid + step * (int) (key - first);
        }
    }

    /** Looks up a CID from a raw code of known byte length. / 바이트 길이를 아는 원시 코드로 CID를 찾는다.
     * @param code unsigned raw code / 부호 없는 원시 코드
     * @param length source code width / 원본 코드 너비
     * @return CID or -1 where no entry matches / CID, 일치하는 항목이 없으면 -1
     */
    int lookup(long code, int length) {
        long key = ((long) length << 32) | code;
        Map.Entry<Long, Interval> entry = intervals.floorEntry(Long.valueOf(key));
        return entry == null || key > entry.getValue().last ? -1 : entry.getValue().cid(entry.getKey().longValue(), key);
    }

    /** Records one rectangle as sequential CID or constant notdef mapping. / 직사각형 범위 하나를 연속 CID 또는 상수 notdef 매핑으로 기록한다.
     * @param box rectangular source bounds / 직사각형 원본 경계
     * @param cid first output CID / 첫 출력 CID
     * @param step 1 for normal mapping or 0 for constant substitution / 일반 매핑이면 1, 상수 대체면 0
     * @param offset original operation position / 원래 연산자 위치
     * @throws PdfException if CIDs or expanded intervals exceed bounds / CID 또는 확장 구간이 한도를 넘을 때
     */
    void put(Box box, int cid, int step, long offset) throws PdfException {
        if (step != 0 && box.size() - 1 > 65535 - cid) {
            throw PdfLexer.error("PDF CMap CID range exceeds 65535", offset);
        }
        int suffix = 8;
        // 연속한 하위 차원은 펼치지 않고 하나의 수치 구간으로 묶는다.
        while (suffix < box.length * 8
                && (box.low >>> (suffix - 8) & 255) == 0 && (box.high >>> (suffix - 8) & 255) == 255) {
            suffix += 8;
        }
        rows(box, (long) box.length << 32, box.length * 8, suffix, cid, step, offset);
    }

    /** Writes consecutive rows of a rectangular mapping in unsigned code order. / 직사각형 매핑의 연속 행을 부호 없는 코드 순서대로 기록한다.
     * @param box rectangular source bounds / 직사각형 원본 경계
     * @param prefix width tag and already chosen bytes / 길이 표시와 이미 선택한 바이트
     * @param available remaining source bits / 남은 원본 비트
     * @param suffix bit width of the consecutive part / 연속 구간의 비트 너비
     * @param cid first CID for the current subrange / 현재 하위 구간의 첫 CID
     * @param step CID increment / CID 증가값
     * @param offset source operation position / 원본 연산자 위치
     * @return next CID after processing the subrange / 하위 구간을 처리한 다음 CID
     * @throws PdfException if too many rows are written / 행을 지나치게 많이 기록했을 때
     */
    private int rows(Box box, long prefix, int available, int suffix, int cid, int step, long offset) throws PdfException {
        if (available == suffix) {
            long mask = (1L << suffix) - 1;
            long first = prefix | (box.low & mask);
            long last = prefix | (box.high & mask);
            insert(first, last, cid, step, offset);
            return cid + (int) (step * (last - first + 1));
        }
        int shift = available - 8;
        long min = box.low >>> shift & 255;
        long max = box.high >>> shift & 255;
        // 연속하지 않는 앞쪽 차원을 순회하고 끝의 연속 구간만 저장한다.
        for (long value = min; value <= max; value++) {
            cid = rows(box, prefix | value << shift, shift, suffix, cid, step, offset);
        }
        return cid;
    }

    /** Replaces one numeric interval while preserving the earlier portions outside it. / 수치 구간 하나를 덮어쓰되 그 밖의 이전 부분을 유지한다.
     * @param first first tagged code / 첫 길이 표시 코드
     * @param last last tagged code / 마지막 길이 표시 코드
     * @param cid first CID / 첫 CID
     * @param step CID increment / CID 증가값
     * @param offset source position for errors / 오류 원본 위치
     * @throws PdfException if the insertion exceeds its work limit / 삽입 횟수가 작업 한도를 넘을 때
     */
    private void insert(long first, long last, int cid, int step, long offset) throws PdfException {
        if (++added > MAX_INSERTIONS) {
            throw PdfLexer.limit("PDF CMap exceeds its interval budget", offset);
        }
        if (content != null) {
            content.chargeFontInstructions(8, offset);
        }
        Long firstKey = Long.valueOf(first);
        Long lastKey = Long.valueOf(last);
        Map.Entry<Long, Interval> before = intervals.floorEntry(firstKey);
        Map.Entry<Long, Interval> after = intervals.floorEntry(lastKey);
        intervals.subMap(firstKey, true, lastKey, true).clear();
        // 이전 구간이 덮는 부분 중 새 매핑 앞뒤에 남은 조각을 보존한다.
        if (before != null && before.getKey().longValue() < first && before.getValue().last >= first) {
            Interval head = before.getValue();
            intervals.put(before.getKey(), new Interval(first - 1, head.firstCid, head.step));
        }
        if (after != null && after.getValue().last > last) {
            Interval tail = after.getValue();
            intervals.put(Long.valueOf(last + 1), new Interval(tail.last, tail.cid(after.getKey().longValue(), last + 1), tail.step));
        }
        intervals.put(firstKey, new Interval(last, cid, step));
    }
}
