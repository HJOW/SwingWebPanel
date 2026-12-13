package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.geom.Path2D;
import java.io.IOException;
import java.util.Arrays;

/** Builds unhinted quadratic outlines from TrueType simple and composite glyphs. / TrueType 단순 및 복합 글리프에서 힌트 없는 2차 곡선 외곽선을 만든다. */
final class PdfTrueTypeOutline {
    /** Maximum component recursion nesting. / 복합 요소 재귀의 최대 깊이. */
    private static final int MAX_DEPTH = 32;
    /** Maximum assembled points in one glyph. / 글리프 하나에 합칠 수 있는 최대 점 수. */
    private static final int MAX_POINTS = 32768;
    /** Maximum glyph components visited across an outline. / 외곽선 전체에서 방문할 최대 글리프 구성 요소 수. */
    private static final int MAX_COMPONENTS = 256;
    /** Limit on design points after component transforms. / 구성 요소 변환 이후 설계 점의 좌표 한도. */
    private static final double MAX_COORDINATE = 1E7;

    /** Prevents construction of the static outline helper. / 정적 외곽선 도우미의 인스턴스화를 막는다. */
    private PdfTrueTypeOutline() {
    }

    /** Decodes an existing TrueType glyph in normalized PDF text space. / 기존 TrueType 글리프를 정규 PDF 텍스트 공간으로 디코딩한다.
     * @param font parsed TrueType glyph locations and metrics / 해석한 TrueType 글리프 위치와 메트릭
     * @param id glyph index in the font / 글꼴 안의 글리프 색인
     * @param content optional shared page budget / 선택 공유 쪽 한도
     * @return normalized glyph outline and advance / 정규화한 글리프 외곽선과 전진값
     * @throws IOException on invalid outline data or work limit / 외곽선 자료 오류 또는 작업 한도 초과 시
     */
    static PdfFont.Glyph glyph(PdfTrueTypeFont font, int id, PdfContent content) throws IOException {
        Geometry points = new Decoder(font, content).read(id, 0);
        return new PdfFont.Glyph(points.path(1.0 / font.unitsPerEm), font.advance(id));
    }

    /** Keeps recursion and expansion budgets for one glyph. / 글리프 하나의 재귀 및 확장 한도를 유지한다. */
    private static final class Decoder {
        /** Font containing referenced glyphs. / 참조 글리프가 들어 있는 글꼴. */
        private final PdfTrueTypeFont font;
        /** Page budget shared with other font operations. / 다른 글꼴 연산과 공유하는 쪽 한도. */
        private final PdfContent content;
        /** Glyph IDs active on the component recursion stack. / 구성 요소 재귀 스택에서 활성인 글리프 ID. */
        private final int[] active = new int[MAX_DEPTH];
        /** Total number of processed component records. / 처리한 구성 요소 레코드 전체 개수. */
        private int components;

        /** Prepares a decoder for one top-level glyph. / 최상위 글리프 하나의 디코더를 준비한다.
         * @param font parsed font data / 해석한 글꼴 자료
         * @param content optional shared work budget / 선택 공유 작업 한도
         */
        Decoder(PdfTrueTypeFont font, PdfContent content) {
            this.font = font;
            this.content = content;
        }

        /** Reads a simple or composite glyph at the given nesting depth. / 지정 중첩 깊이에서 단순 또는 복합 글리프를 읽는다.
         * @param id glyph index / 글리프 색인
         * @param depth current component nesting depth / 현재 구성 요소 중첩 깊이
         * @return assembled design coordinates / 합친 설계 좌표
         * @throws IOException on malformed or excessive glyph data / 글리프 자료 오류 또는 과다 시
         */
        Geometry read(int id, int depth) throws IOException {
            PdfInput.checkInterrupted();
            PdfSfnt.Table glyph = font.glyph(id);
            if (depth >= active.length || ++components > MAX_COMPONENTS) {
                throw PdfLexer.limit("PDF TrueType composite glyph exceeds its component budget", glyph.offset);
            }
            if (content != null) {
                content.chargeFontInstruction(glyph.offset);
            }
            // 현재 경로에서 같은 글리프를 다시 만나면 순환이다.
            for (int i = 0; i < depth; i++) {
                if (active[i] == id) {
                    throw PdfLexer.error("Cyclic PDF TrueType composite glyph", glyph.offset);
                }
            }
            active[depth] = id;
            if (glyph.length == 0) {
                return new Geometry(0, 0);
            }
            int contours = glyph.s16(0);
            glyph.check(0, 10);
            Cursor cursor = new Cursor(glyph, 10);
            if (contours >= 0) {
                return simple(cursor, contours);
            }
            return composite(cursor, depth);
        }

        /** Decodes the simple glyph's contour ends, repeated flags and coordinate deltas. / 단순 글리프의 윤곽 끝·반복 플래그·좌표 증분을 디코딩한다.
         * @param cursor cursor after the glyph header / 글리프 헤더 뒤의 커서
         * @param contours number of contours / 윤곽 개수
         * @return design-space points and contour separators / 설계 공간 점과 윤곽 구분 값
         * @throws PdfException on malformed or excessive glyph data / 글리프 자료 오류 또는 과다 시
         */
        private Geometry simple(Cursor cursor, int contours) throws PdfException {
            if (contours == 0) {
                return new Geometry(0, 0);
            }
            if (contours >= MAX_POINTS) {
                throw cursor.error("PDF TrueType contour count exceeds its limit");
            }
            int[] ends = new int[contours];
            int end = -1;
            // 각 다음 윤곽 끝은 직전 윤곽 끝보다 뒤에서 끝나야 한다.
            for (int i = 0; i < contours; i++) {
                int next = cursor.u16();
                if (next <= end || next >= MAX_POINTS) {
                    throw cursor.error("Invalid PDF TrueType contour endpoints");
                }
                ends[i] = next;
                end = next;
            }
            cursor.skip(cursor.u16());
            int count = end + 1;
            if (content != null) {
                content.chargeFontInstructions(count + contours, cursor.table.offset);
            }
            Geometry result = new Geometry(count, contours);
            System.arraycopy(ends, 0, result.ends, 0, contours);
            result.count = count;
            result.contours = contours;
            // 반복 플래그는 같은 값이 적용되는 추가 점 개수를 나타낸다.
            for (int i = 0; i < count;) {
                int flag = cursor.u8();
                int repeated = (flag & 8) == 0 ? 1 : 1 + cursor.u8();
                if (repeated > count - i) {
                    throw cursor.error("Invalid PDF TrueType repeated flags");
                }
                Arrays.fill(result.flags, i, i + repeated, flag);
                i += repeated;
            }
            unsignedDeltas(cursor, result.flags, result.x, 2, 16);
            unsignedDeltas(cursor, result.flags, result.y, 4, 32);
            return result;
        }

        /** Reads an axis coordinate stream encoded by short and same/positive flag pairs. / 짧음과 같음·양수 플래그 쌍으로 부호화한 축 좌표 스트림을 읽는다.
         * @param cursor position of the coordinate stream / 좌표 스트림 위치
         * @param flags repeated point attributes / 반복한 점 속성
         * @param target absolute coordinates / 절대 좌표
         * @param shortFlag byte delta flag / 바이트 증분 플래그
         * @param sameFlag zero delta or positive byte flag / 증분 0 또는 양의 바이트 플래그
         * @throws PdfException on missing or excessive coordinates / 좌표 누락 또는 과다 시
         */
        private static void unsignedDeltas(Cursor cursor, int[] flags, double[] target, int shortFlag, int sameFlag) throws PdfException {
            int coordinate = 0;
            // 축마다 이전 점 좌표에 부호 있는 증분을 누적한다.
            for (int i = 0; i < target.length; i++) {
                boolean same = (flags[i] & sameFlag) != 0;
                if ((flags[i] & shortFlag) != 0) {
                    int small = cursor.u8();
                    coordinate += same ? small : -small;
                } else if (!same) {
                    coordinate += cursor.s16();
                }
                if (Math.abs(coordinate) > MAX_COORDINATE) {
                    throw cursor.error("PDF TrueType point exceeds its coordinate budget");
                }
                target[i] = coordinate;
            }
        }

        /** Assembles a composite glyph with transforms and optional point attachment. / 변환과 선택 점 연결로 복합 글리프를 구성한다.
         * @param cursor cursor after the composite glyph header / 복합 글리프 헤더 뒤의 커서
         * @param depth current nesting depth / 현재 중첩 깊이
         * @return combined glyph geometry / 결합한 글리프 영역
         * @throws IOException on invalid flags, transforms or components / 플래그·변환·구성 요소 오류 시
         */
        private Geometry composite(Cursor cursor, int depth) throws IOException {
            Geometry result = new Geometry(0, 0);
            boolean instructions = false;
            int flags;
            // MORE_COMPONENTS가 끝날 때까지 구성 요소에 변환과 배치를 적용한다.
            do {
                flags = cursor.u16();
                int id = cursor.u16();
                boolean words = (flags & 1) != 0;
                boolean xy = (flags & 2) != 0;
                int first = cursor.argument(words, xy);
                int second = cursor.argument(words, xy);
                Transform transform = new Transform(cursor, flags);
                Geometry part = read(id, depth + 1);
                double dx;
                double dy;
                if (xy) {
                    dx = (flags & 0x0800) == 0 ? first : transform.horizontal(first, second);
                    dy = (flags & 0x0800) == 0 ? second : transform.vertical(first, second);
                } else {
                    if (first >= result.count || second >= part.count) {
                        throw cursor.error("Invalid PDF TrueType point attachment");
                    }
                    dx = result.x[first] - transform.horizontal(part.x[second], part.y[second]);
                    dy = result.y[first] - transform.vertical(part.x[second], part.y[second]);
                }
                result.append(part, transform, dx, dy, cursor);
                instructions |= (flags & 0x0100) != 0;
            } while ((flags & 0x0020) != 0);
            if (instructions) {
                cursor.skip(cursor.u16());
            }
            return result;
        }
    }

    /** Holds the point coordinates and contour ends before converting to Java2D. / Java2D로 변환하기 전 점 좌표와 윤곽 끝을 보관한다. */
    private static final class Geometry {
        /** Horizontal coordinates in glyph design units. / 글리프 설계 단위의 가로 좌표. */
        private double[] x;
        /** Vertical coordinates in glyph design units. / 글리프 설계 단위의 세로 좌표. */
        private double[] y;
        /** Point attributes including the on-curve bit. / 곡선 위 여부 비트를 포함한 점 속성. */
        private int[] flags;
        /** Last point index for each contour. / 각 윤곽의 마지막 점 색인. */
        private int[] ends;
        /** Number of positions used in the point arrays. / 점 배열에 사용한 위치 수. */
        private int count;
        /** Number of used contour end positions. / 사용한 윤곽 끝 위치 수. */
        private int contours;

        /** Allocates point and contour storage. / 점과 윤곽 저장소를 할당한다.
         * @param points point capacity / 점 저장 용량
         * @param contours contour capacity / 윤곽 저장 용량
         */
        Geometry(int points, int contours) {
            x = new double[points];
            y = new double[points];
            flags = new int[points];
            ends = new int[contours];
        }

        /** Appends and transforms one component without changing the source part. / 원본 구성 요소를 바꾸지 않고 구성 요소 하나를 변환해 덧붙인다.
         * @param part component coordinates / 구성 요소 좌표
         * @param matrix component linear transform / 구성 요소 선형 변환
         * @param dx horizontal translation / 가로 이동량
         * @param dy vertical translation / 세로 이동량
         * @param cursor diagnostic source cursor / 진단 원본 커서
         * @throws PdfException on excessive assembled points or coordinates / 합친 점 또는 좌표 초과 시
         */
        void append(Geometry part, Transform matrix, double dx, double dy, Cursor cursor) throws PdfException {
            int limit = count + part.count;
            if (limit > MAX_POINTS) {
                throw cursor.error("PDF TrueType composite glyph point limit");
            }
            if (limit > x.length) {
                int capacity = Math.min(MAX_POINTS, Math.max(limit, x.length * 2));
                x = Arrays.copyOf(x, capacity);
                y = Arrays.copyOf(y, capacity);
                flags = Arrays.copyOf(flags, capacity);
            }
            if (contours + part.contours > ends.length) {
                ends = Arrays.copyOf(ends, Math.min(MAX_POINTS, Math.max(contours + part.contours, ends.length * 2)));
            }
            // 선형 변환과 이동을 순서대로 적용하여 합친 글리프의 점 배열에 쓴다.
            for (int i = 0; i < part.count; i++) {
                double px = matrix.horizontal(part.x[i], part.y[i]) + dx;
                double py = matrix.vertical(part.x[i], part.y[i]) + dy;
                if (!(Math.abs(px) <= MAX_COORDINATE && Math.abs(py) <= MAX_COORDINATE)) {
                    throw cursor.error("PDF TrueType component transform exceeds its coordinate budget");
                }
                x[count + i] = px;
                y[count + i] = py;
                flags[count + i] = part.flags[i];
            }
            // 구성 요소의 윤곽 끝을 결합한 점 배열의 색인으로 바꾼다.
            for (int i = 0; i < part.contours; i++) {
                ends[contours++] = count + part.ends[i];
            }
            count = limit;
        }

        /** Constructs the closed quadratic contours at normalized PDF scale. / 정규 PDF 배율로 닫힌 2차 곡선 윤곽을 구성한다.
         * @param scale normalized size of one design unit / 설계 단위 하나의 정규화한 크기
         * @return normalized outline / 정규화한 외곽선
         */
        Path2D.Double path(double scale) {
            Path2D.Double result = new Path2D.Double();
            int first = 0;
            // 윤곽마다 독립된 닫힌 하위 경로를 만든다.
            for (int i = 0; i < contours; i++) {
                contour(result, first, ends[i], scale);
                first = ends[i] + 1;
            }
            return result;
        }

        /** Emits a single contour, inserting implied on-curve midpoints. / 암시 곡선 위 중간점을 넣어 윤곽 하나를 출력한다.
         * @param path receiving outline / 받는 외곽선
         * @param first first point of the contour / 윤곽의 첫 점
         * @param last final point of the contour / 윤곽의 마지막 점
         * @param scale normalized size of one design unit / 설계 단위 하나의 정규화 크기
         */
        private void contour(Path2D.Double path, int first, int last, double scale) {
            int from = first;
            int to = last;
            double startX;
            double startY;
            if ((flags[first] & 1) != 0) {
                startX = x[from];
                startY = y[from++];
            } else if ((flags[last] & 1) != 0) {
                startX = x[to];
                startY = y[to--];
            } else {
                startX = (x[first] + x[last]) / 2;
                startY = (y[first] + y[last]) / 2;
            }
            path.moveTo(startX * scale, startY * scale);
            int control = -1;
            // 연속한 두 곡선 밖 점 사이에 암시한 곡선 위 점을 배치한다.
            for (int i = from; i <= to; i++) {
                if ((flags[i] & 1) != 0) {
                    if (control < 0) {
                        path.lineTo(x[i] * scale, y[i] * scale);
                    } else {
                        path.quadTo(x[control] * scale, y[control] * scale, x[i] * scale, y[i] * scale);
                        control = -1;
                    }
                } else {
                    if (control >= 0) {
                        path.quadTo(x[control] * scale, y[control] * scale,
                                (x[control] + x[i]) * scale / 2, (y[control] + y[i]) * scale / 2);
                    }
                    control = i;
                }
            }
            if (control >= 0) {
                path.quadTo(x[control] * scale, y[control] * scale, startX * scale, startY * scale);
            }
            path.closePath();
        }
    }

    /** Linear TrueType component matrix consisting of signed 2.14 elements. / 부호 있는 2.14 성분의 선형 TrueType 구성 요소 행렬. */
    private static final class Transform {
        /** Horizontal multiplier for the source horizontal coordinate. / 원본 가로 좌표의 가로 배율. */
        private double a = 1;
        /** Vertical multiplier for the source horizontal coordinate. / 원본 가로 좌표의 세로 배율. */
        private double b;
        /** Horizontal multiplier for the source vertical coordinate. / 원본 세로 좌표의 가로 배율. */
        private double c;
        /** Vertical multiplier for the source vertical coordinate. / 원본 세로 좌표의 세로 배율. */
        private double d = 1;

        /** Reads the one selected composite transform form. / 선택한 복합 변환 형식 하나를 읽는다.
         * @param cursor cursor at the transform bytes / 변환 바이트의 커서
         * @param flags composite glyph flags / 복합 글리프 플래그
         * @throws PdfException on incompatible flags or missing values / 호환되지 않는 플래그 또는 값 누락 시
         */
        Transform(Cursor cursor, int flags) throws PdfException {
            if (Integer.bitCount(flags & 0x00C8) > 1 || (flags & 0x1800) == 0x1800) {
                throw cursor.error("Incompatible PDF TrueType component transforms");
            }
            if ((flags & 8) != 0) {
                a = d = cursor.s16() / 16384.0;
            } else if ((flags & 0x0040) != 0) {
                a = cursor.s16() / 16384.0;
                d = cursor.s16() / 16384.0;
            } else if ((flags & 0x0080) != 0) {
                a = cursor.s16() / 16384.0;
                b = cursor.s16() / 16384.0;
                c = cursor.s16() / 16384.0;
                d = cursor.s16() / 16384.0;
            }
        }

        /** Applies the matrix's horizontal component. / 행렬의 가로 성분을 적용한다.
         * @param x source horizontal coordinate / 원본 가로 좌표
         * @param y source vertical coordinate / 원본 세로 좌표
         * @return transformed horizontal coordinate / 변환한 가로 좌표
         */
        double horizontal(double x, double y) {
            return a * x + c * y;
        }

        /** Applies the matrix's vertical component. / 행렬의 세로 성분을 적용한다.
         * @param x source horizontal coordinate / 원본 가로 좌표
         * @param y source vertical coordinate / 원본 세로 좌표
         * @return transformed vertical coordinate / 변환한 세로 좌표
         */
        double vertical(double x, double y) {
            return b * x + d * y;
        }
    }

    /** Reads successive fields from a bounded glyf record. / 경계 제한 glyf 레코드에서 연속 필드를 읽는다. */
    private static final class Cursor {
        /** Bounded source glyph record. / 범위를 제한한 원본 글리프 레코드. */
        final PdfSfnt.Table table;
        /** Next byte offset in the glyph record. / 글리프 레코드에서 다음 바이트 오프셋. */
        private int position;

        /** Creates a cursor at the first byte after the glyph header. / 글리프 헤더 뒤 첫 바이트에 커서를 만든다.
         * @param table source glyph / 원본 글리프
         * @param position initial offset / 초기 오프셋
         */
        Cursor(PdfSfnt.Table table, int position) {
            this.table = table;
            this.position = position;
        }

        /** Reads an unsigned byte and advances. / 부호 없는 바이트를 읽고 전진한다.
         * @return unsigned byte value / 부호 없는 바이트 값
         * @throws PdfException if the glyph is truncated / 글리프가 잘렸을 때
         */
        int u8() throws PdfException {
            return table.u8(position++);
        }

        /** Reads an unsigned word and advances. / 부호 없는 워드를 읽고 전진한다.
         * @return unsigned word value / 부호 없는 워드 값
         * @throws PdfException if the glyph is truncated / 글리프가 잘렸을 때
         */
        int u16() throws PdfException {
            int value = table.u16(position);
            position += 2;
            return value;
        }

        /** Reads a signed word and advances. / 부호 있는 워드를 읽고 전진한다.
         * @return signed word value / 부호 있는 워드 값
         * @throws PdfException if the glyph is truncated / 글리프가 잘렸을 때
         */
        int s16() throws PdfException {
            return (short) u16();
        }

        /** Reads an optionally signed composite argument. / 선택적으로 부호 있는 복합 구성 인수를 읽는다.
         * @param words whether the argument occupies a word / 인수가 워드를 차지하는지 여부
         * @param signed whether the argument is a signed translation / 인수가 부호 있는 이동량인지 여부
         * @return parsed argument / 해석한 인수
         * @throws PdfException if the glyph is truncated / 글리프가 잘렸을 때
         */
        int argument(boolean words, boolean signed) throws PdfException {
            int value = words ? u16() : u8();
            return signed ? (words ? (short) value : (byte) value) : value;
        }

        /** Validates and passes over grid-fitting bytecode. / 격자 맞춤 바이트코드 구간을 검증하고 건너뛴다.
         * @param count number of instruction bytes / 명령 바이트 수
         * @throws PdfException if the glyph is truncated / 글리프가 잘렸을 때
         */
        void skip(int count) throws PdfException {
            table.check(position, count);
            position += count;
        }

        /** Returns a glyph format error associated with the input location. / 입력 위치에 연결한 글리프 형식 오류를 반환한다.
         * @param diagnostic error message / 오류 메시지
         * @return invalid-format exception / 형식 오류 예외
         */
        PdfException error(String diagnostic) {
            return PdfLexer.error(diagnostic, table.offset + position);
        }
    }
}
