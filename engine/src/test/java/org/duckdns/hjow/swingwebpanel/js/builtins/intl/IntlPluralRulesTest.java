package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import org.duckdns.hjow.swingwebpanel.js.interp.Scripts;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies the public PluralRules API and its decimal options. / 공개 PluralRules API와 십진 옵션을 검증한다. */
public final class IntlPluralRulesTest {
    /** Creates the service test suite. / 서비스 시험 모음을 만든다. */
    public IntlPluralRulesTest() {
    }

    /** Checks the common language classes and exact ordinal numbers. / 대표 언어의 복수형과 정확한 서수 숫자를 확인한다. */
    public void testCardinalOrdinalAndRanges() {
        Check.equal("other,one,other,other|zero,one,two,few,many,other|one,two,few,other,one,one"
                        + "|two|one|other|other|pt-PT,en-US-u-ca-japanese",
                Scripts.eval("let en=new Intl.PluralRules('en-US'),ar=new Intl.PluralRules('ar'),"
                        + "ordinal=new Intl.PluralRules('en',{type:'ordinal'}),sl=new Intl.PluralRules('sl');"
                        + "[[0,1,1.001,2].map(x=>en.select(x)).join(),[0,1,2,3,15,100].map(x=>ar.select(x)).join(),"
                        + "[21,22,23,11,90071992547409921n,'90071992547409921'].map(x=>ordinal.select(x)).join(),"
                        + "sl.selectRange(1,2),en.selectRange(1.0001,1.0002),en.selectRange(1,2),en.select(Infinity),"
                        + "Intl.PluralRules.supportedLocalesOf(['PT-pt','en-us-u-ca-japanese','zzzzzz']).join()].join('|');"),
                "the JavaScript API retains exact decimals and language-specific range categories");
    }

    /** Checks rounding priority, absolute sign adjustment and compact exponents. / 반올림 우선순위, 원래 부호 및 축약 지수를 검증한다. */
    public void testDigitOptionsAndCompactNotation() {
        Check.equal("other|one|other,one|one,other|one,other|other|one|many|compact,short,morePrecision|[object Intl.PluralRules]",
                Scripts.eval("function rule(locale,options){return new Intl.PluralRules(locale,options);}"
                        + "let a=rule('en',{minimumFractionDigits:1}),b=rule('en',{minimumFractionDigits:1,trailingZeroDisplay:'stripIfInteger'});"
                        + "let c=rule('en',{maximumFractionDigits:0,roundingMode:'halfCeil'});"
                        + "let d=rule('en',{maximumFractionDigits:0,roundingMode:'halfFloor'});"
                        + "let e=rule('ar',{minimumFractionDigits:2,maximumFractionDigits:2,roundingIncrement:5});"
                        + "let more=rule('en',{minimumFractionDigits:1,maximumFractionDigits:1,maximumSignificantDigits:1,roundingPriority:'morePrecision'});"
                        + "let less=rule('en',{minimumFractionDigits:1,maximumFractionDigits:1,maximumSignificantDigits:1,roundingPriority:'lessPrecision'});"
                        + "let compact=rule('fr',{notation:'compact'}),o=compact.resolvedOptions();"
                        + "[a.select(1),b.select(1),[c.select(1.5),c.select(-1.5)].join(),[d.select(1.5),d.select(-1.5)].join(),"
                        + "[e.select(1.024),e.select(1.026)].join(),more.select(1.04),less.select(1.04),compact.select(1200000),"
                        + "[o.notation,o.compactDisplay,o.roundingPriority].join(),Object.prototype.toString.call(compact)].join('|');"),
                "rounding and padding modify the CLDR operands in the same sequence as numeric formatting");
    }

    /** Checks option validation, branded receivers and fresh category arrays. / 옵션 검사, 내부 슬롯 수신자 및 새 범주 배열을 검증한다. */
    public void testErrorsAndBranding() {
        Check.equal("TypeError,RangeError,TypeError,RangeError,TypeError,RangeError,TypeError|true|one,other|cardinal",
                Scripts.eval("class Child extends Intl.PluralRules{};let p=new Child('en');"
                        + "let errors=[()=>Intl.PluralRules(),()=>new Intl.PluralRules('en',{type:'foo'}),"
                        + "()=>new Intl.PluralRules('en',{maximumSignificantDigits:4,roundingIncrement:5}),"
                        + "()=>new Intl.PluralRules('en',{minimumFractionDigits:4,maximumFractionDigits:3}),"
                        + "()=>p.selectRange(1),()=>p.selectRange(1,'bad'),()=>Intl.PluralRules.prototype.select.call({})];"
                        + "let categories=p.resolvedOptions().pluralCategories;categories[0]='changed';"
                        + "[errors.map(f=>{try{f();}catch(e){return e.name;}}).join(),p instanceof Child,"
                        + "p.resolvedOptions().pluralCategories.join(),new Intl.PluralRules('en',true).resolvedOptions().type].join('|');"),
                "invalid numeric combinations, missing endpoints and incompatible receivers are rejected");
    }
}
