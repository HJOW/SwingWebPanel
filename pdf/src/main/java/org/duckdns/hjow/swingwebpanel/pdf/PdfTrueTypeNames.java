package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.HashMap;
import java.util.Map;

/** Looks up glyph names from a TrueType post table. / TrueType post 표에서 글리프 이름을 찾는다. */
final class PdfTrueTypeNames {
    /** Standard glyph index order from Apple's TrueType Reference Manual, 'post' format 1. / Apple TrueType 참조 매뉴얼 'post' 형식 1의 표준 글리프 색인 순서. */
    private static final String[] STANDARD = (".notdef .null nonmarkingreturn space exclam quotedbl numbersign dollar percent ampersand quotesingle parenleft"
            + " parenright asterisk plus comma hyphen period slash zero one two three four"
            + " five six seven eight nine colon semicolon less equal greater question at"
            + " A B C D E F G H I J K L M N O P Q R S T U V W X"
            + " Y Z bracketleft backslash bracketright asciicircum underscore grave a b c d"
            + " e f g h i j k l m n o p q r s t u v w x y z braceleft bar"
            + " braceright asciitilde Adieresis Aring Ccedilla Eacute Ntilde Odieresis Udieresis aacute agrave acircumflex"
            + " adieresis atilde aring ccedilla eacute egrave ecircumflex edieresis iacute igrave icircumflex idieresis"
            + " ntilde oacute ograve ocircumflex odieresis otilde uacute ugrave ucircumflex udieresis dagger degree"
            + " cent sterling section bullet paragraph germandbls registered copyright trademark acute dieresis notequal"
            + " AE Oslash infinity plusminus lessequal greaterequal yen mu partialdiff summation product pi"
            + " integral ordfeminine ordmasculine Omega ae oslash questiondown exclamdown logicalnot radical florin approxequal"
            + " Delta guillemotleft guillemotright ellipsis nonbreakingspace Agrave Atilde Otilde OE oe endash emdash"
            + " quotedblleft quotedblright quoteleft quoteright divide lozenge ydieresis Ydieresis fraction currency guilsinglleft guilsinglright"
            + " fi fl daggerdbl periodcentered quotesinglbase quotedblbase perthousand Acircumflex Ecircumflex Aacute Edieresis Egrave"
            + " Iacute Icircumflex Idieresis Igrave Oacute Ocircumflex apple Ograve Uacute Ucircumflex Ugrave dotlessi"
            + " circumflex tilde macron breve dotaccent ring cedilla hungarumlaut ogonek caron Lslash lslash"
            + " Scaron scaron Zcaron zcaron brokenbar Eth eth Yacute yacute Thorn thorn minus"
            + " multiply onesuperior twosuperior threesuperior onehalf onequarter threequarters franc Gbreve gbreve Idotaccent Scedilla"
            + " scedilla Cacute cacute Ccaron ccaron dcroat").split(" ");
    /** Bounded optional table bytes. / 경계를 제한한 선택 표 바이트. */
    private final PdfSfnt.Table table;
    /** Number of glyphs declared by maxp. / maxp에서 선언한 글리프 수. */
    private final int glyphCount;
    /** Lazy map because the PDF encoding usually resolves through cmap. / PDF 인코딩이 주로 cmap에서 해석되므로 지연 생성하는 맵. */
    private Map<String, Integer> names;

    /** Defers name decoding until cmap misses. / cmap 조회 실패까지 이름 디코딩을 미룬다.
     * @param table optional post table / 선택 post 표
     * @param glyphCount glyph count from maxp / maxp 글리프 수
     */
    PdfTrueTypeNames(PdfSfnt.Table table, int glyphCount) {
        this.table = table;
        this.glyphCount = glyphCount;
    }

    /** Gets the first matching glyph index or zero. / 첫 일치 글리프 색인 또는 0을 얻는다.
     * @param name candidate PostScript name / 후보 PostScript 이름
     * @return matching glyph index or zero / 일치하는 글리프 색인 또는 0
     * @throws PdfException when the name table is malformed / 이름 표가 잘못됐을 때
     */
    int lookup(String name) throws PdfException {
        if (table == null || name == null || ".notdef".equals(name)) {
            return 0;
        }
        if (names == null) {
            names = read();
        }
        Integer value = names.get(name);
        return value == null ? 0 : value.intValue();
    }

    /** Reads the standard order, indexed names, or signed offsets. / 표준 순서·색인 이름 또는 부호 있는 오프셋을 읽는다.
     * @return complete name map / 전체 이름 매핑
     * @throws PdfException when a supported name layout is invalid / 지원 이름 레이아웃이 잘못됐을 때
     */
    private Map<String, Integer> read() throws PdfException {
        Map<String, Integer> result = new HashMap<String, Integer>();
        table.check(0, 32);
        long format = table.u32(0);
        if (format == 0x00010000L) {
            // 형식 1은 저장된 이름 없이 색인으로 이름을 결정한다.
            for (int id = 1; id < Math.min(glyphCount, STANDARD.length); id++) {
                result.put(STANDARD[id], Integer.valueOf(id));
            }
        } else if (format == 0x00020000L || format == 0x00025000L) {
            readIndexed(format == 0x00020000L, result);
        }
        return result;
    }

    /** Reads post format 2.0 or 2.5 name indices and the format 2.0 Pascal strings. / post 형식 2.0·2.5의 이름 색인과 형식 2.0의 Pascal 문자열을 읽는다.
     * @param words true for format 2.0 unsigned words, false for 2.5 signed bytes / 형식 2.0 부호 없는 워드면 true, 2.5 부호 있는 바이트면 false
     * @param result destination name map / 대상 이름 매핑
     * @throws PdfException if indices or string data are invalid / 색인 또는 문자열 자료에 오류가 있을 때
     */
    private void readIndexed(boolean words, Map<String, Integer> result) throws PdfException {
        int count = table.u16(32);
        int width = words ? 2 : 1;
        if (count != glyphCount) {
            throw PdfLexer.error("PDF TrueType post glyph count differs from maxp", table.offset + 32);
        }
        table.check(34, count * width);
        int[] indices = new int[count];
        int max = STANDARD.length - 1;
        // 형식 2.5의 부호 있는 차이는 글리프 색인에 더한다.
        for (int id = 0; id < count; id++) {
            int position = 34 + id * width;
            int index = words ? table.u16(position) : id + (byte) table.u8(position);
            if (!words && (index < 0 || index >= STANDARD.length)) {
                throw PdfLexer.error("Invalid PDF TrueType post name offset", table.offset + position);
            }
            indices[id] = index;
            max = Math.max(max, index);
        }
        String[] custom = new String[max + 1 - STANDARD.length];
        int cursor = 34 + width * count;
        // 참조한 마지막 Pascal 문자열까지만 해석한다.
        for (int i = 0; i < custom.length; i++) {
            int length = table.u8(cursor++);
            table.check(cursor, length);
            if (length > 63) {
                throw PdfLexer.error("PDF TrueType post glyph name exceeds its length limit", table.offset + cursor);
            }
            char[] name = new char[length];
            // ASCII 바이트를 글리프 이름으로 복원한다.
            for (int j = 0; j < length; j++) {
                name[j] = (char) table.u8(cursor++);
            }
            custom[i] = new String(name);
        }
        // 여러 글리프가 이름 하나를 공유하면 첫 번째 실제 글리프를 선택한다.
        for (int id = 1; id < count; id++) {
            int index = indices[id];
            String name = index < STANDARD.length ? STANDARD[index] : custom[index - STANDARD.length];
            if (index != 0 && name.length() != 0 && !result.containsKey(name)) {
                result.put(name, Integer.valueOf(id));
            }
        }
    }
}
