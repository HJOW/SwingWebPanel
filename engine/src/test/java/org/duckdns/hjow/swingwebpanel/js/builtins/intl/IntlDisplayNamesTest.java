package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import org.duckdns.hjow.swingwebpanel.js.interp.Scripts;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests the locale, code and fallback behavior of Intl.DisplayNames. / Intl.DisplayNames의 로케일·코드·대체 동작을 검증한다. */
public final class IntlDisplayNamesTest {
    /** Creates the script-level test suite. / 스크립트 시험 모음을 만든다. */
    public IntlDisplayNamesTest() {
    }

    /** Looks up all code types and composes a standard language label. / 모든 코드 유형을 조회하고 표준 언어 이름을 조합한다. */
    public void testDisplayTypesAndLocale() {
        Check.equal("British English|English (United Kingdom)|inglés británico|US|Latin|US Dollar|Gregorian Calendar|time zone|zone",
                Scripts.eval("let d=(type,options,locale='en')=>new Intl.DisplayNames(locale,Object.assign({type},options));"
                        + "[d('language').of('EN-gb'),d('language',{languageDisplay:'standard'}).of('en-GB'),"
                        + "d('language',{},'es').of('en-GB'),d('region',{style:'short'}).of('us'),d('script').of('LATN'),"
                        + "d('currency').of('usd'),d('calendar').of('GREGORY'),d('dateTimeField').of('timeZoneName'),"
                        + "d('dateTimeField',{style:'narrow'}).of('timeZoneName')].join('|');"),
                "typed names use the requested locale, width, and canonical code");
    }

    /** Checks canonical aliases, label fallback, prototype branding and option order. / 정준 별칭, 이름 대체, 프로토타입 내부 타입과 옵션 순서를 확인한다. */
    public void testValidationAndFallback() {
        Check.equal("Hebrew|QZ|true|true|locale,style,type,fallback|TypeError,TypeError,TypeError,RangeError,RangeError,RangeError"
                        + "|en-GB,ko-KR|localeMatcher,style,type,fallback,languageDisplay",
                Scripts.eval("let d=Intl.DisplayNames, g=(type,code)=>new d('en',{type}).of(code);"
                        + "class Derived extends d{};let a=new Derived('en',{type:'region'}),"
                        + "b=new d('en',{type:'region',fallback:'none'}),trace=[],options={};"
                        + "['localeMatcher','style','type','fallback','languageDisplay'].forEach(n=>"
                        + "Object.defineProperty(options,n,{get(){trace.push(n);return n==='type'?'currency':undefined;}}));"
                        + "new d('en',options);"
                        + "let invalid=[()=>d('en',{}),()=>new d('en'),()=>d.prototype.of.call({},'US'),"
                        + "()=>g('region','USA'),()=>g('language','en-u-ca-gregory'),()=>g('calendar','islamicc')];"
                        + "[g('language','iw'),a.of('qz'),b.of('qz')===undefined,a instanceof Derived,Object.keys(a.resolvedOptions()).join(),"
                        + "invalid.map(f=>{try{f();}catch(e){return e.name;}}).join(),d.supportedLocalesOf(['en-gb','zzzzzz','ko-KR']).join(),"
                        + "trace.join()].join('|');"),
                "codes are validated and options are accessed in specification order");
    }
}
