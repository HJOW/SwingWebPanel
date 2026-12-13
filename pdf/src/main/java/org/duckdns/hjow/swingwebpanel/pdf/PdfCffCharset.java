package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.HashMap;
import java.util.Map;

/** Resolves CFF glyph names, CIDs and built-in byte encodings. / CFF 글리프 이름·CID·내장 바이트 인코딩을 해석한다. */
final class PdfCffCharset {
    /** Selected CFF1 font with its original indexes and offsets. / 원래 색인과 오프셋을 가진 선택 CFF1 글꼴. */
    private final PdfCffProgram font;
    /** GIDs indexed by SID or by CID, with zero meaning the reserved .notdef. / SID 또는 CID로 색인한 GID, 0은 예약 .notdef. */
    private final char[] byKey;
    /** Glyph names in GID order for name-keyed fonts. / 이름 키 글꼴의 GID 순서 글리프 이름. */
    private final String[] names;
    /** Glyph name to GID index where names are defined. / 이름이 정의된 경우 글리프 이름에서 GID로의 색인. */
    private final Map<String, Integer> byName;
    /** GIDs for one-byte codes in name-keyed fonts. / 이름 키 글꼴의 단일 바이트 코드별 GID. */
    private final int[] codes;

    /** Reads the appropriate predefined or custom charset and encoding. / 적용할 사전 정의 또는 사용자 charset 과 인코딩을 읽는다.
     * @param font bounded and parsed CFF font / 경계를 제한하고 해석한 CFF 글꼴
     * @throws PdfException when glyph keys or encoding offsets are invalid / 글리프 키 또는 인코딩 오프셋이 잘못되었을 때
     */
    PdfCffCharset(PdfCffProgram font) throws PdfException {
        this.font = font;
        int[] keys = readKeys();
        int max = 0;
        // 실제 최대 SID 또는 CID까지만 역색인 배열을 할당한다.
        for (int key : keys) {
            max = Math.max(max, key);
        }
        byKey = new char[max + 1];
        // 예약한 0번 키와 기존에 기록한 키는 다른 글리프에 다시 할당할 수 없다.
        for (int i = 1; i < keys.length; i++) {
            int key = keys[i];
            if (key == 0 || byKey[key] != 0) {
                throw PdfLexer.error("Duplicate PDF CFF glyph key", font.source.offset);
            }
            byKey[key] = (char) i;
        }
        if (font.cidKeyed) {
            names = null;
            byName = null;
            codes = null;
        } else {
            names = new String[keys.length];
            byName = new HashMap<String, Integer>();
            // 사전 정의 문자열 및 사용자 String INDEX를 같은 글리프 이름 공간으로 연결한다.
            for (int i = 0; i < keys.length; i++) {
                if (keys[i] > 64999) {
                    throw PdfLexer.error("Invalid PDF CFF string identifier", font.source.offset);
                }
                names[i] = PdfCffStandardData.name(keys[i], font.strings);
                if (!byName.containsKey(names[i])) {
                    byName.put(names[i], Integer.valueOf(i));
                }
            }
            codes = readEncoding();
        }
    }

    /** Selects a glyph by its PostScript name. / PostScript 이름으로 글리프를 선택한다.
     * @param name glyph name from the PDF character encoding / PDF 문자 인코딩의 글리프 이름
     * @return named GID or -1 when absent / 이름이 있는 GID, 없으면 -1
     */
    int named(String name) {
        Integer id = byName == null ? null : byName.get(name);
        return id == null ? -1 : id.intValue();
    }

    /** Selects a glyph for a CID or treats the CID as a GID in a non-CID CFF descendant. / CID에 해당하는 글리프를 선택하거나 일반 CFF 하위 글꼴에서 CID를 GID로 사용한다.
     * @param cid requested character identifier / 요청 문자 식별자
     * @return GID or -1 when absent / GID, 없으면 -1
     */
    int cid(int cid) {
        if (font.cidKeyed) {
            return key(cid);
        }
        return cid >= 0 && cid < font.glyphs.count() ? cid : -1;
    }

    /** Gets the font's intrinsic simple code-to-name encoding. / 글꼴의 내장 단일 코드→이름 인코딩을 얻는다.
     * @return 256-entry array with null for unmapped codes, or null for a CID font / 매핑하지 않은 코드는 null인 256개 배열, CID 글꼴이면 null
     */
    String[] encoding() {
        if (codes == null) {
            return null;
        }
        String[] encoded = new String[codes.length];
        // GID 0에 대응하는 부호는 인코딩 표에서 미정의로 유지한다.
        for (int code = 0; code < codes.length; code++) {
            if (codes[code] != 0) {
                encoded[code] = names[codes[code]];
            }
        }
        return encoded;
    }

    /** Turns a SID or CID into the glyph which owns it. / SID 또는 CID를 소유한 글리프로 바꾼다.
     * @param key candidate SID or CID / 후보 SID 또는 CID
     * @return GID or -1 when there is no matching glyph / GID, 대응 글리프가 없으면 -1
     */
    private int key(int key) {
        if (key == 0) {
            return 0;
        }
        return key > 0 && key < byKey.length && byKey[key] != 0 ? byKey[key] : -1;
    }

    /** Reads predefined keys or expands a custom charset in glyph order. / 사전 정의 키를 읽거나 사용자 charset을 글리프 순서로 확장한다.
     * @return key for each glyph ID / 글리프 ID마다의 키
     * @throws PdfException on invalid charset lengths, identifiers or ranges / 잘못된 charset 길이·식별자·범위 시
     */
    private int[] readKeys() throws PdfException {
        int[] keys = new int[font.glyphs.count()];
        if (font.charset >= 0 && font.charset <= 2) {
            if (font.cidKeyed || keys.length > PdfCffStandardData.charsetSize(font.charset)) {
                throw PdfLexer.error("Invalid predefined PDF CFF charset", font.source.offset);
            }
            // 사전 정의 순서에서 개별 글리프의 SID를 복사한다.
            for (int i = 1; i < keys.length; i++) {
                keys[i] = PdfCffStandardData.charsetKey(font.charset, i);
            }
            return keys;
        }
        PdfSfnt.Table source = font.source;
        int at = font.address(font.charset, "charset");
        int format = source.u8(at++);
        if (format > 2) {
            throw PdfLexer.error("Invalid PDF CFF charset format", source.offset + at - 1);
        }
        // Glyph ID 0의 키는 생략되며 나머지는 형식별 연속 SID·CID 범위로 들어온다.
        for (int i = 1; i < keys.length;) {
            int first = source.u16(at);
            at += 2;
            int left = 0;
            if (format == 1) {
                left = source.u8(at++);
            } else if (format == 2) {
                left = source.u16(at);
                at += 2;
            }
            if (left >= keys.length - i || first + left > 65535) {
                throw PdfLexer.error("Invalid PDF CFF charset range", source.offset + at);
            }
            // 한 범위에서 연속한 키를 순서대로 나열한다.
            for (int j = 0; j <= left; j++) {
                keys[i++] = first + j;
            }
        }
        return keys;
    }

    /** Reads a predefined or custom code-to-glyph encoding. / 사전 정의 또는 사용자 코드→글리프 인코딩을 읽는다.
     * @return glyph ID for each single-byte character code / 단일 바이트 문자 코드별 글리프 ID
     * @throws PdfException when custom encoding sizes or mappings are invalid / 사용자 인코딩 크기 또는 매핑이 잘못되었을 때
     */
    private int[] readEncoding() throws PdfException {
        int[] result = new int[256];
        if (font.encoding == 0 || font.encoding == 1) {
            // 사전 정의 인코딩은 코드에서 먼저 SID를 얻고 글꼴에 있는 글리프만 지정한다.
            for (int code = 0; code < result.length; code++) {
                int glyph = key(PdfCffStandardData.encoded(font.encoding, code));
                result[code] = Math.max(0, glyph);
            }
            return result;
        }
        PdfSfnt.Table source = font.source;
        int at = font.address(font.encoding, "Encoding");
        int flags = source.u8(at++);
        int format = flags & 127;
        if (format > 1) {
            throw PdfLexer.error("Invalid PDF CFF Encoding format", source.offset + at - 1);
        }
        int ranges = source.u8(at++);
        int glyph = 1;
        // 직접 코드는 길이 1 범위처럼 다루고 범위 형식은 연속 코드에 GID를 부여한다.
        for (int i = 0; i < ranges; i++) {
            int first = source.u8(at++);
            int left = format == 0 ? 0 : source.u8(at++);
            if (left >= font.glyphs.count() - glyph || first + left > 255) {
                throw PdfLexer.error("Invalid PDF CFF Encoding code range", source.offset + at);
            }
            // 인코딩의 기초 레코드는 GID 1부터 순서대로 적용한다.
            for (int code = first; code <= first + left; code++) {
                assign(result, code, glyph++, source.offset + at);
            }
        }
        if ((flags & 128) != 0) {
            int supplements = source.u8(at++);
            // 추가 레코드는 명시 SID를 사용해 기존 글리프에 다른 코드를 부여한다.
            for (int i = 0; i < supplements; i++) {
                int code = source.u8(at++);
                int mapped = key(source.u16(at));
                at += 2;
                if (mapped <= 0) {
                    throw PdfLexer.error("Invalid PDF CFF Encoding supplement SID", source.offset + at - 2);
                }
                assign(result, code, mapped, source.offset + at);
            }
        }
        return result;
    }

    /** Records a code assignment while rejecting conflicts. / 충돌하는 할당을 거부하며 코드 할당을 기록한다.
     * @param codes current encoding map / 현재 인코딩 매핑
     * @param code single-byte code / 단일 바이트 코드
     * @param glyph mapped glyph ID / 매핑한 글리프 ID
     * @param offset original file position / 원본 파일 위치
     * @throws PdfException when the code was already mapped to another glyph / 코드가 이미 다른 글리프로 매핑되었을 때
     */
    private static void assign(int[] codes, int code, int glyph, long offset) throws PdfException {
        if (codes[code] != 0 && codes[code] != glyph) {
            throw PdfLexer.error("Conflicting PDF CFF Encoding code", offset);
        }
        codes[code] = glyph;
    }
}
