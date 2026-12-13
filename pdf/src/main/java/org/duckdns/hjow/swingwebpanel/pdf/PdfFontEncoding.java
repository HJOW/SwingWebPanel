package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** Resolves single-byte PDF font codes into PostScript glyph names. / PDF 단일 바이트 글꼴 코드를 PostScript 글리프 이름으로 해석한다. */
final class PdfFontEncoding {
    /** Empty entry marker for these compact tables. / 압축 표의 빈 칸 표시. */
    private static final String UNDEFINED = "-";
    /** Non-ASCII WinAnsi codes from ISO 32000-1 Annex D.2. / ISO 32000-1 부속서 D.2의 비 ASCII WinAnsi 코드. */
    private static final String WIN_HIGH =
            "Euro bullet quotesinglbase florin quotedblbase ellipsis dagger daggerdbl circumflex perthousand Scaron guilsinglleft OE bullet Zcaron bullet "
            + "bullet quoteleft quoteright quotedblleft quotedblright bullet endash emdash tilde trademark scaron guilsinglright oe bullet zcaron Ydieresis "
            + "space exclamdown cent sterling currency yen brokenbar section dieresis copyright ordfeminine guillemotleft logicalnot hyphen registered macron "
            + "degree plusminus twosuperior threesuperior acute mu paragraph periodcentered cedilla onesuperior ordmasculine guillemotright onequarter onehalf threequarters questiondown "
            + "Agrave Aacute Acircumflex Atilde Adieresis Aring AE Ccedilla Egrave Eacute Ecircumflex Edieresis Igrave Iacute Icircumflex Idieresis "
            + "Eth Ntilde Ograve Oacute Ocircumflex Otilde Odieresis multiply Oslash Ugrave Uacute Ucircumflex Udieresis Yacute Thorn germandbls "
            + "agrave aacute acircumflex atilde adieresis aring ae ccedilla egrave eacute ecircumflex edieresis igrave iacute icircumflex idieresis "
            + "eth ntilde ograve oacute ocircumflex otilde odieresis divide oslash ugrave uacute ucircumflex udieresis yacute thorn ydieresis";
    /** Non-ASCII PDF MacRoman codes, including the Annex D currency assignment. / 부속서 D 통화값 할당을 포함한 비 ASCII PDF MacRoman 코드. */
    private static final String MAC_HIGH =
            "Adieresis Aring Ccedilla Eacute Ntilde Odieresis Udieresis aacute agrave acircumflex atilde adieresis aring ccedilla eacute egrave "
            + "ecircumflex edieresis iacute igrave icircumflex idieresis ntilde oacute ograve ocircumflex odieresis otilde uacute ugrave ucircumflex udieresis "
            + "dagger degree cent sterling section bullet paragraph germandbls registered copyright trademark acute dieresis - AE Oslash "
            + "- plusminus - - yen mu - - - - - ordfeminine ordmasculine - ae oslash "
            + "questiondown exclamdown logicalnot - florin - - guillemotleft guillemotright ellipsis space Agrave Atilde Otilde OE oe "
            + "endash emdash quotedblleft quotedblright quoteleft quoteright divide - ydieresis Ydieresis fraction currency guilsinglleft guilsinglright fi fl "
            + "daggerdbl periodcentered quotesinglbase quotedblbase perthousand Acircumflex Ecircumflex Aacute Edieresis Egrave Iacute Icircumflex Idieresis Igrave Oacute Ocircumflex "
            + "- Ograve Uacute Ucircumflex Ugrave dotlessi circumflex tilde macron breve dotaccent ring cedilla hungarumlaut ogonek caron";
    /** MacExpert glyphs from ISO 32000-1 Annex D.4 in one-byte code order. / ISO 32000-1 부속서 D.4의 단일 바이트 코드 순 MacExpert 글리프. */
    private static final String MAC_EXPERT =
            "space exclamsmall Hungarumlautsmall centoldstyle dollaroldstyle dollarsuperior ampersandsmall Acutesmall parenleftsuperior parenrightsuperior twodotenleader onedotenleader comma hyphen period fraction "
            + "zerooldstyle oneoldstyle twooldstyle threeoldstyle fouroldstyle fiveoldstyle sixoldstyle sevenoldstyle eightoldstyle nineoldstyle colon semicolon - threequartersemdash - questionsmall "
            + "- - - - Ethsmall - - onequarter onehalf threequarters oneeighth threeeighths fiveeighths seveneighths onethird twothirds "
            + "- - - - - - ff fi fl ffi ffl parenleftinferior - parenrightinferior Circumflexsmall hypheninferior "
            + "Gravesmall Asmall Bsmall Csmall Dsmall Esmall Fsmall Gsmall Hsmall Ismall Jsmall Ksmall Lsmall Msmall Nsmall Osmall "
            + "Psmall Qsmall Rsmall Ssmall Tsmall Usmall Vsmall Wsmall Xsmall Ysmall Zsmall colonmonetary onefitted rupiah Tildesmall - "
            + "- asuperior centsuperior - - - - Aacutesmall Agravesmall Acircumflexsmall Adieresissmall Atildesmall Aringsmall Ccedillasmall Eacutesmall Egravesmall "
            + "Ecircumflexsmall Edieresissmall Iacutesmall Igravesmall Icircumflexsmall Idieresissmall Ntildesmall Oacutesmall Ogravesmall Ocircumflexsmall Odieresissmall Otildesmall Uacutesmall Ugravesmall Ucircumflexsmall Udieresissmall "
            + "- eightsuperior fourinferior threeinferior sixinferior eightinferior seveninferior Scaronsmall - centinferior twoinferior - Dieresissmall - Caronsmall osuperior "
            + "fiveinferior - commainferior periodinferior Yacutesmall - dollarinferior - - Thornsmall - nineinferior zeroinferior Zcaronsmall AEsmall Oslashsmall "
            + "questiondownsmall oneinferior Lslashsmall - - - - - - Cedillasmall - - - - - OEsmall "
            + "figuredash hyphensuperior - - - - exclamdownsmall - Ydieresissmall - onesuperior twosuperior threesuperior foursuperior fivesuperior sixsuperior "
            + "sevensuperior ninesuperior zerosuperior - esuperior rsuperior tsuperior - - isuperior ssuperior dsuperior - - - - "
            + "- lsuperior Ogoneksmall Brevesmall Macronsmall bsuperior nsuperior msuperior commasuperior periodsuperior Dotaccentsmall Ringsmall - - - -";
    /** PDFDocEncoding accent glyphs preceding standard visible ASCII. / 표준 표시 ASCII 앞의 PDFDocEncoding 악센트 글리프. */
    private static final String DOC_LOW = "breve caron circumflex dotaccent hungarumlaut ogonek ring tilde";
    /** Differing PDFDocEncoding codes in 0x80 through 0x9F. / 0x80~0x9F의 별도 PDFDocEncoding 코드. */
    private static final String DOC_MIDDLE =
            "bullet dagger daggerdbl ellipsis emdash endash florin fraction guilsinglleft guilsinglright minus perthousand quotedblbase quotedblleft quotedblright quoteleft "
            + "quoteright quotesinglbase trademark fi fl Lslash OE Scaron Ydieresis Zcaron dotlessi lslash oe scaron zcaron -";
    /** Inverted Macintosh system encoding used by a TrueType cmap. / TrueType cmap이 사용하는 Macintosh 시스템 인코딩의 역방향 표. */
    private static Map<String, Integer> macintosh;

    /** Glyph names indexed by unsigned character code, with null for undefined codes. / 부호 없는 문자 코드로 찾는 글리프 이름, 정의하지 않은 코드에는 null. */
    private final String[] names;

    /** Stores an independent code table. / 독립 코드 표를 저장한다.
     * @param names glyph names in code order / 코드 순서대로 둔 글리프 이름
     */
    private PdfFontEncoding(String[] names) {
        this.names = names;
    }

    /** Resolves an Encoding name or a dictionary with BaseEncoding and Differences. / Encoding 이름 또는 BaseEncoding과 Differences가 있는 사전을 해석한다.
     * @param file open document / 열린 문서
     * @param value optional encoding entry, including references / 참조를 포함한 선택 인코딩 항목
     * @param inherent optional encoding supplied by the font program / 글꼴 프로그램이 제공하는 선택 인코딩
     * @param offset caller source position / 호출자의 원본 위치
     * @return prepared code-to-name resolver / 준비한 코드에서 이름으로의 해석기
     * @throws IOException on invalid encodings or missing font data / 인코딩 오류 또는 글꼴 자료 누락 시
     */
    static PdfFontEncoding read(PdfFile file, PdfObject value, String[] inherent, long offset) throws IOException {
        PdfObject definition = file.resolve(value);
        if (PdfCatalog.missing(definition) || definition.type == PdfObject.Type.NAME) {
            return new PdfFontEncoding(base(definition, inherent, offset));
        }
        Map<String, PdfObject> entries = PdfCatalog.dictionary(definition, "font Encoding");
        String[] names = base(file.resolve(entries.get("BaseEncoding")), inherent, offset);
        PdfObject differences = file.resolve(entries.get("Differences"));
        if (!PdfCatalog.missing(differences)) {
            if (differences.type != PdfObject.Type.ARRAY) {
                throw PdfLexer.error("Expected PDF font Differences array", offset);
            }
            if (differences.items().size() > 4096) {
                throw PdfLexer.limit("PDF font Differences exceeds the entry budget", offset);
            }
            int cursor = -1;
            // 정수로 시작 코드를 선택하고 이후 글리프 이름마다 코드를 하나씩 올린다.
            for (PdfObject item : differences.items()) {
                PdfObject entry = file.resolve(item);
                if (entry.type == PdfObject.Type.INTEGER && entry.integerValue() >= 0 && entry.integerValue() <= 255) {
                    cursor = (int) entry.integerValue();
                } else if (entry.type == PdfObject.Type.NAME && cursor >= 0 && cursor < names.length) {
                    names[cursor++] = entry.name();
                } else {
                    throw PdfLexer.error("Invalid PDF font Differences entry", offset);
                }
            }
        }
        return new PdfFontEncoding(names);
    }

    /** Builds an independent predefined or font-provided encoding table. / 독립 사전 정의 또는 글꼴 제공 인코딩 표를 만든다.
     * @param object optional encoding name / 선택 인코딩 이름
     * @param inherent optional font-program assignments / 선택 글꼴 프로그램 할당
     * @param offset caller source position / 호출자의 원본 위치
     * @return mutable table of glyph names / 수정 가능한 글리프 이름 표
     * @throws IOException on missing data or unsupported encoding / 자료 누락 또는 미지원 인코딩 시
     */
    private static String[] base(PdfObject object, String[] inherent, long offset) throws IOException {
        if (PdfCatalog.missing(object) && inherent != null) {
            return inherent.clone();
        }
        if (!PdfCatalog.missing(object) && object.type != PdfObject.Type.NAME) {
            throw PdfLexer.error("PDF BaseEncoding must be a name", offset);
        }
        String name = PdfCatalog.missing(object) ? "StandardEncoding" : object.name();
        if ("MacExpertEncoding".equals(name)) {
            String[] result = new String[256];
            put(result, 0x20, MAC_EXPERT);
            return result;
        }
        String[] standard = PdfStandardFonts.face("Helvetica").encoding();
        if ("StandardEncoding".equals(name)) {
            return standard;
        }
        String[] result = new String[256];
        System.arraycopy(standard, 0x20, result, 0x20, 0x5F);
        result[0x27] = "quotesingle";
        result[0x60] = "grave";
        if ("MacRomanEncoding".equals(name)) {
            put(result, 0x80, MAC_HIGH);
        } else if ("WinAnsiEncoding".equals(name)) {
            result[0x7F] = "bullet";
            put(result, 0x80, WIN_HIGH);
        } else if ("PDFDocEncoding".equals(name)) {
            put(result, 0x18, DOC_LOW);
            put(result, 0x80, WIN_HIGH);
            put(result, 0x80, DOC_MIDDLE);
            result[0xA0] = "Euro";
            result[0xAD] = null;
        } else {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF font encoding /" + name);
        }
        return result;
    }

    /** Copies an Annex D block to the next consecutive codes. / 부속서 D 한 구간을 이어진 코드에 복사한다.
     * @param names destination table / 대상 표
     * @param offset first unsigned code / 처음 부호 없는 코드
     * @param block space-separated glyph names / 공백으로 나눈 글리프 이름
     */
    private static void put(String[] names, int offset, String block) {
        // 빈 이름은 정의되지 않은 코드로 남겨 둔다.
        for (String name : block.split(" ")) {
            names[offset++] = UNDEFINED.equals(name) ? null : name;
        }
    }

    /** Finds a glyph in the Mac OS Roman encoding used by TrueType format 1/0. / TrueType 1/0에서 쓰는 Mac OS Roman 인코딩으로 글리프를 찾는다.
     * @param name PostScript glyph name / PostScript 글리프 이름
     * @return Macintosh system code or -1 / Macintosh 시스템 코드 또는 -1
     * @throws IOException when the standard font table is unavailable / 표준 글꼴 표를 사용할 수 없을 때
     */
    static synchronized int macintoshCode(String name) throws IOException {
        if (macintosh == null) {
            String[] names = base(new PdfObject(PdfObject.Type.NAME, "MacRomanEncoding"), null, 0);
            int[] codes = { 173, 176, 178, 179, 182, 183, 184, 185, 186, 189, 195, 197, 198, 215, 219, 240 };
            String[] substitutions = ("notequal infinity lessequal greaterequal partialdiff summation product pi integral Omega radical"
                    + " approxequal Delta lozenge Euro apple").split(" ");
            // ISO 32000-1 표 115의 Macintosh 시스템 부호 차이를 반영한다.
            for (int i = 0; i < codes.length; i++) {
                names[codes[i]] = substitutions[i];
            }
            Map<String, Integer> reverse = new HashMap<String, Integer>();
            // 중복 글리프에는 낮은 쪽의 원래 부호를 사용한다.
            for (int code = names.length - 1; code >= 0; code--) {
                if (names[code] != null) {
                    reverse.put(names[code], Integer.valueOf(code));
                }
            }
            macintosh = reverse;
        }
        Integer code = macintosh.get(name);
        return code == null ? -1 : code.intValue();
    }

    /** Gets the PostScript glyph name at one character code. / 문자 코드 하나의 PostScript 글리프 이름을 얻는다.
     * @param code unsigned character code / 부호 없는 문자 코드
     * @return glyph name or null / 글리프 이름 또는 null
     */
    String name(int code) {
        return names[code];
    }
}
