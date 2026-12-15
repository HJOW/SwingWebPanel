package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyPair;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.interfaces.RSAKey;
import java.security.interfaces.RSAPrivateCrtKey;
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
import org.duckdns.hjow.swingwebpanel.js.JsArray;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.datajson.JsonBuiltins;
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
            Natives.method(realm, subtlePrototype, "encrypt", 3, this, "encrypt");
            Natives.method(realm, subtlePrototype, "decrypt", 3, this, "decrypt");
            Natives.method(realm, subtlePrototype, "wrapKey", 4, this, "wrapKey");
            Natives.method(realm, subtlePrototype, "unwrapKey", 7, this, "unwrapKey");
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
            return Promises.resolved(api.realm(), importKeyValue(format, args[1], algorithm, args[2], extractable, usages));
        } catch (JsException error) {
            return rejected(error);
        }
    }

    /** Imports a key of the algorithm family selected by Web Crypto. / Web Crypto에서 선택한 계열의 키를 가져온다. */
    private CryptoKeyObject importKeyValue(String format, JsValue source, String algorithm, JsValue parameters, boolean extractable, List<String> usages) {
        if (CryptoRsa.supports(algorithm)) {
            return importRsa(format, source, algorithm, parameters, extractable, usages);
        }
        if (CryptoEc.supports(algorithm)) {
            return importEc(format, source, algorithm, parameters, extractable, usages);
        }
        return importSecret(format, source, algorithm, parameters, extractable, usages);
    }

    /** Imports a validated EC point or scalar in the requested key format. / 요청한 키 형식에서 검증된 EC 점이나 스칼라를 가져온다. */
    private CryptoKeyObject importEc(String format, JsValue source, String algorithm, JsValue parameters, boolean extractable, List<String> usages) {
        CryptoEc.Curve curve = namedCurve(parameters);
        CryptoEc.EcKey key;
        try {
            // 공개 점, DER 컨테이너, JWK는 형식에 맞는 경로에서 각각 검증한다.
            if ("raw".equals(format)) {
                key = CryptoEc.importPoint(curve, bytes(source));
            } else if ("jwk".equals(format)) {
                key = ecFromJwk(source, algorithm, curve, extractable, usages);
            } else {
                key = CryptoEc.importDer(curve, bytes(source), "spki".equals(format), RANDOM);
            }
        } catch (GeneralSecurityException error) {
            throw api.domError("DataError", "Invalid EC key encoding");
        }
        boolean publicKey = key instanceof CryptoEc.PointKey;
        if (usages.isEmpty() && !publicKey || !ecUsages(algorithm, publicKey).containsAll(usages)) {
            throw api.domError("SyntaxError", "Invalid usage for this EC key");
        }
        return new CryptoKeyObject(api.realm(), keyPrototype, algorithm, null, extractable, usages, key);
    }

    /** Imports the fixed-width coordinates and optional scalar of an EC JWK. / EC JWK의 고정 폭 좌표와 선택 스칼라를 가져온다. */
    private CryptoEc.EcKey ecFromJwk(JsValue value, String algorithm, CryptoEc.Curve curve, boolean extractable, List<String> usages)
            throws GeneralSecurityException {
        if (!(value instanceof JsObject) || TypedArrays.bufferOf(value) != null) {
            throw api.domError("DataError", "JWK requires a dictionary");
        }
        JsObject jwk = (JsObject) value;
        boolean signing = "ECDSA".equals(algorithm);
        String use = signing ? "sig" : "enc";
        JsValue declaredUse = jwk.get("use");
        if (!"EC".equals(Ops.toString(jwk.get("kty"))) || !curve.webName.equals(Ops.toString(jwk.get("crv")))
                || signing && !optionalString(jwk, "alg", curve.jwkSignature)
                || !usages.isEmpty() && declaredUse != Js.UNDEFINED && !use.equals(Ops.toString(declaredUse))) {
            throw api.domError("DataError", "Invalid EC JWK metadata");
        }
        enforceJwkPermissions(jwk, extractable, usages, declaredUse == Js.UNDEFINED ? null : use);
        int width = curve.arithmetic.fieldBytes();
        byte[] point = new byte[1 + 2 * width];
        point[0] = 4;
        byte[] x = ecJwkBytes(jwk.get("x"), width);
        byte[] y = ecJwkBytes(jwk.get("y"), width);
        System.arraycopy(x, 0, point, 1, width);
        System.arraycopy(y, 0, point, 1 + width, width);
        CryptoEc.PointKey publicKey = CryptoEc.importPoint(curve, point);
        JsValue privateValue = jwk.get("d");
        if (privateValue == Js.UNDEFINED) {
            return publicKey;
        }
        byte[] scalar = ecJwkBytes(privateValue, width);
        try {
            return CryptoEc.importScalar(curve, scalar, publicKey, RANDOM);
        } finally {
            Arrays.fill(scalar, (byte) 0);
        }
    }

    /** Reads a canonical fixed-width JWK coordinate or scalar. / 표준 고정 폭 JWK 좌표 또는 스칼라를 읽는다. */
    private byte[] ecJwkBytes(JsValue value, int length) {
        byte[] bytes = value == Js.UNDEFINED ? null : decodeBase64Url(Ops.toString(value));
        if (bytes == null || bytes.length != length) {
            throw api.domError("DataError", "Invalid EC JWK coordinate or scalar");
        }
        return bytes;
    }

    /** Resolves a named curve identifier in an EC algorithm dictionary. / EC 알고리즘 사전에서 곡선 식별자를 해석한다. */
    private CryptoEc.Curve namedCurve(JsValue parameters) {
        CryptoEc.Curve curve = CryptoEc.curve(Ops.toString(requiredMember(parameters, "namedCurve")));
        if (curve == null) {
            throw api.domError("NotSupportedError", "Unsupported named curve");
        }
        return curve;
    }

    /** Returns the EC key usage set for the algorithm and key type. / 알고리즘과 키 종류의 EC 키 용도를 반환한다. */
    private static List<String> ecUsages(String name, boolean publicKey) {
        if ("ECDH".equals(name)) {
            return publicKey ? java.util.Collections.<String>emptyList() : Arrays.asList("deriveKey", "deriveBits");
        }
        return Arrays.asList(publicKey ? "verify" : "sign");
    }

    /** Imports RSA SPKI, PKCS#8 or JWK, enforcing usages for the key type. / 키 종류별 용도를 적용해 RSA SPKI, PKCS#8 또는 JWK를 가져온다. */
    private CryptoKeyObject importRsa(String format, JsValue source, String algorithm, JsValue parameters, boolean extractable, List<String> usages) {
        String hash = hashName(requiredMember(parameters, "hash"));
        Key key;
        try {
            // 공개·개인 DER 형식과 JWK를 각 형식의 파서로 읽는다.
            if ("spki".equals(format) || "pkcs8".equals(format)) {
                key = CryptoRsa.importDer(bytes(source), "spki".equals(format));
            } else if ("jwk".equals(format)) {
                key = rsaFromJwk(source, algorithm, hash, extractable, usages);
            } else {
                throw api.domError("NotSupportedError", "RSA requires a DER or JWK key");
            }
        } catch (GeneralSecurityException error) {
            throw api.domError("DataError", "Invalid RSA key encoding");
        }
        boolean publicKey = !(key instanceof RSAPrivateCrtKey);
        List<String> allowed = rsaUsages(algorithm, publicKey);
        if (usages.isEmpty() && !publicKey || !allowed.containsAll(usages)) {
            throw api.domError("SyntaxError", "Invalid usage for this RSA key");
        }
        return new CryptoKeyObject(api.realm(), keyPrototype, algorithm, hash, extractable, usages, key);
    }

    /** Imports RSA integers from a JWK after validating algorithm and policy fields. / JWK 알고리즘·정책 필드를 검사한 다음 RSA 정수를 가져온다. */
    private Key rsaFromJwk(JsValue source, String algorithm, String hash, boolean extractable, List<String> usages)
            throws GeneralSecurityException {
        if (!(source instanceof JsObject) || TypedArrays.bufferOf(source) != null) {
            throw api.domError("DataError", "JWK requires a dictionary");
        }
        JsObject jwk = (JsObject) source;
        String use = "RSA-OAEP".equals(algorithm) ? "enc" : "sig";
        JsValue declaredUse = jwk.get("use");
        if (!"RSA".equals(Ops.toString(jwk.get("kty"))) || !optionalString(jwk, "alg", rsaJwkAlgorithm(algorithm, hash))
                || declaredUse != Js.UNDEFINED && !use.equals(Ops.toString(declaredUse))) {
            throw api.domError("DataError", "Invalid RSA JWK metadata");
        }
        enforceJwkPermissions(jwk, extractable, usages, declaredUse == Js.UNDEFINED ? null : use);
        BigInteger modulus = jwkInteger(jwk.get("n"));
        BigInteger exponent = jwkInteger(jwk.get("e"));
        JsValue d = jwk.get("d");
        if (d == Js.UNDEFINED) {
            return CryptoRsa.importPublic(modulus, exponent);
        }
        if (jwk.get("oth") != Js.UNDEFINED) {
            throw api.domError("DataError", "Multi-prime RSA JWK is unsupported");
        }
        return CryptoRsa.importPrivate(modulus, exponent, jwkInteger(d), jwkInteger(jwk.get("p")), jwkInteger(jwk.get("q")),
                jwkInteger(jwk.get("dp")), jwkInteger(jwk.get("dq")), jwkInteger(jwk.get("qi")));
    }

    /** Reads a minimal unsigned JWK integer. / 최소 길이로 인코딩된 JWK 부호 없는 정수를 읽는다. */
    private BigInteger jwkInteger(JsValue value) {
        byte[] bytes = decodeBase64Url(Ops.toString(value));
        if (value == Js.UNDEFINED || bytes == null || bytes.length == 0 || bytes[0] == 0) {
            throw api.domError("DataError", "Invalid RSA JWK integer");
        }
        return new BigInteger(1, bytes);
    }

    /** Selects the RSA key usage set for an algorithm and key type. / 알고리즘과 키 종류에 맞는 RSA 키 용도를 선택한다. */
    private static List<String> rsaUsages(String name, boolean publicKey) {
        if ("RSA-OAEP".equals(name)) {
            return publicKey ? Arrays.asList("encrypt", "wrapKey") : Arrays.asList("decrypt", "unwrapKey");
        }
        return Arrays.asList(publicKey ? "verify" : "sign");
    }

    /** Returns the RSA algorithm name registered for a JWK hash. / JWK 해시에 대응하는 등록 RSA 알고리즘 이름을 반환한다. */
    private static String rsaJwkAlgorithm(String name, String hash) {
        if ("RSA-OAEP".equals(name)) {
            return "SHA-1".equals(hash) ? name : name + hash.substring(3);
        }
        return (CryptoRsa.PKCS1.equals(name) ? "RS" : "PS") + hash.substring(4);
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
        boolean aes = CryptoAes.supports(algorithm);
        checkSecretUsages(algorithm, usages);
        String hash = aes ? null : hashName(requiredMember(parameters, "hash"));
        long length = aes ? -1 : optionalUnsignedLong(parameters, "length", -1);
        byte[] secret;
        // JWK와 원시 자료에는 각각 대응하는 키 검사를 적용한다.
        if ("jwk".equals(format)) {
            secret = jwkSecret(source, extractable, usages, algorithm, hash);
        } else if ("raw".equals(format)) {
            secret = bytes(source);
        } else {
            throw api.domError("NotSupportedError", "Unsupported format for a symmetric key");
        }
        long bits = 8L * secret.length;
        if (length == -1) {
            length = bits;
        }
        if (aes && !CryptoAes.validKeyLength(length)) {
            throw api.domError("DataError", "Invalid AES key length");
        }
        if (length <= bits - 8 || length > bits || length == 0) {
            throw api.domError("DataError", "Invalid secret key length");
        }
        maskUnusedBits(secret, length);
        return new CryptoKeyObject(api.realm(), keyPrototype, algorithm, hash, length, extractable, usages, secret);
    }

    /** Generates a random secret key with the declared bit length. / 지정된 비트 길이로 무작위 비밀 키를 생성한다. */
    JsValue generateKey(JsValue self, JsValue[] args) {
        try {
            requireSubtle(self, args, 3, "generateKey");
            final String algorithm = algorithmName(args[0]);
            if (CryptoRsa.supports(algorithm)) {
                return generateRsa(algorithm, args[0], Ops.toBoolean(args[1]), usages(args[2]));
            }
            if (CryptoEc.supports(algorithm)) {
                return generateEc(algorithm, args[0], Ops.toBoolean(args[1]), usages(args[2]));
            }
            final boolean aes = CryptoAes.supports(algorithm);
            if (!aes) {
                requireHmac(algorithm);
            }
            final String hash = aes ? null : hashName(requiredMember(args[0], "hash"));
            final long length = aes ? aesKeyLength(args[0]) : optionalUnsignedLong(args[0], "length", hmacDefaultLength(hash));
            final boolean extractable = Ops.toBoolean(args[1]);
            final List<String> usages = usages(args[2]);
            checkSecretUsages(algorithm, usages);
            if (length == 0 || (length + 7) / 8 > MAX_KEY_BYTES) {
                throw api.domError("OperationError", "Invalid key length");
            }
            return submit(new Operation<byte[]>() {
                /** Generates secret material off the script thread. / 스크립트 스레드 밖에서 비밀 키 자료를 생성한다. */
                public byte[] run() {
                    byte[] material = new byte[(int) ((length + 7) / 8)];
                    RANDOM.nextBytes(material);
                    maskUnusedBits(material, length);
                    return material;
                }
            }, secretResult(algorithm, hash, length, extractable, usages));
        } catch (JsException error) {
            return rejected(error);
        }
    }

    /** Generates a NIST key pair with independent public and private usages. / 공개·개인 키 용도를 개별 적용하여 NIST 키 쌍을 생성한다. */
    private JsValue generateEc(final String algorithm, JsValue parameters, boolean extractable, List<String> usages) {
        final CryptoEc.Curve curve = namedCurve(parameters);
        final List<String> publicUsages = new ArrayList<String>(usages);
        publicUsages.retainAll(ecUsages(algorithm, true));
        final List<String> privateUsages = new ArrayList<String>(usages);
        privateUsages.retainAll(ecUsages(algorithm, false));
        if (privateUsages.isEmpty() || privateUsages.size() + publicUsages.size() != usages.size()) {
            throw api.domError("SyntaxError", "Invalid usages for an EC key pair");
        }
        return submit(new Operation<KeyPair>() {
            /** Generates the key pair off the script thread. / 스크립트 스레드 밖에서 키 쌍을 생성한다. */
            public KeyPair run() {
                return CryptoEc.generate(curve, RANDOM);
            }
        }, pairResult(algorithm, null, extractable, publicUsages, privateUsages));
    }

    /** Validates RSA generation parameters and generates the pair on a worker. / RSA 생성 매개변수를 검사하고 작업자에서 키 쌍을 만든다. */
    private JsValue generateRsa(String algorithm, JsValue parameters, boolean extractable, List<String> usages) {
        final String hash = hashName(requiredMember(parameters, "hash"));
        final long length = optionalUnsignedLong(parameters, "modulusLength", -1);
        JsValue exponentValue = requiredMember(parameters, "publicExponent");
        if (length < 0 || !(exponentValue instanceof TypedArrayObject)
                || ((TypedArrayObject) exponentValue).getType() != ElementType.UINT8) {
            throw JsException.typeError("RSA requires a modulus length and an unsigned Uint8Array public exponent");
        }
        byte[] exponentBytes = bytes(exponentValue);
        final BigInteger exponent = new BigInteger(1, exponentBytes);
        if (length < 512 || length > 16384 || exponent.bitLength() > length || exponent.compareTo(BigInteger.valueOf(3)) < 0 || !exponent.testBit(0)) {
            throw api.domError("OperationError", "Invalid RSA modulus length or public exponent");
        }
        final List<String> publicUsages = new ArrayList<String>(usages);
        publicUsages.retainAll(rsaUsages(algorithm, true));
        final List<String> privateUsages = new ArrayList<String>(usages);
        privateUsages.retainAll(rsaUsages(algorithm, false));
        if (privateUsages.isEmpty() || publicUsages.size() + privateUsages.size() != usages.size()) {
            throw api.domError("SyntaxError", "Invalid usages for an RSA key pair");
        }
        return submit(new Operation<KeyPair>() {
            /** Generates the RSA pair through the JRE. / JRE로 RSA 키 쌍을 생성한다. */
            public KeyPair run() throws GeneralSecurityException {
                return CryptoRsa.generate((int) length, exponent, RANDOM);
            }
        }, pairResult(algorithm, hash, extractable, publicUsages, privateUsages));
    }

    /** Maps a key pair to the two branded realm objects with separate policies. / 키 쌍을 정책이 분리된 두 렐름 브랜드 객체로 변환한다. */
    private Result<KeyPair> pairResult(final String algorithm, final String hash, final boolean extractable,
            final List<String> publicUsages, final List<String> privateUsages) {
        return new Result<KeyPair>() {
            /** Returns distinct public and private CryptoKeys in a dictionary. / 사전에 별개의 공개·개인 CryptoKey를 넣어 반환한다. */
            public JsValue convert(KeyPair pair) {
                JsObject result = api.realm().newObject();
                result.createDataProperty("publicKey", new CryptoKeyObject(api.realm(), keyPrototype, algorithm, hash, true, publicUsages, pair.getPublic()));
                result.createDataProperty("privateKey",
                        new CryptoKeyObject(api.realm(), keyPrototype, algorithm, hash, extractable, privateUsages, pair.getPrivate()));
                return result;
            }
        };
    }

    /** Exports a permitted key as raw bytes or a fresh JWK dictionary. / 내보내기를 허용한 키를 원시 바이트 또는 새 JWK 사전으로 내보낸다. */
    JsValue exportKey(JsValue self, JsValue[] args) {
        try {
            requireSubtle(self, args, 2, "exportKey");
            String format = keyFormat(args[0]);
            CryptoKeyObject key = CryptoKeyObject.require(args[1]);
            return Promises.resolved(api.realm(), exportKeyValue(format, key));
        } catch (JsException error) {
            return rejected(error);
        }
    }

    /** Exports to fresh script values, keeping the internal material private. / 내부 키 자료를 비공개로 유지하며 새 스크립트 값으로 내보낸다. */
    private JsValue exportKeyValue(String format, CryptoKeyObject key) {
        requireExtractable(key);
        if (key.asymmetric instanceof CryptoEc.EcKey) {
            return exportEc(format, key);
        }
        if (key.asymmetric != null) {
            return exportRsa(format, key);
        }
        // 스크립트가 변경할 수 있는 결과는 키의 내부 저장소와 공유하지 않는다.
        if ("raw".equals(format)) {
            return asBuffer.convert(key.secret);
        }
        if ("jwk".equals(format)) {
            JsObject jwk = api.realm().newObject();
            jwk.createDataProperty("kty", Js.str("oct"));
            jwk.createDataProperty("k", Js.str(base64Url(key.secret)));
            jwk.createDataProperty("alg", Js.str(secretJwkAlgorithm(key.name, key.hash, key.length)));
            jwk.createDataProperty("key_ops", key.usageArray(api.realm()));
            jwk.createDataProperty("ext", Js.TRUE);
            return jwk;
        }
        throw api.domError("NotSupportedError", "Unsupported format for a symmetric key");
    }

    /** Exports EC key data in raw, DER or JWK form. / EC 키 자료를 raw, DER 또는 JWK로 내보낸다. */
    private JsValue exportEc(String format, CryptoKeyObject key) {
        CryptoEc.EcKey ec = (CryptoEc.EcKey) key.asymmetric;
        boolean privateKey = ec instanceof CryptoEc.ScalarKey;
        if ("raw".equals(format) || "spki".equals(format) || "pkcs8".equals(format)) {
            if (privateKey != "pkcs8".equals(format)) {
                throw api.domError("InvalidAccessError", "The key type cannot be exported in this format");
            }
            return asBuffer.convert("raw".equals(format) ? ec.raw() : ec.getEncoded());
        }
        int width = ec.curve.arithmetic.fieldBytes();
        JsObject jwk = api.realm().newObject();
        jwk.createDataProperty("kty", Js.str("EC"));
        jwk.createDataProperty("crv", Js.str(ec.curve.webName));
        jwk.createDataProperty("x", Js.str(base64Url(org.duckdns.hjow.swingwebpanel.crypto.EcCurve.toFixed(ec.point[0], width))));
        jwk.createDataProperty("y", Js.str(base64Url(org.duckdns.hjow.swingwebpanel.crypto.EcCurve.toFixed(ec.point[1], width))));
        if (privateKey) {
            jwk.createDataProperty("d", Js.str(base64Url(org.duckdns.hjow.swingwebpanel.crypto.EcCurve.toFixed(((CryptoEc.ScalarKey) ec).scalar, width))));
        }
        jwk.createDataProperty("key_ops", key.usageArray(api.realm()));
        jwk.createDataProperty("ext", Js.TRUE);
        return jwk;
    }

    /** Exports an RSA key using the appropriate DER container or JWK fields. / 대응하는 DER 컨테이너 또는 JWK 필드로 RSA 키를 내보낸다. */
    private JsValue exportRsa(String format, CryptoKeyObject key) {
        Key providerKey = key.asymmetric;
        boolean privateKey = providerKey instanceof RSAPrivateCrtKey;
        if ("spki".equals(format) || "pkcs8".equals(format)) {
            if (privateKey != "pkcs8".equals(format)) {
                throw api.domError("InvalidAccessError", "The key type cannot be exported in this format");
            }
            return asBuffer.convert(providerKey.getEncoded());
        }
        if (!"jwk".equals(format)) {
            throw api.domError("NotSupportedError", "RSA requires a DER or JWK key format");
        }
        JsObject jwk = api.realm().newObject();
        jwk.createDataProperty("kty", Js.str("RSA"));
        jwk.createDataProperty("alg", Js.str(rsaJwkAlgorithm(key.name, key.hash)));
        jwk.createDataProperty("n", jwkValue(((RSAKey) providerKey).getModulus()));
        jwk.createDataProperty("e", jwkValue(CryptoRsa.publicExponent(providerKey)));
        // 개인 키만 개인 지수와 CRT 성분을 내보낸다.
        if (privateKey) {
            RSAPrivateCrtKey rsa = (RSAPrivateCrtKey) providerKey;
            jwk.createDataProperty("d", jwkValue(rsa.getPrivateExponent()));
            jwk.createDataProperty("p", jwkValue(rsa.getPrimeP()));
            jwk.createDataProperty("q", jwkValue(rsa.getPrimeQ()));
            jwk.createDataProperty("dp", jwkValue(rsa.getPrimeExponentP()));
            jwk.createDataProperty("dq", jwkValue(rsa.getPrimeExponentQ()));
            jwk.createDataProperty("qi", jwkValue(rsa.getCrtCoefficient()));
        }
        jwk.createDataProperty("key_ops", key.usageArray(api.realm()));
        jwk.createDataProperty("ext", Js.TRUE);
        return jwk;
    }

    /** Converts an RSA integer to a Base64urlUInt string. / RSA 정수를 Base64urlUInt 문자열로 바꾼다. */
    private static JsValue jwkValue(BigInteger value) {
        return Js.str(base64Url(CryptoRsa.unsigned(value)));
    }

    /** Enforces the extractable permission before an export or key wrap. / 키 내보내기나 래핑 전 추출 가능 권한을 확인한다. */
    private void requireExtractable(CryptoKeyObject key) {
        if (!key.extractable) {
            throw api.domError("InvalidAccessError", "Key is not extractable");
        }
    }

    /** Signs a message with the selected HMAC or RSA algorithm. / 지정한 HMAC 또는 RSA 알고리즘으로 메시지를 서명한다. */
    JsValue sign(JsValue self, JsValue[] args) {
        try {
            requireSubtle(self, args, 3, "sign");
            final byte[] data = bytes(args[2]);
            final String name = signatureAlgorithm(args[0]);
            final CryptoKeyObject key = requireOperationKey(name, args[1], "sign");
            final String hash = "ECDSA".equals(name) ? hashName(requiredMember(args[0], "hash")) : key.hash;
            final long saltLength = saltLength(name, args[0]);
            return submit(new Operation<byte[]>() {
                /** Computes the authenticator off the script thread. / 스크립트 스레드 밖에서 인증값을 계산한다. */
                public byte[] run() throws GeneralSecurityException {
                    if (key.asymmetric instanceof CryptoEc.ScalarKey) {
                        return CryptoEc.sign((CryptoEc.ScalarKey) key.asymmetric, hash, data, RANDOM);
                    }
                    return key.asymmetric == null ? hmac(hash, key.secret).doFinal(data)
                            : CryptoRsa.sign(name, key.asymmetric, hash, data, saltLength, RANDOM);
                }
            }, asBuffer);
        } catch (JsException error) {
            return rejected(error);
        }
    }

    /** Verifies an HMAC or RSA authenticator. / HMAC 또는 RSA 인증값을 검증한다. */
    JsValue verify(JsValue self, JsValue[] args) {
        try {
            requireSubtle(self, args, 4, "verify");
            final byte[] signature = bytes(args[2]);
            final byte[] data = bytes(args[3]);
            final String name = signatureAlgorithm(args[0]);
            final CryptoKeyObject key = requireOperationKey(name, args[1], "verify");
            final String hash = "ECDSA".equals(name) ? hashName(requiredMember(args[0], "hash")) : key.hash;
            final long saltLength = saltLength(name, args[0]);
            return submit(new Operation<Boolean>() {
                /** Computes and compares the complete authenticator. / 전체 인증값을 계산해 대조한다. */
                public Boolean run() throws GeneralSecurityException {
                    if (key.asymmetric instanceof CryptoEc.PointKey) {
                        return Boolean.valueOf(CryptoEc.verify((CryptoEc.PointKey) key.asymmetric, hash, data, signature));
                    }
                    if (key.asymmetric != null) {
                        return Boolean.valueOf(CryptoRsa.verify(name, key.asymmetric, hash, data, signature, saltLength));
                    }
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

    /** Validates and reads the name of a registered signature operation. / 등록된 서명 연산의 이름을 읽고 검사한다. */
    private String signatureAlgorithm(JsValue parameters) {
        String name = algorithmName(parameters);
        if (!"HMAC".equals(name) && !"RSA-PSS".equals(name) && !CryptoRsa.PKCS1.equals(name) && !"ECDSA".equals(name)) {
            throw api.domError("NotSupportedError", "Unsupported signature algorithm");
        }
        return name;
    }

    /** Reads the required RSA-PSS salt length without truncating a large unsigned value. / 큰 부호 없는 값을 자르지 않고 RSA-PSS의 필수 salt 길이를 읽는다. */
    private static long saltLength(String name, JsValue parameters) {
        if (!"RSA-PSS".equals(name)) {
            return 0;
        }
        long length = optionalUnsignedLong(parameters, "saltLength", -1);
        if (length == -1) {
            throw JsException.typeError("RSA-PSS requires a saltLength");
        }
        return length;
    }

    /** Encrypts bytes with the selected AES mode or RSA-OAEP. / 지정된 AES 모드 또는 RSA-OAEP로 바이트를 암호화한다. */
    JsValue encrypt(JsValue self, JsValue[] args) {
        return crypt(self, args, true);
    }

    /** Decrypts bytes with the selected AES mode or RSA-OAEP. / 지정된 AES 모드 또는 RSA-OAEP로 바이트를 복호화한다. */
    JsValue decrypt(JsValue self, JsValue[] args) {
        return crypt(self, args, false);
    }

    /** Snapshots cipher inputs and checks the key before scheduling the operation. / 연산을 예약하기 전에 입력을 복사하고 키를 검사한다. */
    private JsValue crypt(JsValue self, JsValue[] args, boolean encrypt) {
        try {
            String usage = encrypt ? "encrypt" : "decrypt";
            requireSubtle(self, args, 3, usage);
            byte[] data = bytes(args[2]);
            String name = cipherName(args[0], false);
            CryptoKeyObject key = requireOperationKey(name, args[1], usage);
            return submit(cipherOperation(name, args[0], key, data, encrypt), asBuffer);
        } catch (JsException error) {
            return rejected(error);
        }
    }

    /** Wraps a key with an authorized AES key after serializing only supported, extractable material. / 지원하고 추출 가능한 키를 직렬화한 뒤 권한이 있는 AES 키로 래핑한다. */
    JsValue wrapKey(JsValue self, JsValue[] args) {
        try {
            requireSubtle(self, args, 4, "wrapKey");
            String format = keyFormat(args[0]);
            CryptoKeyObject content = CryptoKeyObject.require(args[1]);
            String name = cipherName(args[3], true);
            CryptoKeyObject wrapper = requireOperationKey(name, args[2], "wrapKey");
            JsValue exported = exportKeyValue(format, content);
            byte[] data = "jwk".equals(format) ? jwkBytes((JsObject) exported, "AES-KW".equals(name)) : bytes(exported);
            return submit(cipherOperation(name, args[3], wrapper, data, true), asBuffer);
        } catch (JsException error) {
            return rejected(error);
        }
    }

    /** Unwraps a key, then imports the decrypted key data within the same realm. / 키 래핑을 해제한 뒤 같은 렐름에서 복호화한 키 자료를 가져온다. */
    JsValue unwrapKey(JsValue self, JsValue[] args) {
        try {
            requireSubtle(self, args, 7, "unwrapKey");
            final String format = keyFormat(args[0]);
            byte[] wrapped = bytes(args[1]);
            String name = cipherName(args[3], true);
            CryptoKeyObject wrapper = requireOperationKey(name, args[2], "unwrapKey");
            final String algorithm = algorithmName(args[4]);
            final JsObject parameters = new JsObject(null);
            // 비동기 연산을 시작하기 전에 알고리즘 객체의 전달값을 복사한다.
            if ("HMAC".equals(algorithm)) {
                parameters.createDataProperty("hash", Js.str(hashName(requiredMember(args[4], "hash"))));
                long length = optionalUnsignedLong(args[4], "length", -1);
                if (length != -1) {
                    parameters.createDataProperty("length", Js.num(length));
                }
            } else if (CryptoRsa.supports(algorithm)) {
                parameters.createDataProperty("hash", Js.str(hashName(requiredMember(args[4], "hash"))));
            } else if (CryptoEc.supports(algorithm)) {
                parameters.createDataProperty("namedCurve", Js.str(namedCurve(args[4]).webName));
            }
            final boolean extractable = Ops.toBoolean(args[5]);
            final List<String> usages = usages(args[6]);
            return submit(cipherOperation(name, args[3], wrapper, wrapped, false), new Result<byte[]>() {
                /** Imports either the recovered bytes or their strictly parsed JWK. / 복원한 바이트 또는 엄격히 파싱한 JWK를 가져온다. */
                public JsValue convert(byte[] data) {
                    try {
                        JsValue source = "jwk".equals(format) ? parseJwk(data) : asBuffer.convert(data);
                        return importKeyValue(format, source, algorithm, parameters, extractable, usages);
                    } finally {
                        Arrays.fill(data, (byte) 0);
                    }
                }
            });
        } catch (JsException error) {
            return rejected(error);
        }
    }

    /** Serializes the generated JWK without script callbacks, padding for RFC 3394 when needed. / 만든 JWK를 스크립트 콜백 없이 직렬화하고 RFC 3394의 공백을 필요시 채운다. */
    private static byte[] jwkBytes(JsObject jwk, boolean aligned) {
        StringBuilder out = new StringBuilder();
        out.append('{');
        // 내부 열거 값은 모두 ASCII이므로 JS 직렬화 훅을 호출하지 않고 쓴다.
        for (Object name : jwk.ownKeys()) {
            if (out.length() > 1) {
                out.append(',');
            }
            out.append('"').append((String) name).append("\":");
            JsValue value = jwk.get(name);
            if (value instanceof JsArray) {
                appendUsages(out, (JsArray) value);
            } else if (value == Js.TRUE || value == Js.FALSE) {
                out.append(value == Js.TRUE ? "true" : "false");
            } else {
                out.append('"').append(Ops.toString(value)).append('"');
            }
        }
        out.append('}');
        // AES-KW는 8바이트 배수만 처리하므로 JSON 문서 뒤에 허용된 공백을 덧붙인다.
        while (aligned && (out.length() & 7) != 0) {
            out.append(' ');
        }
        return Encodings.utf8(out.toString());
    }

    /** Writes the generated array of KeyUsage strings. / 생성된 KeyUsage 문자열 배열을 기록한다. */
    private static void appendUsages(StringBuilder out, JsArray usages) {
        out.append('[');
        // 내부에서 만든 배열은 빠진 인덱스나 접근자 없이 열거 문자열만 담는다.
        for (long i = 0; i < usages.getLength(); i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append('"').append(Ops.toString(usages.get(Long.toString(i)))).append('"');
        }
        out.append(']');
    }

    /** Parses recovered UTF-8 JSON without looking up script-replaceable JSON methods. / 스크립트가 바꿀 수 있는 JSON 메서드를 조회하지 않고 복원한 UTF-8 JSON을 파싱한다. */
    private JsValue parseJwk(byte[] data) {
        try {
            return JsonBuiltins.parse(api.realm(), Encodings.utf8Decode(data));
        } catch (JsException error) {
            throw api.domError("DataError", "Wrapped JWK is not valid JSON");
        }
    }

    /** Selects an algorithm registered for encryption or wrapping. / 암호화 또는 래핑에 등록된 알고리즘을 선택한다. */
    private String cipherName(JsValue parameters, boolean wrapping) {
        String name = algorithmName(parameters);
        if (!"RSA-OAEP".equals(name) && (!CryptoAes.supports(name) || !wrapping && "AES-KW".equals(name))) {
            throw api.domError("NotSupportedError", "Unsupported cipher algorithm for this operation");
        }
        return name;
    }

    /** Captures AES parameters and selects the algorithm for the requested operation. / AES 매개변수를 복사하고 요청한 연산의 알고리즘을 선택한다. */
    private CryptoAes aesParameters(String name, JsValue parameters) {
        if ("AES-KW".equals(name)) {
            return new CryptoAes(name, null, null, 0);
        }
        if ("AES-CTR".equals(name)) {
            byte[] counter = bytes(requiredMember(parameters, "counter"));
            int length = checkedOctet(parameters, "length", -1);
            return new CryptoAes(name, counter, null, length);
        }
        if ("AES-GCM".equals(name)) {
            JsValue additional = optionalMember(parameters, "additionalData");
            byte[] aad = additional == Js.UNDEFINED ? new byte[0] : bytes(additional);
            byte[] iv = bytes(requiredMember(parameters, "iv"));
            int tagLength = checkedOctet(parameters, "tagLength", 128);
            if ((tagLength & 7) != 0) {
                throw api.domError("OperationError", "Invalid AES-GCM tag length");
            }
            return new CryptoAes(name, iv, aad, tagLength / 8);
        }
        return new CryptoAes(name, bytes(requiredMember(parameters, "iv")), null, 0);
    }

    /** Builds a cipher job from validated parameters, a key handle and message bytes. / 검증한 매개변수와 키 핸들 및 메시지 바이트로 암호 작업을 만든다. */
    private Operation<byte[]> cipherOperation(String name, JsValue parameters, final CryptoKeyObject key, final byte[] data,
            final boolean encrypt) {
        if ("RSA-OAEP".equals(name)) {
            JsValue value = optionalMember(parameters, "label");
            final byte[] label = value == Js.UNDEFINED ? new byte[0] : bytes(value);
            return new Operation<byte[]>() {
                /** Runs RSA-OAEP encryption or checked decoding. / RSA-OAEP의 암호화 또는 검증 복호를 실행한다. */
                public byte[] run() throws GeneralSecurityException {
                    return CryptoRsa.oaep(key.asymmetric, key.hash, data, label, encrypt, RANDOM);
                }
            };
        }
        final CryptoAes cipher = aesParameters(name, parameters);
        return new Operation<byte[]>() {
            /** Executes AES using owned input data off the JavaScript thread. / 자바스크립트 스레드 밖에서 소유한 입력 자료로 AES를 실행한다. */
            public byte[] run() throws GeneralSecurityException {
                return cipher.run(key.secret, data, encrypt);
            }
        };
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
            boolean aes = CryptoAes.supports(outputName);
            if (!aes) {
                requireHmac(outputName);
            }
            final String hash = aes ? null : hashName(requiredMember(args[2], "hash"));
            final long length = aes ? aesKeyLength(args[2]) : optionalUnsignedLong(args[2], "length", hmacDefaultLength(hash));
            final boolean extractable = Ops.toBoolean(args[3]);
            final List<String> usages = usages(args[4]);
            checkSecretUsages(outputName, usages);
            if (length == 0) {
                throw api.domError("OperationError", "A derived HMAC key must have a positive length");
            }
            return submit(derivation(args[0], args[1], "deriveKey", length), secretResult(outputName, hash, length, extractable, usages));
        } catch (JsException error) {
            return rejected(error);
        }
    }

    /** Creates a result converter retaining only the parameters for a new key. / 새 키의 매개변수만 유지하는 결과 변환기를 만든다. */
    private Result<byte[]> secretResult(final String name, final String hash, final long length, final boolean extractable,
            final List<String> usages) {
        return new Result<byte[]>() {
            /** Wraps material in a key for the calling realm. / 호출 렐름의 키 객체로 자료를 감싼다. */
            public JsValue convert(byte[] material) {
                return new CryptoKeyObject(api.realm(), keyPrototype, name, hash, length, extractable, usages, material);
            }
        };
    }

    /** Snapshots derivation arguments, validates key permissions, and builds an operation for a worker. / 파생 인수를 복사하고 키 권한을 검사한 뒤 작업자용 연산을 만든다. */
    private Operation<byte[]> derivation(JsValue parameters, JsValue base, String usage, long length) {
        final CryptoKeyObject key = CryptoKeyObject.require(base);
        String name = algorithmName(parameters);
        if ("ECDH".equals(name)) {
            return ecdhDerivation(parameters, key, usage, length);
        }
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

    /** Validates an ECDH pair and derives bits from its common point in a worker. / ECDH 키 쌍을 검사하고 작업자에서 공통 점의 비트를 파생한다. */
    private Operation<byte[]> ecdhDerivation(JsValue params, CryptoKeyObject key, String usage, final long length) {
        CryptoKeyObject peer = CryptoKeyObject.require(requiredMember(params, "public"));
        if (!"ECDH".equals(key.name) || !key.usages.contains(usage) || !(key.asymmetric instanceof CryptoEc.ScalarKey)
                || !"ECDH".equals(peer.name) || !(peer.asymmetric instanceof CryptoEc.PointKey)) {
            throw api.domError("InvalidAccessError", "ECDH requires compatible private and public keys");
        }
        final CryptoEc.ScalarKey privateKey = (CryptoEc.ScalarKey) key.asymmetric;
        final CryptoEc.PointKey publicKey = (CryptoEc.PointKey) peer.asymmetric;
        if (privateKey.curve != publicKey.curve) {
            throw api.domError("InvalidAccessError", "ECDH keys belong to different curves");
        }
        return new Operation<byte[]>() {
            /** Calculates the shared x coordinate using the validated point. / 검증한 점으로 공유 x 좌표를 계산한다. */
            public byte[] run() throws GeneralSecurityException {
                return CryptoEc.agree(privateKey, publicKey, length, RANDOM);
            }
        };
    }

    /** Checks the key's algorithm and operation permission. / 키 알고리즘과 연산 권한을 확인한다. */
    private CryptoKeyObject requireOperationKey(String name, JsValue value, String usage) {
        CryptoKeyObject key = CryptoKeyObject.require(value);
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

    /** Decodes canonical, unpadded Base64url or returns null. / 패딩 없는 표준 Base64url을 해독하거나 null을 반환한다. */
    private static byte[] decodeBase64Url(String text) {
        byte[] bytes = Encodings.base64Decode(text.replace('-', '+').replace('_', '/'));
        return bytes != null && base64Url(bytes).equals(text) ? bytes : null;
    }

    /** Reads and validates an octet JWK and its key policy. / 옥텟 JWK와 그 키 정책을 읽고 검사한다. */
    private byte[] jwkSecret(JsValue value, boolean extractable, List<String> usages, String algorithm, String hash) {
        if (!(value instanceof JsObject) || TypedArrays.bufferOf(value) != null) {
            throw api.domError("DataError", "JWK requires a dictionary");
        }
        JsObject jwk = (JsObject) value;
        JsValue material = jwk.get("k");
        String text = Ops.toString(material);
        byte[] secret = decodeBase64Url(text);
        boolean hmac = hash != null;
        String use = hmac ? "sig" : "enc";
        JsValue useValue = jwk.get("use");
        String declaredUse = useValue == Js.UNDEFINED ? null : Ops.toString(useValue);
        // 서명 용도는 Web Crypto의 sign과 JWK의 sig를 모두 받아들인다.
        boolean validUse = declaredUse == null || use.equals(declaredUse) || "sig".equals(use) && "sign".equals(declaredUse);
        if (!"oct".equals(Ops.toString(jwk.get("kty"))) || material == Js.UNDEFINED
                || secret == null
                || !optionalString(jwk, "alg", secretJwkAlgorithm(algorithm, hash, 8L * secret.length)) || !validUse) {
            throw api.domError("DataError", "Invalid symmetric JWK");
        }
        enforceJwkPermissions(jwk, extractable, usages, declaredUse == null ? null : use);
        return secret;
    }

    /** Validates JWK usage metadata independently of the backing key format. / 키의 실제 형식과 별개로 JWK 용도 메타데이터를 검사한다. */
    private void enforceJwkPermissions(JsObject jwk, boolean extractable, List<String> usages, String use) {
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
            if (use != null) {
                // 알려진 JWK 작업은 선언된 서명 또는 암호화 용도와 일치해야 한다.
                for (String operation : declared) {
                    boolean signature = "sign".equals(operation) || "verify".equals(operation);
                    if (KEY_USAGES.contains(operation) && "sig".equals(use) != signature) {
                        throw api.domError("DataError", "JWK key operations conflict with its use");
                    }
                }
            }
        }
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
        JsValue member = optionalMember(dictionary, name);
        if (member == Js.UNDEFINED) {
            throw JsException.typeError("Algorithm requires a " + name + " member");
        }
        return member;
    }

    /** Reads an optional algorithm dictionary member. / 알고리즘 사전의 선택적 멤버를 읽는다. */
    private static JsValue optionalMember(JsValue dictionary, String name) {
        return dictionary instanceof JsObject ? ((JsObject) dictionary).get(name) : Js.UNDEFINED;
    }

    /** Converts an optional [EnforceRange] unsigned long dictionary member. / 선택적인 사전 멤버를 [EnforceRange] unsigned long으로 바꾼다. */
    private static long optionalUnsignedLong(JsValue dictionary, String name, long fallback) {
        JsValue member = optionalMember(dictionary, name);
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

    /** Reads a required or optional [EnforceRange] octet from an algorithm dictionary. / 알고리즘 사전에서 필수 또는 선택 [EnforceRange] 옥텟을 읽는다. */
    private static int checkedOctet(JsValue dictionary, String name, int fallback) {
        long n = optionalUnsignedLong(dictionary, name, fallback);
        if (n < 0 || n > 255) {
            throw JsException.typeError("Algorithm requires an octet " + name);
        }
        return (int) n;
    }

    /** Validates a required AES key generation or derivation length in bits. / AES 키 생성 또는 파생의 필수 길이를 비트 단위로 검사한다. */
    private long aesKeyLength(JsValue parameters) {
        long n = optionalUnsignedLong(parameters, "length", -1);
        if (n < 0 || n > 65535) {
            throw JsException.typeError("Algorithm requires an unsigned short key length");
        }
        if (!CryptoAes.validKeyLength(n)) {
            throw api.domError("OperationError", "Invalid AES key length");
        }
        return n;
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
    private void requireUsages(List<String> usages, String... allowed) {
        if (usages.isEmpty()) {
            throw api.domError("SyntaxError", "At least one key usage is required");
        }
        if (!Arrays.asList(allowed).containsAll(usages)) {
            throw api.domError("SyntaxError", "Invalid usage for this key algorithm");
        }
    }

    /** Checks the usages allowed by the selected symmetric key algorithm. / 선택한 대칭 키 알고리즘이 허용하는 용도를 확인한다. */
    private void checkSecretUsages(String name, List<String> usages) {
        if ("AES-KW".equals(name)) {
            requireUsages(usages, "wrapKey", "unwrapKey");
        } else if (CryptoAes.supports(name)) {
            requireUsages(usages, "encrypt", "decrypt", "wrapKey", "unwrapKey");
        } else {
            requireHmac(name);
            requireUsages(usages, "sign", "verify");
        }
    }

    /** Selects HMAC as the currently registered signature algorithm. / 현재 등록된 서명 알고리즘인 HMAC을 선택한다. */
    private void requireHmac(String name) {
        if (!"HMAC".equals(name)) {
            throw api.domError("NotSupportedError", "Unsupported key algorithm");
        }
    }

    /** Returns the JWK identifier for a symmetric AES or HMAC key. / 대칭 AES 또는 HMAC 키의 JWK 식별자를 반환한다. */
    private static String secretJwkAlgorithm(String name, String hash, long length) {
        return hash == null ? "A" + length + name.substring(4) : "HS" + hash.substring(4);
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
            runWorker(new Runnable() {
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

    /** Dispatches a bounded cryptographic operation that uses no script objects. / 스크립트 객체를 사용하지 않는 제한된 암호 작업을 예약한다. */
    static void runWorker(Runnable task) {
        WORK.execute(task);
    }
}
