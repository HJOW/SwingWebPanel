package org.duckdns.hjow.swingwebpanel.js.interp;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Exercises locale-sensitive prototype methods through the script entry point.
 * <p>
 * 스크립트 진입점으로 지역화 프로토타입 메서드를 검증한다.
 */
public final class LocaleFallbackTest {

    /** Creates the test suite. / 시험 묶음을 만든다. */
    public LocaleFallbackTest() {
    }

    /**
     * Tests Unicode 18 canonical equivalence and operand coercion before comparison.
     * <p>
     * Unicode 18의 정준 동치와 비교 전 피연산자 변환 순서를 검증한다.
     */
    public void testStringComparison() {
        Check.equal("left,right|true|true|true|true|TypeError|stop", Scripts.eval(
                "var log=[], out=[], compare=String.prototype.localeCompare;"
                + "var spare={toString(){throw 'reserved';}};"
                + "var a='\\u{11938}', b='\\u{11935}\\u{11930}';"
                + "var order=compare.call({toString(){log.push('left');return a;}},"
                + "{toString(){log.push('right');return b;}},spare,spare);"
                + "out.push(log.join(),Object.is(order,0),Object.is(b.localeCompare(a),0),"
                + "Object.is(('\\ud800'+a).localeCompare('\\ud800'+b),0),'a'.localeCompare('b')<0);"
                + "try{compare.call(null,{toString(){throw 'right';}});}catch(e){out.push(e.name);}"
                + "try{compare.call({toString(){throw 'stop';}},{toString(){throw 'right';}});}catch(e){out.push(e);}"
                + "out.join('|');"), "canonical equivalents match after ordered coercion");
        Check.equal("I,\u0130,\uD801\uDC00", Scripts.eval("var x={toString(){throw 'reserved';}};"
                + "['i'.toLocaleUpperCase(x),'\\u0130'.toLocaleUpperCase(x),'\\u{10428}'.toLocaleUpperCase(x)].join();"),
                "an empty locale request uses the default Unicode mappings");
    }

    /** Checks locale case tailoring and the precedence of the first language tag. / 지역 대소문자 변환과 첫 언어 태그 우선순위를 확인한다. */
    public void testLocaleCaseAndValidation() {
        Check.equal("İ|iı|i|i\u0307\u0301|I\u0301|i|𐐀|RangeError|TypeError|left,locale",
                Scripts.eval("var log=[],locales={length:1,get 0(){log.push('locale');return 'tr';}},"
                        + "receiver={toString(){log.push('left');return 'i';}};"
                        + "String.prototype.toLocaleUpperCase.call(receiver,locales);"
                        + "var invalid=[()=>''.toLocaleLowerCase('en#US'),()=>String.prototype.toLocaleUpperCase.call(null,'tr')];"
                        + "['i'.toLocaleUpperCase('tr'),'İI'.toLocaleLowerCase('az'),'I\u0307'.toLocaleLowerCase('tr'),"
                        + "'I\u0301'.toLocaleLowerCase('lt'),'i\u0307\u0301'.toLocaleUpperCase('lt'),"
                        + "'I'.toLocaleLowerCase(['en','tr']),'𐐨'.toLocaleUpperCase('tr'),"
                        + "invalid.map(f=>{try{f();}catch(e){return e.name;}}).join('|'),log.join()].join('|');"),
                "localized casing uses pinned rules without losing default full Unicode mappings");
    }

    /**
     * Checks localized numbers, invalid dates and receiver branding.
     * <p>
     * 지역화 숫자와 잘못된 날짜 및 수신 객체의 내부 타입을 확인한다.
     */
    public void testNumberBigIntAndDate() {
        Check.equal("1,234.568|-0|NaN|∞|-∞|-12,345,678,901,234,567,890|Invalid Date|Invalid Date|Invalid Date|true|"
                + "TypeError|TypeError|TypeError", Scripts.eval(
                "var spare={toString(){throw 'reserved';},get year(){throw 'reserved';}};"
                + "var number=Number.prototype.toLocaleString, big=BigInt.prototype.toLocaleString;"
                + "var date=Date.prototype.toLocaleString, invalid=new Date(NaN), valid=new Date(0);"
                + "var out=[number.call(new Number(1234.5678),'en-US'),(-0).toLocaleString('en-US'),"
                + "NaN.toLocaleString('en-US'),Infinity.toLocaleString('en-US'),(-Infinity).toLocaleString('en-US'),"
                + "big.call(Object(-12345678901234567890n),'en-US'),invalid.toLocaleString(spare,spare),"
                + "invalid.toLocaleDateString(spare,spare),invalid.toLocaleTimeString(spare,spare),"
                + "valid.toLocaleString('en',{timeZone:'UTC'}).startsWith(valid.toLocaleDateString('en',{timeZone:'UTC'}))];"
                + "[number,big,date].forEach(f=>{try{f.call({valueOf(){throw 'wrong';}},spare);}"
                + "catch(e){out.push(e.name);}});out.join('|');"),
                "locale methods format numbers with CLDR data and check internal receiver slots");
    }

    /**
     * Checks generic calls, sparse elements, fixed lengths and abrupt completion.
     * <p>
     * 범용 호출, 희소 원소, 길이 확보와 갑작스러운 완료를 검증한다.
     */
    public void testObjectArrayAndTypedArray() {
        Check.equal("true|5,,|length,0,method,2|2|1,|2|TypeError|stop|length,0", Scripts.eval(
                "var a=Array.prototype.toLocaleString, obj=Object.prototype.toLocaleString;"
                + "var reserved={toString(){throw 'reserved';}}, marker={},log=[], counts=[];"
                + "var o={toString(){return this===o&&arguments.length===0?marker:undefined;}};"
                + "var entry={toLocaleString(){counts.push(arguments.length);return this===entry?5:0;}};"
                + "var view={get length(){log.push('length');return 3;},get 0(){log.push('0');return entry;},"
                + "get 2(){log.push('2');return null;}};"
                + "var fun=entry.toLocaleString;"
                + "Object.defineProperty(entry,'toLocaleString',{get(){log.push('method');return fun;}});"
                + "var out=[obj.call(o,reserved,reserved)===marker,a.call(view,reserved,reserved),log.join(),counts.join()];"
                + "var buffer=new ArrayBuffer(2,{maxByteLength:4}), typed=new Uint8Array(buffer);typed[0]=1;"
                + "Number.prototype.toLocaleString=function(){'use strict';counts=[arguments.length];buffer.resize(1);return this;};"
                + "out.push(typed.toLocaleString(reserved,reserved),counts.join());"
                + "buffer.transfer();try{typed.toLocaleString(reserved);}catch(e){out.push(e.name);}"
                + "log=[];try{a.call({get length(){log.push('length');return 2;},"
                + "get 0(){log.push('0');return {toLocaleString(){throw 'stop';}};},get 1(){log.push('late');}});}"
                + "catch(e){out.push(e,log.join());}out.join('|');"),
                "element calls pass two arguments, retain receivers and stop at the first exception");
    }

    /** Checks numeric formatting options passed through array prototype entry points. / 배열 프로토타입 진입점이 숫자 서식 옵션을 전달하는지 확인한다. */
    public void testLocaleArraysForwardOptions() {
        Check.equal("1,25,2,50|١٬٢٣٤,٥|true,true,2|true,true,2", Scripts.eval(
                "let opts={minimumFractionDigits:2},types=new Uint16Array([1234,5]),"
                + "log=[],entry={toLocaleString(l,o){log.push(l==='de',o===opts,arguments.length);return 1;}};"
                + "let numbers=[1.25,2.5].toLocaleString('de',opts),d=types.toLocaleString('en-u-nu-arab');"
                + "[entry].toLocaleString('de',opts);let a=log.join();log=[];"
                + "Number.prototype.toLocaleString=entry.toLocaleString;new Uint8Array([1]).toLocaleString('de',opts);"
                + "[numbers,d,a,log.join()].join('|');"),
                "array and typed array receivers forward the caller's locale and options to element methods");
    }
}
