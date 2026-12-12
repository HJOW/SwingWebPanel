package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.tls13.Tls13Exception;
import org.duckdns.hjow.swingwebpanel.tls13.proto.ByteReader;
import org.duckdns.hjow.swingwebpanel.tls13.proto.ByteWriter;
import org.duckdns.hjow.swingwebpanel.tls13.proto.RecordLayer;

/** Immutable DTLS 1.2 record framing, including the explicit epoch and record sequence. / 명시적인 에포크와 레코드 순번을 포함한 불변 DTLS 1.2 레코드 프레이밍. */
public final class DtlsRecord {
    /** DTLS 1.2 wire version. / DTLS 1.2 전송 버전. */
    public static final int VERSION_12 = 0xfefd;
    /** DTLS 1.0 record wire version used by some initial ClientHello senders. / 일부 초기 ClientHello 송신자가 쓰는 DTLS 1.0 레코드 전송 버전. */
    public static final int VERSION_10 = 0xfeff;
    /** Record header size including the explicit sequence number. / 명시적인 순번을 포함한 레코드 헤더 크기. */
    public static final int HEADER_SIZE = 13;
    /** The largest unsigned 48-bit record sequence number. / 부호 없는 48비트 레코드 순번의 최댓값. */
    public static final long MAX_SEQUENCE = 0xffffffffffffL;
    /** TLS 1.2 framing limit for protected records before unprotecting. / 보호 해제 전 TLS 1.2 보호 레코드의 프레이밍 한도. */
    private static final int MAX_CIPHERTEXT = RecordLayer.MAX_PLAINTEXT + 2048;
    /** RFC 6520 heartbeat content type. The framing layer retains it for protocol dispatch. / RFC 6520 하트비트 내용 유형. 프레이밍 계층이 프로토콜 전달용으로 유지한다. */
    private static final int HEARTBEAT = 24;

    /** TLS content type. / TLS 내용 유형. */
    private final int type;
    /** DTLS wire version. / DTLS 전송 버전. */
    private final int version;
    /** Cipher-state epoch. / 암호 상태 에포크. */
    private final int epoch;
    /** Nonnegative record sequence within its epoch. / 해당 에포크의 0 이상 레코드 순번. */
    private final long sequence;
    /** Owned plaintext or protected fragment bytes. / 소유한 평문 또는 보호 조각 바이트. */
    private final byte[] fragment;

    /** Captures an outbound record and validates its framing fields. / 송신 레코드를 확보하고 프레이밍 필드를 검증한다.
     * @param type content type / 내용 유형
     * @param version supported DTLS wire version / 지원 DTLS 전송 버전
     * @param epoch unsigned cipher-state epoch / 부호 없는 암호 상태 에포크
     * @param sequence unsigned 48-bit sequence / 부호 없는 48비트 순번
     * @param fragment plaintext or protected fragment / 평문 또는 보호 조각 */
    public DtlsRecord(int type, int version, int epoch, long sequence, byte[] fragment) {
        this(type, version, epoch, sequence, fragment, true);
    }

    /** Captures fields with an explicit ownership choice. / 명시적인 소유권 선택으로 필드를 확보한다.
     * @param type content type / 내용 유형
     * @param version DTLS wire version / DTLS 전송 버전
     * @param epoch cipher-state epoch / 암호 상태 에포크
     * @param sequence sequence within the epoch / 에포크 안의 순번
     * @param fragment validated fragment data / 검증된 조각 데이터
     * @param copy whether callers keep ownership of the fragment / 조각의 소유권을 호출자가 유지하는지 여부 */
    private DtlsRecord(int type, int version, int epoch, long sequence, byte[] fragment, boolean copy) {
        if (fragment == null || epoch < 0 || epoch > 0xffff || sequence < 0 || sequence > MAX_SEQUENCE
                || !valid(type, version, epoch, fragment.length)) {
            throw new IllegalArgumentException("Invalid DTLS record fields");
        }
        this.type = type;
        this.version = version;
        this.epoch = epoch;
        this.sequence = sequence;
        this.fragment = copy ? fragment.clone() : fragment;
    }

    /** Reads one or more complete records from the datagram extent. / 데이터그램 범위에서 완전한 레코드를 하나 이상 읽는다.
     * @param datagram receive buffer / 수신 버퍼
     * @param offset beginning of the packet / 패킷 시작 위치
     * @param length occupied bytes / 사용한 바이트
     * @return immutable list, ordered as received / 수신 순서대로 된 불변 목록
     * @throws Tls13Exception when the datagram is malformed or incomplete / 데이터그램 형식이 잘못됐거나 불완전하면 발생 */
    public static List<DtlsRecord> parseDatagram(byte[] datagram, int offset, int length) throws Tls13Exception {
        if (datagram == null || offset < 0 || length < 0 || offset > datagram.length - length) {
            throw new IllegalArgumentException("Invalid DTLS buffer range");
        }
        if (length < HEADER_SIZE) {
            throw Tls13Exception.protocol(Tls13Exception.DECODE_ERROR, "DTLS record header is truncated");
        }
        ByteReader source = new ByteReader(datagram, offset, offset + length);
        List<DtlsRecord> records = new ArrayList<DtlsRecord>();
        while (source.remaining() != 0) { // 하나의 데이터그램 경계를 넘어가는 레코드는 허용하지 않는다.
            int type = source.u8();
            int version = source.u16();
            int epoch = source.u16();
            long sequence = ((long) source.u16() << 32) | ((long) source.u16() << 16) | source.u16();
            int size = source.u16();
            if (!valid(type, version, epoch, size)) {
                throw Tls13Exception.protocol(Tls13Exception.DECODE_ERROR, "Unsupported DTLS record header or size");
            }
            records.add(new DtlsRecord(type, version, epoch, sequence, source.bytes(size), false));
        }
        return Collections.unmodifiableList(records);
    }

    /** Encodes the fixed header and fragment for sending on the wire. / 전송할 고정 헤더와 조각을 인코딩한다.
     * @return independent record bytes / 독립 레코드 바이트 */
    public byte[] encode() {
        return new ByteWriter().u8(type).u16(version).u16(epoch).u16((int) (sequence >>> 32)).u16((int) (sequence >>> 16))
                .u16((int) sequence).vector16(fragment).toByteArray();
    }

    /** Returns the record's content type. / 레코드의 내용 유형을 반환한다.
     * @return TLS content type number / TLS 내용 유형 번호 */
    public int getType() {
        return type;
    }

    /** Returns the version carried in the record header. / 레코드 헤더가 전달한 버전을 반환한다.
     * @return DTLS wire version / DTLS 전송 버전 */
    public int getVersion() {
        return version;
    }

    /** Returns the cipher-state epoch. / 암호 상태 에포크를 반환한다.
     * @return unsigned 16-bit epoch / 부호 없는 16비트 에포크 */
    public int getEpoch() {
        return epoch;
    }

    /** Returns the record sequence within its epoch. / 에포크 안의 레코드 순번을 반환한다.
     * @return positive or zero sequence / 양수 또는 0인 순번 */
    public long getSequence() {
        return sequence;
    }

    /** Returns the explicit 64-bit epoch and sequence bit pattern for record protection. / 레코드 보호용 명시적인 64비트 에포크와 순번 비트 패턴을 반환한다.
     * @return high 16 epoch bits followed by 48 sequence bits / 상위 에포크 비트 16개와 이어지는 순번 비트 48개 */
    public long getEpochSequence() {
        return ((long) epoch << 48) | sequence;
    }

    /** Returns the independent plaintext or protected fragment. / 독립적인 평문 또는 보호 조각을 반환한다.
     * @return fragment bytes excluding the fixed header / 고정 헤더를 제외한 조각 바이트 */
    public byte[] getFragment() {
        return fragment.clone();
    }

    /** Identifies supported record header values and the length allowed for this epoch. / 지원 레코드 헤더 값과 이 에포크에서 허용하는 길이를 확인한다.
     * @param type content type / 내용 유형
     * @param version DTLS wire version / DTLS 전송 버전
     * @param epoch cipher-state epoch / 암호 상태 에포크
     * @param size fragment length / 조각 길이
     * @return whether the header makes sense for this framing / 이 프레이밍에서 유효한 헤더인지 여부 */
    private static boolean valid(int type, int version, int epoch, int size) {
        return type >= RecordLayer.CHANGE_CIPHER_SPEC && type <= HEARTBEAT
                && (version == VERSION_12 || version == VERSION_10)
                && size <= (epoch == 0 ? RecordLayer.MAX_PLAINTEXT : MAX_CIPHERTEXT);
    }
}
