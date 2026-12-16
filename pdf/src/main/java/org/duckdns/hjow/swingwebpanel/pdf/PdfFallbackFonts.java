package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.GraphicsEnvironment;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

/** Immutable, document-shareable fallback outline sources. / 불변이며 문서 간 공유할 수 있는 대체 외곽선 원본. */
final class PdfFallbackFonts {
    /** Configuration without host files. / 호스트 파일이 없는 구성. */
    static final PdfFallbackFonts EMPTY = new PdfFallbackFonts(new Font[0], new Font[0]);
    /** Design size used by Java outline fonts. / Java 외곽선 글꼴에서 사용하는 설계 크기. */
    private static final float DESIGN_SIZE = 1000;
    /** Maximum files in one registration. / 한 번에 등록할 수 있는 최대 파일 수. */
    private static final int MAX_FILES = 16;
    /** Maximum input size of one face. / 한 글꼴의 최대 입력 크기. */
    private static final int MAX_FILE_BYTES = 32 * 1024 * 1024;
    /** Maximum total input size of one registration. / 한 번에 등록할 수 있는 최대 입력 크기 합계. */
    private static final int MAX_TOTAL_BYTES = 64 * 1024 * 1024;

    /** Registered faces in the host's priority order. / 호스트가 정한 우선순위의 등록 글꼴. */
    private final Font[] files;
    /** Installed physical faces available when the host registered files. / 호스트가 파일을 등록할 때 설치되어 있던 물리 글꼴. */
    private final Font[] installed;

    /** Stores the two privately owned face arrays. / 두 글꼴 배열을 전용으로 보관한다.
     * @param files registered faces / 등록 글꼴
     * @param installed installed system faces / 설치 시스템 글꼴
     */
    private PdfFallbackFonts(Font[] files, Font[] installed) {
        this.files = files;
        this.installed = installed;
    }

    /** Loads all faces before creating a replacement configuration. / 교체 구성을 만들기 전에 모든 글꼴을 읽는다.
     * @param sources ordered TrueType files / 순서가 있는 TrueType 파일
     * @return complete replacement, possibly empty / 비어 있을 수 있는 완성한 교체 구성
     * @throws IllegalArgumentException for a null list, null entry or too many files / 목록이나 요소가 null이거나 파일 수를 초과할 때
     * @throws IOException for a failed read or unsupported font / 읽기 실패 또는 미지원 글꼴 시
     */
    static PdfFallbackFonts load(File[] sources) throws IOException {
        if (sources == null || sources.length > MAX_FILES) {
            throw new IllegalArgumentException("Specify at most " + MAX_FILES + " PDF fallback font files.");
        }
        File[] paths = sources.clone();
        // 잘못된 인수는 파일을 읽기 전에 거부한다.
        for (File path : paths) {
            if (path == null) {
                throw new IllegalArgumentException("A PDF fallback font file is null.");
            }
        }
        if (paths.length == 0) {
            return EMPTY;
        }
        Font[] faces = new Font[paths.length];
        int remaining = MAX_TOTAL_BYTES;
        // 읽기와 파싱이 모두 끝나야 호출자가 새 구성을 받을 수 있다.
        for (int i = 0; i < paths.length; i++) {
            try {
                byte[] bytes = read(paths[i], remaining);
                faces[i] = Font.createFont(Font.TRUETYPE_FONT, new ByteArrayInputStream(bytes)).deriveFont(DESIGN_SIZE);
                remaining -= bytes.length;
            } catch (FontFormatException e) {
                throw new IOException("Invalid PDF fallback font: " + paths[i], e);
            } catch (SecurityException e) {
                throw new IOException("Cannot read PDF fallback font: " + paths[i], e);
            }
        }
        return new PdfFallbackFonts(faces, GraphicsEnvironment.getLocalGraphicsEnvironment().getAllFonts());
    }

    /** Reads one bounded file and checks its single-face sfnt signature. / 크기를 제한하여 파일 하나를 읽고 단일 글꼴 sfnt 서명을 확인한다.
     * @param path file supplied by the caller / 호출자가 지정한 파일
     * @param remaining remaining registration size in bytes / 등록할 수 있는 남은 바이트 수
     * @return complete file bytes / 전체 파일 바이트
     * @throws IOException on an invalid file, format or length / 잘못된 파일·형식·크기 시
     */
    private static byte[] read(File path, int remaining) throws IOException {
        long length = path.length();
        if (!path.isFile() || length < 12 || length > Math.min(MAX_FILE_BYTES, remaining)) {
            throw new IOException("Invalid PDF fallback font file or size: " + path);
        }
        byte[] bytes = new byte[(int) length];
        DataInputStream input = new DataInputStream(new FileInputStream(path));
        try {
            input.readFully(bytes);
            if (input.read() != -1) {
                throw new IOException("PDF fallback font changed while reading: " + path);
            }
        } finally {
            input.close();
        }
        // TrueType 윤곽의 단일 sfnt만 받는다. 컬렉션과 PostScript 윤곽은 다른 서명을 쓴다.
        if (bytes[0] != 0 || bytes[1] != 1 || bytes[2] != 0 || bytes[3] != 0) {
            throw new IOException("Unsupported PDF fallback font format: " + path);
        }
        return bytes;
    }

    /** Draws a mapping that the standard fonts could not display, keeping PDF advances outside this outline. / 표준 대체 글꼴에서 표시할 수 없는 매핑을 그리며 PDF 전진값은 외곽선과 분리한다.
     * @param primary existing PDF-selected font / 기존 PDF 선택 글꼴
     * @param logical existing secondary logical font / 기존 보조 논리 글꼴
     * @param text known Unicode text / 확인된 유니코드 텍스트
     * @return combined outline or null if no missing character was resolved / 결합 외곽선, 해결한 누락 문자가 없으면 null
     */
    Shape outline(Font primary, Font logical, String text) {
        if (files.length == 0 || text == null || text.length() == 0) {
            return null;
        }
        Path2D.Double outline = new Path2D.Double();
        double x = 0;
        boolean changed = false;
        // 한 PDF 코드의 유니코드 매핑에 여러 문자가 있을 때도 코드 포인트별로 글꼴을 고른다.
        for (int start = 0; start < text.length();) {
            int codePoint = text.codePointAt(start);
            int end = start + Character.charCount(codePoint);
            Font face = primary;
            // 현재 시스템 글꼴을 우선하고, 파일로 표시할 수 있는 문자에는 설치 글꼴도 확인한다.
            if (!primary.canDisplay(codePoint)) {
                if (logical.canDisplay(codePoint)) {
                    face = logical;
                    changed = true;
                } else {
                    Font supplied = firstWithGlyph(files, codePoint);
                    if (supplied != null) {
                        Font system = firstWithGlyph(installed, codePoint);
                        face = system == null ? supplied : system.deriveFont(DESIGN_SIZE);
                        changed = true;
                    }
                }
            }
            PdfFont.Glyph glyph = PdfFont.javaGlyph(face, text.substring(start, end));
            outline.append(AffineTransform.getTranslateInstance(x, 0).createTransformedShape(glyph.outline), false);
            x += glyph.advance;
            start = end;
        }
        return changed ? outline : null;
    }

    /** Selects the first face with a Unicode glyph. / 유니코드 글리프가 있는 첫 글꼴을 고른다.
     * @param faces faces to search in order / 순서대로 확인할 글꼴
     * @param codePoint Unicode scalar from a PDF mapping / PDF 매핑의 유니코드 스칼라
     * @return a supporting face or null / 지원 글꼴 또는 null
     */
    private static Font firstWithGlyph(Font[] faces, int codePoint) {
        // 설치 글꼴과 파일 글꼴 각각에 순서대로 표시 가능 여부를 묻는다.
        for (Font face : faces) {
            if (face.canDisplay(codePoint)) {
                return face;
            }
        }
        return null;
    }
}
