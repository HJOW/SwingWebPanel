package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import org.duckdns.hjow.swingwebpanel.js.interp.Scripts;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests ECMA-402 date and time formatting using bundled patterns. / 번들 패턴을 사용하는 ECMA-402 날짜·시간 서식을 검증한다. */
public final class IntlDateTimeFormatTest {
    /** Creates the script-level test suite. / 스크립트 시험 모음을 만든다. */
    public IntlDateTimeFormatTest() {
    }

    /** Checks numeric defaults and CLDR named months and weekdays. / 숫자 기본값과 CLDR 월·요일 이름을 확인한다. */
    public void testDatePatternsAndParts() {
        Check.equal("1/2/2024|2. Januar 2024|weekday=Tuesday,literal=, ,month=January,literal= ,day=2,literal=, ,year=2024"
                        + "|fr-FR,ko-KR|year,month,day",
                Scripts.eval("let f=Intl.DateTimeFormat,a=new f('en-US',{timeZone:'UTC'}),date=Date.UTC(2024,0,2);"
                        + "let full=new f('en',{timeZone:'UTC',dateStyle:'full'}),"
                        + "de=new f('de',{timeZone:'UTC',year:'numeric',month:'long',day:'numeric'});"
                        + "[a.format(date),de.format(date),full.formatToParts(date).map(p=>p.type+'='+p.value).join(),"
                        + "f.supportedLocalesOf(['fr-FR','zzzzzz','ko-KR']).join(),"
                        + "Object.keys(a.resolvedOptions()).slice(-3).join()].join('|');"),
                "date patterns and consuming year, month and weekday fields follow the locale data");
    }

    /** Checks absolute and named offsets with hour-cycle and fraction fields. / 시간 주기 및 소수 자릿수 필드와 절대·이름 시간대를 확인한다. */
    public void testTimeZonesAndCycle() {
        Check.equal("05:30:00.125|+05:30|20:00|America/New_York|00|24|٢٤",
                Scripts.eval("let f=Intl.DateTimeFormat,t=Date.UTC(2024,6,1,0,0,0,125),"
                        + "a=new f('en',{timeZone:'+0530',hourCycle:'h23',hour:'2-digit',minute:'2-digit',second:'2-digit',fractionalSecondDigits:3}),"
                        + "ny=new f('en',{timeZone:'us/eastern',hourCycle:'h23',hour:'2-digit',minute:'2-digit'});"
                        + "function hour(c,locale){return new f(locale,{timeZone:'UTC',hourCycle:c,hour:'2-digit'}).formatToParts(t)"
                        + ".filter(p=>p.type==='hour')[0].value;}"
                        + "[a.format(t),a.resolvedOptions().timeZone,ny.format(t),ny.resolvedOptions().timeZone,"
                        + "hour('h23','en'),hour('h24','en'),hour('h24','ar-u-nu-arab')].join('|');"),
                "fixed offsets, canonical names, daylight rules, and hour cycles are applied to the instant");
    }

    /** Checks constructor forms, branding, and invalid timestamps or options. / 생성자 형태와 내부 타입, 잘못된 시각 및 옵션을 확인한다. */
    public void testBrandAndValidation() {
        Check.equal("true|true|[object Intl.DateTimeFormat]|RangeError,RangeError,RangeError,TypeError,TypeError",
                Scripts.eval("let f=Intl.DateTimeFormat; class Sub extends f{};let a=new Sub('en',{timeZone:'UTC'});"
                        + "let invalid=[()=>f('en',{timeZone:'Invalid/Test'}),()=>f('en',{fractionalSecondDigits:4}),"
                        + "()=>a.format(NaN),()=>f('en',{dateStyle:'short',year:'numeric'}),()=>f.prototype.formatToParts.call({},0)];"
                        + "[a instanceof Sub,a.format===a.format,Object.prototype.toString.call(a),"
                        + "invalid.map(g=>{try{g();}catch(e){return e.name;}}).join()].join('|');"),
                "the new target, cached function and option validation follow the constructor contract");
    }
}
