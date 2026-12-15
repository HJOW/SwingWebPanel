package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.RSAKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAKeyGenParameterSpec;
import java.security.spec.RSAPrivateCrtKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import javax.crypto.BadPaddingException;
import javax.crypto.Cipher;
import javax.crypto.IllegalBlockSizeException;
import org.duckdns.hjow.swingwebpanel.crypto.BlockBytes;

/** RSA keys and operations over Java 6 public security APIs. / Java 6 공개 보안 API를 사용하는 RSA 키와 연산. */
final class CryptoRsa {
    /** RSA signature identifier for RSASSA-PKCS1-v1_5 in normalized name comparisons. / 정규화한 이름 비교에 쓰는 RSASSA-PKCS1-v1_5 식별자. */
    static final String PKCS1 = "RSASSA-PKCS1-V1_5";

    /** The unambiguous trailer octet used in EMSA-PSS. / EMSA-PSS에서 쓰는 고정 종료 옥텟. */
    private static final byte PSS_TRAILER = (byte) 0xbc;

    /** Uses the provider and static helpers only. / 공급자와 정적 도우미만 사용한다. */
    private CryptoRsa() {
    }

    /** Returns whether the normalized algorithm belongs to RSA. / 정규화한 알고리즘이 RSA에 속하는지 반환한다. */
    static boolean supports(String name) {
        return PKCS1.equals(name) || "RSA-PSS".equals(name) || "RSA-OAEP".equals(name);
    }

    /** Creates a key pair with the supplied modulus length and public exponent. / 지정한 모듈러스 길이와 공개 지수로 키 쌍을 만든다. */
    static KeyPair generate(int bits, BigInteger exponent, SecureRandom random) throws GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(new RSAKeyGenParameterSpec(bits, exponent), random);
        return generator.generateKeyPair();
    }

    /** Parses SubjectPublicKeyInfo or PKCS#8 through the JRE's RSA KeyFactory. / JRE RSA KeyFactory로 SubjectPublicKeyInfo 또는 PKCS#8을 파싱한다. */
    static Key importDer(byte[] input, boolean publicKey) throws GeneralSecurityException {
        checkDerSequence(input);
        KeyFactory factory = KeyFactory.getInstance("RSA");
        if (publicKey) {
            return factory.generatePublic(new X509EncodedKeySpec(input));
        }
        Key key = factory.generatePrivate(new PKCS8EncodedKeySpec(input));
        if (!(key instanceof RSAPrivateCrtKey)) {
            throw new GeneralSecurityException("RSA PKCS#8 requires a public exponent");
        }
        return key;
    }

    /** Checks that the input is a single minimally framed DER sequence. / 입력이 최소 길이 방식으로 감싼 단일 DER 시퀀스인지 확인한다. */
    private static void checkDerSequence(byte[] bytes) throws GeneralSecurityException {
        if (bytes.length < 2 || bytes[0] != 0x30) {
            throw new GeneralSecurityException("Expected one DER sequence");
        }
        int prefix = 2;
        long length = bytes[1] & 255;
        if (length >= 128) {
            int count = (int) length & 127;
            if (count == 0 || count > 4 || count > bytes.length - prefix || bytes[prefix] == 0) {
                throw new GeneralSecurityException("Invalid DER length prefix");
            }
            length = 0;
            // 키 DER 배열의 끝을 넘어가지 않는 범위에서 길이 필드를 해석한다.
            for (int i = 0; i < count; i++) {
                length = length * 256 + (bytes[prefix++] & 255);
            }
            if (length < 128) {
                throw new GeneralSecurityException("Nonminimal DER length prefix");
            }
        }
        if (length != bytes.length - prefix) {
            throw new GeneralSecurityException("DER contains trailing or missing bytes");
        }
    }

    /** Imports an RSA public key from JWK integers. / JWK 정수로 RSA 공개 키를 가져온다. */
    static Key importPublic(BigInteger modulus, BigInteger exponent) throws GeneralSecurityException {
        return KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(modulus, exponent));
    }

    /** Checks an RSA CRT private JWK and imports it through the JRE. / RSA CRT 개인 JWK를 검사하고 JRE로 가져온다. */
    static Key importPrivate(BigInteger modulus, BigInteger exponent, BigInteger privateExponent, BigInteger p, BigInteger q,
            BigInteger dp, BigInteger dq, BigInteger coefficient) throws GeneralSecurityException {
        if (p.compareTo(BigInteger.ONE) <= 0 || q.compareTo(BigInteger.ONE) <= 0 || p.equals(q) || !modulus.equals(p.multiply(q))) {
            throw new GeneralSecurityException("RSA JWK factors do not match");
        }
        BigInteger pMinusOne = p.subtract(BigInteger.ONE);
        BigInteger qMinusOne = q.subtract(BigInteger.ONE);
        BigInteger lambda = pMinusOne.divide(pMinusOne.gcd(qMinusOne)).multiply(qMinusOne);
        if (!privateExponent.mod(pMinusOne).equals(dp) || !privateExponent.mod(qMinusOne).equals(dq)
                || !coefficient.multiply(q).mod(p).equals(BigInteger.ONE)
                || !exponent.multiply(privateExponent).mod(lambda).equals(BigInteger.ONE)) {
            throw new GeneralSecurityException("RSA JWK CRT components do not match");
        }
        return KeyFactory.getInstance("RSA").generatePrivate(new RSAPrivateCrtKeySpec(modulus, exponent, privateExponent, p, q, dp, dq, coefficient));
    }

    /** Obtains the public exponent from either kind of supported RSA key. / 지원하는 두 RSA 키 종류에서 공개 지수를 구한다. */
    static BigInteger publicExponent(Key key) {
        return key instanceof RSAPublicKey ? ((RSAPublicKey) key).getPublicExponent() : ((RSAPrivateCrtKey) key).getPublicExponent();
    }

    /** Returns a minimal unsigned big-endian encoding of a positive integer. / 양의 정수의 최소 길이 빅 엔디언 부호 없는 표현을 반환한다. */
    static byte[] unsigned(BigInteger integer) {
        byte[] bytes = integer.toByteArray();
        return bytes.length > 1 && bytes[0] == 0 ? Arrays.copyOfRange(bytes, 1, bytes.length) : bytes;
    }

    /** Computes OAEP using provider RSA and the specified hash for both the label and MGF1. / 공급자 RSA와 지정한 라벨·MGF1 해시로 OAEP를 계산한다. */
    static byte[] oaep(Key key, String hash, byte[] input, byte[] label, boolean encrypt, SecureRandom random) throws GeneralSecurityException {
        MessageDigest digest = MessageDigest.getInstance(hash);
        byte[] labelHash = digest.digest(label);
        int hashLength = labelHash.length;
        int size = (((RSAKey) key).getModulus().bitLength() + 7) / 8;
        int maximum = size - 2 * hashLength - 2;
        if (maximum < 0 || (encrypt ? input.length > maximum : input.length != size)) {
            throw new GeneralSecurityException("Invalid OAEP input length");
        }
        if (encrypt) {
            return rsa(key, Cipher.ENCRYPT_MODE, oaepEncode(digest, labelHash, input, size, random));
        }
        return oaepDecode(digest, labelHash, rsa(key, Cipher.DECRYPT_MODE, input));
    }

    /** Applies EME-OAEP encoding from RFC 8017 §7.1.1. / RFC 8017 7.1.1절의 EME-OAEP 부호화를 적용한다. */
    private static byte[] oaepEncode(MessageDigest digest, byte[] labelHash, byte[] input, int size, SecureRandom random) {
        int hashLength = labelHash.length;
        byte[] db = new byte[size - hashLength - 1];
        byte[] seed = new byte[hashLength];
        random.nextBytes(seed);
        System.arraycopy(labelHash, 0, db, 0, hashLength);
        db[db.length - input.length - 1] = 1;
        System.arraycopy(input, 0, db, db.length - input.length, input.length);
        applyMask(digest, seed, db, db.length);
        applyMask(digest, db, seed, seed.length);
        byte[] out = new byte[size];
        System.arraycopy(seed, 0, out, 1, seed.length);
        System.arraycopy(db, 0, out, 1 + seed.length, db.length);
        Arrays.fill(seed, (byte) 0);
        Arrays.fill(db, (byte) 0);
        return out;
    }

    /** Decodes EME-OAEP from RFC 8017 §7.1.2 with one error outcome for all padding checks. / RFC 8017 7.1.2절에 따라 패딩 오류를 같은 결과로 처리하며 EME-OAEP를 해독한다. */
    private static byte[] oaepDecode(MessageDigest digest, byte[] labelHash, byte[] encoded) throws GeneralSecurityException {
        int hashLength = labelHash.length;
        byte[] seed = Arrays.copyOfRange(encoded, 1, 1 + hashLength);
        byte[] db = Arrays.copyOfRange(encoded, 1 + hashLength, encoded.length);
        try {
            applyMask(digest, db, seed, seed.length);
            applyMask(digest, seed, db, db.length);
            int invalid = encoded[0];
            // 라벨 해시를 모두 비교하고 첫 불일치 위치는 구별하지 않는다.
            for (int i = 0; i < hashLength; i++) {
                invalid |= db[i] ^ labelHash[i];
            }
            int found = 0;
            int separator = 0;
            // 0으로 채운 구간의 끝을 찾되 구분 바이트를 발견해도 전체 데이터 블록을 확인한다.
            for (int i = hashLength; i < db.length; i++) {
                int value = db[i] & 255;
                int zero = (value - 1) >>> 31;
                int one = ((value ^ 1) - 1) >>> 31;
                int before = 1 ^ found;
                invalid |= before & (1 ^ zero) & (1 ^ one);
                int select = -(before & one);
                separator = (separator & ~select) | (i & select);
                found |= one;
            }
            if ((invalid | (1 ^ found)) != 0) {
                throw new GeneralSecurityException("Invalid OAEP padding");
            }
            return Arrays.copyOfRange(db, separator + 1, db.length);
        } finally {
            Arrays.fill(seed, (byte) 0);
            Arrays.fill(db, (byte) 0);
            Arrays.fill(encoded, (byte) 0);
        }
    }

    /** Signs with RSASSA-PKCS1-v1_5 or EMSA-PSS using the JRE's private RSA operation. / JRE 개인 RSA 연산으로 RSASSA-PKCS1-v1_5 또는 EMSA-PSS 서명을 만든다. */
    static byte[] sign(String name, Key key, String hash, byte[] input, long saltLength, SecureRandom random) throws GeneralSecurityException {
        if (PKCS1.equals(name)) {
            Signature signer = Signature.getInstance(hash.replace("-", "") + "withRSA");
            signer.initSign((PrivateKey) key, random);
            signer.update(input);
            return signer.sign();
        }
        return rsa(key, Cipher.ENCRYPT_MODE, pssEncode((RSAKey) key, hash, input, saltLength, random));
    }

    /** Verifies an RSA signature without treating malformed signatures as provider errors. / 잘못된 서명은 공급자 오류로 처리하지 않고 RSA 서명을 검증한다. */
    static boolean verify(String name, Key key, String hash, byte[] input, byte[] signature, long saltLength)
            throws GeneralSecurityException {
        RSAKey rsa = (RSAKey) key;
        if (signature.length != (rsa.getModulus().bitLength() + 7) / 8) {
            return false;
        }
        // 길이가 맞아도 정수 값이 모듈러스 이상이거나 패딩이 무효일 수 있다.
        try {
            if (PKCS1.equals(name)) {
                Signature verifier = Signature.getInstance(hash.replace("-", "") + "withRSA");
                verifier.initVerify((PublicKey) key);
                verifier.update(input);
                return verifier.verify(signature);
            }
            return pssVerify(rsa, hash, input, rsa(key, Cipher.DECRYPT_MODE, signature), saltLength);
        } catch (BadPaddingException e) {
            return false;
        } catch (IllegalBlockSizeException e) {
            return false;
        } catch (java.security.SignatureException e) {
            return false;
        }
    }

    /** Invokes only the provider's unpadded RSA primitive for EMSA-PSS. / EMSA-PSS에서 공급자의 패딩 없는 RSA 원시 연산만 호출한다. */
    private static byte[] rsa(Key key, int mode, byte[] input) throws GeneralSecurityException {
        Cipher rsa = Cipher.getInstance("RSA/ECB/NoPadding");
        rsa.init(mode, key);
        return rsa.doFinal(input);
    }

    /** Encodes EMSA-PSS for signing as defined by RFC 8017 §9.1.1. / RFC 8017 9.1.1절에 맞춰 서명할 EMSA-PSS를 인코딩한다. */
    private static byte[] pssEncode(RSAKey key, String hash, byte[] input, long saltLength, SecureRandom random)
            throws GeneralSecurityException {
        MessageDigest digest = MessageDigest.getInstance(hash);
        int hashLength = digest.getDigestLength();
        int bits = key.getModulus().bitLength() - 1;
        int size = (bits + 7) / 8;
        int dbLength = size - hashLength - 1;
        if (saltLength > dbLength - 1) {
            throw new GeneralSecurityException("RSA-PSS salt is too large for this key");
        }
        byte[] salt = new byte[(int) saltLength];
        random.nextBytes(salt);
        byte[] encoded = new byte[size];
        byte[] h = pssHash(digest, input, salt, 0, salt.length);
        int saltAt = dbLength - salt.length;
        encoded[saltAt - 1] = 1;
        System.arraycopy(salt, 0, encoded, saltAt, salt.length);
        applyMask(digest, h, encoded, dbLength);
        encoded[0] &= 255 >>> (size * 8 - bits);
        System.arraycopy(h, 0, encoded, dbLength, hashLength);
        encoded[size - 1] = PSS_TRAILER;
        Arrays.fill(salt, (byte) 0);
        return encoded;
    }

    /** Checks a recovered EMSA-PSS encoded message as defined by RFC 8017 §9.1.2. / RFC 8017 9.1.2절에 맞춰 복구한 EMSA-PSS 메시지를 검사한다. */
    private static boolean pssVerify(RSAKey key, String hash, byte[] input, byte[] recovered, long saltLength)
            throws GeneralSecurityException {
        MessageDigest digest = MessageDigest.getInstance(hash);
        int hashLength = digest.getDigestLength();
        int bits = key.getModulus().bitLength() - 1;
        int size = (bits + 7) / 8;
        int dbLength = size - hashLength - 1;
        int start = recovered.length - size;
        int mask = 255 >>> (size * 8 - bits);
        if (saltLength > dbLength - 1 || start < 0 || recovered[recovered.length - 1] != PSS_TRAILER
                || ((recovered[start] & 255) & ~mask) != 0) {
            return false;
        }
        // 모듈러스의 바이트 크기가 인코딩보다 크면 선행 바이트는 모두 0이어야 한다.
        for (int i = 0; i < start; i++) {
            if (recovered[i] != 0) {
                return false;
            }
        }
        byte[] db = Arrays.copyOfRange(recovered, start, start + dbLength);
        byte[] h = Arrays.copyOfRange(recovered, start + dbLength, recovered.length - 1);
        applyMask(digest, h, db, dbLength);
        db[0] &= mask;
        int saltAt = dbLength - (int) saltLength;
        int difference = db[saltAt - 1] ^ 1;
        // 구분 바이트 앞의 패딩을 전부 확인한다.
        for (int i = 0; i < saltAt - 1; i++) {
            difference |= db[i];
        }
        byte[] expected = pssHash(digest, input, db, saltAt, (int) saltLength);
        // 비교를 일찍 끝내지 않고 계산한 해시를 대조한다.
        for (int i = 0; i < hashLength; i++) {
            difference |= h[i] ^ expected[i];
        }
        return difference == 0;
    }

    /** Computes the hash over the PSS prefix, message hash and salt. / PSS 접두부, 메시지 해시와 salt의 해시를 계산한다. */
    private static byte[] pssHash(MessageDigest digest, byte[] input, byte[] salt, int saltOffset, int saltLength) {
        byte[] mHash = digest.digest(input);
        digest.update(new byte[8]);
        digest.update(mHash);
        digest.update(salt, saltOffset, saltLength);
        return digest.digest();
    }

    /** XORs MGF1 output with the beginning of the encoded block. / 인코딩한 블록의 앞부분과 MGF1 출력을 XOR한다. */
    private static void applyMask(MessageDigest digest, byte[] seed, byte[] target, int length) {
        byte[] counter = new byte[4];
        int offset = 0;
        // RFC 8017에 따라 각 빅 엔디언 카운터의 해시를 순서대로 적용한다.
        for (int block = 0; offset < length; block++) {
            BlockBytes.write32(block, counter, 0);
            digest.update(seed);
            byte[] generated = digest.digest(counter);
            int count = Math.min(generated.length, length - offset);
            // 데이터 블록의 남은 부분에 대해서만 마스크를 적용한다.
            for (int i = 0; i < count; i++) {
                target[offset + i] ^= generated[i];
            }
            offset += count;
        }
    }
}
