package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests TrueType locations, advances and cmap selection against small sfnt fixtures. / 작은 sfnt 시험 자료로 TrueType 위치·전진 폭·cmap 선택을 검증한다. */
public final class PdfTrueTypeFontTest {
    /** Creates TrueType font table tests. / TrueType 글꼴 표 시험을 만든다. */
    public PdfTrueTypeFontTest() {
    }

    /** Verifies both loca widths with Unicode, Macintosh and Windows Symbol mappings. / Unicode·Macintosh·Windows Symbol 매핑으로 두 loca 너비를 검증한다.
     * @throws IOException when the fixture cannot be encoded or parsed / 시험 자료를 인코딩하거나 해석할 수 없을 때
     */
    public void testTrueTypeMetricsLocationsAndCmap() throws IOException {
        byte[][] glyphs = { new byte[0], { 11, 12, 13, 14 }, { 21, 22, 23, 24, 25, 26 } };
        // 짧은 위치와 긴 위치가 같은 글리프 범위와 메트릭을 주는지 확인한다.
        for (int i = 0; i < 2; i++) {
            PdfTrueTypeFont font = new PdfTrueTypeFont(new PdfSfnt(sfnt(glyphs, i != 0), 0));
            Check.equal(1000, font.unitsPerEm, "TrueType unitsPerEm");
            Check.equal(0, font.glyph(0).length, "empty .notdef glyph");
            Check.equal(4, font.glyph(1).length, "first real glyph length");
            Check.equal(26, font.glyph(2).u8(5), "last glyph byte at the long or short loca offset");
            Check.isTrue(Math.abs(font.advance(2) - .65) < 1e-12, "trailing glyphs share the final horizontal advance");
            Check.equal(1, font.glyphId(65, "A", false), "Windows Unicode format 4 glyph");
            Check.equal(2, font.glyphId(65, "A", true), "Windows Symbol high-byte page");
            Check.equal(2, font.glyphId(66, "B", false), "Macintosh Roman byte fallback");
            Check.equal(2, font.glyphId(128, "u1F642", false), "Unicode supplementary format 12 glyph");
            Check.equal(0, font.glyphId(67, "C", false), "unmapped glyph selects index zero");
        }
        Check.equal(219, PdfFontEncoding.macintoshCode("Euro"), "Mac OS cmap uses euro instead of PDF MacRoman currency");
    }

    /** Rejects an sfnt table that extends past the loaded font data. / 읽은 글꼴 자료 밖으로 나가는 sfnt 표를 거부한다.
     * @throws IOException when the fixture cannot be encoded / 시험 자료를 인코딩할 수 없을 때
     */
    public void testTrueTypeTableBounds() throws IOException {
        byte[] invalid = sfnt(new byte[][] { new byte[0], new byte[0], new byte[0] }, true);
        invalid[20] = 0x7F;
        try {
            new PdfSfnt(invalid, 0);
            Check.fail("accepted an out-of-range sfnt table");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), "sfnt offset", "directory table bounds diagnostic");
        }
    }

    /** Builds a minimal TrueType face with three supplied glyph bodies. / 공급한 글리프 본문 세 개로 최소 TrueType 글꼴을 만든다.
     * @param glyphs three glyf byte records / glyf 바이트 레코드 세 개
     * @param longLocations whether to use four-byte loca entries / 네 바이트 loca 항목을 사용할지 여부
     * @return complete sfnt fixture / 완성한 sfnt 시험 자료
     * @throws IOException on fixture output errors / 시험 자료 출력 오류 시
     */
    static byte[] sfnt(byte[][] glyphs, boolean longLocations) throws IOException {
        return sfnt(glyphs, longLocations, null);
    }

    /** Builds a minimal TrueType face with an optional glyph name table. / 선택 글리프 이름 표가 있는 최소 TrueType 글꼴을 만든다.
     * @param glyphs three glyf byte records / glyf 바이트 레코드 세 개
     * @param longLocations whether to use four-byte loca entries / 네 바이트 loca 항목을 사용할지 여부
     * @param post optional PostScript glyph name table / 선택 PostScript 글리프 이름 표
     * @return complete sfnt fixture / 완성한 sfnt 시험 자료
     * @throws IOException on fixture output errors / 시험 자료 출력 오류 시
     */
    static byte[] sfnt(byte[][] glyphs, boolean longLocations, byte[] post) throws IOException {
        Map<String, byte[]> tables = new LinkedHashMap<String, byte[]>();
        byte[] head = new byte[54];
        head[12] = 0x5F;
        head[13] = 0x0F;
        head[14] = 0x3C;
        head[15] = (byte) 0xF5;
        head[18] = 3;
        head[19] = (byte) 232;
        head[51] = (byte) (longLocations ? 1 : 0);
        byte[] hhea = new byte[36];
        hhea[35] = 2;
        tables.put("head", head);
        tables.put("maxp", new byte[] { 0, 1, 0, 0, 0, 3 });
        tables.put("hhea", hhea);
        tables.put("hmtx", new byte[] { 1, (byte) 244, 0, 0, 2, (byte) 138, 0, 0, 0, 0 });
        ByteArrayOutputStream outlines = new ByteArrayOutputStream();
        ByteArrayOutputStream locations = new ByteArrayOutputStream();
        DataOutputStream loca = new DataOutputStream(locations);
        // 처음 위치부터 마지막 경계까지 glyf 위치를 기록하고 짧은 구간을 워드에 맞춘다.
        for (byte[] glyph : glyphs) {
            writeLocation(loca, outlines.size(), longLocations);
            outlines.write(glyph);
            if (!longLocations && (outlines.size() & 1) != 0) {
                outlines.write(0);
            }
        }
        writeLocation(loca, outlines.size(), longLocations);
        tables.put("loca", locations.toByteArray());
        tables.put("glyf", outlines.toByteArray());
        tables.put("cmap", cmap());
        if (post != null) {
            tables.put("post", post);
        }
        return directory(tables);
    }

    /** Emits one short or long loca offset. / 짧거나 긴 loca 오프셋 하나를 기록한다.
     * @param output loca output stream / loca 출력 스트림
     * @param position glyph byte location / 글리프 바이트 위치
     * @param longLocations whether a full four-byte position is required / 네 바이트 전체 위치가 필요한지 여부
     * @throws IOException on fixture output errors / 시험 자료 출력 오류 시
     */
    private static void writeLocation(DataOutputStream output, int position, boolean longLocations) throws IOException {
        if (longLocations) {
            output.writeInt(position);
        } else {
            output.writeShort(position / 2);
        }
    }

    /** Writes a minimal directory and aligned table contents. / 최소 디렉터리와 정렬한 표 내용을 기록한다.
     * @param tables tables to include in directory order / 디렉터리 순서대로 포함할 표
     * @return complete sfnt bytes / 완성한 sfnt 바이트
     * @throws IOException on fixture output errors / 시험 자료 출력 오류 시
     */
    private static byte[] directory(Map<String, byte[]> tables) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(buffer);
        output.writeInt(0x00010000);
        output.writeShort(tables.size());
        output.write(new byte[6]);
        int position = 12 + 16 * tables.size();
        // 네 바이트 표 태그와 전체 글꼴 기준의 오프셋을 차례로 기록한다.
        for (Map.Entry<String, byte[]> table : tables.entrySet()) {
            output.writeBytes(table.getKey());
            output.writeInt(0);
            output.writeInt(position);
            output.writeInt(table.getValue().length);
            position += (table.getValue().length + 3) & ~3;
        }
        // 표 본문을 같은 순서로 쓰고 네 바이트 경계까지 0을 채운다.
        for (byte[] bytes : tables.values()) {
            output.write(bytes);
            // 표마다 다음 네 바이트 경계까지 패딩한다.
            while ((buffer.size() & 3) != 0) {
                output.write(0);
            }
        }
        return buffer.toByteArray();
    }

    /** Builds four platform entries covering simple and supplementary character mappings. / 단순 문자와 보충 문자 매핑을 덮는 플랫폼 항목 네 개를 만든다.
     * @return encoded cmap table / 부호화한 cmap 표
     * @throws IOException on fixture output errors / 시험 자료 출력 오류 시
     */
    private static byte[] cmap() throws IOException {
        byte[] roman = new byte[262];
        roman[2] = 1;
        roman[3] = 6;
        roman[6 + 66] = 2;
        byte[][] subtables = { roman, segment(0xF041, 2), segment(65, 1), supplementary() };
        int[][] platforms = { { 1, 0 }, { 3, 0 }, { 3, 1 }, { 3, 10 } };
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(buffer);
        output.writeShort(0);
        output.writeShort(platforms.length);
        int start = 4 + 8 * platforms.length;
        // 플랫폼 인코딩마다 하위 표 위치를 지정한다.
        for (int i = 0; i < platforms.length; i++) {
            output.writeShort(platforms[i][0]);
            output.writeShort(platforms[i][1]);
            output.writeInt(start);
            start += subtables[i].length;
        }
        // 계산한 위치 순서대로 하위 매핑을 쓴다.
        for (byte[] subtable : subtables) {
            output.write(subtable);
        }
        return buffer.toByteArray();
    }

    /** Builds a format 4 subtable with one character and a sentinel. / 문자 하나와 끝 경계 값을 가진 형식 4 하위 표를 만든다.
     * @param code mapped BMP code / 매핑할 BMP 코드
     * @param glyph resulting glyph ID / 결과 글리프 ID
     * @return encoded format 4 subtable / 부호화한 형식 4 하위 표
     * @throws IOException on fixture output errors / 시험 자료 출력 오류 시
     */
    private static byte[] segment(int code, int glyph) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(buffer);
        int[] words = { 4, 34, 0, 4, 4, 1, 0, code, 65535, 0, code, 65535, 0, 1, 4, 0, glyph };
        // uint16 이름·범위·배열 오프셋과 글리프 값을 표 순서대로 기록한다.
        for (int word : words) {
            output.writeShort(word);
        }
        return buffer.toByteArray();
    }

    /** Builds a format 12 mapping for one supplementary scalar. / 보충 스칼라 하나의 형식 12 매핑을 만든다.
     * @return encoded format 12 subtable / 부호화한 형식 12 하위 표
     * @throws IOException on fixture output errors / 시험 자료 출력 오류 시
     */
    private static byte[] supplementary() throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(buffer);
        output.writeShort(12);
        output.writeShort(0);
        output.writeInt(28);
        output.writeInt(0);
        output.writeInt(1);
        output.writeInt(0x1F642);
        output.writeInt(0x1F642);
        output.writeInt(2);
        return buffer.toByteArray();
    }
}
