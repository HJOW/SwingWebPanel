package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import org.duckdns.hjow.swingwebpanel.js.interp.Scripts;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies Intl locale operations through the script engine's public entry point. / 스크립트 엔진의 공개 진입점을 통해 Intl 로케일 연산을 검증한다. */
public final class IntlLocaleTest {
    /** Creates the test suite. / 시험 묶음을 만든다. */
    public IntlLocaleTest() {
    }

    /** Checks sparse array-like lists, receiver branding, canonical aliases and observable property access. / 희소 유사 배열, 내부 슬롯, 정준 별칭과 관찰 가능한 프로퍼티 접근을 검증한다. */
    public void testCanonicalLocales() {
        Check.equal("[object Intl]|he-IL,en-US|he-IL|length,2,first|0|TypeError,TypeError,RangeError,RangeError",
                Scripts.eval("let log=[],out=[Object.prototype.toString.call(Intl)];"
                        + "let locale=new Intl.Locale('iw-IL');locale.toString=()=>{throw 'used'};"
                        + "let prototype={get 2(){log.push('2');return 'en-us';}};"
                        + "let list=Object.create(prototype);"
                        + "Object.defineProperty(list,'length',{get(){log.push('length');return 5;}});"
                        + "list[0]=locale;list[3]='HE-il';list[4]={toString(){log.push('first');return 'en-US';}};"
                        + "out.push(Intl.getCanonicalLocales(list).join(),Intl.getCanonicalLocales(locale).join(),log.join(),"
                        + "Intl.getCanonicalLocales().length);let errors=[];"
                        + "for(let input of [null,[7],['en_US'],['sl-rozaj-ROZAJ']])"
                        + "{try{Intl.getCanonicalLocales(input);}catch(e){errors.push(e.name);}}"
                        + "out.push(errors.join());out.join('|');"), "canonical lists validate, deduplicate and preserve collection order");
    }

    /** Checks slot access, all ordered constructor options, aliasing and maximization or minimization. / 슬롯 접근, 생성자 옵션 순서, 별칭 처리 및 최대화·최소화를 검증한다. */
    public void testLocaleOptionsAndTransforms() {
        Check.equal("zh-Hant-TW-fonipa-u-ca-islamic-civil-co-pinyin-fw-sun-hc-h23-kf-upper-kn-nu-latn-x-u-old"
                        + "|zh-Hant-TW-fonipa|zh|Hant|TW|fonipa|islamic-civil|pinyin|sun|h23|upper|true|latn"
                        + "|[object Intl.Locale]|true|false|zh-Hant-TW|zh-TW|language,script,region,variants,calendar,"
                        + "collation,firstDayOfWeek,hourCycle,caseFirst,numeric,numberingSystem",
                Scripts.eval("let trace=[];let vals={language:'ZH',script:'hant',region:'tw',variants:'fonipa',calendar:'islamicc',"
                        + "collation:'pinyin',firstDayOfWeek:7,hourCycle:'h23',caseFirst:'upper',numeric:1,numberingSystem:'LATN'};"
                        + "let dict=new Proxy(vals,{get(t,p){trace.push(p);return t[p];}});"
                        + "class Child extends Intl.Locale{};let loc=new Child('sh-u-nu-arab-x-u-old',dict), m=new Child('zh-TW');"
                        + "[loc,loc.baseName,loc.language,loc.script,loc.region,loc.variants,loc.calendar,loc.collation,"
                        + "loc.firstDayOfWeek,loc.hourCycle,loc.caseFirst,loc.numeric,loc.numberingSystem,"
                        + "Object.prototype.toString.call(loc),loc instanceof Child,m.maximize() instanceof Child,"
                        + "m.maximize(),m.maximize().minimize(),trace.join()].join('|');"), "Locale applies options and retains private use");
    }

    /** Checks invalid input, coercion order and built-in descriptors. / 잘못된 입력, 변환 순서와 내장 프로퍼티 속성을 검증한다. */
    public void testLocaleValidationAndDescriptors() {
        Check.equal("TypeError,TypeError,TypeError,RangeError,RangeError,RangeError,RangeError,TypeError|false|true|1|false|false|true",
                Scripts.eval("let methods=[()=>Intl.Locale('ko'),()=>new Intl.Locale(42),()=>new Intl.Locale('_',null),"
                        + "()=>new Intl.Locale('en',{language:'en-US'}),()=>new Intl.Locale('en',{variants:'fonipa-FONIPA'}),"
                        + "()=>new Intl.Locale('en',{firstDayOfWeek:'8'}),()=>new Intl.Locale('en',{hourCycle:'H23'}),"
                        + "()=>Intl.Locale.prototype.maximize.call({})];"
                        + "let errors=methods.map(f=>{try{f();}catch(e){return e.name;}}).join();"
                        + "let proto=Intl.Locale.prototype,d=Object.getOwnPropertyDescriptor(proto,'baseName');"
                        + "[errors,new Intl.Locale('en',{numeric:false}).numeric,new Intl.Locale('en-u-kn').numeric,"
                        + "Intl.Locale.length,d.enumerable,Object.getOwnPropertyDescriptor(Intl.Locale,'prototype').writable,d.configurable].join('|');"),
                "malformed locale arguments and unbranded receivers are rejected at the right boundary");
    }

    /** Checks CLDR preferences, explicit keyword overrides and IANA region time zones. / CLDR 선호도, 명시 키워드 및 IANA 지역 시간대를 검증한다. */
    public void testLocalePreferences() {
        Check.equal("buddhist,gregory|buddhist,gregory|japanese|emoji,eor,phonebk|pinyin|h23,h11,h12|h24|arab|arabext|latn"
                        + "|Asia/Seoul|true|true|0|true|TypeError,TypeError,TypeError,TypeError,TypeError,TypeError,TypeError",
                Scripts.eval("let th=new Intl.Locale('th'), jp=new Intl.Locale('ja'), de=new Intl.Locale('de-AT');"
                        + "let kr=new Intl.Locale('ko-KR'), us=new Intl.Locale('en-US'), z=us.getTimeZones();"
                        + "let names=['getCalendars','getCollations','getHourCycles','getNumberingSystems','getTimeZones','getTextInfo','getWeekInfo'];"
                        + "let errors=names.map(n=>{try{Intl.Locale.prototype[n].call({});}catch(e){return e.name;}});"
                        + "[th.getCalendars(),new Intl.Locale('fa-u-rg-thzzzz').getCalendars(),"
                        + "new Intl.Locale('en-u-rg-thzzzz',{calendar:'japanese'}).getCalendars(),de.getCollations(),"
                        + "new Intl.Locale('zh-u-co-pinyin').getCollations(),jp.getHourCycles(),new Intl.Locale('ja-u-hc-h24').getHourCycles(),"
                        + "new Intl.Locale('ar-EG').getNumberingSystems(),new Intl.Locale('fa').getNumberingSystems(),"
                        + "new Intl.Locale('ar-EG',{numberingSystem:'latn'}).getNumberingSystems(),kr.getTimeZones(),"
                        + "new Intl.Locale('ko').getTimeZones()===undefined,z.includes('America/Denver') && z.join()===z.slice().sort().join(),"
                        + "new Intl.Locale('en-001').getTimeZones().length,z!==us.getTimeZones(),errors].join('|');"),
                "information methods read branded slots and return fresh lists with canonical values");
    }

    /** Checks week override precedence and script direction. / 주 시작일 재정의 우선순위와 문자 체계 방향을 검증한다. */
    public void testWeekAndDirection() {
        Check.equal("7:6,7|1:6,7|4:4,5|6:4,5|1:6,7|7:5,6|rtl|ltr|rtl|true|firstDay,weekend",
                Scripts.eval("function w(tag){let r=new Intl.Locale(tag).getWeekInfo();return r.firstDay+':'+r.weekend.join();}"
                        + "[w('en-US'),w('en-GB'),w('en-US-u-ca-iso8601-fw-thu-rg-afzzzz'),w('en-US-u-ca-iso8601-rg-afzzzz'),"
                        + "w('en-US-u-ca-iso8601'),w('en-u-sd-ilta'),new Intl.Locale('ar').getTextInfo().direction,"
                        + "new Intl.Locale('ar-Latn').getTextInfo().direction,new Intl.Locale('und-Hebr').getTextInfo().direction,"
                        + "new Intl.Locale('en-Zzzz').getTextInfo().direction===undefined,"
                        + "Object.keys(new Intl.Locale('en').getWeekInfo())].join('|');"),
                "regional overrides, keyword choices and ISO weekend ranges retain their precedence");
    }
}
