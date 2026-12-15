package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import org.duckdns.hjow.swingwebpanel.js.interp.Scripts;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies locale-aware collation, comparison options and String integration. / 로케일 정렬, 비교 옵션 및 String 연결을 검증한다. */
public final class IntlCollatorTest {
    /** Creates the collation suite. / 정렬 시험 모음을 만든다. */
    public IntlCollatorTest() {
    }

    /** Checks Swedish and German ordering, phonebook tailoring, and localeCompare arguments. / 스웨덴어와 독일어 순서, 전화번호부 정렬, localeCompare 인수를 검증한다. */
    public void testLocaleAndTailoring() {
        Check.equal("1,-1,-1,1,-1,0|de-u-co-phonebk,phonebk|sv-SE,de-u-co-phonebk",
                Scripts.eval("let sv=new Intl.Collator('sv-SE'),de=Intl.Collator('de'),phone=new Intl.Collator('de-u-co-phonebk');"
                        + "let r=phone.resolvedOptions();"
                        + "[[sv.compare('ä','z'),de.compare('ä','z'),de.compare('ä','ad'),phone.compare('ä','ad'),"
                        + "'a2'.localeCompare('a10','en',{numeric:true}),'a-2'.localeCompare('a2','en',{ignorePunctuation:true})].join(),"
                        + "[r.locale,r.collation].join(),Intl.Collator.supportedLocalesOf(['sv-SE','DE-u-co-phonebk','zzzzzz']).join()].join('|');"),
                "regional collation and the String comparison use the requested locale options");
    }

    /** Checks bound compare identity, normalization, numeric runs and case tiebreaks. / 바인딩 비교의 동일성, 정규화, 숫자 열 및 대소문자 순위를 확인한다. */
    public void testBoundNumericAndSensitivity() {
        Check.equal("true,,2,-1,0,-1,0,0,1,1|true,upper,en-u-kf-upper-kn|[object Intl.Collator]",
                Scripts.eval("let n=new Intl.Collator('en-u-kn-kf-upper'),bound=n.compare,base=new Intl.Collator('en',{sensitivity:'base'}),"
                        + "a=new Intl.Collator('en',{sensitivity:'accent'}),c=new Intl.Collator('en',{sensitivity:'case',caseFirst:'upper'});"
                        + "let r=n.resolvedOptions();"
                        + "[[bound===n.compare,bound.name,bound.length,bound.call(null,'x٢','x10'),bound('x2','x0002'),"
                        + "bound('v999999999999999999999','v1000000000000000000000'),base.compare('A','ä'),"
                        + "a.compare('A','a'),a.compare('ä','a'),c.compare('a','A')].join(),"
                        + "[r.numeric,r.caseFirst,r.locale].join(),Object.prototype.toString.call(n)].join('|');"),
                "cached compare closure and selected collation levels determine the order");
    }

    /** Checks options and receiver failures, subclassing and operand coercion order. / 옵션 및 수신자 오류, 하위 클래스, 피연산자 변환 순서를 검증한다. */
    public void testOptionsAndBrands() {
        Check.equal("RangeError,RangeError,TypeError,TypeError|true|left,right|false,default|usage,localeMatcher,collation,numeric,caseFirst,sensitivity,ignorePunctuation",
                Scripts.eval("let trace=[],keys=[];class Child extends Intl.Collator{};"
                        + "let f=new Child('en',{numeric:false}),c=new Intl.Collator('en-u-kn-co-emoji',{numeric:false});"
                        + "let results=[()=>new Intl.Collator('en',{collation:'x y'}),()=>new Intl.Collator('en',{caseFirst:'UPPER'}),"
                        + "()=>Intl.Collator.prototype.compare,()=>Intl.Collator.prototype.resolvedOptions.call({})];"
                        + "let errors=results.map(g=>{try{g();}catch(e){return e.name;}}).join();"
                        + "f.compare({toString(){trace.push('left');return '1';}},{toString(){trace.push('right');return '2';}});"
                        + "new Intl.Collator('en',new Proxy({},{get(o,k){keys.push(k);return undefined;}}));let r=c.resolvedOptions();"
                        + "[errors,f instanceof Child,trace.join(),[r.numeric,r.collation].join(),keys.join()].join('|');"),
                "locale and comparison options are read in order and the compare function requires initialized state");
    }
}
