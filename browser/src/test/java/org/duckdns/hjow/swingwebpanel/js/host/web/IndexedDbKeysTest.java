package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbKey;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbKeyPath;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies the IndexedDB key ordering and key range bindings before database installation. / 데이터베이스 설치 전에 IndexedDB 키 순서와 키 범위 바인딩을 검증한다. */
public final class IndexedDbKeysTest {
    /** Creates the suite. / 검증 스위트를 만든다. */
    public IndexedDbKeysTest() {
    }

    /** Checks numeric, date, string, binary and array comparison. / 숫자·날짜·문자열·바이너리·배열의 비교를 확인한다. */
    public void testKeyOrder() {
        WebFixture f = fixture();
        Check.equal("-1,-1,-1,-1,-1,0,1,-1,0", f.js(
                "var b=new Uint8Array([255]),c=new Uint8Array([0]),d=new Uint8Array([0,1]);"
                + "[cmp(-Infinity,Infinity),cmp(Infinity,new Date(0)),cmp(new Date(0),''),cmp('x',c),cmp(b,[]),"
                + "cmp(-0,0),cmp(b,c),cmp(c,d),cmp([new Date(5),[1,2]],[new Date(5),[1,2]])].join()"),
                "key kinds follow the IndexedDB ordering and raw binary bytes are unsigned");
        Check.equal("-1,1,-1", f.js("[cmp([1],[1,2]),cmp([2],[1,9]),cmp('\ud800','\ue000')].join()"),
                "array prefixes and UTF-16 code units sort lexicographically");
    }

    /** Checks DataError for invalid rich keys and preserves exceptions from property access. / 잘못된 복합 키의 DataError와 속성 접근 중 예외가 그대로 전달되는지 확인한다. */
    public void testInvalidKeys() {
        WebFixture f = fixture();
        Check.equal("DataError,DataError,DataError,DataError,DataError,DataError,DataError,DataError,Error,TypeError", f.js(
                "function error(f){try {f();return 'ok';}catch(e){return e.name;}}"
                + "var self=[];self[0]=self;var shared=[1];var sparse=Array(1);var getter=[];"
                + "Object.defineProperty(getter,0,{get:function(){throw new Error('getter');}});"
                + "var detached=new ArrayBuffer(1);structuredClone(detached,{transfer:[detached]});"
                + "[NaN,new Date(NaN),null,{},1n,sparse,self,[shared,shared]].map(function(v){return error(function(){cmp(v,0);});})"
                + ".concat(error(function(){cmp(getter,0);}),error(function(){cmp(1);})).join()"),
                "ineligible builtins, holes and repeated arrays are rejected");
        Check.equal("DataError", f.js("error(function(){IDBKeyRange.only(detached);})"), "detached buffers are invalid keys");
    }

    /** Checks range membership, invalid limits and independent copies of mutable bounds. / 범위 포함, 잘못된 한계 및 변경 가능한 한계의 분리 복사본을 검증한다. */
    public void testKeyRangesCopyTheirEndpoints() {
        WebFixture f = fixture();
        Check.equal("true|[object IDBKeyRange]|false|true|true|false|undefined|true|3", f.js(
                "var r=IDBKeyRange.bound(1,5,true,false),top=IDBKeyRange.upperBound(3);"
                + "[r instanceof IDBKeyRange,Object.prototype.toString.call(r),r.includes(1),r.includes(4),r.includes(5),r.includes(6),"
                + "typeof top.lower,top.lowerOpen,top.upper].join('|')"), "lower and upper openness follow the stored bounds");
        Check.equal("8,9|true|true|true|DataError|DataError", f.js(
                "var raw=new Uint8Array([7,8,9,10]),view=raw.subarray(1,3),b=IDBKeyRange.only(view),x=b.lower;raw[1]=0;"
                + "new Uint8Array(x)[0]=0;var d=IDBKeyRange.only(new Date(1));d.lower.setTime(2);var i=IDBKeyRange.only([4,5]);i.lower[0]=9;"
                + "var a='',z='';try{IDBKeyRange.bound(5,1)}catch(e){a=e.name}try{IDBKeyRange.bound(1,1,true)}catch(e){z=e.name}"
                + "[Array.from(new Uint8Array(b.lower)).join(),b.lower!==b.upper,d.includes(new Date(1)),i.includes([4,5]),a,z].join('|')"),
                "copies retain the original bytes, date and array elements");
    }

    /** Checks extraction from own data, builtin metadata and compound paths. / 자체 데이터·내장 메타데이터 및 복합 경로에서 키 값 추출을 확인한다. */
    public void testKeyPathEvaluation() {
        WebFixture f = fixture();
        Check.equal("[7,3,3,3,\"text/plain\",\"sample\",4]|true|true|7", f.js(
                "var v=Object.create({inherited:9});v.data={key:7};v.text='a😀';v.array=[4,5,6];"
                + "v.file=new File(['abc'],'sample',{type:'text/plain',lastModified:4});"
                + "[JSON.stringify(pathValue(v,['data.key','text.length','array.length','file.size','file.type','file.name','file.lastModified'])),"
                + "pathValue(v,'inherited')===undefined,pathValue(v,'')===v,pathValue({한글:{class:7}},'한글.class')].join('|')"),
                "compound key paths extract own fields and the permitted builtin properties");
        Check.equal("2|1|SyntaxError,SyntaxError,SyntaxError,SyntaxError,SyntaxError,TypeError|true|1", f.js(
                "var getter=0;var it={get [Symbol.iterator](){getter++;return function(){return ['one','two'][Symbol.iterator]();}}};"
                + "var count=pathValue({one:1,two:2},it).length,flags={closed:false,steps:0};"
                + "var bad={[Symbol.iterator](){return {next:function(){flags.steps++;return {value:Symbol(),done:false};},"
                + "'return':function(){flags.closed=true;return {done:true};}};}};"
                + "var errors=['a b','a..b','a.','0a',[],bad].map(function(p){try{pathValue({},p);return 'ok';}catch(e){return e.name;}});"
                + "[count,getter,errors.join(),flags.closed,flags.steps].join('|')"),
                "key path sequence conversion reads the iterator once and closes an abrupt conversion");
    }

    /** Checks generated key insertion and distinct multiEntry keys. / 생성 키 삽입과 중복 없는 multiEntry 키를 확인한다. */
    public void testGeneratedKeysAndMultiEntry() {
        WebFixture f = fixture();
        Check.equal("19|true|true|false|DataError|true", f.js(
                "var o={};injectKey(o,'__proto__.entry',19);var other={path:8};var err='';"
                + "try{injectKey(other,'path.id',3);}catch(e){err=e.name;}"
                + "[o.__proto__.entry,Object.getPrototypeOf(o)===Object.prototype,Object.hasOwn(o,'__proto__'),"
                + "Object.hasOwn(Object.prototype,'entry'),err,other.path===8].join('|')"),
                "generated paths are created as own data and invalid paths do not change the record");
        Check.equal("[20,10,[1,2],30]", f.js(
                "var sample=[20,null,10,20,[1,2],[1,2],undefined,30];"
                + "Object.defineProperty(sample,1,{get:function(){throw new Error('skip');}});JSON.stringify(multiKey(sample));"),
                "multiEntry skips invalid values and keeps only the first of equal keys");
    }

    /** Installs just the key bindings and comparison function for these focused tests. / 이 집중 검증을 위해 키 바인딩과 비교 함수만 설치한다. */
    private static WebFixture fixture() {
        WebFixture result = new WebFixture();
        final IndexedDbKeys keys = new IndexedDbKeys(result.scripts.getBridge());
        keys.install();
        JsRealm realm = result.scripts.getRealm();
        Natives.method(realm, realm.getGlobalObject(), "cmp", 2, keys, "compare");
        realm.getGlobalObject().defineBuiltin("pathValue", realm.newFunction("pathValue", 2, new NativeFunction.Call() {
            /** Returns the evaluated path for the test inputs. / 시험 입력의 경로 값을 반환한다. */
            public JsValue call(JsRealm realm, JsValue self, JsValue[] args) {
                JsValue value = keys.evaluatePath(args[0], keys.keyPath(args[1]));
                return value == null ? Js.UNDEFINED : value;
            }
        }));
        realm.getGlobalObject().defineBuiltin("injectKey", realm.newFunction("injectKey", 3, new NativeFunction.Call() {
            /** Inserts a generated value into the test record. / 시험 레코드에 생성 키를 넣는다. */
            public JsValue call(JsRealm realm, JsValue self, JsValue[] args) {
                IdbKeyPath path = keys.keyPath(args[1]);
                keys.inject(args[0], path, keys.requireKey(args[2]));
                return Js.UNDEFINED;
            }
        }));
        realm.getGlobalObject().defineBuiltin("multiKey", realm.newFunction("multiKey", 1, new NativeFunction.Call() {
            /** Returns the converted distinct keys as script values. / 변환한 중복 없는 키를 스크립트 값으로 반환한다. */
            public JsValue call(JsRealm realm, JsValue self, JsValue[] args) {
                IdbKey converted = IndexedDbKeys.convertMultiEntry(args[0]);
                return keys.value(converted);
            }
        }));
        return result;
    }
}
