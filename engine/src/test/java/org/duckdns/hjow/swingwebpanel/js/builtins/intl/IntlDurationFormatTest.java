package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import org.duckdns.hjow.swingwebpanel.js.interp.Scripts;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests ECMA-402 duration records, display widths and digital fields. / ECMA-402 기간 레코드와 표시 너비, 디지털 필드를 검증한다. */
public final class IntlDurationFormatTest {
    /** Creates the script-level duration format suite. / 기간 서식 스크립트 시험 모음을 만든다. */
    public IntlDurationFormatTest() {
    }

    /** Checks localized unit labels, grouping formats, and the single displayed negative sign. / 지역 단위 이름과 목록 서식 및 한 번만 나오는 음수 부호를 확인한다. */
    public void testNamedUnitsAndSign() {
        Check.equal("1 year, 2 months, 3 days|-0 minutes, 2 seconds|integer=1@hour,literal= @hour,unit=hour@hour,"
                        + "literal=, @,integer=2@minute,literal= @minute,unit=minutes@minute|en-US,ko-KR",
                Scripts.eval("let f=Intl.DurationFormat,a=new f('en',{style:'long'}),b=new f('en',{style:'long',minutesDisplay:'always'});"
                        + "[a.format({years:1,months:2,days:3}),b.format({seconds:-2}),"
                        + "a.formatToParts({hours:1,minutes:2}).map(p=>p.type+'='+p.value+'@'+(p.unit||'')).join(),"
                        + "f.supportedLocalesOf(['en-US','zzzzzz','ko-KR']).join()].join('|');"),
                "duration labels use the selected CLDR unit list and only the first displayed value carries its sign");
    }

    /** Checks digital separators, explicit fractional digits and localized digits. / 디지털 구분자, 명시 소수 자릿수와 지역 숫자를 확인한다. */
    public void testDigitalAndFractions() {
        Check.equal("1:02:03.123456789|-0:01:02.30|1.02.03|١:٠٢:٠٣|integer=0@hour,literal=:@,integer=00@minute,"
                        + "literal=:@,integer=00@second,decimal=.@second,fraction=125@second|numeric,2-digit,numeric,auto,2",
                Scripts.eval("let f=Intl.DurationFormat,a=new f('en',{style:'digital'}),"
                        + "b=new f('en',{style:'digital',fractionalDigits:2}),o=b.resolvedOptions(),"
                        + "input={hours:1,minutes:2,seconds:3};"
                        + "[a.format({...input,milliseconds:123,microseconds:456,nanoseconds:789}),"
                        + "b.format({minutes:-1,seconds:-2,milliseconds:-309}),new f('da',{style:'digital'}).format(input),"
                        + "new f('en-u-nu-arab',{style:'digital'}).format(input),"
                        + "a.formatToParts({milliseconds:125}).map(p=>p.type+'='+p.value+'@'+(p.unit||'')).join(),"
                        + "[o.hours,o.minutes,o.milliseconds,o.millisecondsDisplay,o.fractionalDigits].join()].join('|');"),
                "digital time uses exact fractional arithmetic and preserves unit metadata");
    }

    /** Checks sign agreement, the duration bound, constructor branding and property access order. / 부호 일치, 기간 상한, 생성자 내부 타입 및 프로퍼티 접근 순서를 확인한다. */
    public void testValidationAndReadOrder() {
        Check.equal("true|[object Intl.DurationFormat]|days,hours,microseconds,milliseconds,minutes,months,nanoseconds,seconds,weeks,years|"
                        + "RangeError,TypeError,RangeError,RangeError,RangeError,RangeError,TypeError,TypeError",
                Scripts.eval("let f=Intl.DurationFormat;class Child extends f{};let d=new Child('en'),trace=[],o={};"
                        + "['years','weeks','seconds','nanoseconds','months','minutes','milliseconds','microseconds','hours','days']"
                        + ".forEach(n=>Object.defineProperty(o,n,{get(){trace.push(n);return 0;}}));d.format(o);"
                        + "let bad=[()=>d.format('P1D'),()=>d.format({}),()=>d.format({hours:-1,minutes:3}),"
                        + "()=>d.format({months:4294967296}),()=>d.format({seconds:9007199254740992}),"
                        + "()=>new f('en',{hours:'numeric',minutes:'long'}),()=>f('en'),()=>f.prototype.format.call({},o)];"
                        + "[d instanceof Child,Object.prototype.toString.call(d),trace.join(),"
                        + "bad.map(g=>{try{g();}catch(e){return e.name;}}).join()].join('|');"),
                "duration record validation gathers ordered fields and checks integer ranges and compatible styles");
    }
}
