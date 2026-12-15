package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import org.duckdns.hjow.swingwebpanel.js.interp.Scripts;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies localized list templates through the ECMAScript API. / ECMAScript API로 지역화 목록 템플릿을 검증한다. */
public final class IntlListFormatTest {
    /** Creates the list formatting suite. / 목록 서식 시험 모음을 만든다. */
    public IntlListFormatTest() {
    }

    /** Checks regional templates, list types, style and iterable text. / 지역 템플릿·목록 유형·스타일 및 반복할 수 있는 문자열을 확인한다. */
    public void testLocalePatternsAndStyles() {
        Check.equal("A and B|A, B, C, and D|A, B and C|A, B ou C|A, B 및 C|1kg 2kg|A and 😀|", Scripts.eval(
                "function fmt(locale, a, options){return new Intl.ListFormat(locale,options).format(a);}"
                + "[fmt('en-US',['A','B']),fmt('en-US',['A','B','C','D']),fmt('en-GB',['A','B','C']),"
                + "fmt('fr-CA',['A','B','C'],{type:'disjunction'}),fmt('ko-KR',['A','B','C']),"
                + "fmt('fr',['1kg','2kg'],{type:'unit',style:'narrow'}),fmt('en-US','A😀'),fmt('en-US')].join('|');"),
                "mix of locale parent data, style selection and Unicode iterable strings");
    }

    /** Checks part values, empty elements and resolved descriptor fields. / 부분 값, 빈 원소 및 결정한 속성 필드를 검증한다. */
    public void testPartsAndOptions() {
        Check.equal("element=|literal=, |element=B|literal=, and |element=C||en-US,conjunction,long|"
                        + "localeMatcher,type,style|en-US-u-nu-latn,ko-KR|true|[object Intl.ListFormat]",
                Scripts.eval("class Child extends Intl.ListFormat{};let seen=[];let options=new Proxy({},"
                        + "{get(t,p){seen.push(p);return undefined;}});"
                        + "let f=new Child('en-US-u-ca-japanese',options);let p=f.formatToParts(['','B','C']);"
                        + "let resolved=f.resolvedOptions();let supported=Intl.ListFormat.supportedLocalesOf(['EN-us-u-nu-latn','zzzzzz','ko-KR'],"
                        + "{localeMatcher:'lookup'});[p.map(x=>x.type+'='+x.value).join('|'),f.formatToParts([]).join(),"
                        + "[resolved.locale,resolved.type,resolved.style].join(),seen.join(),supported.join(),"
                        + "f instanceof Child,Object.prototype.toString.call(f)].join('|');"),
                "part ordering and fresh resolved options follow the ECMAScript contract");
    }

    /** Checks input branding, option errors and iterator cleanup on a non-string value. / 입력 내부 슬롯, 옵션 오류 및 비문자열 값에서 이터레이터 정리를 검증한다. */
    public void testInvalidInputsAndIteratorClosing() {
        Check.equal("TypeError,TypeError,RangeError,RangeError,TypeError,TypeError,TypeError|1|a and b",
                Scripts.eval("let f=new Intl.ListFormat('en');let closed=0;let iterable={"
                        + "*[Symbol.iterator](){try{yield 'a';yield 42;yield 'b';}finally{closed++;}}};"
                        + "let checks=[()=>Intl.ListFormat(),()=>new Intl.ListFormat('en',null),"
                        + "()=>new Intl.ListFormat('en',{type:'and'}),()=>new Intl.ListFormat('en',{style:'LONG'}),"
                        + "()=>f.format(iterable),()=>f.format(null),()=>Intl.ListFormat.prototype.format.call({})];"
                        + "let errors=checks.map(fn=>{try{fn();}catch(e){return e.name;}}).join();"
                        + "[errors,closed,f.format(new Set(['a','b']))].join('|');"),
                "errors close the iterator and branded instances remain usable");
    }
}
