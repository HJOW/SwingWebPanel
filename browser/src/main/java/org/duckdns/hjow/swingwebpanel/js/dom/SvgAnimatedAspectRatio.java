package org.duckdns.hjow.swingwebpanel.js.dom;

import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.js.JsException;

/** Reflects SVG preserveAspectRatio in base and animated views. / SVG preserveAspectRatio를 기본 뷰와 애니메이션 뷰에 반영한다. */
final class SvgAnimatedAspectRatio {
    /** SVG alignment keywords in the WebIDL constant order. / WebIDL 상수 순서의 SVG 정렬 키워드. */
    private static final String[] ALIGNMENTS = {null, "none", "xMinYMin", "xMidYMin", "xMaxYMin",
        "xMinYMid", "xMidYMid", "xMaxYMid", "xMinYMax", "xMidYMax", "xMaxYMax"};
    /** Writable aspect ratio view. / 쓰기 가능 가로세로비 뷰. */
    private final Ratio base;
    /** Read-only companion of the base view. / 기본 뷰에 대응하는 읽기 전용 뷰. */
    private final Ratio animated;

    /** Creates reflected aspect ratio views for one SVG element. / SVG 요소의 반영 가로세로비 뷰를 만든다. */
    SvgAnimatedAspectRatio(Element element) {
        this(element, false);
    }

    /** Creates a read-only base view for a current SVG view when requested. / 지정하면 현재 SVG 뷰용 읽기 전용 기본 뷰를 만든다. */
    SvgAnimatedAspectRatio(Element element, boolean readOnly) {
        base = new Ratio(element, readOnly);
        animated = new Ratio(element, true);
    }

    /** Returns the writable aspect ratio. / 쓰기 가능한 가로세로비를 반환한다. */
    public Ratio getBaseVal() {
        return base;
    }

    /** Returns the read-only aspect ratio. / 읽기 전용 가로세로비를 반환한다. */
    public Ratio getAnimVal() {
        return animated;
    }

    /** Publishes the native value interfaces and their numeric constants. / 네이티브 값 인터페이스와 숫자 상수를 공개한다. */
    static void install(DomBridge bridge) {
        bridge.addClassifier(new DomBridge.Classifier() {
            /** Identifies an aspect ratio value wrapper. / 가로세로비 값 래퍼를 식별한다. */
            public String classify(Object target) {
                if (target instanceof SvgAnimatedAspectRatio) {
                    return "SVGAnimatedPreserveAspectRatio";
                }
                return target instanceof Ratio ? "SVGPreserveAspectRatio" : null;
            }
        });
        bridge.defineInterface("SVGAnimatedPreserveAspectRatio", null, SvgAnimatedAspectRatio.class,
                new String[] {"a:baseVal", "a:animVal"});
        bridge.defineInterface("SVGPreserveAspectRatio", null, Ratio.class, new String[] {"a:align=", "a:meetOrSlice=",
            "c:SVG_PRESERVEASPECTRATIO_UNKNOWN=0", "c:SVG_PRESERVEASPECTRATIO_NONE=1",
            "c:SVG_PRESERVEASPECTRATIO_XMINYMIN=2", "c:SVG_PRESERVEASPECTRATIO_XMIDYMIN=3", "c:SVG_PRESERVEASPECTRATIO_XMAXYMIN=4",
            "c:SVG_PRESERVEASPECTRATIO_XMINYMID=5", "c:SVG_PRESERVEASPECTRATIO_XMIDYMID=6", "c:SVG_PRESERVEASPECTRATIO_XMAXYMID=7",
            "c:SVG_PRESERVEASPECTRATIO_XMINYMAX=8", "c:SVG_PRESERVEASPECTRATIO_XMIDYMAX=9", "c:SVG_PRESERVEASPECTRATIO_XMAXYMAX=10",
            "c:SVG_MEETORSLICE_UNKNOWN=0", "c:SVG_MEETORSLICE_MEET=1", "c:SVG_MEETORSLICE_SLICE=2"});
    }

    /** Reads and writes component members of the XML attribute. / XML 속성의 성분을 읽고 쓴다. */
    static final class Ratio {
        /** Element whose aspect ratio is reflected. / 가로세로비를 반영할 요소. */
        private final Element element;
        /** True for the animation view. / 애니메이션 뷰이면 true. */
        private final boolean readOnly;

        /** Binds one view to its element. / 뷰 하나를 요소와 연결한다. */
        Ratio(Element element, boolean readOnly) {
            this.element = element;
            this.readOnly = readOnly;
        }

        /** Returns the current alignment code. / 현재 정렬 숫자를 반환한다. */
        public int getAlign() {
            return read()[0];
        }

        /** Changes the alignment while retaining the meet-or-slice component. / meet-or-slice 성분을 유지하며 정렬을 바꾼다. */
        public void setAlign(int value) {
            write(value & 65535, getMeetOrSlice());
        }

        /** Returns the current meet or slice code. / 현재 meet 또는 slice 숫자를 반환한다. */
        public int getMeetOrSlice() {
            return read()[1];
        }

        /** Changes the meet or slice code while retaining alignment. / 정렬을 유지하며 meet 또는 slice 숫자를 바꾼다. */
        public void setMeetOrSlice(int value) {
            write(getAlign(), value & 65535);
        }

        /** Resolves both keywords or returns the initial pair for an invalid attribute. / 키워드 둘을 해석하고 잘못된 속성에는 기본 쌍을 반환한다. */
        private int[] read() {
            String raw = element.getAttributeNS(null, "preserveAspectRatio");
            String[] fields = raw == null ? new String[0] : raw.trim().split("\\s+");
            int start = fields.length > 0 && "defer".equals(fields[0]) ? 1 : 0;
            if (fields.length == start + 1 || fields.length == start + 2) {
                int fit = fields.length == start + 1 || "meet".equals(fields[start + 1]) ? 1
                        : "slice".equals(fields[start + 1]) ? 2 : 0;
                for (int align = 1; fit != 0 && align < ALIGNMENTS.length; align++) { // XML 키워드를 정의된 정렬 상수에 대응시킨다.
                    if (ALIGNMENTS[align].equals(fields[start])) {
                        return new int[] {align, fit};
                    }
                }
            }
            return new int[] {6, 1};
        }

        /** Validates both components before updating the attribute. / 속성을 갱신하기 전에 성분 둘을 검증한다. */
        private void write(int align, int fit) {
            if (readOnly) {
                throw new DomException("NoModificationAllowedError", DomException.NO_MODIFICATION_ALLOWED_ERR, "Read-only SVG aspect ratio");
            }
            if (align <= 0 || align >= ALIGNMENTS.length || fit < 1 || fit > 2) {
                throw JsException.typeError("Invalid SVG aspect ratio constant");
            }
            element.setAttributeNS(null, "preserveAspectRatio", ALIGNMENTS[align] + (fit == 1 ? " meet" : " slice"));
        }
    }
}
