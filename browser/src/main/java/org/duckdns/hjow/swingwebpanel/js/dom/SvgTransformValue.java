package org.duckdns.hjow.swingwebpanel.js.dom;

import java.awt.geom.AffineTransform;
import org.duckdns.hjow.swingwebpanel.dom.DomMatrix;
import org.duckdns.hjow.swingwebpanel.dom.DomMatrixReadOnly;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgImage;

/** A detached or reflected SVGTransform with a live matrix view. / 분리 또는 반영된 SVGTransform 및 실시간 행렬 뷰. */
final class SvgTransformValue {
    /** SVG spelling for each nonzero SVG_TRANSFORM constant. / 0이 아닌 SVG_TRANSFORM 상수별 SVG 표기. */
    private static final String[] FUNCTIONS = {"", "matrix", "translate", "scale", "rotate", "skewX", "skewY"};
    /** Matrix view kept stable across transform changes. / 변환이 달라져도 동일하게 유지하는 행렬 뷰. */
    private final LiveMatrix matrix = new LiveMatrix();
    /** Matrix, translation, scale, rotation or skew type. / 행렬·이동·크기·회전·기울이기 종류. */
    private int type = 1;
    /** Rotation or skew angle in degrees. / 도 단위의 회전 또는 기울기 각도. */
    private double angle;
    /** Serialized transform function. / 직렬화한 변환 함수. */
    private String text = "matrix(1 0 0 1 0 0)";
    /** Owning list, or null when detached. / 소유 목록. 분리되면 null. */
    SvgTransformList list;

    /** Publishes SVGTransform constants, read accessors and writable operations. / SVGTransform 상수·읽기 접근자·쓰기 연산을 공개한다. */
    static void install(final DomBridge bridge) {
        bridge.addClassifier(new DomBridge.Classifier() {
            /** Classifies transform values. / 변환 값을 분류한다. */
            public String classify(Object target) {
                return target instanceof SvgTransformValue ? "SVGTransform" : null;
            }
        });
        JsObject prototype = bridge.defineInterface("SVGTransform", null, SvgTransformValue.class, new String[] {
            "a:type", "a:angle", "a:matrix", "m:setTranslate(double,double)", "m:setScale(double,double)",
            "m:setRotate(double,double,double)", "m:setSkewX(double)", "m:setSkewY(double)",
            "c:SVG_TRANSFORM_UNKNOWN=0", "c:SVG_TRANSFORM_MATRIX=1", "c:SVG_TRANSFORM_TRANSLATE=2", "c:SVG_TRANSFORM_SCALE=3",
            "c:SVG_TRANSFORM_ROTATE=4", "c:SVG_TRANSFORM_SKEWX=5", "c:SVG_TRANSFORM_SKEWY=6"
        }).getPrototype();
        prototype.defineData("setMatrix", bridge.getRealm().newFunction("setMatrix", 0, new NativeFunction.Call() {
            /** Sets a matrix from an optional matrix dictionary. / 선택 행렬 사전으로 행렬을 설정한다. */
            public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
                SvgTransformValue value = (SvgTransformValue) DomBridge.targetOf(receiver, SvgTransformValue.class);
                if (value == null) {
                    throw JsException.typeError("Illegal invocation");
                }
                try {
                    value.setMatrix(MatrixBindings.fromInit2D(Js.arg(args, 0)));
                } catch (org.duckdns.hjow.swingwebpanel.dom.DomException failure) {
                    throw bridge.domError(failure);
                }
                return Js.UNDEFINED;
            }
        }), true, true, true);
    }

    /** Reads a transform already validated by the renderer. / 렌더러가 이미 검증한 변환을 읽는다. */
    static SvgTransformValue from(String source) {
        SvgTransformValue result = new SvgTransformValue();
        result.apply(source, SvgImage.parseTransform(source));
        return result;
    }

    /** Creates a detached transform from a 2D matrix. / 2D 행렬에서 분리 변환을 만든다. */
    static SvgTransformValue from(DomMatrixReadOnly source) {
        SvgTransformValue result = new SvgTransformValue();
        result.setMatrix(source);
        return result;
    }

    /** Returns a transform's source form for list serialization. / 목록 직렬화에 쓸 변환 표기를 반환한다. */
    String source() {
        return text;
    }

    /** Returns the SVG numeric transform type. / SVG 변환 종류 숫자를 반환한다. */
    public int getType() {
        sync();
        return type;
    }

    /** Returns the angle in degrees for a rotation or skew. / 회전 또는 기울이기의 도 단위 각도를 반환한다. */
    public double getAngle() {
        sync();
        return angle;
    }

    /** Returns the mutable live matrix view. / 변경 가능한 실시간 행렬 뷰를 반환한다. */
    public DomMatrix getMatrix() {
        sync();
        return matrix;
    }

    /** Sets a translation with both components expressed in user units. / 사용자 단위로 두 성분의 이동을 지정한다. */
    public void setTranslate(double x, double y) {
        set(2, x, y);
    }

    /** Sets the independent horizontal and vertical scale. / 가로와 세로 크기 배율을 독립적으로 설정한다. */
    public void setScale(double x, double y) {
        set(3, x, y);
    }

    /** Sets a rotation in degrees around the supplied point. / 지정한 점 주위에 도 단위 회전을 설정한다. */
    public void setRotate(double degrees, double x, double y) {
        set(4, degrees, x, y);
    }

    /** Sets the horizontal skew in degrees. / 도 단위의 가로 기울이기를 설정한다. */
    public void setSkewX(double degrees) {
        set(5, degrees);
    }

    /** Sets the vertical skew in degrees. / 도 단위의 세로 기울이기를 설정한다. */
    public void setSkewY(double degrees) {
        set(6, degrees);
    }

    /** Replaces the transformation with a matrix-type value. / 변환을 행렬 종류의 값으로 바꾼다. */
    void setMatrix(DomMatrixReadOnly source) {
        if (!source.is2D()) {
            throw JsException.typeError("SVGTransform requires a two-dimensional matrix");
        }
        set(1, source.get(0), source.get(1), source.get(4), source.get(5), source.get(12), source.get(13));
    }

    /** Reads the current affine matrix for DOM list composition. / DOM 목록 합성을 위해 현재 아핀 행렬을 읽는다. */
    AffineTransform affine() {
        sync();
        return new AffineTransform(matrix.get(0), matrix.get(1), matrix.get(4), matrix.get(5), matrix.get(12), matrix.get(13));
    }

    /** Synchronizes the owning list before operating on a retained transform. / 보유 변환에서 연산하기 전에 소유 목록을 동기화한다. */
    void sync() {
        if (list != null) {
            list.refresh();
        }
    }

    /** Updates the validated function and its matrix together. / 검증한 함수와 해당 행렬을 함께 갱신한다. */
    private void set(int kind, double... arguments) {
        sync();
        if (list != null) {
            list.requireWritable();
        }
        StringBuilder source = new StringBuilder(FUNCTIONS[kind]).append('(');
        for (int i = 0; i < arguments.length; i++) { // 유한한 함수 인수만 SVG 숫자로 직렬화한다.
            double v = arguments[i];
            if (Double.isNaN(v) || Double.isInfinite(v)) {
                throw JsException.typeError("SVGTransform arguments must be finite");
            }
            if (i != 0) {
                source.append(' ');
            }
            source.append(Ops.toString(Js.num(v)));
        }
        String next = source.append(')').toString();
        AffineTransform parsed = SvgImage.parseTransform(next);
        if (parsed == null) {
            throw JsException.typeError("Invalid SVG transform");
        }
        apply(next, parsed);
        if (list != null) {
            list.write();
        }
    }

    /** Updates local fields from a validated SVG transform function. / 검증한 SVG 변환 함수로 로컬 필드를 갱신한다. */
    private void apply(String source, AffineTransform parsed) {
        int opening = source.indexOf('(');
        String name = source.substring(0, opening).trim();
        for (int i = 1; i < FUNCTIONS.length; i++) { // 파서가 승인한 함수명은 SVG 변환 상수 하나에 대응한다.
            if (FUNCTIONS[i].equals(name)) {
                type = i;
                break;
            }
        }
        angle = type >= 4 ? SvgImage.parseNumberValues(source.substring(opening + 1, source.length() - 1))[0] : 0;
        text = source;
        matrix.replaceSilently(parsed);
    }

    /** A DOMMatrix whose writes update its SVGTransform and its owning list. / 쓰기를 SVGTransform과 소유 목록에 반영하는 DOMMatrix. */
    final class LiveMatrix extends DomMatrix {
        /** Returns the current matrix component after synchronizing the transform. / 변환을 동기화한 후 현재 행렬 성분을 반환한다. */
        public double get(int index) {
            sync();
            return super.get(index);
        }

        /** Changes a component in a scratch matrix before committing the reflected transform. / 임시 행렬의 성분을 바꾼 뒤 반영 변환을 확정한다. */
        public void set(int index, double value) {
            DomMatrix copy = scratch();
            copy.set(index, value);
            commit(copy);
        }

        /** Makes a writable scratch copy for native DOMMatrix mutator methods. / 네이티브 DOMMatrix 변경 메서드용 쓰기 가능 임시 복사본을 만든다. */
        DomMatrix scratch() {
            sync();
            return new DomMatrix(this);
        }

        /** Reflects a completed mutation back through the transform. / 완료한 변경을 변환에 반영한다. */
        void commit(DomMatrixReadOnly changed) {
            setMatrix(changed);
        }

        /** Changes the live fields without triggering a second attribute update. / 두 번째 속성 갱신 없이 실시간 필드를 바꾼다. */
        void replaceSilently(AffineTransform transform) {
            super.setValues(new DomMatrix(transform.getScaleX(), transform.getShearY(), transform.getShearX(),
                    transform.getScaleY(), transform.getTranslateX(), transform.getTranslateY()).toArray(), true);
        }
    }
}
