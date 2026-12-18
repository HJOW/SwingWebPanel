package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import org.duckdns.hjow.swingwebpanel.js.interp.Scripts;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the Segmenter API, its collections, and UTF-16 indexes. / Segmenter API, 컬렉션 및 UTF-16 인덱스를 검증한다. */
public final class IntlSegmenterTest {
    /** Creates the segmenter test suite. / 분할기 시험 모음을 만든다. */
    public IntlSegmenterTest() {
    }

    /** Checks containing and independent iterator state over extended grapheme clusters. / 확장 글자 군집의 포함 조회와 독립 이터레이터 상태를 확인한다. */
    public void testGraphemeIterationAndContaining() {
        Check.equal("0,2,7|👩\u200d🚀|🇰🇷|true,true,true|á|👩\u200d🚀|á|true|[object Segmenter String Iterator]",
                Scripts.eval("let f=new Intl.Segmenter('ko-KR'),s=f.segment('a\u0301👩\u200d🚀🇰🇷'),"
                        + "first=s[Symbol.iterator](),second=s[Symbol.iterator]();"
                        + "[Array.from(s,x=>x.index).join(),s.containing(3.8).segment,s.containing(7).segment,"
                        + "[s.containing(-1)===undefined,s.containing(Infinity)===undefined,s.containing(10).input===s.containing(0).input].join(),"
                        + "first.next().value.segment,first.next().value.segment,second.next().value.segment,"
                        + "first[Symbol.iterator]()===first,Object.prototype.toString.call(first)].join('|');"),
                "containing uses original UTF-16 indexes and each traversal starts independently");
    }

    /** Checks word-like fields and sentence parts on the public interface. / 공개 인터페이스의 단어형 필드와 문장 부분을 검증한다. */
    public void testWordsAndSentences() {
        Check.equal("0:can't:true,5: :false,6:12,345:true,12: :false,13:😀:false,15: :false,16:𞤀:true"
                        + "|11:Next sentence!|false|ko-KR,sentence|en,ko-KR",
                Scripts.eval("let w=new Intl.Segmenter('en',{granularity:'word'}),p=new Intl.Segmenter('ko-KR',{granularity:'sentence'}),"
                        + "s=p.segment('It is 4.2. Next sentence!'),tail=s.containing(12),o=p.resolvedOptions();"
                        + "[Array.from(w.segment(\"can't 12,345 😀 𞤀\"),x=>[x.index,x.segment,x.isWordLike].join(':')).join(),"
                        + "tail.index+':'+tail.segment,'isWordLike' in tail,[o.locale,o.granularity].join(),"
                        + "Intl.Segmenter.supportedLocalesOf(['en','zzzzzz','ko-KR']).join()].join('|');"),
                "word results mark letters and numbers and omit their word flag for sentence granularity");
    }

    /** Checks branding, constructor validation, subtypes and empty iterators. / 내부 슬롯 검사, 생성자 유효성, 하위 타입과 빈 이터레이터를 확인한다. */
    public void testBrandingAndEmptyInput() {
        Check.equal("TypeError,RangeError,TypeError,TypeError,TypeError|true|true|true|true",
                Scripts.eval("class Child extends Intl.Segmenter{};let child=new Child('en'),s=child.segment(''),i=s[Symbol.iterator]();"
                        + "let checks=[()=>Intl.Segmenter(),()=>new Intl.Segmenter('en',{granularity:'line'}),"
                        + "()=>Intl.Segmenter.prototype.segment.call({}),()=>s.containing.call({}),()=>i.next.call({})];"
                        + "[checks.map(fn=>{try{fn();}catch(e){return e.name;}}).join(),child instanceof Child,"
                        + "i.next().done,i.next().done,s.containing(0)===undefined].join('|');"),
                "Segmenter, Segments and iterator each require their initialized internal slots");
    }
}
