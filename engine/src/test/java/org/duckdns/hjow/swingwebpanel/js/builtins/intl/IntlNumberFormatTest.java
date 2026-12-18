package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.js.interp.Scripts;

/** Exercises number formatting through script-visible ECMA-402 entry points. / 스크립트에 노출된 ECMA-402 진입점에서 숫자 서식을 검증한다. */
public final class IntlNumberFormatTest {
    /** Creates the script-level test suite. / 스크립트 시험 모음을 만든다. */
    public IntlNumberFormatTest() {
    }

    /** Checks locale-specific grouping, decimal precision, and exact BigInt and string inputs. / 지역별 그룹, 소수 정밀도, BigInt 및 문자열 입력의 정확성을 확인한다. */
    public void testDecimalAndLocalePrototypes() {
        Check.equal("1.234,5|12,34,567.5|٩٬٠٠٧٬١٩٩٬٢٥٤٬٧٤٠٬٩٩٣|9007199254740993.5|00042.00|1.003",
                Scripts.eval("let f=Intl.NumberFormat;"
                        + "[(1234.5).toLocaleString('de-DE'),(1234567.5).toLocaleString('hi-IN'),"
                        + "9007199254740993n.toLocaleString('en-u-nu-arab'),"
                        + "f('en',{useGrouping:false}).format('9007199254740993.5'),"
                        + "f('en',{minimumIntegerDigits:5,minimumFractionDigits:2,useGrouping:false}).format(42),"
                        + "f('es-ES',{useGrouping:'always'}).format(1003)].join('|');"),
                "the selected locale and exact mathematical value govern the result");
    }

    /** Checks grouping, positive signs and CLDR percentage affixes in typed parts. / 유형이 있는 부분의 그룹, 양수 부호와 CLDR 백분율 접사를 확인한다. */
    public void testPercentAndTypedParts() {
        Check.equal("plusSign=+,integer=1,group=\u202f,integer=234,decimal=,,fraction=5,literal=\u00a0,percentSign=%|"
                        + "ar-EG-u-nu-arab,arab|١٢٣٫٤|en-US,ko-KR|1000",
                Scripts.eval("let a=new Intl.NumberFormat('fr-FR',{style:'percent',signDisplay:'always',minimumFractionDigits:1}),"
                        + "b=new Intl.NumberFormat('ar-EG-u-nu-arab'),r=b.resolvedOptions();"
                        + "[a.formatToParts(12.345).map(p=>p.type+'='+p.value).join(),[r.locale,r.numberingSystem].join(),"
                        + "b.format(123.4),Intl.NumberFormat.supportedLocalesOf(['en-US','zzzzzz','ko-KR']).join(),"
                        + "new Intl.NumberFormat('en',{useGrouping:'min2'}).format(1000)].join('|');"),
                "parts preserve separators and percent placement in the selected data");
    }

    /** Checks exponent recomputation, directional rounding and negative zero. / 지수 재계산, 방향성 반올림과 음의 0을 확인한다. */
    public void testExponentRoundingAndSign() {
        Check.equal("1E3|12.3E3|integer:1,exponentSeparator:E,exponentMinusSign:-,exponentInteger:3|-0|0|NaN|+∞|"
                        + "-1.25|1.25|2|4",
                Scripts.eval("let f=Intl.NumberFormat, sci=f('en',{notation:'scientific',maximumFractionDigits:1}),"
                        + "eng=f('en',{notation:'engineering',maximumFractionDigits:1}),"
                        + "step=f('en',{minimumFractionDigits:2,maximumFractionDigits:2,roundingIncrement:25,roundingMode:'ceil'}),"
                        + "half=f('en',{maximumFractionDigits:0,roundingMode:'halfEven'});"
                        + "[sci.format(999.9),eng.format(12340),sci.formatToParts('.001').map(p=>p.type+':'+p.value).join(),"
                        + "f('en').format(-0),f('en',{signDisplay:'negative'}).format(-0.0001),"
                        + "f('en',{signDisplay:'exceptZero'}).format(NaN),f('en',{signDisplay:'always'}).format(Infinity),"
                        + "step.format(-1.49),step.format(1.01),half.format(2.5),half.format(3.5)].join('|');"),
                "typed exponent parts and sign decisions use the correctly rounded quantity");
    }

    /** Checks CLDR currency patterns, digits, names and accounting signs. / CLDR 통화 패턴과 자리, 이름과 회계 부호를 확인한다. */
    public void testCurrencyStyle() {
        Check.equal("($1,234.50)|integer=1,group=\u202f,integer=234,decimal=,,fraction=50,literal=\u00a0,currency=€|"
                        + "¥1,235|1.00 US dollars|USD\u00a02.00|EUR,code,standard,2",
                Scripts.eval("let f=Intl.NumberFormat;"
                        + "let eu=f('fr',{style:'currency',currency:'eur'}),code=f('en',{style:'currency',currency:'eur',currencyDisplay:'code'}),"
                        + "d=code.resolvedOptions();"
                        + "[f('en',{style:'currency',currency:'usd',currencySign:'accounting'}).format(-1234.5),"
                        + "eu.formatToParts(1234.5).map(p=>p.type+'='+p.value).join(),"
                        + "f('en',{style:'currency',currency:'jpy'}).format(1234.5),"
                        + "f('en',{style:'currency',currency:'USD',currencyDisplay:'name'}).format(1),"
                        + "f('en',{style:'currency',currency:'USD',currencyDisplay:'code'}).format(2),"
                        + "[d.currency,d.currencyDisplay,d.currencySign,d.minimumFractionDigits].join()].join('|');"),
                "currency names and symbols use locale patterns and ISO currency precision");
    }

    /** Checks sanctioned units, compound rates and localized compact patterns. / 허용 단위, 복합 단위 및 지역 축약 패턴을 확인한다. */
    public void testUnitsAndCompact() {
        Check.equal("1 meter|2 meters per hour|integer=2,literal= ,unit=m|1M|1.2 million|1.2万|"
                        + "integer=1,decimal=.,fraction=2,compact=K|compact,long,min2|TypeError,TypeError,RangeError,RangeError",
                Scripts.eval("let f=Intl.NumberFormat, long=f('en',{notation:'compact',compactDisplay:'long'}),o=long.resolvedOptions();"
                        + "let invalid=[()=>f('en',{style:'unit'}),()=>f('en',{style:'currency'}),()=>f('en',{unit:'furlong'}),"
                        + "()=>f('en',{currency:'u$'})];"
                        + "[f('en',{style:'unit',unit:'meter',unitDisplay:'long'}).format(1),"
                        + "f('en',{style:'unit',unit:'meter-per-hour',unitDisplay:'long'}).format(2),"
                        + "f('en',{style:'unit',unit:'meter'}).formatToParts(2).map(p=>p.type+'='+p.value).join(),"
                        + "f('en',{notation:'compact'}).format(999950),long.format(1200000),"
                        + "f('ja',{notation:'compact'}).format(12345),"
                        + "f('en',{notation:'compact'}).formatToParts(1234).map(p=>p.type+'='+p.value).join(),"
                        + "[o.notation,o.compactDisplay,o.useGrouping].join(),"
                        + "invalid.map(g=>{try{g();}catch(e){return e.name;}}).join()].join('|');"),
                "unit and compact categories use localized templates at the rounded value");
    }

    /** Verifies localized interval parts, approximate equality and ordered conversion. / 지역화 범위 부분, 근사 동일성과 변환 순서를 확인한다. */
    public void testRangesAndApproximation() {
        Check.equal("3–1|−∞–∞|integer=1@startRange,literal=–@shared,integer=2@endRange|"
                        + "approximatelySign=~@shared,integer=1@shared|≃1|TypeError,RangeError|start,end",
                Scripts.eval("let f=Intl.NumberFormat('en',{maximumFractionDigits:0}),"
                        + "parts=items=>items.map(p=>p.type+'='+p.value+'@'+p.source).join(), trace=[];"
                        + "let bad=[()=>f.formatRange(1),()=>f.formatRange({valueOf(){trace.push('start');return NaN;}},"
                        + "{valueOf(){trace.push('end');return 1;}})];"
                        + "[f.formatRange(3,1),Intl.NumberFormat('sv').formatRange(-Infinity,Infinity),parts(f.formatRangeToParts(1,2)),"
                        + "parts(f.formatRangeToParts(1.1,1.3)),Intl.NumberFormat('fr').formatRange(1,1),"
                        + "bad.map(g=>{try{g();}catch(e){return e.name;}}).join(),trace.join()].join('|');"),
                "the range identifies each endpoint and treats matching display values as approximate");
    }

    /** Verifies the optional legacy constructor and its limited unwrapping. / 선택적인 레거시 생성자와 제한된 내부 서식기 조회를 확인한다. */
    public void testLegacyConstructorReceiver() {
        Check.equal("true|50\u00a0%|percent|false,false,false|TypeError,TypeError,TypeError|true",
                Scripts.eval("let nf=Intl.NumberFormat, receiver=Object.create(nf.prototype),"
                        + "fromCall=nf.call(receiver,'fr',{style:'percent'}),"
                        + "symbol=Object.getOwnPropertySymbols(receiver)[0], d=Object.getOwnPropertyDescriptor(receiver,symbol);"
                        + "let bad=[()=>receiver.formatToParts(1),()=>receiver.formatRange(1,2),()=>nf.call(receiver,'en')];"
                        + "[receiver===fromCall,receiver.format(0.5),receiver.resolvedOptions().style,"
                        + "[d.writable,d.enumerable,d.configurable].join(),"
                        + "bad.map(g=>{try{g();}catch(e){return e.name;}}).join(),nf.call({}) instanceof nf].join('|');"),
                "legacy receiver wrapping preserves real slot checks on partition and range methods");
    }

    /** Checks branding, bound identities, and ordered option reads. / 내부 타입, 바인딩 함수의 동일성, 옵션을 읽는 순서를 확인한다. */
    public void testBrandAndOptions() {
        Check.equal("true|true|1|[object Intl.NumberFormat]|TypeError,TypeError,RangeError,RangeError|"
                        + "minimumIntegerDigits,minimumFractionDigits,maximumFractionDigits,minimumSignificantDigits,maximumSignificantDigits,"
                        + "roundingIncrement,roundingMode,roundingPriority,trailingZeroDisplay,compactDisplay,useGrouping,signDisplay",
                Scripts.eval("class Extended extends Intl.NumberFormat{};"
                        + "let x=new Extended('en'), fn=x.format, trace=[];"
                        + "let names=['minimumIntegerDigits','minimumFractionDigits','maximumFractionDigits','minimumSignificantDigits',"
                        + "'maximumSignificantDigits','roundingIncrement','roundingMode','roundingPriority','trailingZeroDisplay',"
                        + "'compactDisplay','useGrouping','signDisplay'], options={};"
                        + "names.forEach(n=>Object.defineProperty(options,n,{get(){trace.push(n);}}));"
                        + "Intl.NumberFormat('en',options);"
                        + "let invalid=[()=>Intl.NumberFormat.prototype.formatToParts.call({}),()=>x.format(Symbol()),"
                        + "()=>Intl.NumberFormat('en',{useGrouping:'yes'}),()=>Intl.NumberFormat('en',{roundingIncrement:9})];"
                        + "[x instanceof Extended,fn===x.format,fn(1),Object.prototype.toString.call(x),"
                        + "invalid.map(g=>{try{g();}catch(e){return e.name;}}).join(),trace.join()].join('|');"),
                "the accessible properties and errors follow the number formatter contract");
    }
}
