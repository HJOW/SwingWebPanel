package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Tests the readable stream bindings with actual browser script execution.
 * <p>
 * 실제 브라우저 스크립트 실행으로 읽기 스트림 바인딩을 검사한다.
 */
public final class ReadableStreamTest {
    /** Creates a suite for the runner. / 실행기에 제공할 시험 묶음을 만든다. */
    public ReadableStreamTest() {
    }

    /** Checks FIFO reads, queued data on close and brand checks. / FIFO 읽기, 닫힐 때 대기 데이터와 인터페이스 타입을 검사한다. */
    public void testReaderClosesAfterQueuedChunks() {
        WebFixture f = new WebFixture();
        f.js("var log=[], saved; var stream=new ReadableStream({start(c){saved=c;}});"
                + "var r=stream.getReader(); log.push(stream.locked, r instanceof ReadableStreamDefaultReader);"
                + "try{stream.getReader();}catch(e){log.push(e.name);}"
                + "r.read().then(item=>log.push(item.value+':'+item.done)); saved.enqueue('a'); saved.enqueue('b'); saved.close();"
                + "r.closed.then(()=>log.push('closed'));"
                + "r.read().then(item=>log.push(item.value+':'+item.done));"
                + "r.read().then(item=>{log.push(item.done,stream.locked);r.releaseLock();log.push(stream.locked);});");
        f.run();
        Check.equal("true,true,TypeError,a:false,closed,b:false,true,true,false", f.js("log.join(',')"), "read and close order");
    }

    /** Checks lock release with pending reads and asynchronous cancellation. / 대기 읽기가 있는 잠금 해제와 비동기 취소를 검사한다. */
    public void testReleaseAndCancel() {
        WebFixture f = new WebFixture();
        f.js("var log=[], saved, finish; var stream=new ReadableStream({start(c){saved=c;},cancel(reason){"
                + "log.push('cancel '+reason); return new Promise(resolve=>finish=resolve);}});"
                + "var first=stream.getReader();var original=first.closed;first.read().catch(e=>log.push('read '+e.name));"
                + "original.catch(e=>log.push('closed '+e.name));first.releaseLock();"
                + "var r=new ReadableStreamDefaultReader(stream);log.push(original===first.closed);"
                + "stream.cancel().catch(e=>log.push('lock '+e.name));r.read().then(item=>log.push('done '+item.done));");
        f.run();
        Check.equal("true,closed TypeError,read TypeError,lock TypeError", f.js("log.join(',')"), "old promises reject on release");
        f.js("r.cancel('stop').then(value=>log.push('settled '+value));");
        f.run();
        Check.equal("true,closed TypeError,read TypeError,lock TypeError,cancel stop,done true", f.js("log.join(',')"),
                "pending read closes while cancellation waits for the source");
        f.js("finish(7);");
        f.run();
        Check.equal("settled undefined", f.js("log.pop()"), "the result of cancelling is undefined");
    }

    /** Exercises start, pull, asynchronous iteration and Array.fromAsync. / start, pull, 비동기 반복과 Array.fromAsync를 시험한다. */
    public void testAsyncIterationAndFromAsync() {
        WebFixture f = new WebFixture();
        f.js("var log=[], next=0, start; var stream=new ReadableStream({"
                + "start(c){return new Promise(resolve=>start=resolve);},pull(c){c.enqueue(++next);if(next===3)c.close();}},"
                + "{highWaterMark:0}); var values=Array.fromAsync(stream,x=>x*2);"
                + "values.then(x=>log.push(x.join('|'),stream.locked));"
                + "var other=new ReadableStream({start(c){c.enqueue(5);c.enqueue(6);c.close();}});"
                + "(async()=>{let n=0;for await(const x of other)n+=x;log.push(n,other.locked);})();");
        f.run();
        Check.equal("0,11,false", f.js("[next].concat(log).join(',')"), "pull waits for start while another stream finishes");
        f.js("start();");
        f.run();
        Check.equal("11,false,2|4|6,false", f.js("log.join(',')"), "Array.fromAsync releases the lock after consuming the source");
    }

    /** Checks queued iterator return, preventCancel and errors during iteration. / 대기 중인 반복자 반환, preventCancel과 반복 오류를 검사한다. */
    public void testIteratorReturnAndFailure() {
        WebFixture f = new WebFixture();
        f.js("var log=[], saved; var stream=new ReadableStream({start(c){saved=c;},cancel(){log.push('cancel');}});"
                + "var it=stream.values({preventCancel:true});it.next().then(r=>log.push(r.value));"
                + "it.return('end').then(r=>log.push(r.value,stream.locked)); saved.enqueue('first'); saved.enqueue('second');");
        f.run();
        Check.equal("first,end,false", f.js("log.join(',')"), "return is queued behind next and unlocks without cancelling");
        f.js("var broken=stream.values();broken.next().then(r=>log.push(r.value));"
                + "broken.next().catch(e=>log.push(e,stream.locked));");
        f.run();
        Check.equal("false", f.js("saved.error('broken');String(stream.locked)"), "the read error unlocks before the iterator promise reacts");
        f.run();
        Check.equal("first,end,false,second,broken,false", f.js("log.join(',')"), "queued chunk and subsequent error are delivered in order");
        f.js("var last=new ReadableStream({start(c){c.enqueue(1);},cancel(reason){log.push('cancel:'+reason);}});"
                + "var lastIt=last[Symbol.asyncIterator]();lastIt.next();lastIt.return('early').then(r=>log.push(r.done,last.locked));");
        f.run();
        Check.equal("cancel:early,true,false", f.js("log.slice(-3).join(',')"), "early return normally cancels the stream");
    }

    /** Checks default writable stream locks, backpressure, order, close and abort. / 기본 쓰기 스트림의 잠금, 흐름 제어, 순서, 닫기와 중단을 검사한다. */
    public void testWritableStreamWriter() {
        WebFixture f = new WebFixture();
        f.js("var log=[], sinkStart, finishWrite;"
                + "var stream=new WritableStream({start(c){sinkStart=c;return Promise.resolve();},write(x,c){log.push('write:'+x);"
                + "if(x===2)return new Promise(r=>finishWrite=r);},close(){log.push('close');},abort(x){log.push('abort:'+x);}},"
                + "{highWaterMark:1,size(x){return x;}}); var writer=stream.getWriter();"
                + "log.push(stream.locked,writer.desiredSize,sinkStart instanceof WritableStreamDefaultController);"
                + "var a=writer.write(1), b=writer.write(2), c=writer.close();"
                + "a.then(()=>log.push('a'));b.then(()=>log.push('b'));c.then(()=>log.push('c'));"
                + "stream.abort('locked').catch(e=>log.push(e.name));"
                + "log.push(writer.desiredSize);");
        f.run();
        Check.equal("true,1,true,0,write:1,TypeError,write:2,a", f.js("log.join(',')"),
                "writes are queued at the writer and stream methods reject while locked");
        f.js("finishWrite();");
        f.run();
        Check.equal("close,b,c", f.js("log.slice(-3).join(',')"), "close waits for the final write");
        f.js("writer.releaseLock();var ended;new WritableStream({abort(x){log.push('abort:'+x);}}).abort('why').then(()=>ended=true);");
        f.run();
        f.run();
        Check.equal("abort:why,true", f.js("log.slice(-1)+','+ended"), "unlocked abort calls the underlying sink");
    }

    /** Checks pipeTo and pipeThrough ordering, locks, error cancellation and transform output. / pipeTo·pipeThrough 순서, 잠금, 오류 취소와 변환 출력을 검사한다. */
    public void testPipeOperationsAndTransform() {
        WebFixture f = new WebFixture();
        f.js("var log=[], copied=[];var source=new ReadableStream({start(c){[1,2,3].forEach(x=>c.enqueue(x));c.close();}});"
                + "source.pipeTo(new WritableStream({write(x){copied.push(x);},close(){log.push('closed');}}))"
                + ".then(()=>log.push(copied.join(''),source.locked));");
        f.run();
        Check.equal("closed,123,false", f.js("log.join(',')"), "pipeTo preserves chunk order and releases locks");
        f.js("var input=new ReadableStream({start(c){c.enqueue(2);c.enqueue(3);c.close();}});"
                + "var doubled=input.pipeThrough(new TransformStream({transform(x,c){c.enqueue(x*2);},flush(c){c.enqueue(9);}}));"
                + "(async()=>{var out=[];for await(const x of doubled)out.push(x);log.push(out.join('|'),input.locked,doubled.locked);})();");
        f.run();
        Check.equal("4|6|9,true,false", f.js("log.slice(-3).join(',')"), "pipeThrough exposes transformed output");
        f.js("var broken=new ReadableStream({pull(c){c.error('read-failed');}}), aborted;"
                + "broken.pipeTo(new WritableStream({abort(x){aborted=x;}})).catch(x=>log.push(x,aborted));");
        f.run();
        Check.equal("read-failed,read-failed", f.js("log.slice(-2).join(',')"), "source failure aborts the destination");
    }

    /** Checks TextEncoderStream and streaming UTF-8 TextDecoderStream state and properties. / TextEncoderStream과 UTF-8 스트림 디코더 상태·속성을 검사한다. */
    public void testTextEncodingStreams() {
        WebFixture f = new WebFixture();
        f.js("var log=[];var enc=new TextEncoderStream();var ew=enc.writable.getWriter();var er=enc.readable.getReader();"
                + "log.push(enc.encoding,enc.readable instanceof ReadableStream,enc.writable instanceof WritableStream);"
                + "ew.write('A\\ud83d');ew.write('\\ude00');ew.close();"
                + "(async()=>{var bytes=[];for(let r=await er.read();!r.done;r=await er.read())bytes.push(...r.value);"
                + "log.push(bytes.join('|'));})();");
        f.run();
        Check.equal("utf-8,true,true,65|239|191|189|239|191|189", f.js("log.join(',')"),
                "the encoder stream uses a USVString for each chunk");
        f.js("var dec=new TextDecoderStream('utf-8',{fatal:false});var dw=dec.writable.getWriter(),dr=dec.readable.getReader();"
                + "log.push(dec.encoding,dec.fatal,dec.ignoreBOM);dw.write(new Uint8Array([0xef,0xbb]));"
                + "dw.write(new Uint8Array([0xbf,0xeA,0xb0]));dw.write(new Uint8Array([0x80]));dw.close();"
                + "(async()=>{var text='';for(let r=await dr.read();!r.done;r=await dr.read())text+=r.value;log.push(text);})();");
        f.run();
        Check.equal("utf-8,false,false,가", f.js("log.slice(-4).join(',')"),
                "decoder streams keep incomplete bytes and remove the BOM");
    }
}
