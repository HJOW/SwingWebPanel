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
        Check.equal("05:30:00.125|+05:30|20:00|US/Eastern|00|24|٢٤",
                Scripts.eval("let f=Intl.DateTimeFormat,t=Date.UTC(2024,6,1,0,0,0,125),"
                        + "a=new f('en',{timeZone:'+0530',hourCycle:'h23',hour:'2-digit',minute:'2-digit',second:'2-digit',fractionalSecondDigits:3}),"
                        + "ny=new f('en',{timeZone:'us/eastern',hourCycle:'h23',hour:'2-digit',minute:'2-digit'});"
                        + "function hour(c,locale){return new f(locale,{timeZone:'UTC',hourCycle:c,hour:'2-digit'}).formatToParts(t)"
                        + ".filter(p=>p.type==='hour')[0].value;}"
                        + "[a.format(t),a.resolvedOptions().timeZone,ny.format(t),ny.resolvedOptions().timeZone,"
                        + "hour('h23','en'),hour('h24','en'),hour('h24','ar-u-nu-arab')].join('|');"),
                "fixed offsets, canonical names, daylight rules, and hour cycles are applied to the instant");
    }

    /** Checks both a time zone created after JRE 6 and seasonal clock transitions. / JRE 6 이후 생성한 시간대와 계절별 시계 전환을 확인한다. */
    public void testBundledIanaTimeZoneRules() {
        Check.equal("01:00|02:00|01:59|03:00|01:59|03:00|America/Coyhaique|Etc/GMT|Africa/Abidjan",
                Scripts.eval("let f=Intl.DateTimeFormat;let clock=(timeZone,t)=>f('en',{timeZone,hourCycle:'h23',hour:'2-digit',minute:'2-digit'}).format(t);"
                        + "let winter=Date.UTC(2026,6,15,5),ny=Date.UTC(2026,2,8,7),berlin=Date.UTC(2026,2,29,1);"
                        + "[clock('America/Santiago',winter),clock('America/Coyhaique',winter),"
                        + "clock('America/New_York',ny-60000),clock('America/New_York',ny),clock('Europe/Berlin',berlin-60000),"
                        + "clock('Europe/Berlin',berlin),f('en',{timeZone:'america/coyhaique'}).resolvedOptions().timeZone,"
                        + "f('en',{timeZone:'etc/gmt'}).resolvedOptions().timeZone,f('en',{timeZone:'africa/ABIDJAN'}).resolvedOptions().timeZone].join('|');"),
                "the named zone archive applies modern offsets without discarding accepted aliases");
    }

    /** Checks CLDR day periods and style width under a different hour cycle. / CLDR 하루 시간대와 다른 시간 주기의 스타일 너비를 확인한다. */
    public void testDayPeriodAndStyleWidth() {
        Check.equal("midnight|in the morning|noon|in the evening|14:05:06 Coordinated Universal Time|fractionalSecond",
                Scripts.eval("let f=Intl.DateTimeFormat,p=f('en',{dayPeriod:'long',timeZone:'UTC'}),"
                        + "full=f('en',{timeStyle:'full',hourCycle:'h23',timeZone:'UTC'}),"
                        + "fraction=f('en',{minute:'numeric',second:'numeric',fractionalSecondDigits:2,timeZone:'UTC'});"
                        + "[p.format(0),p.format(3*3600000),p.format(12*3600000),p.format(19*3600000),"
                        + "full.format(Date.UTC(2026,0,1,14,5,6)),fraction.formatToParts(234).slice(-1)[0].type].join('|');"),
                "clock points and range rules retain the pinned label and field widths");
    }

    /** Verifies locale calendar preferences and Japanese era transitions at local midnight. / 로케일의 달력 선호도와 지역 자정의 일본력 시대 전환을 검증한다. */
    public void testCalendarEraAndLocalBoundary() {
        Check.equal("平成,31|令和,元|ปฏิทินญี่ปุ่น,buddhist,2567|roc,113|1,BC|gregory,2024",
                Scripts.eval("let f=Intl.DateTimeFormat,j=f('ja-JP-u-ca-japanese',{timeZone:'Asia/Tokyo',year:'numeric',era:'long'});"
                        + "const fields=(x,t)=>x.formatToParts(t).filter(p=>p.type==='era'||p.type==='year').map(p=>p.value).join();"
                        + "let thai=f('th-TH',{year:'numeric',timeZone:'UTC'}),"
                        + "roc=f('en-u-ca-roc',{year:'numeric',timeZone:'UTC'}),"
                        + "greg=f('en',{calendar:'gregory',year:'numeric',era:'short',timeZone:'UTC'}),"
                        + "forced=f('th-TH-u-ca-buddhist',{calendar:'gregory',year:'numeric',timeZone:'UTC'}),"
                        + "year=Date.UTC(2024,1,29),bc=new Date(0);bc.setUTCFullYear(0);"
                        + "[fields(j,Date.UTC(2019,3,30,14,59)),fields(j,Date.UTC(2019,3,30,15)),"
                        + "[new Intl.DisplayNames('th',{type:'calendar'}).of('japanese'),thai.resolvedOptions().calendar,fields(thai,year)].join(),"
                        + "[roc.resolvedOptions().calendar,roc.formatToParts(year).filter(p=>p.type==='year')[0].value].join(),"
                        + "fields(greg,bc),[forced.resolvedOptions().calendar,fields(forced,year)].join()].join('|');"),
                "calendar data uses the era for the selected local date rather than the UTC date");
    }

    /** Checks scoped Date defaults and rejects incompatible style fields. / Date 메서드별 기본값을 확인하고 호환되지 않는 스타일을 거부한다. */
    public void testDatePrototypeDefaults() {
        Check.equal("1/2/2024|3:04:05\u202fAM|2. Januar 2024|Invalid Date|TypeError|TypeError|true",
                Scripts.eval("let d=new Date(Date.UTC(2024,0,2,3,4,5)),tz={timeZone:'UTC'};"
                        + "let bad=[()=>d.toLocaleDateString('en',{timeStyle:'short'}),()=>d.toLocaleTimeString('en',{dateStyle:'short'})];"
                        + "[d.toLocaleDateString('en',tz),d.toLocaleTimeString('en',tz),d.toLocaleDateString('de',{dateStyle:'long',timeZone:'UTC'}),"
                        + "new Date(NaN).toLocaleString(Symbol(),null),bad.map(g=>{try{g();}catch(e){return e.name;}}).join('|'),"
                        + "d.toLocaleString('en',tz).includes('1/2/2024')&&d.toLocaleString('en',tz).includes('3:04:05')].join('|');"),
                "Date methods localize their own default fields and keep invalid-date behavior");
    }

    /** Verifies interval selection, shared fields, and ordered range conversion. / 범위 선택, 공유 필드 및 범위 변환 순서를 검증한다. */
    public void testDateTimeRanges() {
        Check.equal("Jan 2\u2009–\u20095, 2024|month=Jan@shared,day=2@startRange,day=5@endRange,year=2024@shared|true|"
                        + "TypeError,RangeError|first,last",
                Scripts.eval("let f=Intl.DateTimeFormat('en',{timeZone:'UTC',year:'numeric',month:'short',day:'numeric'}),"
                        + "a=Date.UTC(2024,0,2),b=Date.UTC(2024,0,5),trace=[];"
                        + "let bad=[()=>f.formatRange(a),()=>f.formatRange({valueOf(){trace.push('first');return NaN;}},"
                        + "{valueOf(){trace.push('last');return b;}})];"
                        + "[f.formatRange(a,b),f.formatRangeToParts(a,b).filter(p=>p.type!=='literal').map(p=>p.type+'='+p.value+'@'+p.source).join(),"
                        + "f.formatRangeToParts(a,a+1).every(p=>p.source==='shared'),"
                        + "bad.map(g=>{try{g();}catch(e){return e.name;}}).join(),trace.join()].join('|');"),
                "the locale's interval layout identifies the shared month and year and distinct days");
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
