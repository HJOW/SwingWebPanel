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
        Check.equal("plusSign=+,integer=1,group= ,integer=234,decimal=,,fraction=5,literal= ,percentSign=%|"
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
