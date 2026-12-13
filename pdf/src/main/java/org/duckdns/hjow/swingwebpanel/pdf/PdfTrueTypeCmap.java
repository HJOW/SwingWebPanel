package org.duckdns.hjow.swingwebpanel.pdf;

/** Selects TrueType glyph IDs from Unicode, Macintosh Roman and symbol cmap subtables. / Unicode·Macintosh Roman·기호 cmap 하위 표로 TrueType 글리프 ID를 선택한다. */
final class PdfTrueTypeCmap {
    /** Preferred Windows Unicode BMP mapping. / 우선 Windows Unicode BMP 매핑. */
    private final Subtable bmp;
    /** Unicode mapping capable of supplementary code points. / 보충 코드 포인트를 지원하는 Unicode 매핑. */
    private final Subtable full;
    /** Apple platform Unicode mapping, when supplied. / 제공한 경우 Apple 플랫폼 Unicode 매핑. */
    private final Subtable appleUnicode;
    /** Macintosh platform Roman byte mapping. / Macintosh 플랫폼 Roman 바이트 매핑. */
    private final Subtable mac;
    /** Windows symbol-byte mapping. / Windows 기호 바이트 매핑. */
    private final Subtable symbol;

    /** Parses the cmap encoding records and holds the preferred supported tables. / cmap 인코딩 항목을 해석하고 우선 지원 표를 보관한다.
     * @param table optional sfnt cmap table / 선택 sfnt cmap 표
     * @throws PdfException when a supported encoding lies outside the font / 지원 인코딩이 글꼴 경계 밖일 때
     */
    PdfTrueTypeCmap(PdfSfnt.Table table) throws PdfException {
        Subtable unicodeBmp = null;
        Subtable unicodeFull = null;
        Subtable unicodeApple = null;
        Subtable roman = null;
        Subtable symbolic = null;
        if (table != null) {
            int count = table.u16(2);
            if (table.u16(0) != 0 || count > 256) {
                throw PdfLexer.error("Invalid PDF TrueType cmap directory", table.offset);
            }
            table.check(4, 8 * count);
            // PDF 글꼴에 관련된 플랫폼·부호 조합을 골라 하위 표의 주소와 길이를 검증한다.
            for (int i = 0; i < count; i++) {
                int entry = 4 + i * 8;
                int platform = table.u16(entry);
                int encoding = table.u16(entry + 2);
                if (platform == 0 && encoding <= 6 || platform == 1 && encoding == 0 || platform == 3 && (encoding <= 1 || encoding == 10)) {
                    Subtable sub = Subtable.read(table, table.index(table.u32(entry + 4), entry + 4));
                    if (sub != null) {
                        if (platform == 0) {
                            if (unicodeApple == null || sub.format > unicodeApple.format) {
                                unicodeApple = sub;
                            }
                        } else if (platform == 1) {
                            roman = sub;
                        } else if (encoding == 0) {
                            symbolic = sub;
                        } else if (encoding == 1) {
                            unicodeBmp = sub;
                        } else {
                            unicodeFull = sub;
                        }
                    }
                }
            }
        }
        bmp = unicodeBmp;
        full = unicodeFull;
        appleUnicode = unicodeApple;
        mac = roman;
        symbol = symbolic;
    }

    /** Looks up a Unicode scalar in the applicable TrueType subtables. / 적용할 TrueType 하위 표에서 유니코드 스칼라를 찾는다.
     * @param code Unicode code point / 유니코드 코드 포인트
     * @return glyph ID or zero for an unsupported code / 글리프 ID, 대응하지 않는 코드면 0
     * @throws PdfException on invalid glyph mapping data / 글리프 매핑 자료 오류 시
     */
    int unicode(int code) throws PdfException {
        int id = bmp == null ? 0 : bmp.lookup(code);
        if (id == 0 && full != null) {
            id = full.lookup(code);
        }
        if (id == 0 && appleUnicode != null) {
            id = appleUnicode.lookup(code);
        }
        return id;
    }

    /** Looks up a Macintosh Roman code. / Macintosh Roman 코드를 찾는다.
     * @param code unsigned Mac character code / 부호 없는 Mac 문자 코드
     * @return glyph ID or zero for an unsupported code / 글리프 ID, 대응하지 않는 코드면 0
     * @throws PdfException on invalid glyph mapping data / 글리프 매핑 자료 오류 시
     */
    int mac(int code) throws PdfException {
        return mac == null || code < 0 ? 0 : mac.lookup(code);
    }

    /** Looks up a symbolic byte using the four allowed PDF Windows symbol pages. / PDF에서 허용하는 Windows 기호 페이지 네 곳으로 기호 바이트를 찾는다.
     * @param code unsigned input byte / 부호 없는 입력 바이트
     * @return glyph ID or zero when the symbol is absent / 글리프 ID, 기호가 없으면 0
     * @throws PdfException on invalid glyph mapping data / 글리프 매핑 자료 오류 시
     */
    int symbol(int code) throws PdfException {
        if (symbol == null) {
            return mac(code);
        }
        int id = symbol.lookup(code);
        // 0x00 페이지에 없으면 PDF에서 정의한 개인 사용 영역의 세 페이지를 확인한다.
        for (int high = 0xF000; id == 0 && high <= 0xF200; high += 0x100) {
            id = symbol.lookup(high | code);
        }
        return id;
    }

    /** One bounded supported cmap subtable with its declared format. / 선언한 형식과 경계를 제한한 cmap 하위 표 하나. */
    private static final class Subtable {
        /** Bounded subtable storage. / 경계를 제한한 하위 표 저장소. */
        private final PdfSfnt.Table data;
        /** Cmap format number. / cmap 형식 번호. */
        final int format;

        /** Records one validated range. / 검증한 구간 하나를 기록한다.
         * @param data subtable bytes / 하위 표 바이트
         * @param format numeric cmap format / 수치 cmap 형식
         */
        private Subtable(PdfSfnt.Table data, int format) {
            this.data = data;
            this.format = format;
        }

        /** Loads a supported cmap format after checking its declared length. / 선언 길이를 검증한 뒤 지원 cmap 형식을 읽는다.
         * @param source parent cmap table / 상위 cmap 표
         * @param start subtable start / 하위 표 시작
         * @return validated subtable or null for a different format / 검증한 하위 표 또는 다른 형식이면 null
         * @throws PdfException if data is truncated or inconsistent / 자료가 잘리거나 일관되지 않을 때
         */
        static Subtable read(PdfSfnt.Table source, int start) throws PdfException {
            int format = source.u16(start);
            int length;
            if (format == 0 || format == 4 || format == 6) {
                length = source.u16(start + 2);
            } else if (format == 10 || format == 12 || format == 13) {
                length = source.index(source.u32(start + 4), start + 4);
            } else {
                return null;
            }
            PdfSfnt.Table table = source.slice(start, length);
            // 형식별 고정 메타데이터와 선언한 표 구간이 실제 하위 표에 들어가는지 검증한다.
            switch (format) {
                case 0:
                    table.check(0, 262);
                    break;
                case 4:
                    int twice = table.u16(6);
                    if (twice == 0 || (twice & 1) != 0) {
                        throw PdfLexer.error("Invalid PDF TrueType cmap segments", table.offset);
                    }
                    table.check(0, 16 + 4 * twice);
                    break;
                case 6:
                    table.check(10, 2 * table.u16(8));
                    break;
                case 10:
                    table.check(20, 2 * table.index(table.u32(16), 16));
                    break;
                default:
                    table.check(16, 12 * table.index(table.u32(12), 12));
            }
            return new Subtable(table, format);
        }

        /** Maps one character using the current subtable format. / 현재 하위 표 형식으로 문자 하나를 매핑한다.
         * @param code nonnegative character code / 음이 아닌 문자 코드
         * @return mapped glyph index or zero / 매핑한 글리프 색인 또는 0
         * @throws PdfException on invalid mapping offsets / 잘못된 매핑 위치 시
         */
        int lookup(int code) throws PdfException {
            switch (format) {
                case 0:
                    return code < 256 ? data.u8(6 + code) : 0;
                case 4:
                    return code <= 0xFFFF ? segments(code) : 0;
                case 6:
                    int relative = code - data.u16(6);
                    return relative >= 0 && relative < data.u16(8) ? data.u16(10 + 2 * relative) : 0;
                case 10:
                    long delta = code - data.u32(12);
                    return delta >= 0 && delta < data.u32(16) ? data.u16(20 + (int) delta * 2) : 0;
                default:
                    return groups(code);
            }
        }

        /** Locates a BMP code in a format 4 segmented mapping. / 형식 4 구간 매핑에서 BMP 코드 위치를 구한다.
         * @param code BMP code / BMP 코드
         * @return glyph ID or zero / 글리프 ID 또는 0
         * @throws PdfException if a declared glyph-array index lies out of range / 선언한 글리프 배열 색인이 범위 밖일 때
         */
        private int segments(int code) throws PdfException {
            int count = data.u16(6) / 2;
            int low = 0;
            int high = count;
            // 첫 번째로 코드에 닿거나 코드보다 큰 끝 코드의 위치를 이진 탐색한다.
            while (low < high) {
                int mid = (low + high) / 2;
                if (data.u16(14 + 2 * mid) < code) {
                    low = mid + 1;
                } else {
                    high = mid;
                }
            }
            if (low == count) {
                return 0;
            }
            int starts = 16 + 2 * count;
            int start = data.u16(starts + 2 * low);
            if (start > code) {
                return 0;
            }
            int delta = data.s16(starts + 2 * count + 2 * low);
            int rangePosition = starts + 4 * count + 2 * low;
            int range = data.u16(rangePosition);
            if (range == 0) {
                return (code + delta) & 65535;
            }
            int glyphPosition = rangePosition + range + 2 * (code - start);
            if ((range & 1) != 0 || glyphPosition < 16 + 8 * count) {
                throw PdfLexer.error("Invalid PDF TrueType cmap glyph position", data.offset + rangePosition);
            }
            int glyph = data.u16(glyphPosition);
            return glyph == 0 ? 0 : (glyph + delta) & 65535;
        }

        /** Locates a scalar in format 12 sequential or format 13 constant groups. / 형식 12 순차 또는 형식 13 상수 그룹에서 스칼라를 찾는다.
         * @param code nonnegative Unicode value / 음이 아닌 유니코드 값
         * @return glyph ID or zero / 글리프 ID 또는 0
         * @throws PdfException on invalid glyph mapping data / 글리프 매핑 자료 오류 시
         */
        private int groups(int code) throws PdfException {
            int low = 0;
            int high = (int) data.u32(12) - 1;
            // 정렬된 구간의 시작과 끝을 대조하고 대응할 경우 첫 글리프 ID에서 계산한다.
            while (low <= high) {
                int mid = (low + high) / 2;
                int start = 16 + mid * 12;
                long first = data.u32(start);
                long last = data.u32(start + 4);
                if (first > last || last > 0x10FFFF) {
                    throw PdfLexer.error("Invalid PDF TrueType cmap group", data.offset + start);
                }
                if (code < first) {
                    high = mid - 1;
                } else if (code > last) {
                    low = mid + 1;
                } else {
                    long id = data.u32(start + 8) + (format == 12 ? code - first : 0);
                    return id <= 65535 ? (int) id : 0;
                }
            }
            return 0;
        }
    }
}
