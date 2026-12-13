package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Font;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** Supplies widths, built-in code mappings and logical fallback faces for the standard 14 PDF fonts. / PDF 표준 14 글꼴의 폭·내장 코드 매핑·논리 대체 글꼴을 제공한다. */
final class PdfStandardFonts {
    /** Holds the small set of AFM tables and fallback faces after their first use. / 처음 사용한 뒤 작은 AFM 표 세트와 대체 글꼴을 보관한다. */
    private static final Map<String, Face> loaded = new HashMap<String, Face>();

    /** Prevents construction of a static font catalog. / 정적 글꼴 목록의 인스턴스 생성을 막는다. */
    private PdfStandardFonts() {
    }

    /** Retrieves standard metrics when the PDF names one of the standard faces. / PDF가 표준 글꼴을 지정하면 표준 메트릭을 읽는다.
     * @param name PDF BaseFont name / PDF BaseFont 이름
     * @return standard face or null for a different name / 표준 글꼴, 다른 이름이면 null
     * @throws IOException when installed AFM data cannot be read / 설치한 AFM 자료를 읽을 수 없을 때
     */
    static synchronized Face face(String name) throws IOException {
        Face face = loaded.get(name);
        if (face != null) {
            return face;
        }
        Font fallback = fallback(name);
        if (fallback == null) {
            return null;
        }
        face = new Face(fallback);
        BufferedReader reader = PdfGlyphNames.open(name + ".afm");
        try {
            String line;
            // 내장 문자 메트릭 구간에서 공식 폭과 부호 위치만 얻는다.
            while ((line = reader.readLine()) != null && !line.equals("EndCharMetrics")) {
                if (line.startsWith("C ")) {
                    face.readMetric(line);
                }
            }
            if (line == null || face.widths.isEmpty()) {
                throw new IOException("Missing AFM character metrics for " + name);
            }
        } finally {
            reader.close();
        }
        loaded.put(name, face);
        return face;
    }

    /** Selects a JRE logical fallback only for the 14 defined names. / 정의된 14개 이름에 대해서만 JRE 논리 대체 글꼴을 선택한다.
     * @param name PDF BaseFont name / PDF BaseFont 이름
     * @return logical face at 1000 units or null / 1,000 단위 논리 글꼴 또는 null
     */
    private static Font fallback(String name) {
        if (name == null) {
            return null;
        }
        String family;
        if ("Courier".equals(name) || "Courier-Bold".equals(name) || "Courier-Oblique".equals(name) || "Courier-BoldOblique".equals(name)) {
            family = Font.MONOSPACED;
        } else if ("Helvetica".equals(name) || "Helvetica-Bold".equals(name) || "Helvetica-Oblique".equals(name)
                || "Helvetica-BoldOblique".equals(name)) {
            family = Font.SANS_SERIF;
        } else if ("Times-Roman".equals(name) || "Times-Bold".equals(name) || "Times-Italic".equals(name) || "Times-BoldItalic".equals(name)) {
            family = Font.SERIF;
        } else if ("Symbol".equals(name) || "ZapfDingbats".equals(name)) {
            family = Font.DIALOG;
        } else {
            return null;
        }
        int style = name.indexOf("Bold") >= 0 ? Font.BOLD : Font.PLAIN;
        if (name.indexOf("Italic") >= 0 || name.indexOf("Oblique") >= 0) {
            style |= Font.ITALIC;
        }
        return new Font(family, style, 1000);
    }

    /** Parsed AFM advances and a logical face for corresponding Unicode outlines. / 해석한 AFM 전진 폭과 대응 유니코드 외곽선을 얻을 논리 글꼴. */
    static final class Face {
        /** JRE logical fallback independent of installed commercial fonts. / 상용 글꼴 설치 여부와 독립된 JRE 논리 대체 글꼴. */
        final Font fallback;
        /** AFM widths by glyph name in traditional 1000-unit text space. / 글리프 이름별 전통적인 1,000 단위 텍스트 공간의 AFM 폭. */
        private final Map<String, Integer> widths = new HashMap<String, Integer>();
        /** Built-in code assignments for the named standard face. / 이름 있는 표준 글꼴의 내장 코드 할당. */
        private final String[] codes = new String[256];

        /** Records the logical fallback for a new AFM table. / 새 AFM 표의 논리 대체 글꼴을 보관한다.
         * @param fallback 1000-unit JRE logical face / 1,000 단위 JRE 논리 글꼴
         */
        private Face(Font fallback) {
            this.fallback = fallback;
        }

        /** Returns a copy of the built-in code-to-name table. / 내장 코드에서 이름으로의 표 사본을 반환한다.
         * @return mutable independent encoding array / 수정 가능한 독립 인코딩 배열
         */
        String[] encoding() {
            return codes.clone();
        }

        /** Retrieves an Adobe width by name in text-space units. / Adobe 글리프 폭을 이름으로 텍스트 공간 단위로 읽는다.
         * @param name selected glyph name / 선택한 글리프 이름
         * @return width, or -1 if the name is absent / 폭 또는 이름이 없으면 -1
         */
        int width(String name) {
            Integer width = widths.get(name);
            return width == null ? -1 : width.intValue();
        }

        /** Extracts the encoded code, width and name from one AFM metric row. / AFM 메트릭 행 하나에서 부호 코드·폭·이름을 읽는다.
         * @param line Adobe AFM row / Adobe AFM 행
         * @throws IOException on malformed numeric fields / 숫자 항목 형식 오류 시
         */
        private void readMetric(String line) throws IOException {
            int code = -1;
            int width = -1;
            String name = null;
            try {
                // 세미콜론으로 구분한 세 필드만 읽으며 BBox와 커닝은 참조 자료에 남겨 둔다.
                for (String field : line.split(";")) {
                    String value = field.trim();
                    if (value.startsWith("C ")) {
                        code = Integer.parseInt(value.substring(2).trim());
                    } else if (value.startsWith("WX ")) {
                        width = Integer.parseInt(value.substring(3).trim());
                    } else if (value.startsWith("N ")) {
                        name = value.substring(2).trim();
                    }
                }
            } catch (NumberFormatException e) {
                throw new IOException("Invalid numeric PDF AFM metric", e);
            }
            if (name == null || width < 0 || code < -1 || code >= codes.length) {
                throw new IOException("Invalid PDF AFM character metric");
            }
            widths.put(name, Integer.valueOf(width));
            if (code >= 0) {
                codes[code] = name;
            }
        }
    }
}
