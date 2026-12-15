package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ElementType;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrayObject;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrays;

/** Installs Web Crypto in a Window or Worker realm. / 창 또는 워커 렐름에 Web Crypto를 설치한다. */
final class CryptoApi {
    /** Entropy source seeded on first use. / 처음 사용할 때 시드를 만드는 난수 원천. */
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Shared work queue for cryptographic operations outside the script thread. / 스크립트 스레드 밖의 암호 작업을 처리하는 공용 큐. */
    private static final ThreadPoolExecutor WORK = new ThreadPoolExecutor(2, 2, 10, TimeUnit.SECONDS,
            new ArrayBlockingQueue<Runnable>(64), new ThreadFactory() {
                /** Creates a daemon that can expire when idle. / 쉬는 동안 만료할 수 있는 데몬을 만든다. */
                public Thread newThread(Runnable task) {
                    Thread thread = new Thread(task, "swingwebpanel-web-crypto");
                    thread.setDaemon(true);
                    return thread;
                }
            });

    static {
        WORK.allowCoreThreadTimeOut(true);
    }

    /** Context used for Promise delivery and WebIDL errors. / 프라미스 전달과 WebIDL 오류에 사용하는 문맥. */
    private final WebApis api;

    /** Crypto singleton exposed by the current realm. / 현재 렐름에 노출하는 Crypto 싱글턴. */
    private Crypto crypto;

    /** Branded Crypto receiver. / 브랜드가 붙은 Crypto 수신자. */
    private static final class Crypto extends JsObject {
        /** Secure-context member, or null when hidden. / 보안 문맥 멤버. 숨긴 경우 null. */
        final Subtle subtle;

        /** Creates a Crypto for the owning realm. / 소유 렐름의 Crypto를 만든다. */
        Crypto(JsObject prototype, Subtle subtle) {
            super(prototype);
            this.subtle = subtle;
        }
    }

    /** Branded SubtleCrypto receiver. / 브랜드가 붙은 SubtleCrypto 수신자. */
    private static final class Subtle extends JsObject {
        /** Creates the subtle object with the realm's prototype. / 렐름의 프로토타입으로 subtle 객체를 만든다. */
        Subtle(JsObject prototype) {
            super(prototype);
        }
    }

    /** Low-level byte operation that can run outside the JavaScript realm. / 자바스크립트 렐름 밖에서 실행할 수 있는 바이트 연산. */
    private interface BytesOperation {
        /** Produces the result bytes. / 결과 바이트를 만들어 반환한다. */
        byte[] run() throws GeneralSecurityException;
    }

    /** Creates an installer and task receiver for one realm. / 렐름 하나의 설치기와 작업 수신자를 만든다. */
    CryptoApi(WebApis api) {
        this.api = api;
    }

    /** Installs crypto and the interfaces allowed in this context. / crypto와 현재 문맥에서 허용되는 인터페이스를 설치한다. */
    void install(JsObject global, boolean secure) {
        JsRealm realm = api.realm();
        JsObject prototype = Natives.defineClass(realm, global, "Crypto", 0, null, null).prototype;
        Natives.method(realm, prototype, "getRandomValues", 1, this, "randomValues");
        Subtle subtle = null;
        // 보안 문맥에 한해서 암호 연산 인터페이스와 보안 전용 메서드를 공개한다.
        if (secure) {
            JsObject subtlePrototype = Natives.defineClass(realm, global, "SubtleCrypto", 0, null, null).prototype;
            Natives.method(realm, subtlePrototype, "digest", 2, this, "digest");
            subtle = new Subtle(subtlePrototype);
            Natives.getter(realm, prototype, "subtle", this, "getSubtle");
            Natives.method(realm, prototype, "randomUUID", 0, this, "randomUuid");
        }
        crypto = new Crypto(prototype, subtle);
        Natives.getter(realm, global, "crypto", this, "getCrypto");
    }

    /** Returns the current realm's Crypto. / 현재 렐름의 Crypto를 반환한다. */
    JsValue getCrypto(JsValue self, JsValue[] args) {
        return crypto;
    }

    /** Returns the receiver's subtle interface. / 수신자의 subtle 인터페이스를 반환한다. */
    JsValue getSubtle(JsValue self, JsValue[] args) {
        Crypto receiver = requireCrypto(self);
        return receiver.subtle == null ? Js.UNDEFINED : receiver.subtle;
    }

    /** Validates the WebIDL receiver. / WebIDL 수신자 타입을 확인한다. */
    private static Crypto requireCrypto(JsValue self) {
        if (!(self instanceof Crypto)) {
            throw JsException.typeError("Illegal invocation");
        }
        return (Crypto) self;
    }

    /** Fills an integer typed array up to the 65,536-byte Web Crypto limit. / Web Crypto의 65,536바이트 한도 내에서 정수 형식 배열을 채운다. */
    JsValue randomValues(JsValue self, JsValue[] args) {
        requireCrypto(self);
        Natives.requireArgs(args, 1, "getRandomValues", "Crypto");
        JsValue value = args[0];
        if (TypedArrays.isTypedArray(value) || TypedArrays.isDataView(value)) {
            Natives.bufferSource(value, false);
        }
        ElementType type = value instanceof TypedArrayObject ? ((TypedArrayObject) value).getType() : null;
        if (type == null || type == ElementType.FLOAT16 || type == ElementType.FLOAT32 || type == ElementType.FLOAT64) {
            throw api.domError("TypeMismatchError", "The data argument must be an integer-type TypedArray.");
        }
        TypedArrays.ByteView view = TypedArrays.bytesOf(value);
        if (view != null) {
            if (view.length > 65536) {
                throw api.domError("QuotaExceededError", "getRandomValues accepts at most 65536 bytes.");
            }
            byte[] randomBytes = new byte[view.length];
            RANDOM.nextBytes(randomBytes);
            System.arraycopy(randomBytes, 0, view.array, view.offset, view.length);
        }
        return value;
    }

    /** Generates a UUID version 4 from the JRE's cryptographically strong source. / JRE의 암호학적 난수 원천으로 UUID 버전 4를 생성한다. */
    JsValue randomUuid(JsValue self, JsValue[] args) {
        Crypto receiver = requireCrypto(self);
        if (receiver.subtle == null) {
            throw JsException.typeError("Illegal invocation");
        }
        return Js.str(UUID.randomUUID().toString());
    }

    /** Implements the one-shot SHA digest operation. / SHA 다이제스트 일회 연산을 구현한다. */
    JsValue digest(JsValue self, JsValue[] args) {
        try {
            if (!(self instanceof Subtle)) {
                throw JsException.typeError("Illegal invocation");
            }
            Natives.requireArgs(args, 2, "digest", "SubtleCrypto");
            final byte[] data = bytes(args[1]);
            final String hash = hashName(args[0]);
            return runBytes(new BytesOperation() {
                /** Computes the digest on a background worker. / 백그라운드 작업자에서 다이제스트를 계산한다. */
                public byte[] run() throws GeneralSecurityException {
                    return MessageDigest.getInstance(hash).digest(data);
                }
            });
        } catch (JsException error) {
            return Promises.rejected(api.realm(), error.getValue(api.realm()));
        }
    }

    /** Snapshots the specified BufferSource range before passing it to a worker. / 워커에 넘기기 전에 지정한 BufferSource의 범위를 복사한다. */
    private static byte[] bytes(JsValue source) {
        if (!Natives.bufferSource(source, false)) {
            throw JsException.typeError("Expected a BufferSource");
        }
        TypedArrays.ByteView view = TypedArrays.bytesOf(source);
        if (view == null) {
            return new byte[0];
        }
        byte[] data = new byte[view.length];
        System.arraycopy(view.array, view.offset, data, 0, view.length);
        return data;
    }

    /** Reads an AlgorithmIdentifier and normalizes an ASCII algorithm name. / AlgorithmIdentifier를 읽어 ASCII 알고리즘 이름을 정규화한다. */
    private static String algorithmName(JsValue identifier) {
        JsValue name = identifier instanceof JsObject ? ((JsObject) identifier).get("name") : identifier;
        if (identifier instanceof JsObject && name == Js.UNDEFINED) {
            throw JsException.typeError("Algorithm requires a name");
        }
        String value = Ops.toString(name);
        StringBuilder normalized = new StringBuilder(value.length());
        // Web Crypto는 ASCII 대소문자만 같은 이름으로 취급한다.
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            normalized.append(c >= 'a' && c <= 'z' ? (char) (c - 'a' + 'A') : c);
        }
        return normalized.toString();
    }

    /** Selects one of the registered SHA functions. / 등록된 SHA 함수 중 하나를 선택한다. */
    private String hashName(JsValue identifier) {
        String name = algorithmName(identifier);
        if ("SHA-1".equals(name) || "SHA-256".equals(name) || "SHA-384".equals(name) || "SHA-512".equals(name)) {
            return name;
        }
        throw api.domError("NotSupportedError", "Unsupported digest algorithm");
    }

    /** Computes bytes off-thread and settles the Promise on the owner task queue. / 별도 스레드에서 계산하고 소유 작업 큐에서 프라미스를 확정한다. */
    private JsValue runBytes(final BytesOperation operation) {
        final Promises.Deferred settled = Promises.create(api.realm());
        try {
            WORK.execute(new Runnable() {
                /** Performs a byte operation without accessing JavaScript objects. / 자바스크립트 객체를 읽지 않고 바이트 연산을 수행한다. */
                public void run() {
                    if (!api.active()) {
                        return;
                    }
                    byte[] data;
                    try {
                        data = operation.run();
                    } catch (GeneralSecurityException e) {
                        data = null;
                    }
                    final byte[] result = data;
                    api.post(new Runnable() {
                        /** Publishes the result in the originating realm. / 호출한 렐름에 결과를 게시한다. */
                        public void run() {
                            if (result == null) {
                                settled.reject(api.domError("OperationError", "Cryptographic operation failed").getValue(api.realm()));
                            } else {
                                settled.resolve(TypedArrays.newArrayBufferCopy(api.realm(), result, 0, result.length));
                            }
                        }
                    });
                }
            });
        } catch (RejectedExecutionException e) {
            settled.reject(api.domError("OperationError", "Cryptographic work queue is full").getValue(api.realm()));
        }
        return settled.promise;
    }
}
