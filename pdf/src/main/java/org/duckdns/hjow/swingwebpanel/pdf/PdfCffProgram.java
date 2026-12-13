package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.geom.AffineTransform;
import java.io.IOException;
import java.util.Arrays;

/** Parses a CFF1 font program and its per-glyph font dictionaries. / CFF1 글꼴 프로그램과 글리프별 글꼴 사전을 해석한다. */
final class PdfCffProgram {
    /** Encoded dictionary prefix for two-byte operators. / 두 바이트 연산자의 부호화 사전 접두부. */
    private static final int ESCAPE = PdfCffDict.ESCAPE;
    /** Default CFF transformation into text space. / 텍스트 공간으로의 기본 CFF 변환. */
    private static final double[] DEFAULT_MATRIX = { .001, 0, 0, .001, 0, 0 };
    /** Bounded complete program, used for glyph names and character addressing tables. / 글리프 이름과 문자 주소 표에 사용하는 전체 한도 프로그램. */
    final PdfSfnt.Table source;
    /** Selected PostScript font name. / 선택한 PostScript 글꼴 이름. */
    final String name;
    /** Whether glyph keys represent CIDs instead of SIDs. / 글리프 키가 SID 대신 CID를 나타내는지 여부. */
    final boolean cidKeyed;
    /** Charset offset or predefined identifier. / Charset 오프셋 또는 사전 정의 식별자. */
    final int charset;
    /** Encoding offset or predefined identifier. / Encoding 오프셋 또는 사전 정의 식별자. */
    final int encoding;
    /** First possible starting position after the fixed INDEX sequence. / 고정 INDEX 시퀀스 이후 가능한 첫 시작 위치. */
    final int payload;
    /** User-defined SID data. / 사용자 정의 SID 자료. */
    final PdfCffIndex strings;
    /** Global Type 2 subroutines shared by all glyphs. / 모든 글리프가 공유하는 전역 Type 2 서브루틴. */
    final PdfCffIndex global;
    /** One bounded charstring entry per glyph ID. / 글리프 ID 하나마다 경계 제한 charstring 항목 하나. */
    final PdfCffIndex glyphs;
    /** SID/CID keys and encoding for this font's glyphs. / 이 글꼴 글리프의 SID·CID 키와 인코딩. */
    final PdfCffCharset characters;
    /** Subfont state including the matrix, widths and local subroutines. / 행렬·폭·지역 서브루틴을 포함한 하위 글꼴 상태. */
    private final Private[] dictionaries;
    /** CID glyph-to-Font-DICT mapping, absent for non-CID fonts. / CID 글리프에서 Font DICT로의 매핑, CID 이외 글꼴이면 없음. */
    private final byte[] selection;

    /** Selects and parses one usable Type 2 font program from a CFF1 FontSet. / CFF1 FontSet에서 사용 가능한 Type 2 글꼴 프로그램 하나를 선택해 해석한다.
     * @param source full standalone or OpenType-wrapped CFF bytes / 독립 또는 OpenType에 포함된 전체 CFF 바이트
     * @param requested font name when supplied / 제공한 경우 글꼴 이름
     * @throws IOException when fixed indexes or the selected dictionary are invalid / 고정 색인 또는 선택 사전이 잘못되었을 때
     */
    PdfCffProgram(PdfSfnt.Table source, String requested) throws IOException {
        this.source = source;
        source.check(0, 4);
        if (source.u8(0) != 1) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF CFF major version " + source.u8(0));
        }
        int header = source.u8(2);
        int offsetSize = source.u8(3);
        if (header < 4 || offsetSize < 1 || offsetSize > 4) {
            throw PdfLexer.error("Invalid PDF CFF header", source.offset);
        }
        PdfCffIndex names = new PdfCffIndex(source, header);
        PdfCffIndex top = new PdfCffIndex(source, names.end);
        strings = new PdfCffIndex(source, top.end);
        global = new PdfCffIndex(source, strings.end);
        payload = global.end;
        if (names.count() == 0 || names.count() != top.count()) {
            throw PdfLexer.error("Invalid PDF CFF Name and Top DICT counts", source.offset);
        }
        int selected = select(names, requested);
        PdfSfnt.Table programName = names.item(selected);
        name = programName.name();
        PdfCffDict face = new PdfCffDict(top.item(selected));
        if (face.integer(ESCAPE | 6, 2) != 2 || face.args(ESCAPE | 20, 1) != null) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF CFF synthetic font or charstring type");
        }
        cidKeyed = face.args(ESCAPE | 30, 3) != null;
        charset = face.integer(15, 0);
        encoding = face.integer(16, 0);
        glyphs = new PdfCffIndex(source, address(face.integer(17, -1), "CharStrings"));
        if (glyphs.count() == 0) {
            throw PdfLexer.error("PDF CFF font contains no glyphs", source.offset);
        }
        double[] matrix = face.args(ESCAPE | 7, 6);
        if (cidKeyed) {
            PdfCffIndex fonts = new PdfCffIndex(source, address(face.integer(ESCAPE | 36, -1), "FDArray"));
            if (fonts.count() == 0 || fonts.count() > 256) {
                throw PdfLexer.error("Invalid PDF CFF FDArray size", source.offset);
            }
            dictionaries = new Private[fonts.count()];
            // 각 Font DICT에 연결한 비공개 사전과 하위 글꼴 행렬을 읽는다.
            for (int i = 0; i < dictionaries.length; i++) {
                PdfCffDict subfont = new PdfCffDict(fonts.item(i));
                dictionaries[i] = privateData(subfont, transform(matrix, subfont.args(ESCAPE | 7, 6)));
            }
            selection = selectDictionaries(face.integer(ESCAPE | 37, -1));
        } else {
            dictionaries = new Private[] { privateData(face, transform(matrix, null)) };
            selection = null;
        }
        characters = new PdfCffCharset(this);
    }

    /** Finds the requested name and tolerates a different name for a single live embedded face. / 요청 이름을 찾고 내장 글꼴이 하나면 다른 이름도 허용한다.
     * @param names Name INDEX / Name INDEX
     * @param requested optional requested PostScript name / 선택 요청 PostScript 이름
     * @return selected name and Top DICT index / 선택한 이름과 Top DICT 색인
     * @throws IOException when no usable font can be selected / 사용할 글꼴을 고를 수 없을 때
     */
    private static int select(PdfCffIndex names, String requested) throws IOException {
        int first = -1;
        int count = 0;
        // 글꼴 삭제 표시는 제외하고 요청 이름과 정확히 일치하는 항목을 찾는다.
        for (int index = 0; index < names.count(); index++) {
            PdfInput.checkInterrupted();
            PdfSfnt.Table entry = names.item(index);
            if (entry.length != 0 && entry.u8(0) != 0) {
                if (requested == null || requested.equals(entry.name())) {
                    return index;
                }
                if (count++ == 0) {
                    first = index;
                }
            }
        }
        if (count == 1) {
            return first;
        }
        throw PdfLexer.error("Unable to select a PDF CFF font from its Name INDEX", names.item(0).offset);
    }

    /** Gets a CFF payload location after excluding the four leading indexes. / 앞쪽 색인 네 개를 제외한 CFF 본문 위치를 얻는다.
     * @param candidate requested offset / 요청 오프셋
     * @param field dictionary field for errors / 오류에 사용할 사전 필드
     * @return validated offset / 검증한 오프셋
     * @throws PdfException when the offset lies outside the payload / 오프셋이 본문 범위 밖일 때
     */
    int address(int candidate, String field) throws PdfException {
        if (candidate < payload || candidate >= source.length) {
            throw PdfLexer.error("Invalid PDF CFF " + field + " offset", source.offset);
        }
        return candidate;
    }

    /** Loads one Private DICT and the local INDEX relative to that dictionary. / Private DICT 하나와 해당 사전 상대 위치의 지역 INDEX를 읽는다.
     * @param dict parent font or subfont dictionary / 상위 글꼴 또는 하위 글꼴 사전
     * @param matrix effective glyph-space transform / 유효 글리프 공간 변환
     * @return local font state / 지역 글꼴 상태
     * @throws IOException on malformed private data / 비공개 자료가 잘못되었을 때
     */
    private Private privateData(PdfCffDict dict, AffineTransform matrix) throws IOException {
        double[] values = dict.args(18, 2);
        if (values == null || values[0] == 0) {
            return new Private(matrix, 0, 0, 0, null);
        }
        int size = PdfCffDict.integer(values[0], source.offset);
        int start = address(PdfCffDict.integer(values[1], source.offset), "Private DICT");
        PdfCffDict privateDict = new PdfCffDict(source.slice(start, size));
        int relative = privateDict.integer(19, -1);
        PdfCffIndex locals = null;
        if (relative != -1) {
            if (relative < size) {
                throw PdfLexer.error("Invalid PDF CFF local Subrs offset", source.offset + start);
            }
            locals = new PdfCffIndex(source, source.index((long) start + relative, start));
        }
        return new Private(matrix, privateDict.number(20, 0), privateDict.number(21, 0),
                privateDict.integer(ESCAPE | 19, 0), locals);
    }

    /** Builds the transform from the top font and optional subfont matrices. / 상위 글꼴과 선택 하위 글꼴 행렬로 변환을 만든다.
     * @param top font's matrix if declared / 선언한 경우 글꼴 행렬
     * @param local subfont matrix if declared / 선언한 경우 하위 글꼴 행렬
     * @return normalized text-space transformation / 정규화한 텍스트 공간 변환
     */
    private static AffineTransform transform(double[] top, double[] local) {
        if (top == null) {
            return new AffineTransform(local == null ? DEFAULT_MATRIX : local);
        }
        AffineTransform matrix = new AffineTransform(top);
        if (local != null) {
            matrix.concatenate(new AffineTransform(local));
        }
        return matrix;
    }

    /** Reads a per-glyph or range FDSelect mapping. / 글리프별 또는 범위 FDSelect 매핑을 읽는다.
     * @param at FDSelect location relative to CFF data / CFF 자료 상대 FDSelect 위치
     * @return zero-based subfont index per glyph / 글리프마다 0 기반 하위 글꼴 색인
     * @throws PdfException when the format or glyph ranges are invalid / 형식 또는 글리프 범위가 잘못되었을 때
     */
    private byte[] selectDictionaries(int at) throws PdfException {
        address(at, "FDSelect");
        int format = source.u8(at);
        byte[] result = new byte[glyphs.count()];
        if (format == 0) {
            source.check(at + 1, result.length);
            // 형식 0에서는 글리프마다 Font DICT 색인 하나를 읽는다.
            for (int i = 0; i < result.length; i++) {
                result[i] = dictionaryIndex(at + 1 + i);
            }
        } else if (format == 3) {
            int count = source.u16(at + 1);
            source.check(at + 3, count * 3 + 2);
            if (count == 0 || count > result.length || source.u16(at + 3) != 0) {
                throw PdfLexer.error("Invalid PDF CFF FDSelect ranges", source.offset + at);
            }
            int first = 0;
            // 형식 3에서는 다음 시작 GID 또는 끝 경계가 현재 범위의 끝을 정한다.
            for (int index = 0; index < count; index++) {
                int entry = at + 3 + 3 * index;
                int limit = source.u16(entry + 3);
                if (limit <= first || limit > result.length) {
                    throw PdfLexer.error("Invalid PDF CFF FDSelect range end", source.offset + entry);
                }
                Arrays.fill(result, first, limit, dictionaryIndex(entry + 2));
                first = limit;
            }
            if (first != result.length) {
                throw PdfLexer.error("Invalid PDF CFF FDSelect sentinel", source.offset + at);
            }
        } else {
            throw PdfLexer.error("Unsupported PDF CFF FDSelect format", source.offset + at);
        }
        return result;
    }

    /** Checks a subfont index before storing it in the lookup table. / 조회 표에 보관하기 전에 하위 글꼴 색인을 확인한다.
     * @param at index position in the CFF data / CFF 자료 안의 색인 위치
     * @return preserved unsigned index byte / 보존한 부호 없는 색인 바이트
     * @throws PdfException if the index is outside FDArray / 색인이 FDArray 범위 밖일 때
     */
    private byte dictionaryIndex(int at) throws PdfException {
        int index = source.u8(at);
        if (index >= dictionaries.length) {
            throw PdfLexer.error("Invalid PDF CFF Font DICT index", source.offset + at);
        }
        return (byte) index;
    }

    /** Gets local metrics and subroutines for an existing glyph. / 존재하는 글리프의 지역 메트릭과 서브루틴을 얻는다.
     * @param glyph validated glyph ID / 검증한 글리프 ID
     * @return applicable glyph dictionary / 적용할 글리프 사전
     */
    Private data(int glyph) {
        return dictionaries[selection == null ? 0 : selection[glyph] & 255];
    }

    /** Holds the Type 2 settings shared by one range of glyphs. / 글리프 범위 하나가 공유하는 Type 2 설정을 보관한다. */
    static final class Private {
        /** Concatenated font transform into normalized PDF text space. / 정규 PDF 텍스트 공간으로 연결한 글꼴 변환. */
        final AffineTransform matrix;
        /** Glyph width when the charstring omits an explicit width operand. / charstring 너비 피연산자가 생략된 경우의 기본 글리프 폭. */
        final double defaultWidth;
        /** Base added to a charstring's initial width operand. / charstring 첫 폭 피연산자에 더할 기준값. */
        final double nominalWidth;
        /** Private DICT seed for Type 2 random. / Type 2 random의 Private DICT 초기값. */
        final int randomSeed;
        /** Local Type 2 subroutines or null when not declared. / 지역 Type 2 서브루틴, 선언하지 않았으면 null. */
        final PdfCffIndex local;

        /** Binds normalized placement and local charstring data. / 정규화 배치와 지역 charstring 자료를 연결한다.
         * @param matrix glyph coordinates to normalized text transform / 글리프 좌표에서 정규 텍스트로의 변환
         * @param defaultWidth advance for glyphs without a width operand / 폭 피연산자가 없는 글리프의 전진값
         * @param nominalWidth base for explicit widths / 명시 폭의 기준값
         * @param randomSeed private dictionary random seed / 비공개 사전 무작위 초기값
         * @param local optional local subroutines / 선택 지역 서브루틴
         */
        Private(AffineTransform matrix, double defaultWidth, double nominalWidth, int randomSeed, PdfCffIndex local) {
            this.matrix = matrix;
            this.defaultWidth = defaultWidth;
            this.nominalWidth = nominalWidth;
            this.randomSeed = randomSeed;
            this.local = local;
        }
    }
}
