package org.duckdns.hjow.swingwebpanel.js.dom;

import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.DomMatrix;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.host.HostEnvironment;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgImage;

/** Supplies SVG local, screen and relative coordinate matrices. / SVG 로컬·화면·상대 좌표 행렬을 제공한다. */
final class SvgCoordinateQueries {
    /** Bridge for wrapping fresh matrices and DOM exceptions. / 새 행렬 및 DOM 예외를 감싸는 브리지. */
    private final DomBridge bridge;
    /** Optional host supplying the HTML content box transform. / HTML 콘텐츠 상자 변환을 제공하는 선택 호스트. */
    private final HostEnvironment environment;

    /** Uses the current realm and its layout host. / 현재 렐름과 그 배치 호스트를 사용한다. */
    SvgCoordinateQueries(DomBridge bridge, HostEnvironment environment) {
        this.bridge = bridge;
        this.environment = environment;
    }

    /** Installs viewport queries on SVGGraphicsElement. / SVGGraphicsElement에 뷰포트 조회를 설치한다. */
    void install(JsObject prototype) {
        prototype.defineData("getCTM", bridge.getRealm().newFunction("getCTM", 0, new MatrixQuery(false)), true, true, true);
        prototype.defineData("getScreenCTM", bridge.getRealm().newFunction("getScreenCTM", 0, new MatrixQuery(true)), true, true, true);
        prototype.defineData("getTransformToElement", bridge.getRealm().newFunction("getTransformToElement", 1, new NativeFunction.Call() {
            /** Maps source local coordinates into the chosen element. / 원본 로컬 좌표를 선택한 요소에 대응시킨다. */
            public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
                Element from = require(receiver);
                Element to = require(Js.arg(args, 0));
                AffineTransform source = matrix(from, true);
                AffineTransform target = matrix(to, true);
                if (source == null || target == null || from.getOwnerDocument() != to.getOwnerDocument()) {
                    throw bridge.domError(DomException.invalidState("SVG elements do not share a rendered document"));
                }
                try {
                    AffineTransform relative = target.createInverse();
                    relative.concatenate(source);
                    return wrap(relative);
                } catch (NoninvertibleTransformException singular) {
                    throw bridge.domError(DomException.invalidState("The target SVG matrix is not invertible"));
                }
            }
        }), true, true, true);
    }

    /** Reads an SVG matrix in one of the viewport coordinate spaces. / SVG 뷰포트 좌표계 중 하나에서 행렬을 읽는다. */
    private final class MatrixQuery implements NativeFunction.Call {
        /** Whether to include all transforms through the page's viewport. / 페이지 뷰포트까지 모든 변환을 포함하는지 여부. */
        private final boolean screen;

        /** Sets the viewport coordinate space to query. / 조회할 뷰포트 좌표계를 정한다. */
        MatrixQuery(boolean screen) {
            this.screen = screen;
        }

        /** Returns a fresh DOMMatrix or null. / 새 DOMMatrix 또는 null을 반환한다. */
        public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
            AffineTransform value = matrix(require(receiver), screen);
            return value == null ? Js.NULL : wrap(value);
        }
    }

    /** Resolves the matrix using the real rendered outer viewport where available. / 사용 가능한 바깥 실제 렌더링 뷰포트로 행렬을 구한다. */
    private AffineTransform matrix(Element element, boolean screen) {
        if (!element.isConnected()) {
            return null;
        }
        Element root = element;
        for (Element parent = root.getParentElement(); parent != null && Namespaces.SVG.equals(parent.getNamespaceURI());
                parent = root.getParentElement()) { // CSS 배치가 시작되는 바깥 SVG 뷰포트를 찾는다.
            root = parent;
        }
        double[] viewport = environment == null ? null : environment.getSvgViewport(root);
        try {
            AffineTransform result = SvgImage.matrixOf(element, viewport == null ? 0 : viewport[0], viewport == null ? 0 : viewport[1], screen,
                    viewport != null && viewport.length > 8 && viewport[8] != 0);
            if (screen && result != null && viewport != null) {
                result.preConcatenate(new AffineTransform(viewport[2], viewport[3], viewport[4], viewport[5], viewport[6], viewport[7]));
            }
            return result;
        } catch (MediaException failure) {
            throw bridge.domError(DomException.invalidState(failure.getMessage()));
        }
    }

    /** Copies a Java2D affine transform into a detached DOMMatrix. / Java2D 아핀 변환을 분리 DOMMatrix에 복사한다. */
    private JsValue wrap(AffineTransform matrix) {
        return bridge.toJs(new DomMatrix(matrix.getScaleX(), matrix.getShearY(), matrix.getShearX(), matrix.getScaleY(),
                matrix.getTranslateX(), matrix.getTranslateY()));
    }

    /** Checks the receiver's native graphical type. / 수신자의 네이티브 그래픽 타입을 확인한다. */
    private static Element require(JsValue receiver) {
        Element element = (Element) DomBridge.targetOf(receiver, Element.class);
        if (element == null || !Namespaces.SVG.equals(element.getNamespaceURI()) || !SvgDomBindings.isGraphics(element.getLocalName())) {
            throw JsException.typeError("An SVGGraphicsElement is required");
        }
        return element;
    }
}
