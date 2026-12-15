package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.util.Arrays;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.js.IteratorHelper;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;
import org.duckdns.hjow.swingwebpanel.js.text.TextBoundaries;

/** Installs the Intl.Segmenter constructor, Segments and Segment Iterator. / Intl.Segmenter 생성자, Segments 및 구간 이터레이터를 설치한다. */
final class SegmenterBuiltins {
    /** Intrinsic name of the Segmenter instance prototype. / Segmenter 인스턴스 프로토타입의 내재 이름. */
    private static final String PROTOTYPE = "%Intl.Segmenter.prototype%";
    /** Intrinsic name of the Segments instance prototype. / Segments 인스턴스 프로토타입의 내재 이름. */
    private static final String SEGMENTS = "%IntlSegmentsPrototype%";
    /** Intrinsic name of the segment iterator prototype. / 구간 이터레이터 프로토타입의 내재 이름. */
    private static final String ITERATOR = "%IntlSegmentIteratorPrototype%";

    /** Prevents construction of the installer. / 설치기의 인스턴스 생성을 막는다. */
    private SegmenterBuiltins() {
    }

    /** Installs the standard prototypes and constructor. / 표준 프로토타입과 생성자를 설치한다. */
    static void install(JsRealm realm, JsObject intl) {
        JsObject prototype = realm.newObject();
        realm.setIntrinsic(PROTOTYPE, prototype);
        NativeFunction constructor = new NativeFunction(realm, "Segmenter", 0, new NativeFunction.Call() {
            /** Requires new when constructing a segmenter. / 분할기를 만들 때 new를 요구한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                throw JsException.typeError("Intl.Segmenter must be called with new");
            }
        }, new NativeFunction.Construct() {
            /** Resolves the locale matcher and granularity. / 로케일 조회 방식과 분할 단위를 결정한다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                JsObject proto = Ops.getIntrinsicPrototypeFromConstructor(r, newTarget, PROTOTYPE);
                Set<String> locales = IntlInstaller.canonicalList(r, Js.arg(args, 0));
                JsObject options = IntlServiceLocales.options(Js.arg(args, 1));
                String matcher = IntlServiceLocales.option(options, "localeMatcher", "lookup|best fit", "best fit");
                String granularity = IntlServiceLocales.option(options, "granularity", "grapheme|word|sentence", "grapheme");
                return new Segmenter(proto, IntlServiceLocales.resolve(locales, matcher), granularity);
            }
        });
        constructor.defineData("prototype", prototype, false, false, false);
        prototype.defineBuiltin("constructor", constructor);
        prototype.defineData(WellKnownSymbols.TO_STRING_TAG, Js.str("Intl.Segmenter"), false, false, true);
        intl.defineBuiltin("Segmenter", constructor);
        realm.setIntrinsic("%Intl.Segmenter%", constructor);
        realm.method(constructor, "supportedLocalesOf", 1, new NativeFunction.Call() {
            /** Filters locale IDs using the requested matcher. / 요청한 조회 방식으로 로케일 ID를 거른다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return IntlServiceLocales.supported(r, Js.arg(args, 0), Js.arg(args, 1));
            }
        });
        realm.method(prototype, "resolvedOptions", 0, new NativeFunction.Call() {
            /** Returns the segmenter's effective locale and granularity. / 적용 로케일과 분할 단위를 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Segmenter state = require(self);
                JsObject result = r.newObject();
                result.defineData("locale", Js.str(state.locale), true, true, true);
                result.defineData("granularity", Js.str(state.granularity), true, true, true);
                return result;
            }
        });
        realm.method(prototype, "segment", 1, new NativeFunction.Call() {
            /** Returns a Segments instance bound to a source string. / 원문 문자열에 연결된 Segments 인스턴스를 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Segmenter state = require(self);
                return new Segments(r.getIntrinsic(SEGMENTS), Ops.toString(Js.arg(args, 0)), state.granularity);
            }
        });
        installSegments(realm);
    }

    /** Installs the hidden collection and iterator prototypes. / 숨겨진 컬렉션 및 이터레이터 프로토타입을 설치한다. */
    private static void installSegments(JsRealm realm) {
        JsObject prototype = realm.newObject();
        realm.setIntrinsic(SEGMENTS, prototype);
        realm.method(prototype, "containing", 1, new NativeFunction.Call() {
            /** Finds the segment containing the requested UTF-16 code unit. / 요청한 UTF-16 코드 단위를 포함하는 구간을 찾는다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Segments segments = requireSegments(self);
                double index = Ops.toInteger(Js.arg(args, 0));
                if (index < 0 || index >= segments.input.length()) {
                    return Js.UNDEFINED;
                }
                int found = Arrays.binarySearch(segments.offsets(), (int) index);
                return segments.at(r, found >= 0 ? found : -found - 2);
            }
        });
        realm.method(prototype, WellKnownSymbols.ITERATOR, 0, new NativeFunction.Call() {
            /** Starts a new independent traversal. / 새 독립 순회를 시작한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return new SegmentIterator(r.getIntrinsic(ITERATOR), requireSegments(self));
            }
        });
        JsObject iterator = new JsObject(realm.getIteratorPrototype());
        realm.setIntrinsic(ITERATOR, iterator);
        iterator.defineData(WellKnownSymbols.TO_STRING_TAG, Js.str("Segmenter String Iterator"), false, false, true);
        realm.method(iterator, "next", 0, new NativeFunction.Call() {
            /** Advances one independent iterator cursor. / 독립 이터레이터 커서를 한 칸 진행한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                if (!(self instanceof SegmentIterator)) {
                    throw JsException.typeError("Segment Iterator method called on an incompatible receiver");
                }
                SegmentIterator iter = (SegmentIterator) self;
                boolean done = iter.position >= iter.segments.offsets().length - 1;
                return IteratorHelper.createResult(r, done ? Js.UNDEFINED : iter.segments.at(r, iter.position++), done);
            }
        });
    }

    /** Requires the segmenter initialization slot. / 분할기 초기화 슬롯을 요구한다. */
    private static Segmenter require(JsValue self) {
        if (!(self instanceof Segmenter)) {
            throw JsException.typeError("Intl.Segmenter method called on an incompatible receiver");
        }
        return (Segmenter) self;
    }

    /** Requires the Segments input string slot. / Segments의 원문 문자열 슬롯을 요구한다. */
    private static Segments requireSegments(JsValue self) {
        if (!(self instanceof Segments)) {
            throw JsException.typeError("Segments method called on an incompatible receiver");
        }
        return (Segments) self;
    }

    /** Segmenter slots resolved by the constructor. / 생성자가 결정한 분할기 슬롯. */
    private static final class Segmenter extends JsObject {
        /** Canonical resolved locale. / 결정된 정준 로케일. */
        private final String locale;
        /** Grapheme, word or sentence granularity. / 글자·단어·문장 중 선택한 분할 단위. */
        private final String granularity;

        /** Creates an initialized segmenter. / 초기화한 분할기를 만든다. */
        Segmenter(JsObject prototype, String locale, String granularity) {
            super(prototype);
            this.locale = locale;
            this.granularity = granularity;
        }
    }

    /** Represents segment data for one input and computes boundaries on first use. / 원문 하나의 구간 자료를 나타내며 처음 사용할 때 경계를 계산한다. */
    private static final class Segments extends JsObject {
        /** Source text. / 원문 텍스트. */
        private final String input;
        /** Selected boundary class. / 선택한 경계 종류. */
        private final String granularity;
        /** Immutable offsets shared by iterators once computed. / 계산 후 이터레이터가 공유하는 불변 위치. */
        private int[] offsets;

        /** Creates a lazy Segments view for a fixed input string. / 고정 입력 문자열에 대한 지연 Segments 뷰를 만든다. */
        Segments(JsObject prototype, String input, String granularity) {
            super(prototype);
            this.input = input;
            this.granularity = granularity;
        }

        /** Computes segmentation once for independent iterators and containing lookups. / 독립 이터레이터 및 포함 위치 조회에 쓰는 분할을 한 번 계산한다. */
        int[] offsets() {
            if (offsets == null) {
                offsets = TextBoundaries.find(input, granularity);
            }
            return offsets;
        }

        /** Returns a fresh ordinary object with one segment and its original UTF-16 index. / 구간과 원래 UTF-16 인덱스를 새 일반 객체에 넣어 반환한다. */
        JsObject at(JsRealm realm, int position) {
            int[] boundaries = offsets();
            int start = boundaries[position];
            int end = boundaries[position + 1];
            JsObject data = realm.newObject();
            data.defineData("segment", Js.str(input.substring(start, end)), true, true, true);
            data.defineData("index", Js.num(start), true, true, true);
            data.defineData("input", Js.str(input), true, true, true);
            if ("word".equals(granularity)) {
                data.defineData("isWordLike", Js.bool(TextBoundaries.isWordLike(input, start, end)), true, true, true);
            }
            return data;
        }
    }

    /** One cursor over the immutable segmentation result. / 불변 분할 결과를 순회하는 커서 하나. */
    private static final class SegmentIterator extends JsObject {
        /** Backing Segments view. / 기반 Segments 뷰. */
        private final Segments segments;
        /** Index of the next segment to return. / 다음에 반환할 구간의 인덱스. */
        private int position;

        /** Starts a cursor at the first segment. / 첫 구간에서 커서를 시작한다. */
        SegmentIterator(JsObject prototype, Segments segments) {
            super(prototype);
            this.segments = segments;
        }
    }
}
