package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import org.duckdns.hjow.swingwebpanel.js.interp.Scripts;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks locale-specific relative names, numeric parts and API semantics. / 로케일별 상대 이름, 숫자 부분 및 API 의미를 검증한다. */
public final class IntlRelativeTimeFormatTest {
    /** Creates the relative format test suite. / 상대 서식 시험 모음을 만든다. */
    public IntlRelativeTimeFormatTest() {
    }

    /** Checks named relative days, singular and plural units, styles and signed zero. / 상대 날짜 이름, 단수·복수 단위, 스타일 및 부호 있는 0을 확인한다. */
    public void testRelativeWordsAndNumericModes() {
        Check.equal("yesterday|in 3 weeks|in 1 day|2 days ago|0 days ago|in 0 days|in 3d|모레|그저께|literal|aujourd’hui",
                Scripts.eval("let en=new Intl.RelativeTimeFormat('en-US'),named=new Intl.RelativeTimeFormat('en-US',{numeric:'auto'}),"
                        + "narrow=new Intl.RelativeTimeFormat('en',{style:'narrow'}),"
                        + "ko=new Intl.RelativeTimeFormat('ko',{numeric:'auto'}),fr=new Intl.RelativeTimeFormat('fr',{numeric:'auto'});"
                        + "[named.format(-1,'days'),named.format(3,'weeks'),en.format(1,'days'),en.format(-2,'day'),"
                        + "en.format(-0,'days'),en.format(0,'days'),narrow.format(3,'days'),ko.format(2,'day'),ko.format(-2,'day'),"
                        + "ko.formatToParts(-2,'day').map(p=>p.type).join(),fr.format(0,'day')].join('|');"),
                "localized names are used in auto mode while always mode preserves both directions of zero");
    }

    /** Checks grouped decimal parts, numbering systems and resolved options. / 그룹화 십진 부분, 숫자 체계, 결정 옵션을 검증한다. */
    public void testDecimalPartsAndNumberingSystems() {
        Check.equal("literal=in ,integer=1@day,group=,@day,integer=234@day,decimal=.@day,fraction=5@day,literal= days"
                        + "|١٬٢٣٤٫٥|1,23,456.25|en-US-u-nu-arab,short,always,arab|en-US,latn|en-US,ko-KR",
                Scripts.eval("let en=new Intl.RelativeTimeFormat('en-US'),ar=new Intl.RelativeTimeFormat('en-US-u-nu-arab',{style:'short'}),"
                        + "india=new Intl.RelativeTimeFormat('hi-IN',{numberingSystem:'latn'}),"
                        + "alt=new Intl.RelativeTimeFormat('en-US-u-nu-arab',{numberingSystem:'latn'});"
                        + "function number(f,x){return f.formatToParts(x,'days').filter(p=>p.unit).map(p=>p.value).join('');}"
                        + "let r=ar.resolvedOptions(),t=alt.resolvedOptions();"
                        + "[en.formatToParts(1234.5,'days').map(p=>p.type+'='+p.value+(p.unit?'@'+p.unit:'')).join(),"
                        + "number(ar,1234.5),number(india,123456.25),[r.locale,r.style,r.numeric,r.numberingSystem].join(),"
                        + "[t.locale,t.numberingSystem].join(),Intl.RelativeTimeFormat.supportedLocalesOf(['en-US','zzzzzz','ko-KR']).join()].join('|');"),
                "all number parts carry the resolved unit and use the locale's separators and digit mapping");
    }

    /** Rejects invalid inputs and observes conversion order before validating finite values and units. / 잘못된 입력을 거부하고 유한값 및 단위 검사 전 변환 순서를 확인한다. */
    public void testBrandAndValidation() {
        Check.equal("TypeError,RangeError,RangeError,RangeError,TypeError,TypeError|number,unit|true|[object Intl.RelativeTimeFormat]",
                Scripts.eval("class Child extends Intl.RelativeTimeFormat{};let f=new Child('en'),trace=[];"
                        + "let invalid=[()=>Intl.RelativeTimeFormat(),()=>f.format(Infinity,'day'),()=>f.format(1,'minutesx'),"
                        + "()=>new Intl.RelativeTimeFormat('en',{numberingSystem:'invalid system'}),()=>f.format(1n,'day'),"
                        + "()=>Intl.RelativeTimeFormat.prototype.formatToParts.call({})];"
                        + "let labels=invalid.map(g=>{try{g();}catch(e){return e.name;}});"
                        + "try{f.format({valueOf(){trace.push('number');return NaN;}},{toString(){trace.push('unit');return 'day';}});}catch(e){}"
                        + "[labels.join(),trace.join(),f instanceof Child,Object.prototype.toString.call(f)].join('|');"),
                "relative time functions observe conversions and reject uninitialized instances");
    }
}
