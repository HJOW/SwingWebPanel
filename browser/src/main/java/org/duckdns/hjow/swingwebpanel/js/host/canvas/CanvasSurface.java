package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;

/**
 * The drawing surface of one <code>canvas</code> element: its bitmap, its 2D context (created by the first <code>getContext("2d")</code>), the
 * origin-clean flag and the change tracking for the renderer. The script thread draws through the context; the renderer reads an immutable
 * snapshot with {@link #snapshot()}, a copy of the pixels that is made only when something changed since the last snapshot (so an unchanged
 * canvas costs nothing per frame and a changing one costs one copy per rendered frame). One change notification is sent per snapshot, however many
 * drawing calls happened in between. All methods are synchronized on the surface, and the script bindings hold the same monitor while a context
 * method runs.
 * <p>
 * <code>canvas</code> 요소 하나의 그리기 표면: 비트맵, 2D 컨텍스트(첫 <code>getContext("2d")</code> 가 만든다), origin-clean 표시, 렌더러를 위한 변경 추적.
 * 스크립트 스레드는 컨텍스트로 그리고, 렌더러는 {@link #snapshot()} 으로 불변 스냅샷을 읽는다. 스냅샷은 마지막 스냅샷 이후 무언가 바뀌었을 때만 화소를
 * 복사해 만들므로(바뀌지 않은 캔버스는 프레임마다 비용이 없고 바뀌는 캔버스는 그려진 프레임마다 복사 한 번이 든다) 그 사이에 그리기 호출이 몇 번이든
 * 변경 알림은 스냅샷마다 한 번만 보낸다. 모든 메서드는 표면에서 동기화하며, 스크립트 연결은 컨텍스트 메서드가 도는 동안 같은 모니터를 잡는다.
 */
public final class CanvasSurface {

    /**
     * The receiver of change notifications.
     * <p>
     * 변경 알림을 받는 쪽.
     */
    public interface Listener {
        /**
         * Called (possibly from the script thread, while the surface is locked, so it must only post work) when the picture changed after
         * the last snapshot.
         * <p>
         * 마지막 스냅샷 뒤 그림이 바뀌었을 때 불린다(스크립트 스레드에서 표면이 잠긴 채 불릴 수 있으므로 작업을 올리기만 해야 한다).
         */
        void surfaceChanged();
    }

    /**
     * The width of the bitmap that the canvas attributes ask for.
     * <p>
     * 캔버스 속성이 요구하는 비트맵 너비.
     */
    private int width;

    /**
     * The height of the bitmap that the canvas attributes ask for.
     * <p>
     * 캔버스 속성이 요구하는 비트맵 높이.
     */
    private int height;

    /**
     * The bitmap, never null (possibly empty).
     * <p>
     * 비트맵. null 이 아니다(비어 있을 수 있음).
     */
    private CanvasBitmap bitmap;

    /**
     * The 2D context, null until the script asked for it.
     * <p>
     * 2D 컨텍스트. 스크립트가 요청하기 전에는 null.
     */
    private Context2D context;

    /** The mutually exclusive bitmap rendering context, if selected. / 비트맵 표시 모드를 선택했을 때의 컨텍스트. */
    private BitmapRenderingContext bitmapContext;

    /** Optional accelerated context. / 선택형 가속 컨텍스트다. */
    private CanvasGraphics graphics;

    /** Selected WebGL state, independent of its script wrapper. / 스크립트 래퍼와 분리된 WebGL 상태다. */
    WebGLContext webgl;

    /** Whether the requested dimensions fit the signed coordinates of this surface.
     * 요청한 크기를 이 표면의 부호 있는 좌표로 나타낼 수 있는지 확인한다.
     * @return false for saturated OffscreenCanvas sizes / OffscreenCanvas 크기가 포화되면 거짓 */
    synchronized boolean scalable() {
        return width >= 0 && height >= 0 && width < Integer.MAX_VALUE && height < Integer.MAX_VALUE;
    }

    /** Scales one axis with a common factor and bounds device storage.
     * 공통 배율로 한 축의 장치 저장 크기를 제한한다.
     * @param axis requested dimension / 요청한 크기
     * @return actual device dimension / 실제 장치 크기 */
    private int drawingSize(int axis) {
        int longest = Math.max(width, height);
        return Math.max(1, longest <= 4096 ? axis : (int) ((long) axis * 4096 / longest));
    }

    /** Returns the actual WebGL buffer width. / 실제 WebGL 버퍼 너비를 반환한다.
     * @return device width / 장치 너비 */
    synchronized int drawingWidth() { return drawingSize(width); }

    /** Returns the actual WebGL buffer height. / 실제 WebGL 버퍼 높이를 반환한다.
     * @return device height / 장치 높이 */
    synchronized int drawingHeight() { return drawingSize(height); }

    /** Allocates only the visible pixel copy of a bounded device.
     * 제한한 장치의 표시 화소 복사본만 할당한다.
     * @return presentation bitmap / 표시 비트맵 */
    private CanvasBitmap deviceBitmap() {
        if (!scalable() || width == 0 || height == 0) return new CanvasBitmap(0, 0);
        return new CanvasBitmap(drawingWidth(), drawingHeight());
    }

    /** Adopts an isolated device only on an unclaimed surface. / 미선택 표면에만 독립 장치를 연결한다.
     * @param device new device of matching dimensions / 같은 크기의 새 장치
     * @param alpha allow transparency / 투명도 허용
     * @param premultiplied use premultiplied colors / 알파를 미리 곱한 색 사용
     * @return adopted context or null / 연결한 컨텍스트 또는 null */
    public synchronized CanvasGraphics attachGraphics(org.duckdns.hjow.swingwebpanel.NativeBridgeProvider.Surface device,
            boolean alpha, boolean premultiplied) {
        if (device == null) return null;
        if (disposed || hasContext() || !scalable()) {
            device.close();
            return null;
        }
        if (bitmap.getWidth() != drawingWidth() || bitmap.getHeight() != drawingHeight()) {
            bitmap.dispose();
            bitmap = deviceBitmap();
        }
        graphics = new CanvasGraphics(this, device, premultiplied);
        setOpaque(!alpha);
        return graphics;
    }

    /** Returns the selected graphics mode. / 선택한 그래픽 모드를 반환한다.
     * @return accelerated context or null / 가속 컨텍스트 또는 null */
    synchronized CanvasGraphics graphics() { return graphics; }

    /** The transferred immutable picture, or null in blank mode. / 넘어온 불변 그림. 빈 비트맵 모드이면 null. */
    private CanvasImage transferredImage;

    /**
     * The view that shares the pixels of {@link #bitmap}, kept while other canvases draw this one, or null.
     * <p>
     * {@link #bitmap} 의 화소를 공유하는 보기. 다른 캔버스가 이 캔버스를 그리는 동안 보관하며 없으면 null.
     */
    private CanvasImage shared;

    /**
     * False once a pixel that scripts must not read was drawn.
     * <p>
     * 스크립트가 읽으면 안 되는 화소가 그려진 뒤에는 false.
     */
    private boolean originClean = true;

    /**
     * Incremented whenever the picture or the size changes.
     * <p>
     * 그림이나 크기가 바뀔 때마다 증가한다.
     */
    private long version;

    /**
     * The version that {@link #cached} was made from.
     * <p>
     * {@link #cached} 를 만든 버전.
     */
    private long cachedVersion = -1;

    /**
     * The last snapshot.
     * <p>
     * 마지막 스냅샷.
     */
    private DecodedImage cached;

    /**
     * True after a notification was sent and until the next snapshot.
     * <p>
     * 알림을 보낸 뒤 다음 스냅샷까지 true.
     */
    private boolean notified;

    /**
     * True after {@link #dispose()}.
     * <p>
     * {@link #dispose()} 뒤에는 true.
     */
    private boolean disposed;

    /**
     * The receiver of change notifications, or null.
     * <p>
     * 변경 알림을 받는 쪽. 없으면 null.
     */
    private Listener listener;

    /**
     * The owner (weakly held), or null.
     * <p>
     * 소유자(약하게 잡음). 없으면 null.
     */
    private java.lang.ref.WeakReference<Object> owner;

    /**
     * The owner that this surface keeps alive (an <code>OffscreenCanvas</code>: the context of such a canvas must be able to name it as long as
     * the context lives), or null.
     * <p>
     * 이 표면이 살려 두는 소유자(<code>OffscreenCanvas</code>: 그런 캔버스의 컨텍스트는 자신이 살아 있는 동안 캔버스를 알려 줄 수 있어야 한다). 없으면 null.
     */
    private Object strongOwner;

    /**
     * Creates a surface with a bitmap of a size.
     * <p>
     * 크기가 정해진 비트맵을 가진 표면을 만든다.
     *
     * @param width    width in pixels / 너비(화소)
     * @param height   height in pixels / 높이(화소)
     * @param listener the receiver of change notifications, or null / 변경 알림을 받는 쪽. 없으면 null
     */
    public CanvasSurface(int width, int height, Listener listener) {
        this.width = width;
        this.height = height;
        this.listener = listener;
        this.bitmap = new CanvasBitmap(width, height);
    }

    /**
     * Remembers the object that owns the surface (the <code>canvas</code> element) without keeping it alive.
     * <p>
     * 표면을 소유한 객체(<code>canvas</code> 요소)를 살려 두지 않고 기억한다.
     *
     * @param o the owner / 소유자
     */
    public synchronized void setOwner(Object o) {
        owner = new java.lang.ref.WeakReference<Object>(o);
    }

    /**
     * Returns the owner, or null if it was collected.
     * <p>
     * 소유자를 반환한다. 수거되었으면 null.
     *
     * @return the owner or null / 소유자 또는 null
     */
    public synchronized Object getOwner() {
        if (strongOwner != null) {
            return strongOwner;
        }
        return owner == null ? null : owner.get();
    }

    /**
     * Remembers the object that owns the surface and keeps it alive (for an <code>OffscreenCanvas</code>, which has no element that something
     * else holds).
     * <p>
     * 표면을 소유한 객체를 기억하고 살려 둔다(다른 것이 붙잡고 있는 요소가 없는 <code>OffscreenCanvas</code> 용).
     *
     * @param o the owner / 소유자
     */
    synchronized void setStrongOwner(Object o) {
        strongOwner = o;
    }

    /**
     * Replaces the picture by a blank one of the same size (transparent black, or opaque black for an opaque canvas) without touching the state
     * of the context; <code>OffscreenCanvas.transferToImageBitmap()</code> does it after it took the picture.
     * <p>
     * 컨텍스트의 상태를 건드리지 않고 그림을 같은 크기의 빈 것(투명한 검정. 불투명 캔버스는 불투명한 검정)으로 바꾼다. <code>OffscreenCanvas.transferToImageBitmap()</code>
     * 이 그림을 가져간 뒤 이렇게 한다.
     */
    synchronized void blank() {
        // 비트맵 컨텍스트에 전달된 화소는 다른 래퍼와 공유될 수 있어 새 빈 그림으로 교체한다.
        if (bitmapContext != null) {
            replaceImage(null);
            return;
        }
        if (disposed || bitmap.isEmpty()) {
            return;
        }
        if (graphics != null) graphics.reset();
        bitmap.clear();
        // 불투명한 캔버스는 불투명한 검정으로 다시 시작한다.
        if (opaque) {
            bitmap.fillOpaqueBlack();
        }
        markChanged();
    }

    /**
     * Returns the width that the canvas asks for.
     * <p>
     * 캔버스가 요구하는 너비를 반환한다.
     *
     * @return width in pixels / 너비(화소)
     */
    public synchronized int getWidth() {
        return width;
    }

    /**
     * Returns the height that the canvas asks for.
     * <p>
     * 캔버스가 요구하는 높이를 반환한다.
     *
     * @return height in pixels / 높이(화소)
     */
    public synchronized int getHeight() {
        return height;
    }

    /** Looks up a bitmap region at a fractional position in the displayed content. / 표시 콘텐츠의 비례 좌표에서 비트맵 영역을 조회한다. */
    synchronized String hitRegionAt(double fractionX, double fractionY) {
        if (context == null || fractionX < 0 || fractionY < 0 || fractionX >= 1 || fractionY >= 1) {
            return null;
        }
        return context.hitRegionAt(Math.floor(fractionX * width) + 0.5, Math.floor(fractionY * height) + 0.5);
    }

    /**
     * Returns the bitmap.
     * <p>
     * 비트맵을 반환한다.
     *
     * @return the bitmap / 비트맵
     */
    synchronized CanvasBitmap bitmap() {
        return bitmap;
    }

    /**
     * Returns the 2D context, creating it at the first call.
     * <p>
     * 2D 컨텍스트를 반환한다. 처음 부를 때 만든다.
     *
     * @return the context / 컨텍스트
     */
    public synchronized Context2D getContext() {
        if (graphics != null || bitmapContext != null || disposed) return null;
        if (context == null) {
            context = new Context2D(this);
        }
        return context;
    }

    /**
     * Tells whether the 2D context exists.
     * <p>
     * 2D 컨텍스트가 있는지 알려 준다.
     *
     * @return true after the first {@link #getContext()} / 첫 {@link #getContext()} 뒤에는 true
     */
    public synchronized boolean hasContext() {
        return context != null || bitmapContext != null || graphics != null;
    }

    /** Gets the bitmap context without selecting a context mode. / 컨텍스트 모드를 선택하지 않고 비트맵 컨텍스트를 얻는다.
     * @return existing bitmap context or null / 기존 비트맵 컨텍스트 또는 null */
    synchronized BitmapRenderingContext bitmapContext() {
        return bitmapContext;
    }

    /** Selects bitmap rendering while the canvas still has no context. / 아직 컨텍스트가 없는 캔버스의 비트맵 표시 모드를 선택한다.
     * @param alpha whether the bitmap preserves transparency / 비트맵 투명도 보존 여부
     * @return bitmap context or null if a 2D context already exists / 비트맵 컨텍스트. 2D 컨텍스트가 이미 있으면 null */
    synchronized BitmapRenderingContext selectBitmapContext(boolean alpha) {
        // 속성을 읽는 동안 다른 getContext가 먼저 모드를 정했을 수 있다.
        if (context != null || graphics != null || disposed) {
            return null;
        }
        if (bitmapContext == null) {
            bitmapContext = new BitmapRenderingContext(this);
            setOpaque(!alpha);
        }
        return bitmapContext;
    }

    /** Installs the bitmap renderer's output picture and origin flag. / 비트맵 표시 컨텍스트의 출력 그림과 오리진 표시를 설정한다.
     * @param image immutable source, or null to restore a clean blank bitmap / 불변 원본. 깨끗한 빈 비트맵으로 바꾸려면 null */
    synchronized void replaceImage(CanvasImage image) {
        if (disposed) {
            return;
        }
        // 불투명 합성에는 새 배열을 쓰고 투명 모드에서는 전달된 화소 배열을 그대로 참조한다.
        if (image != null && opaque) {
            int[] pixels = image.getPixels().clone();
            CanvasBitmap.flattenOverBlack(pixels);
            image = new CanvasImage(image.getWidth(), image.getHeight(), pixels, image.isOriginClean());
        }
        bitmap.dispose();
        transferredImage = image;
        bitmap = image == null ? new CanvasBitmap(width, height) : new CanvasBitmap(0, 0);
        if (image == null && opaque) {
            bitmap.fillOpaqueBlack();
        }
        originClean = image == null || image.isOriginClean();
        markChanged();
    }

    /** Checks for zero dimensions of the active image. / 현재 출력 그림의 크기가 0인지 검사한다.
     * @return true if either active dimension is zero / 한 치수가 0이면 true */
    synchronized boolean hasZeroImageSize() {
        return transferredImage == null && (width == 0 || height == 0);
    }

    /**
     * Resets the bitmap and 2D state even for repeated values. WebGL keeps the context state and
     * replaces its drawing buffer only on an actual size change.
     * <p>
     * 2D는 같은 크기로 지정해도 비트맵과 상태를 초기화한다. WebGL은 컨텍스트 상태를 유지하고
     * 실제로 크기가 달라졌을 때만 그리기 버퍼를 교체한다.
     *
     * @param w new width in pixels / 새 너비(화소)
     * @param h new height in pixels / 새 높이(화소)
     */
    public synchronized void resize(int w, int h) {
        if (disposed) {
            return;
        }
        // WebGL은 실제 크기가 같으면 색·깊이·스텐실을 유지한다. 2D는 같은 값도 초기화한다.
        if (graphics != null && width == w && height == h) return;
        width = w;
        height = h;
        // HTML canvas의 유효한 전달 그림은 콘텐츠 속성이 바뀌어도 유지된다.
        if (transferredImage != null && !(getOwner() instanceof OffscreenCanvasValue)) {
            return;
        }
        transferredImage = null;
        bitmap.dispose();
        bitmap = graphics == null ? new CanvasBitmap(w, h) : deviceBitmap();
        if (graphics != null) graphics.reset();
        originClean = true;
        // 불투명 캔버스는 새 비트맵도 불투명한 검정으로 시작한다.
        if (opaque) {
            bitmap.fillOpaqueBlack();
        }
        if (context != null) {
            context.resetState();
        }
        markChanged();
    }

    /**
     * Tells whether scripts may read the pixels back (<code>getImageData</code>, <code>toDataURL</code>, <code>toBlob</code>).
     * <p>
     * 스크립트가 화소를 다시 읽어도 되는지(<code>getImageData</code>, <code>toDataURL</code>, <code>toBlob</code>) 알려 준다.
     *
     * @return true while the canvas is origin-clean / 캔버스가 origin-clean 인 동안 true
     */
    public synchronized boolean isOriginClean() {
        return originClean;
    }

    /**
     * Marks the canvas as tainted: it drew pixels of another origin, so reading back is no longer allowed. The flag is reset by
     * {@link #resize(int, int)} only.
     * <p>
     * 캔버스를 오염된 것으로 표시한다: 다른 오리진의 화소를 그렸으므로 더 이상 읽어 올 수 없다. 표시는 {@link #resize(int, int)} 만 지운다.
     */
    synchronized void taint() {
        originClean = false;
    }

    /**
     * Records that the picture changed and tells the listener once until the next snapshot.
     * <p>
     * 그림이 바뀌었음을 기록하고 다음 스냅샷까지 리스너에 한 번만 알린다.
     */
    synchronized void markChanged() {
        version++;
        if (!notified && !disposed) {
            notified = true;
            // 알림은 작업을 올리기만 하는 리스너가 처리한다.
            if (listener != null) {
                listener.surfaceChanged();
            }
        }
    }

    /**
     * Returns an immutable copy of the current picture for the renderer, or the previous copy when nothing changed.
     * <p>
     * 렌더러를 위한 현재 그림의 불변 복사본을 반환한다. 바뀐 것이 없으면 이전 복사본을 반환한다.
     *
     * @return the snapshot, or null if nothing was ever drawn (no context), the bitmap is empty or the surface was disposed / 스냅샷. 그린 적이 없거나(컨텍스트 없음) 비트맵이 비었거나 표면이 폐기되었으면 null
     */
    public synchronized DecodedImage snapshot() {
        notified = false;
        if (disposed || !hasContext() || (transferredImage == null && bitmap.isEmpty())) {
            return null;
        }
        flattenIfOpaque();
        if (cached == null || cachedVersion != version) {
            cached = transferredImage == null ? bitmap.snapshot()
                    : new DecodedImage(transferredImage.getWidth(), transferredImage.getHeight(), transferredImage.getPixels());
            cachedVersion = version;
        }
        return cached;
    }

    /**
     * Whether the context was created with <code>alpha: false</code>: the bitmap is then opaque and starts black.
     * <p>
     * 컨텍스트를 <code>alpha: false</code> 로 만들었는지 여부. 그러면 비트맵은 불투명하며 검정으로 시작한다.
     */
    private boolean opaque;

    /**
     * The version for which the pixels were last flattened onto black (-1: never).
     * <p>
     * 화소를 마지막으로 검정 위에 합친 버전(-1 은 한 번도 없음).
     */
    private long flatVersion = -1;

    /**
     * Makes the canvas opaque (the context attribute <code>alpha: false</code>): the bitmap becomes opaque black now, and whatever is drawn is
     * flattened onto black whenever the pixels are read, so scripts and the renderer never see a transparent pixel.
     * <p>
     * 캔버스를 불투명하게 한다(컨텍스트 속성 <code>alpha: false</code>): 비트맵은 지금 불투명한 검정이 되고, 그려진 것은 화소를 읽을 때마다 검정 위에 합쳐지므로
     * 스크립트와 렌더러는 투명한 화소를 보지 못한다.
     *
     * @param value true for an opaque canvas / 불투명한 캔버스이면 true
     */
    public synchronized void setOpaque(boolean value) {
        opaque = value;
        if (value && !bitmap.isEmpty()) {
            bitmap.fillOpaqueBlack();
            markChanged();
        }
    }

    /**
     * The context attribute <code>willReadFrequently</code> that the context was created with (a hint; it changes nothing here).
     * <p>
     * 컨텍스트를 만들 때 준 컨텍스트 속성 <code>willReadFrequently</code>(힌트이며 여기서는 아무것도 바꾸지 않는다).
     */
    private boolean willReadFrequently;

    /**
     * The context attribute <code>desynchronized</code> that the context was created with (a hint; it changes nothing here).
     * <p>
     * 컨텍스트를 만들 때 준 컨텍스트 속성 <code>desynchronized</code>(힌트이며 여기서는 아무것도 바꾸지 않는다).
     */
    private boolean desynchronized;

    /**
     * Remembers the two hint attributes of the context settings so that <code>getContextAttributes()</code> reports them back.
     * <p>
     * 컨텍스트 설정의 두 힌트 속성을 기억해 <code>getContextAttributes()</code> 가 그대로 돌려주게 한다.
     *
     * @param willRead      the value of <code>willReadFrequently</code> / <code>willReadFrequently</code> 값
     * @param desynchronize the value of <code>desynchronized</code> / <code>desynchronized</code> 값
     */
    synchronized void setHints(boolean willRead, boolean desynchronize) {
        willReadFrequently = willRead;
        desynchronized = desynchronize;
    }

    /**
     * Returns the <code>willReadFrequently</code> hint.
     * <p>
     * <code>willReadFrequently</code> 힌트를 반환한다.
     *
     * @return the hint / 힌트
     */
    synchronized boolean isWillReadFrequently() {
        return willReadFrequently;
    }

    /**
     * Returns the <code>desynchronized</code> hint.
     * <p>
     * <code>desynchronized</code> 힌트를 반환한다.
     *
     * @return the hint / 힌트
     */
    synchronized boolean isDesynchronized() {
        return desynchronized;
    }

    /**
     * Tells whether the canvas is opaque.
     * <p>
     * 캔버스가 불투명한지 알려 준다.
     *
     * @return true for <code>alpha: false</code> / <code>alpha: false</code> 이면 true
     */
    public synchronized boolean isOpaque() {
        return opaque;
    }

    /**
     * Flattens the pixels of an opaque canvas onto black if something was drawn since the last time; does nothing for other canvases.
     * <p>
     * 불투명한 캔버스에서 마지막 이후에 그린 것이 있으면 화소를 검정 위에 합친다. 다른 캔버스에서는 아무것도 하지 않는다.
     */
    synchronized void flattenIfOpaque() {
        if (opaque && flatVersion != version && !bitmap.isEmpty()) {
            bitmap.flattenOverBlack();
            flatVersion = version;
        }
    }

    /**
     * Returns the current pixels as an image source for <code>drawImage()</code>, <code>createPattern()</code> and the encoders.
     * <p>
     * 현재 화소를 <code>drawImage()</code>, <code>createPattern()</code>, 인코더를 위한 이미지 소스로 반환한다.
     *
     * @param copy true to copy the pixels (needed when the source is the canvas that is drawn on), false to share the live array / 화소를 복사하려면 true(그리는 대상 캔버스 자신이 원본일 때 필요), 살아 있는 배열을 공유하려면 false
     * @return the image, or null if the bitmap is empty / 이미지. 비트맵이 비었으면 null
     */
    public synchronized CanvasImage image(boolean copy) {
        // drawImage·인코딩·비트맵 전송은 합성 작업이 오기 전이라도 현재의 장치 화소를 읽어야 한다.
        if (graphics != null) graphics.resolve();
        // 전달된 화소 배열은 스크립트의 그리기 연산으로 바뀌지 않는다.
        if (transferredImage != null) {
            return transferredImage;
        }
        if (bitmap.isEmpty()) {
            return null;
        }
        flattenIfOpaque();
        if (copy) {
            return new CanvasImage(bitmap.getWidth(), bitmap.getHeight(), bitmap.pixels().clone(), originClean);
        }
        // 화소 배열을 공유하는 보기는 비트맵이나 오염 표시가 바뀔 때까지 다시 쓴다.
        if (shared == null || shared.getPixels() != bitmap.pixels() || shared.isOriginClean() != originClean) {
            shared = new CanvasImage(bitmap.getWidth(), bitmap.getHeight(), bitmap.pixels(), originClean);
        }
        return shared;
    }

    /** Drops CPU pixel copies on eviction while retaining the requested size.
     * 장치를 회수할 때 요청 크기를 유지하면서 CPU의 화소 복사본을 해제한다. */
    synchronized void evictPixels() {
        bitmap.dispose();
        bitmap = new CanvasBitmap(0, 0);
        shared = null;
        cached = null;
        markChanged();
    }

    /** Recreates evicted storage after a successful device restoration.
     * 장치 복원 성공 후 회수했던 비트맵을 다시 만든다. */
    synchronized void restorePixels() {
        if (bitmap.getWidth() != drawingWidth() || bitmap.getHeight() != drawingHeight()) {
            bitmap.dispose();
            bitmap = deviceBitmap();
        }
        if (opaque) bitmap.fillOpaqueBlack();
        else bitmap.clear();
        markChanged();
    }



    /**
     * Releases the bitmap and the context; the surface draws nothing afterwards and the renderer sees no picture.
     * <p>
     * 비트맵과 컨텍스트를 해제한다. 그 뒤 표면은 아무것도 그리지 않고 렌더러는 그림을 보지 못한다.
     */
    public synchronized void dispose() {
        disposed = true;
        listener = null;
        cached = null;
        shared = null;
        strongOwner = null;
        bitmap.dispose();
        bitmap = new CanvasBitmap(0, 0);
        context = null;
        bitmapContext = null;
        if (graphics != null) graphics.release();
        graphics = null;
        webgl = null;
        transferredImage = null;
    }

    /**
     * Tells whether the surface was disposed.
     * <p>
     * 표면이 폐기되었는지 알려 준다.
     *
     * @return true after {@link #dispose()} / {@link #dispose()} 뒤에는 true
     */
    public synchronized boolean isDisposed() {
        return disposed;
    }
}
