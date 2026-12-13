package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.BitSet;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import javax.swing.JComponent;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

/** Lays out consecutive pages and paints a bounded cache of their visible rasters. / 연속 쪽을 배치하고 가시 래스터의 제한된 캐시를 그린다. */
final class PdfViewerCanvas extends JComponent implements Scrollable {
    /** Swing serialization identifier. / Swing 직렬화 식별자. */
    private static final long serialVersionUID = 1L;
    /** Space around and between pages in display pixels. / 쪽 사이와 주위의 표시 화소 여백. */
    static final int GAP = 16;
    /** Largest single display dimension for useful integer scrolling. / 정수 스크롤에 사용하는 한 쪽의 최대 표시 치수. */
    private static final int MAX_DISPLAY = 24000;
    /** Neutral surround for the document paper. / 문서의 용지 주위에 쓰는 중립색. */
    private static final Color SURROUND = new Color(55, 58, 62);
    /** Byte limit for retained rasters in one viewport. / 뷰포트 하나에 보관할 래스터의 바이트 한도. */
    private static final long CACHE_BYTES = Math.min(16L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 5);

    /** Work queue shared with source opening. / 원본 열기와 공유하는 작업 큐. */
    private final ExecutorService worker;
    /** Least-recently-used page images of the current size. / 현재 크기로 보관하는 최근 접근 순서의 쪽 이미지. */
    private final Map<Integer, BufferedImage> cache = new LinkedHashMap<Integer, BufferedImage>(8, .75f, true);
    /** Pages with a drawing failure in this size generation. / 현재 크기 세대에서 그리기를 실패한 쪽. */
    private final BitSet failed = new BitSet();
    /** Engine for the document currently laid out. / 현재 배치한 문서의 엔진. */
    private PdfPageRenderer renderer;
    /** Ordered physical page dimensions and crop bounds. / 순서가 있는 물리 쪽 치수와 크롭 경계. */
    private List<PdfCatalog.Page> pages = Collections.emptyList();
    /** Page rectangles with centered x resolved during painting. / 그리기 중 가운데 x를 구하는 쪽 사각형 목록. */
    private Rectangle[] boxes = new Rectangle[0];
    /** Preferred display extent including paper margins. / 용지 여백을 포함한 기본 표시 영역. */
    private Dimension preferred = new Dimension(1, 1);
    /** Current magnification of display geometry. / 표시 영역의 현재 배율. */
    private double zoom = 1;
    /** Estimated cache bytes. / 추정 캐시 바이트 수. */
    private long bytes;
    /** Single outstanding rendering task. / 아직 끝나지 않은 그리기 작업 하나. */
    private Future<?> task;
    /** Page chosen for the outstanding task. / 끝나지 않은 작업에서 선택한 쪽. */
    private int pending = -1;
    /** Invalidates asynchronously returned results after a view change. / 화면 변경 뒤 비동기 결과를 무효화하는 세대. */
    private long generation;

    /** Creates an empty canvas attached to a document worker. / 문서 작업 스레드에 연결한 빈 캔버스를 만든다.
     * @param worker viewer-owned queue / 뷰어가 소유한 큐
     */
    PdfViewerCanvas(ExecutorService worker) {
        this.worker = worker;
        setOpaque(true);
        setBackground(SURROUND);
    }

    /** Reflows the pages when a new document or new magnification is selected. / 새 문서나 새 배율을 선택할 때 쪽을 다시 배치한다.
     * @param selected current PDF renderer, or null / 현재 PDF 렌더러 또는 null
     * @param scale pixels per PDF point / PDF 포인트당 화소 수
     */
    void configure(PdfPageRenderer selected, double scale) {
        if (renderer == selected && zoom == scale) {
            return;
        }
        cancel();
        clearImages();
        failed.clear();
        renderer = selected;
        zoom = scale;
        pages = selected == null ? Collections.<PdfCatalog.Page>emptyList() : selected.catalog().pages();
        boxes = new Rectangle[pages.size()];
        int widest = 1;
        int top = GAP;
        // 정렬할 가로 위치를 제외한 쪽 배치를 위에서부터 구성한다.
        for (int i = 0; i < boxes.length; i++) {
            Dimension size = displaySize(pages.get(i), scale);
            boxes[i] = new Rectangle(0, top, size.width, size.height);
            top += size.height + GAP;
            widest = Math.max(widest, size.width);
        }
        preferred = new Dimension(widest + 2 * GAP, top);
        revalidate();
        repaint();
    }

    /** Provides the display geometry of a single page. / 쪽 하나의 표시 영역을 반환한다.
     * @param index zero-based page index / 0부터 시작하는 쪽 번호
     * @return rectangle centered in the canvas / 캔버스 가운데의 쪽 사각형
     */
    Rectangle pageBounds(int index) {
        Rectangle bounds = new Rectangle(boxes[index]);
        bounds.x = (Math.max(getWidth(), preferred.width) - bounds.width) / 2;
        return bounds;
    }

    /** Returns the displayed geometry scale after limiting exceptionally large pages. / 예외적으로 큰 쪽에 한도를 적용한 표시 영역 배율을 반환한다.
     * @param index zero-based page index / 0부터 시작하는 쪽 번호
     * @return page display zoom / 쪽 표시 확대율
     */
    double displayZoom(int index) {
        PdfCatalog.Page page = pages.get(index);
        return displayScale(page, zoom) / page.userUnit;
    }

    /** Finds the first page whose bottom is below the viewport position. / 아래쪽 경계가 뷰포트 위치보다 밑에 있는 첫 쪽을 찾는다.
     * @param y vertical canvas position / 캔버스 세로 위치
     * @return zero-based page index or -1 for an empty view / 0부터 시작하는 번호 또는 빈 화면이면 -1
     */
    int pageAt(int y) {
        int low = 0;
        int high = boxes.length;
        // 쪽의 세로 순서를 이용해 긴 문서에서도 보이는 쪽을 직접 찾는다.
        while (low < high) {
            int mid = (low + high) / 2;
            Rectangle box = boxes[mid];
            if (box.y + box.height <= y) {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        return Math.min(low, boxes.length - 1);
    }

    /** Paints cached images and schedules a missing visible page. / 캐시에 있는 이미지를 그리고 빠진 가시 쪽을 예약한다.
     * @param graphics Swing paint target / Swing 그리기 대상
     */
    protected void paintComponent(Graphics graphics) {
        Rectangle clip = graphics.getClipBounds();
        if (clip == null) {
            clip = new Rectangle(0, 0, getWidth(), getHeight());
        }
        graphics.setColor(getBackground());
        graphics.fillRect(clip.x, clip.y, clip.width, clip.height);
        int first = pageAt(clip.y);
        if (first < 0) {
            return;
        }
        Rectangle visible = getVisibleRect();
        // 화면과 겹치는 쪽만 확인하고 사용자에게 보이는 누락 이미지를 한 장씩 요청한다.
        for (int index = first; index < boxes.length && boxes[index].y < clip.y + clip.height; index++) {
            Rectangle bounds = pageBounds(index);
            BufferedImage image = cache.get(Integer.valueOf(index));
            if (image != null) {
                graphics.drawImage(image, bounds.x, bounds.y, bounds.width, bounds.height, null);
                continue;
            }
            graphics.setColor(Color.WHITE);
            graphics.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
            if (failed.get(index)) {
                graphics.setColor(Color.DARK_GRAY);
                graphics.drawString("Unable to display PDF page", bounds.x + 12, bounds.y + 24);
            } else {
                request(index, visible);
            }
        }
    }

    /** Queues one visible page with a raster scale that fits the cache and engine limits. / 캐시와 엔진 한도에 맞는 래스터 배율로 가시 쪽 하나를 예약한다.
     * @param index zero-based page index / 0부터 시작하는 쪽 번호
     * @param visible current visible canvas rectangle / 현재 보이는 캔버스 사각형
     */
    private void request(final int index, Rectangle visible) {
        if (pending >= 0) {
            if (pending == index || pageBounds(pending).intersects(visible)) {
                return;
            }
            cancel();
        }
        final PdfPageRenderer current = renderer;
        int visiblePages = pageAt(visible.y + Math.max(0, visible.height - 1)) - pageAt(visible.y) + 1;
        final double scale = PdfPageRenderer.fitRaster(pages.get(index), zoom, CACHE_BYTES / (4 * (Math.max(4, visiblePages) + 1)));
        final long ticket = generation;
        pending = index;
        task = worker.submit(new Runnable() {
            /** Renders one page and publishes its result back to Swing. / 쪽 하나를 그려 Swing으로 결과를 돌려보낸다. */
            public void run() {
                BufferedImage image = null;
                try {
                    image = current.render(index, scale);
                } catch (IOException ignored) {
                    // 입출력 오류를 자리 표시로 표시한다. 취소한 작업은 세대 검증에서 무시한다.
                } finally {
                    rendered(index, ticket, image);
                }
            }
        });
    }

    /** Publishes one completed raster if it still belongs to the viewport. / 완성한 래스터가 아직 뷰포트에 속할 때만 확정한다.
     * @param index rendered page index / 그린 쪽 번호
     * @param ticket request generation / 요청 세대
     * @param image rendered image or null on failure / 그린 이미지 또는 실패 시 null
     */
    private void rendered(final int index, final long ticket, final BufferedImage image) {
        SwingUtilities.invokeLater(new Runnable() {
            /** Accepts or discards a background raster on the event thread. / 이벤트 스레드에서 백그라운드 래스터를 인수하거나 버린다. */
            public void run() {
                if (ticket != generation) {
                    if (image != null) {
                        image.flush();
                    }
                    return;
                }
                task = null;
                pending = -1;
                if (image == null) {
                    failed.set(index);
                } else {
                    retain(index, image);
                }
                repaint();
            }
        });
    }

    /** Keeps the raster while evicting older pages before the cache grows past its budget. / 캐시가 한도를 넘기 전에 오래된 쪽을 제거하며 래스터를 보관한다.
     * @param index rendered page index / 그린 쪽 번호
     * @param image decoded raster / 해석한 래스터
     */
    private void retain(int index, BufferedImage image) {
        long required = rasterBytes(image);
        // 뷰포트가 여러 쪽을 번갈아 그려도 가장 최근에 사용한 쪽을 남긴다.
        while (!cache.isEmpty() && bytes + required > CACHE_BYTES) {
            BufferedImage removed = cache.remove(cache.keySet().iterator().next());
            bytes -= rasterBytes(removed);
            removed.flush();
        }
        cache.put(Integer.valueOf(index), image);
        bytes += required;
    }

    /** Measures retained storage for a 32-bit raster. / 32비트 래스터의 보관 크기를 계산한다.
     * @param image PDF raster / PDF 래스터
     * @return raster bytes / 래스터 바이트 수
     */
    private static long rasterBytes(BufferedImage image) {
        return 4L * image.getWidth() * image.getHeight();
    }

    /** Cancels the outstanding raster task and invalidates pending delivery. / 끝나지 않은 래스터 작업을 취소하고 대기 결과를 무효화한다. */
    private void cancel() {
        generation++;
        if (task != null) {
            task.cancel(true);
            task = null;
        }
        pending = -1;
    }

    /** Releases all retained raster images. / 보관한 래스터 이미지 전부를 해제한다. */
    private void clearImages() {
        // 이전 배율의 이미지가 메모리에 남지 않게 그래픽 자원을 해제한다.
        for (BufferedImage image : cache.values()) {
            image.flush();
        }
        cache.clear();
        bytes = 0;
    }

    /** Returns the width and height of the cropped, rotated page at a display zoom. / 크롭과 회전을 적용한 쪽의 표시 너비와 높이를 반환한다.
     * @param page parsed PDF page / 해석한 PDF 쪽
     * @param zoom display magnification / 표시 확대율
     * @return display dimensions / 표시 치수
     */
    static Dimension displaySize(PdfCatalog.Page page, double zoom) {
        double width = page.cropBox.right - page.cropBox.left;
        double height = page.cropBox.top - page.cropBox.bottom;
        double scale = displayScale(page, zoom);
        boolean turned = page.rotation == 90 || page.rotation == 270;
        return new Dimension(Math.max(1, (int) Math.ceil((turned ? height : width) * scale)),
                Math.max(1, (int) Math.ceil((turned ? width : height) * scale)));
    }

    /** Limits the combined display scale without changing the aspect ratio. / 가로세로 비를 유지하면서 결합 표시 배율에 한도를 적용한다.
     * @param page page geometry / 쪽 영역
     * @param zoom display magnification / 표시 확대율
     * @return output pixels per PDF user coordinate / PDF 사용자 좌표당 출력 화소
     */
    private static double displayScale(PdfCatalog.Page page, double zoom) {
        double extent = Math.max(page.cropBox.right - page.cropBox.left, page.cropBox.top - page.cropBox.bottom);
        return Math.min(zoom * page.userUnit, MAX_DISPLAY / extent);
    }

    /** Returns the display extent of all pages. / 모든 쪽의 표시 영역을 반환한다.
     * @return preferred canvas size / 기본 캔버스 크기
     */
    public Dimension getPreferredSize() {
        return new Dimension(preferred);
    }

    /** Returns an initial viewport extent. / 초기 뷰포트 영역을 반환한다.
     * @return preferred viewport size / 기본 뷰포트 크기
     */
    public Dimension getPreferredScrollableViewportSize() {
        return new Dimension(650, 500);
    }

    /** Returns a keyboard or scrollbar unit. / 키보드나 스크롤 막대 단위를 반환한다.
     * @param visible visible viewport / 가시 뷰포트
     * @param orientation axis / 축
     * @param direction scroll direction / 스크롤 방향
     * @return unit pixels / 단위 화소 수
     */
    public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
        return 32;
    }

    /** Returns nearly one viewport of movement. / 뷰포트 한 칸에 가까운 이동량을 반환한다.
     * @param visible visible viewport / 가시 뷰포트
     * @param orientation axis / 축
     * @param direction scroll direction / 스크롤 방향
     * @return movement in pixels / 화소 단위 이동량
     */
    public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
        return Math.max(32, (orientation == SwingConstants.VERTICAL ? visible.height : visible.width) - 32);
    }

    /** Fills extra horizontal viewport space around narrow pages. / 좁은 쪽 주위의 추가 가로 뷰포트 영역을 채운다.
     * @return whether to match viewport width / 뷰포트 너비에 맞추는지 여부
     */
    public boolean getScrollableTracksViewportWidth() {
        return getParent() != null && getParent().getWidth() >= preferred.width;
    }

    /** Allows scrolling across the full stacked document height. / 쌓은 문서 높이 전체를 스크롤할 수 있게 한다.
     * @return false to preserve independent document height / 독립적인 문서 높이를 유지하도록 false
     */
    public boolean getScrollableTracksViewportHeight() {
        return false;
    }
}
