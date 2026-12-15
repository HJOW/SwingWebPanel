package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.duckdns.hjow.swingwebpanel.js.IteratorRecord;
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
    /** Limits a generated key to the browser's maximum buffered type size. / 생성하는 키를 브라우저의 메모리 본문 최대 크기로 제한한다. */
    private static final int MAX_KEY_BYTES = 16 * 1024 * 1024;

    /** Web Crypto's canonical order for the known key usages. / Web Crypto에 등록된 키 용도의 표준 순서. */
    private static final List<String> KEY_USAGES = Arrays.asList("encrypt", "decrypt", "sign", "verify",
            "deriveKey", "deriveBits", "wrapKey", "unwrapKey");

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

    /** Realm-specific CryptoKey prototype. / 렐름별 CryptoKey 프로토타입. */
    private JsObject keyPrototype;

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

    /** Low-level operation that can run outside the JavaScript realm. / 자바스크립트 렐름 밖에서 실행할 수 있는 연산. */
    private interface Operation<T> {
        /** Produces the Java result. / Java 결과를 만들어 반환한다. */
        T run() throws GeneralSecurityException;
    }

    /** Converts a completed operation to a value in the current realm. / 완료한 연산을 현재 렐름의 값으로 변환한다. */
    private interface Result<T> {
        /** Returns the value used to resolve the promise. / 프라미스를 완료할 값을 반환한다. */
        JsValue convert(T value);
    }

    /** Makes a buffer for byte results in the owning realm. / 소유 렐름에서 바이트 결과용 버퍼를 만든다. */
    private final Result<byte[]> asBuffer = new Result<byte[]>() {
        /** Allocates a result buffer in the calling realm. / 호출 렐름에서 결과 버퍼를 만든다. */
        public JsValue convert(byte[] value) {
            return TypedArrays.newArrayBufferCopy(api.realm(), value, 0, value.length);
        }
    };

    /** Converts the result from a verification operation. / 검증 연산 결과를 변환한다. */
    private static final Result<Boolean> AS_BOOLEAN = new Result<Boolean>() {
        /** Converts the host Boolean to a JavaScript Boolean. / 호스트 Boolean을 자바스크립트 Boolean으로 바꾼다. */
        public JsValue convert(Boolean value) {
            return Js.bool(value.booleanValue());
        }
    };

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
            Natives.method(realm, subtlePrototype, "generateKey", 3, this, "generateKey");
            Natives.method(realm, subtlePrototype, "importKey", 5, this, "importKey");
            Natives.method(realm, subtlePrototype, "exportKey", 2, this, "exportKey");
            Natives.method(realm, subtlePrototype, "sign", 3, this, "sign");
            Natives.method(realm, subtlePrototype, "verify", 4, this, "verify");
            Natives.method(realm, subtlePrototype, "deriveBits", 3, this, "deriveBits");
            Natives.method(realm, subtlePrototype, "deriveKey", 5, this, "deriveKey");
            keyPrototype = Natives.defineClass(realm, global, "CryptoKey", 0, null, null).prototype;
            realm.setIntrinsic(CryptoKeyObject.PROTOTYPE, keyPrototype);
            Natives.getter(realm, keyPrototype, "type", this, "keyType");
            Natives.getter(realm, keyPrototype, "extractable", this, "keyExtractable");
            Natives.getter(realm, keyPrototype, "algorithm", this, "keyAlgorithm");
            Natives.getter(realm, keyPrototype, "usages", this, "keyUsages");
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
            requireSubtle(self, args, 2, "digest");
            final byte[] data = bytes(args[1]);
            final String hash = hashName(args[0]);
            return submit(new Operation<byte[]>() {
                /** Computes the digest on a background worker. / 백그라운드 작업자에서 다이제스트를 계산한다. */
                public byte[] run() throws GeneralSecurityException {
                    return MessageDigest.getInstance(hash).digest(data);
                }
            }, asBuffer);
        } catch (JsException error) {
            return rejected(error);
        }
    }

    /** Returns the key's internal Web Crypto type. / 키의 내부 Web Crypto 종류를 반환한다. */
    JsValue keyType(JsValue self, JsValue[] args) {
        return Js.str(CryptoKeyObject.require(self).keyType());
    }

    /** Returns the key's export permission. / 키의 내보내기 허용 여부를 반환한다. */
    JsValue keyExtractable(JsValue self, JsValue[] args) {
        return Js.bool(CryptoKeyObject.require(self).extractable);
    }

    /** Returns the cached script view of the key algorithm. / 저장해 둔 키 알고리즘의 스크립트 조회 객체를 반환한다. */
    JsValue keyAlgorithm(JsValue self, JsValue[] args) {
        return CryptoKeyObject.require(self).algorithmView;
    }

    /** Returns the cached script view of key usages. / 저장해 둔 키 용도의 스크립트 조회 배열을 반환한다. */
    JsValue keyUsages(JsValue self, JsValue[] args) {
        return CryptoKeyObject.require(self).usageView;
    }

    /** Validates a SubtleCrypto receiver and argument count. / SubtleCrypto 수신자와 인수 개수를 검사한다. */
    private static void requireSubtle(JsValue self, JsValue[] args, int count, String method) {
        if (!(self instanceof Subtle)) {
            throw JsException.typeError("Illegal invocation");
        }
        Natives.requireArgs(args, count, method, "SubtleCrypto");
    }

    /** Imports a secret key from raw bytes or JWK. / 원시 바이트 또는 JWK에서 비밀 키를 가져온다. */
    JsValue importKey(JsValue self, JsValue[] args) {
        try {
            requireSubtle(self, args, 5, "importKey");
            String format = keyFormat(args[0]);
            String algorithm = algorithmName(args[2]);
            boolean extractable = Ops.toBoolean(args[3]);
            List<String> usages = usages(args[4]);
            return Promises.resolved(api.realm(), importSecret(format, args[1], algorithm, args[2], extractable, usages));
        } catch (JsException error) {
            return rejected(error);
        }
    }

    /** Validates the format and creates key material and its usage restrictions. / 형식을 검사하고 키의 자료와 용도 제약을 만든다. */
    private CryptoKeyObject importSecret(String format, JsValue source, String algorithm, JsValue parameters,
            boolean extractable, List<String> usages) {
        // HKDF와 PBKDF2의 입력 키 자료는 raw로 받아 다른 용도로 사용하거나 내보낼 수 없다.
        if ("HKDF".equals(algorithm) || "PBKDF2".equals(algorithm)) {
            if (!"raw".equals(format)) {
                throw api.domError("NotSupportedError", "A derivation key requires raw input");
            }
            requireUsages(usages, "deriveKey", "deriveBits");
            if (extractable) {
                throw api.domError("SyntaxError", "A derivation key cannot be extractable");
            }
            return new CryptoKeyObject(api.realm(), keyPrototype, algorithm, null, -1, false, usages, bytes(source));
        }
        requireHmac(algorithm);
        requireUsages(usages, "sign", "verify");
        String hash = hashName(requiredMember(parameters, "hash"));
        long length = optionalUnsignedLong(parameters, "length", -1);
        byte[] secret;
        // JWK와 원시 자료에는 각각 대응하는 키 검사를 적용한다.
        if ("jwk".equals(format)) {
            secret = jwkSecret(source, extractable, usages, hmacJwkAlgorithm(hash), "sig");
        } else if ("raw".equals(format)) {
            secret = bytes(source);
        } else {
            throw api.domError("NotSupportedError", "Unsupported format for a symmetric key");
        }
        long bits = 8L * secret.length;
        if (length == -1) {
            length = bits;
        }
        if (length <= bits - 8 || length > bits || length == 0) {
            throw api.domError("DataError", "Invalid HMAC key length");
        }
        maskUnusedBits(secret, length);
        return new CryptoKeyObject(api.realm(), keyPrototype, algorithm, hash, length, extractable, usages, secret);
    }

    /** Generates a random HMAC key with the declared bit length. / 지정된 비트 길이로 무작위 HMAC 키를 생성한다. */
    JsValue generateKey(JsValue self, JsValue[] args) {
        try {
            requireSubtle(self, args, 3, "generateKey");
            final String algorithm = algorithmName(args[0]);
            requireHmac(algorithm);
            final String hash = hashName(requiredMember(args[0], "hash"));
            final long length = optionalUnsignedLong(args[0], "length", hmacDefaultLength(hash));
            final boolean extractable = Ops.toBoolean(args[1]);
            final List<String> usages = usages(args[2]);
            requireUsages(usages, "sign", "verify");
            if (length == 0 || (length + 7) / 8 > MAX_KEY_BYTES) {
                throw api.domError("OperationError", "Invalid HMAC key length");
            }
            return submit(new Operation<byte[]>() {
                /** Generates secret material off the script thread. / 스크립트 스레드 밖에서 비밀 키 자료를 생성한다. */
                public byte[] run() {
                    byte[] material = new byte[(int) ((length + 7) / 8)];
                    RANDOM.nextBytes(material);
                    maskUnusedBits(material, length);
                    return material;
                }
            }, new Result<byte[]>() {
                /** Wraps the material in a key for the calling realm. / 호출 렐름의 키 객체로 자료를 감싼다. */
                public JsValue convert(byte[] material) {
                    return new CryptoKeyObject(api.realm(), keyPrototype, algorithm, hash, length, extractable, usages, material);
                }
            });
        } catch (JsException error) {
            return rejected(error);
        }
    }

    /** Exports a permitted key as raw bytes or a fresh JWK dictionary. / 내보내기를 허용한 키를 원시 바이트 또는 새 JWK 사전으로 내보낸다. */
    JsValue exportKey(JsValue self, JsValue[] args) {
        try {
            requireSubtle(self, args, 2, "exportKey");
            String format = keyFormat(args[0]);
            CryptoKeyObject key = CryptoKeyObject.require(args[1]);
            if (!key.extractable) {
                throw api.domError("InvalidAccessError", "Key is not extractable");
            }
            JsValue exported;
            // 스크립트가 읽고 변경할 수 있는 결과는 내부 저장소와 공유하지 않는다.
            if ("raw".equals(format)) {
                exported = asBuffer.convert(key.secret);
            } else if ("jwk".equals(format)) {
                JsObject jwk = api.realm().newObject();
                jwk.createDataProperty("kty", Js.str("oct"));
                jwk.createDataProperty("k", Js.str(base64Url(key.secret)));
                jwk.createDataProperty("alg", Js.str(hmacJwkAlgorithm(key.hash)));
                jwk.createDataProperty("key_ops", key.usageArray(api.realm()));
                jwk.createDataProperty("ext", Js.TRUE);
                exported = jwk;
            } else {
                throw api.domError("NotSupportedError", "Unsupported format for a symmetric key");
            }
            return Promises.resolved(api.realm(), exported);
        } catch (JsException error) {
            return rejected(error);
        }
    }

    /** Signs a message with the HMAC algorithm of the key. / 키의 HMAC 알고리즘으로 메시지를 서명한다. */
    JsValue sign(JsValue self, JsValue[] args) {
        try {
            requireSubtle(self, args, 3, "sign");
            final byte[] data = bytes(args[2]);
            final CryptoKeyObject key = operationKey(args[0], args[1], "sign");
            return submit(new Operation<byte[]>() {
                /** Computes the authenticator off the script thread. / 스크립트 스레드 밖에서 인증값을 계산한다. */
                public byte[] run() throws GeneralSecurityException {
                    return hmac(key.hash, key.secret).doFinal(data);
                }
            }, asBuffer);
        } catch (JsException error) {
            return rejected(error);
        }
    }

    /** Verifies an HMAC with a fixed-time content comparison for a matching tag length. / 태그 길이가 맞으면 콘텐츠를 일정한 방식으로 대조해 HMAC을 검증한다. */
    JsValue verify(JsValue self, JsValue[] args) {
        try {
            requireSubtle(self, args, 4, "verify");
            final byte[] signature = bytes(args[2]);
            final byte[] data = bytes(args[3]);
            final CryptoKeyObject key = operationKey(args[0], args[1], "verify");
            return submit(new Operation<Boolean>() {
                /** Computes and compares the complete authenticator. / 전체 인증값을 계산해 대조한다. */
                public Boolean run() throws GeneralSecurityException {
                    byte[] expected = hmac(key.hash, key.secret).doFinal(data);
                    if (signature.length != expected.length) {
                        return Boolean.FALSE;
                    }
                    int difference = 0;
                    // 첫 불일치 위치에 관계없이 같은 길이의 모든 바이트를 읽는다.
                    for (int i = 0; i < expected.length; i++) {
                        difference |= expected[i] ^ signature[i];
                    }
                    return Boolean.valueOf(difference == 0);
                }
            }, AS_BOOLEAN);
        } catch (JsException error) {
            return rejected(error);
        }
    }

    /** Derives raw bytes using HKDF or PBKDF2. / HKDF 또는 PBKDF2로 원시 바이트를 파생한다. */
    JsValue deriveBits(JsValue self, JsValue[] args) {
        try {
            requireSubtle(self, args, 3, "deriveBits");
            long length = args[2] == Js.NULL || args[2] == Js.UNDEFINED ? -1 : Ops.toUint32(args[2]);
            return submit(derivation(args[0], args[1], "deriveBits", length), asBuffer);
        } catch (JsException error) {
            return rejected(error);
        }
    }

    /** Derives an HMAC key and assigns independent metadata and usage permissions. / HMAC 키를 파생하고 새 메타데이터와 용도 권한을 지정한다. */
    JsValue deriveKey(JsValue self, JsValue[] args) {
        try {
            requireSubtle(self, args, 5, "deriveKey");
            final String outputName = algorithmName(args[2]);
            requireHmac(outputName);
            final String hash = hashName(requiredMember(args[2], "hash"));
            final long length = optionalUnsignedLong(args[2], "length", hmacDefaultLength(hash));
            final boolean extractable = Ops.toBoolean(args[3]);
            final List<String> usages = usages(args[4]);
            requireUsages(usages, "sign", "verify");
            if (length == 0) {
                throw api.domError("OperationError", "A derived HMAC key must have a positive length");
            }
            return submit(derivation(args[0], args[1], "deriveKey", length), new Result<byte[]>() {
                /** Installs the derived secret in a new CryptoKey. / 파생한 비밀 자료를 새 CryptoKey에 저장한다. */
                public JsValue convert(byte[] material) {
                    return new CryptoKeyObject(api.realm(), keyPrototype, outputName, hash, length, extractable, usages, material);
                }
            });
        } catch (JsException error) {
            return rejected(error);
        }
    }

    /** Snapshots derivation arguments, validates key permissions, and builds an operation for a worker. / 파생 인수를 복사하고 키 권한을 검사한 뒤 작업자용 연산을 만든다. */
    private Operation<byte[]> derivation(JsValue parameters, JsValue base, String usage, long length) {
        final CryptoKeyObject key = CryptoKeyObject.require(base);
        String name = algorithmName(parameters);
        final boolean hkdf = "HKDF".equals(name);
        if (!hkdf && !"PBKDF2".equals(name)) {
            throw api.domError("NotSupportedError", "Unsupported derivation algorithm");
        }
        final String hash = hashName(requiredMember(parameters, "hash"));
        final byte[] info = hkdf ? bytes(requiredMember(parameters, "info")) : null;
        final long iterations = hkdf ? 0 : optionalUnsignedLong(parameters, "iterations", -1);
        final byte[] salt = bytes(requiredMember(parameters, "salt"));
        if (!hkdf && iterations == -1) {
            throw JsException.typeError("Algorithm requires an iterations member");
        }
        if (!name.equals(key.name) || !key.usages.contains(usage)) {
            throw api.domError("InvalidAccessError", "Key is not authorized for this operation");
        }
        if (length < 0 || (length & 7) != 0 || length / 8 > MAX_KEY_BYTES || !hkdf && (iterations == 0 || length == 0)) {
            throw api.domError("OperationError", "Invalid bit length or iteration count");
        }
        final int bytes = (int) (length / 8);
        return new Operation<byte[]>() {
            /** Runs the selected derivation with the captured byte inputs. / 복사한 바이트 입력으로 지정된 키 파생을 실행한다. */
            public byte[] run() throws GeneralSecurityException {
                return hkdf ? CryptoDerivation.hkdf(hash, key.secret, salt, info, bytes)
                        : CryptoDerivation.pbkdf2(hash, key.secret, salt, iterations, bytes, api);
            }
        };
    }

    /** Rejects a recognized operation using an incompatible or unauthorized key. / 호환되지 않거나 용도 권한이 없는 키의 연산을 거부한다. */
    private CryptoKeyObject operationKey(JsValue algorithm, JsValue value, String usage) {
        CryptoKeyObject key = CryptoKeyObject.require(value);
        String name = algorithmName(algorithm);
        requireHmac(name);
        if (!name.equals(key.name) || !key.usages.contains(usage)) {
            throw api.domError("InvalidAccessError", "Key is not authorized for this operation");
        }
        return key;
    }

    /** Encodes a byte string as unpadded Base64url for a JWK. / JWK용 바이트열을 패딩 없는 Base64url로 인코딩한다. */
    private static String base64Url(byte[] value) {
        String encoded = Encodings.base64Encode(value);
        int padding = encoded.indexOf('=');
        return (padding < 0 ? encoded : encoded.substring(0, padding)).replace('+', '-').replace('/', '_');
    }

    /** Reads and validates an octet JWK and its key policy. / 옥텟 JWK와 그 키 정책을 읽고 검사한다. */
    private byte[] jwkSecret(JsValue value, boolean extractable, List<String> usages, String algorithm, String use) {
        if (!(value instanceof JsObject) || TypedArrays.bufferOf(value) != null) {
            throw api.domError("DataError", "JWK requires a dictionary");
        }
        JsObject jwk = (JsObject) value;
        JsValue material = jwk.get("k");
        String text = Ops.toString(material);
        byte[] secret = Encodings.base64Decode(text.replace('-', '+').replace('_', '/'));
        JsValue useValue = jwk.get("use");
        String declaredUse = useValue == Js.UNDEFINED ? null : Ops.toString(useValue);
        // 서명 용도는 Web Crypto의 sign과 JWK의 sig를 모두 받아들인다.
        boolean validUse = declaredUse == null || use.equals(declaredUse) || "sig".equals(use) && "sign".equals(declaredUse);
        if (!"oct".equals(Ops.toString(jwk.get("kty"))) || material == Js.UNDEFINED
                || secret == null || !base64Url(secret).equals(text) || !optionalString(jwk, "alg", algorithm) || !validUse) {
            throw api.domError("DataError", "Invalid symmetric JWK");
        }
        JsValue ext = jwk.get("ext");
        if (ext != Js.UNDEFINED && !Ops.toBoolean(ext) && extractable) {
            throw api.domError("DataError", "JWK is not extractable");
        }
        JsValue operations = jwk.get("key_ops");
        if (operations != Js.UNDEFINED) {
            List<String> declared = usageSequence(operations, false);
            LinkedHashSet<String> distinct = new LinkedHashSet<String>(declared);
            if (distinct.size() != declared.size() || !distinct.containsAll(usages)) {
                throw api.domError("DataError", "JWK key operations do not authorize the requested usages");
            }
            if (declaredUse != null && "sig".equals(use)) {
                // 알려진 JWK 작업은 선언된 서명 용도와도 일치해야 한다.
                for (String operation : declared) {
                    if (KEY_USAGES.contains(operation) && !"sign".equals(operation) && !"verify".equals(operation)) {
                        throw api.domError("DataError", "JWK key operations conflict with its use");
                    }
                }
            }
        }
        return secret;
    }

    /** Checks the value of an optional JWK string member. / 선택적 JWK 문자열 멤버의 값을 확인한다. */
    private static boolean optionalString(JsObject object, String field, String expected) {
        JsValue value = object.get(field);
        return value == Js.UNDEFINED || expected.equals(Ops.toString(value));
    }

    /** Reads and validates the WebIDL KeyFormat enumeration. / WebIDL KeyFormat 열거 값을 읽고 검사한다. */
    private static String keyFormat(JsValue value) {
        String format = Ops.toString(value);
        if (!"raw".equals(format) && !"jwk".equals(format) && !"pkcs8".equals(format) && !"spki".equals(format)) {
            throw JsException.typeError("Unrecognized key format");
        }
        return format;
    }

    /** Reads a required dictionary member. / 필수 사전 멤버를 읽는다. */
    private static JsValue requiredMember(JsValue dictionary, String name) {
        JsValue member = dictionary instanceof JsObject ? ((JsObject) dictionary).get(name) : Js.UNDEFINED;
        if (member == Js.UNDEFINED) {
            throw JsException.typeError("Algorithm requires a " + name + " member");
        }
        return member;
    }

    /** Converts an optional [EnforceRange] unsigned long dictionary member. / 선택적인 사전 멤버를 [EnforceRange] unsigned long으로 바꾼다. */
    private static long optionalUnsignedLong(JsValue dictionary, String name, long fallback) {
        JsValue member = dictionary instanceof JsObject ? ((JsObject) dictionary).get(name) : Js.UNDEFINED;
        if (member == Js.UNDEFINED) {
            return fallback;
        }
        double numeric = Ops.toNumber(member);
        double integer = Ops.toInteger(numeric);
        if (Double.isNaN(numeric) || integer < 0 || integer > 0xffffffffL) {
            throw JsException.typeError("Algorithm " + name + " is outside the unsigned long range");
        }
        return (long) integer;
    }

    /** Reads a DOMString or KeyUsage sequence without deduplicating it. / 중복을 제거하지 않고 DOMString 또는 KeyUsage 시퀀스를 읽는다. */
    private List<String> usageSequence(JsValue sequence, boolean enumeration) {
        if (!(sequence instanceof JsObject)) {
            throw JsException.typeError("Key usages must be iterable");
        }
        List<String> usages = new ArrayList<String>();
        IteratorRecord iterator = IteratorRecord.from(api.realm(), sequence);
        try {
            JsValue value;
            // 이터레이터를 진행하면서 각 값을 변환하고, 고정 열거가 필요하면 그 자리에서 확인한다.
            while ((value = iterator.stepValue()) != null) {
                String name = Ops.toString(value);
                if (enumeration && !KEY_USAGES.contains(name)) {
                    throw JsException.typeError("Unrecognized key usage");
                }
                usages.add(name);
            }
        } catch (JsException error) {
            iterator.closeOnError();
            throw error;
        }
        return usages;
    }

    /** Returns normalized key usages in Web Crypto order. / 키 사용 권한을 Web Crypto 순서로 정규화한다. */
    private List<String> usages(JsValue sequence) {
        List<String> allowed = new ArrayList<String>(KEY_USAGES);
        allowed.retainAll(new LinkedHashSet<String>(usageSequence(sequence, true)));
        return allowed;
    }

    /** Enforces a nonempty, algorithm-specific set of secret key usages. / 비밀 키의 용도가 비어 있지 않으며 해당 알고리즘에 허용되는지 검사한다. */
    private void requireUsages(List<String> usages, String first, String second) {
        if (usages.isEmpty()) {
            throw api.domError("SyntaxError", "At least one key usage is required");
        }
        // 키 알고리즘이 허용하지 않는 작업이 포함돼 있으면 등록하지 않는다.
        for (String usage : usages) {
            if (!first.equals(usage) && !second.equals(usage)) {
                throw api.domError("SyntaxError", "Invalid usage for this key algorithm");
            }
        }
    }

    /** Selects HMAC as the currently registered signature algorithm. / 현재 등록된 서명 알고리즘인 HMAC을 선택한다. */
    private void requireHmac(String name) {
        if (!"HMAC".equals(name)) {
            throw api.domError("NotSupportedError", "Unsupported key algorithm");
        }
    }

    /** Returns the RFC 7518 algorithm identifier for the HMAC hash. / HMAC 해시의 RFC 7518 알고리즘 식별자를 반환한다. */
    private static String hmacJwkAlgorithm(String hash) {
        return "HS" + hash.substring(4);
    }

    /** Returns a SHA-family HMAC compression block size in bits. / SHA 계열 HMAC의 압축 블록 길이를 비트 단위로 반환한다. */
    private static int hmacDefaultLength(String hash) {
        return "SHA-384".equals(hash) || "SHA-512".equals(hash) ? 1024 : 512;
    }

    /** Clears the unused low bits of the final octet of a partial-byte key. / 바이트 단위가 아닌 키의 마지막 옥텟에서 안 쓰는 하위 비트를 지운다. */
    private static void maskUnusedBits(byte[] bytes, long length) {
        int extra = (int) (length & 7);
        if (extra != 0) {
            bytes[bytes.length - 1] &= 0xff << (8 - extra);
        }
    }

    /** Initializes a JRE HMAC for a SHA function and a byte key. / SHA 함수와 바이트 키로 JRE HMAC을 초기화한다. */
    static Mac hmac(String hash, byte[] key) throws GeneralSecurityException {
        String algorithm = "HmacSHA" + hash.substring(4);
        Mac mac = Mac.getInstance(algorithm);
        mac.init(new SecretKeySpec(key.length == 0 ? new byte[1] : key, algorithm));
        return mac;
    }

    /** Converts a JavaScript validation error to a rejected Promise. / 자바스크립트 검증 오류를 거절된 프라미스로 바꾼다. */
    private JsValue rejected(JsException error) {
        return Promises.rejected(api.realm(), error.getValue(api.realm()));
    }

    /** Snapshots the specified BufferSource range before passing it to a worker. / 워커에 넘기기 전에 지정한 BufferSource의 범위를 복사한다. */
    private static byte[] bytes(JsValue source) {
        if (!Natives.bufferSource(source, false)) {
            throw JsException.typeError("Expected a BufferSource");
        }
        return TypedArrays.copyBytes(source);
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

    /** Computes off-thread and settles the Promise on the owner task queue. / 별도 스레드에서 계산하고 소유 작업 큐에서 프라미스를 확정한다. */
    private <T> JsValue submit(final Operation<T> operation, final Result<T> convert) {
        final Promises.Deferred settled = Promises.create(api.realm());
        try {
            WORK.execute(new Runnable() {
                /** Performs a crypto operation without accessing JavaScript objects. / 자바스크립트 객체를 읽지 않고 암호 연산을 수행한다. */
                public void run() {
                    if (!api.active()) {
                        return;
                    }
                    T data;
                    try {
                        data = operation.run();
                    } catch (GeneralSecurityException e) {
                        data = null;
                    }
                    final T result = data;
                    api.post(new Runnable() {
                        /** Publishes the result in the originating realm. / 호출한 렐름에 결과를 게시한다. */
                        public void run() {
                            if (result == null) {
                                settled.reject(api.domError("OperationError", "Cryptographic operation failed").getValue(api.realm()));
                            } else {
                                try {
                                    settled.resolve(convert.convert(result));
                                } catch (JsException error) {
                                    settled.reject(error.getValue(api.realm()));
                                }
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
