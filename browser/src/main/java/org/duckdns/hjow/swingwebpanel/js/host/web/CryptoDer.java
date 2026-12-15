package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.security.GeneralSecurityException;
import java.util.Arrays;

/** Strict DER reading and writing for Web Crypto key containers. / Web Crypto 키 컨테이너용 엄격한 DER 읽기와 쓰기. */
final class CryptoDer {
    /** Constructed SEQUENCE tag. / 구성 SEQUENCE 태그. */
    static final int SEQUENCE = 0x30;
    /** INTEGER tag. / INTEGER 태그. */
    static final int INTEGER = 0x02;
    /** BIT STRING tag. / BIT STRING 태그. */
    static final int BIT_STRING = 0x03;
    /** OCTET STRING tag. / OCTET STRING 태그. */
    static final int OCTET_STRING = 0x04;
    /** OBJECT IDENTIFIER tag. / OBJECT IDENTIFIER 태그. */
    static final int OID = 0x06;

    /** Input shared with bounded readers of nested fields. / 경계가 있는 중첩 필드 읽기가 공유하는 입력. */
    private final byte[] bytes;
    /** Exclusive end of the field. / 필드의 배타적 끝 위치. */
    private final int limit;
    /** Offset of the next field. / 다음 필드의 시작 위치. */
    private int cursor;

    /** Creates a reader spanning a complete encoding. / 전체 인코딩을 읽는 읽기 객체를 만든다. */
    CryptoDer(byte[] bytes) {
        this(bytes, 0, bytes.length);
    }

    /** Limits a reader to a field within the encoding. / 읽기 객체의 범위를 인코딩 안의 필드로 제한한다. */
    private CryptoDer(byte[] bytes, int cursor, int limit) {
        this.bytes = bytes;
        this.cursor = cursor;
        this.limit = limit;
    }

    /** Reads an expected tag and opens a reader for its contents. / 예상 태그를 읽고 그 내용의 읽기 객체를 연다. */
    CryptoDer take(int tag) throws GeneralSecurityException {
        if (limit - cursor < 2 || (bytes[cursor++] & 255) != tag) {
            throw new GeneralSecurityException("Unexpected DER tag");
        }
        long length = bytes[cursor++] & 255;
        if (length >= 128) {
            int count = (int) length & 127;
            if (count == 0 || count > 4 || count > limit - cursor || bytes[cursor] == 0) {
                throw new GeneralSecurityException("Invalid DER length");
            }
            length = 0;
            // 바이트를 끝까지 읽고 최소 길이 표현인지 확인한다.
            for (int i = 0; i < count; i++) {
                length = length * 256 + (bytes[cursor++] & 255);
            }
            if (length < 128) {
                throw new GeneralSecurityException("Nonminimal DER length");
            }
        }
        if (length > limit - cursor) {
            throw new GeneralSecurityException("Truncated DER value");
        }
        int start = cursor;
        cursor += (int) length;
        return new CryptoDer(bytes, start, cursor);
    }

    /** Returns and copies the contents of the expected field. / 예상한 필드의 내용 복사본을 반환한다. */
    byte[] field(int tag) throws GeneralSecurityException {
        CryptoDer field = take(tag);
        return Arrays.copyOfRange(bytes, field.cursor, field.limit);
    }

    /** Reads an octet-aligned BIT STRING, removing its unused-bit count. / 옥텟 정렬 BIT STRING에서 남는 비트 개수 필드를 제거하여 읽는다. */
    byte[] bitString() throws GeneralSecurityException {
        CryptoDer field = take(BIT_STRING);
        if (field.cursor == field.limit || bytes[field.cursor] != 0) {
            throw new GeneralSecurityException("Expected an octet-aligned DER bit string");
        }
        return Arrays.copyOfRange(bytes, field.cursor + 1, field.limit);
    }

    /** Requires one minimally encoded small INTEGER of the given value. / 주어진 값의 작은 INTEGER 하나가 최소 길이로 나타나는지 검사한다. */
    void integer(int version) throws GeneralSecurityException {
        CryptoDer field = take(INTEGER);
        if (field.limit != field.cursor + 1 || (bytes[field.cursor] & 255) != version) {
            throw new GeneralSecurityException("Unexpected DER version");
        }
    }

    /** Tells whether the next field has the tag without consuming it. / 다음 필드의 태그가 일치하는지 소비하지 않고 확인한다. */
    boolean nextIs(int tag) {
        return cursor < limit && (bytes[cursor] & 255) == tag;
    }

    /** Ensures there is no trailing field or suffix. / 남은 필드나 접미 바이트가 없는지 확인한다. */
    void end() throws GeneralSecurityException {
        if (cursor != limit) {
            throw new GeneralSecurityException("Unexpected trailing DER data");
        }
    }

    /** Encodes a DER field from its contents in order. / 내용을 순서대로 이어 붙여 하나의 DER 필드를 만든다. */
    static byte[] encode(int tag, byte[]... content) {
        int length = 0;
        // 필드를 구성하는 모든 조각의 길이를 더한다.
        for (byte[] value : content) {
            length += value.length;
        }
        int extra = length < 128 ? 0 : (32 - Integer.numberOfLeadingZeros(length) + 7) / 8;
        byte[] encoded = new byte[2 + extra + length];
        encoded[0] = (byte) tag;
        encoded[1] = extra == 0 ? (byte) length : (byte) (0x80 | extra);
        // 긴 길이에서는 빅 엔디언 길이 필드를 사용한다.
        for (int i = 0; i < extra; i++) {
            encoded[i + 2] = (byte) (length >>> (8 * (extra - i - 1)));
        }
        int offset = 2 + extra;
        // 인수 순서대로 각 필드의 내용을 기록한다.
        for (byte[] value : content) {
            System.arraycopy(value, 0, encoded, offset, value.length);
            offset += value.length;
        }
        return encoded;
    }
}
