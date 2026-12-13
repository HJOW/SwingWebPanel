package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;

/** SCTP initiation values and the state cookie exchange. / SCTP 초기화 값과 상태 쿠키 교환. */
final class SctpInit {
    /** Initiation chunk type. / 초기화 청크 유형. */
    static final int INIT = 1;
    /** Initiation acknowledgement chunk type. / 초기화 확인 청크 유형. */
    static final int INIT_ACK = 2;
    /** State cookie echo chunk type. / 상태 쿠키 응답 청크 유형. */
    static final int COOKIE_ECHO = 10;
    /** State cookie acknowledgement chunk type. / 상태 쿠키 확인 청크 유형. */
    static final int COOKIE_ACK = 11;
    /** Type of the state cookie parameter. / 상태 쿠키 매개변수 유형. */
    static final int STATE_COOKIE = 7;
    /** Supported Extensions parameter type. / 지원 확장 매개변수 유형. */
    static final int SUPPORTED_EXTENSIONS = 0x8008;
    /** Empty Forward-TSN-Supported parameter from RFC 3758. / RFC 3758의 값이 비어 있는 Forward-TSN-Supported 매개변수. */
    static final int FORWARD_TSN_SUPPORTED = 0xc000;
    /** Width of the fixed initiation fields. / 고정 초기화 필드 크기. */
    private static final int FIXED_SIZE = 16;
    /** Width of a type-length header. / 유형·길이 헤더 크기. */
    private static final int PARAMETER_HEADER = 4;
    /** Largest chunk value after its four byte chunk header. / 4바이트 청크 헤더 뒤에 허용되는 최대 값 길이. */
    private static final int MAX_VALUE_SIZE = 65531;

    /** Nonzero tag the peer echoes. / 상대가 되돌려 보낼 0이 아닌 태그. */
    final long tag;
    /** Advertised receiver window credit in bytes. / 바이트 단위로 알린 수신 윈도 한도. */
    final long receiveCredit;
    /** Requested send stream count. / 요청한 송신 스트림 수. */
    final int outgoingStreams;
    /** Supported receive stream count. / 수용하는 수신 스트림 수. */
    final int incomingStreams;
    /** First transmission sequence number. / 첫 전송 순번. */
    final long initialTsn;
    /** INIT or INIT ACK. / INIT 또는 INIT ACK. */
    final int type;
    /** Immutable, ordered SCTP parameters. / 순서를 보존한 불변 SCTP 매개변수. */
    final List<Parameter> parameters;
    /** State cookie carried by INIT ACK, or null for INIT. / INIT ACK가 운반하는 상태 쿠키, INIT에서는 null. */
    private final Parameter stateCookie;
    /** Whether this peer offered the partial reliability extension. / 이 피어가 부분 신뢰 확장을 제안했는지 여부. */
    final boolean forwardTsnSupported;

    /** Builds checked initiation values. / 검사한 초기화 값을 구성한다.
     * @param type INIT or INIT ACK / INIT 또는 INIT ACK
     * @param tag nonzero verification tag / 0이 아닌 검증 태그
     * @param receiveCredit receive window in bytes / 바이트 단위 수신 윈도
     * @param outgoingStreams requested outgoing streams / 요청한 송신 스트림 수
     * @param incomingStreams supported incoming streams / 수용하는 수신 스트림 수
     * @param initialTsn first TSN / 첫 전송 순번
     * @param parameters ordered additional parameters / 순서를 보존한 추가 매개변수 */
    SctpInit(int type, long tag, long receiveCredit, int outgoingStreams, int incomingStreams, long initialTsn,
            List<Parameter> parameters) {
        if ((type != INIT && type != INIT_ACK) || tag < 1 || tag > 0xffffffffL
                || receiveCredit < 1500 || receiveCredit > 0xffffffffL || initialTsn < 0 || initialTsn > 0xffffffffL
                || outgoingStreams < 1 || outgoingStreams > 65535 || incomingStreams < 1 || incomingStreams > 65535) {
            throw new IllegalArgumentException("Invalid SCTP initiation fields");
        }
        this.type = type;
        this.tag = tag;
        this.receiveCredit = receiveCredit;
        this.outgoingStreams = outgoingStreams;
        this.incomingStreams = incomingStreams;
        this.initialTsn = initialTsn;
        this.parameters = Collections.unmodifiableList(new ArrayList<Parameter>(parameters));
        Parameter found = null;
        boolean forward = false;
        // INIT ACK에 상태 쿠키가 하나만 있고 내용이 있는지 확인한다.
        for (Parameter parameter : this.parameters) {
            if (parameter.type == STATE_COOKIE) {
                if (type != INIT_ACK || found != null || parameter.value.length == 0) {
                    throw new IllegalArgumentException("Invalid SCTP state cookie parameter");
                }
                found = parameter;
            } else if (parameter.type == FORWARD_TSN_SUPPORTED) {
                if (forward || parameter.value.length != 0) {
                    throw new IllegalArgumentException("Invalid SCTP Forward-TSN-Supported parameter");
                }
                forward = true;
            }
        }
        if (type == INIT_ACK && found == null) {
            throw new IllegalArgumentException("Missing SCTP state cookie");
        }
        this.stateCookie = found;
        this.forwardTsnSupported = forward;
    }

    /** Parses an initiation chunk with its optional parameters. / 초기화 청크와 선택 매개변수를 읽는다.
     * @param chunk a raw INIT or INIT ACK / 원시 INIT 또는 INIT ACK
     * @return decoded initiation values / 읽은 초기화 값 */
    static SctpInit parse(Chunk chunk) {
        byte[] value = chunk.getValue();
        if (value.length < FIXED_SIZE || (chunk.getType() != INIT && chunk.getType() != INIT_ACK)) {
            throw new IllegalArgumentException("Invalid SCTP initiation chunk");
        }
        ByteBuffer input = ByteBuffer.wrap(value);
        long tag = input.getInt() & 0xffffffffL;
        long receiveCredit = input.getInt() & 0xffffffffL;
        int outgoingStreams = input.getShort() & 0xffff;
        int incomingStreams = input.getShort() & 0xffff;
        long initialTsn = input.getInt() & 0xffffffffL;
        List<Parameter> parameters = new ArrayList<Parameter>();
        // 중간 매개변수의 패딩을 건너뛰고 끝 매개변수의 패딩은 생략됐을 수도 있다.
        while (input.hasRemaining()) {
            if (input.remaining() < PARAMETER_HEADER) {
                throw new IllegalArgumentException("Truncated SCTP parameter header");
            }
            int type = input.getShort() & 0xffff;
            int size = input.getShort() & 0xffff;
            int count = size - PARAMETER_HEADER;
            if (count < 0 || count > input.remaining()) {
                throw new IllegalArgumentException("Invalid SCTP parameter length");
            }
            int start = input.position();
            parameters.add(new Parameter(type, Arrays.copyOfRange(value, start, start + count)));
            input.position(start + count);
            if (input.hasRemaining()) {
                int padding = padding(count);
                if (input.remaining() < padding) {
                    throw new IllegalArgumentException("Truncated SCTP parameter padding");
                }
                input.position(input.position() + padding);
            }
        }
        return new SctpInit(chunk.getType(), tag, receiveCredit, outgoingStreams, incomingStreams, initialTsn, parameters);
    }

    /** Creates the INIT or INIT ACK chunk. / INIT 또는 INIT ACK 청크를 만든다.
     * @return immutable initiation chunk / 불변 초기화 청크 */
    Chunk encode() {
        int size = FIXED_SIZE;
        // 마지막 매개변수의 패딩은 이 값에 넣지 않고 공통 청크 인코더에서 추가한다.
        for (int i = 0; i < parameters.size(); i++) {
            Parameter parameter = parameters.get(i);
            int count = parameter.value.length;
            size += PARAMETER_HEADER + count + (i + 1 < parameters.size() ? padding(count) : 0);
            if (size > MAX_VALUE_SIZE) {
                throw new IllegalArgumentException("SCTP initiation chunk too large");
            }
        }
        ByteBuffer buffer = ByteBuffer.allocate(size);
        buffer.putInt((int) tag).putInt((int) receiveCredit);
        buffer.putShort((short) outgoingStreams).putShort((short) incomingStreams).putInt((int) initialTsn);
        // 순서를 유지하며 중간 매개변수에만 0 패딩을 적용한다.
        for (int i = 0; i < parameters.size(); i++) {
            Parameter parameter = parameters.get(i);
            int count = parameter.value.length;
            buffer.putShort((short) parameter.type).putShort((short) (PARAMETER_HEADER + count)).put(parameter.value);
            if (i + 1 < parameters.size()) {
                buffer.position(buffer.position() + padding(count));
            }
        }
        return Chunk.of(type, 0, buffer.array());
    }

    /** Copies the received cookie bytes directly into a COOKIE ECHO. / 받은 쿠키 바이트를 COOKIE ECHO에 그대로 복사한다.
     * @return cookie echo chunk / 쿠키 응답 청크 */
    Chunk echo() {
        if (stateCookie == null) {
            throw new IllegalStateException("Only SCTP INIT ACK has a state cookie");
        }
        return Chunk.of(COOKIE_ECHO, 0, stateCookie.value);
    }

    /** Reads a COOKIE ECHO value without parameter framing. / 매개변수 헤더 없이 COOKIE ECHO의 값을 읽는다.
     * @param chunk expected echo chunk / 확인할 응답 청크
     * @return opaque cookie bytes / 불투명 쿠키 바이트 */
    static byte[] readEcho(Chunk chunk) {
        byte[] value = chunk.getValue();
        if (chunk.getType() != COOKIE_ECHO || value.length == 0) {
            throw new IllegalArgumentException("Invalid SCTP COOKIE ECHO");
        }
        return value;
    }

    /** Creates a COOKIE ACK chunk. / COOKIE ACK 청크를 만든다.
     * @return empty acknowledgement chunk / 값이 빈 확인 청크 */
    static Chunk acknowledgeCookie() {
        return Chunk.of(COOKIE_ACK, 0, new byte[0]);
    }

    /** Verifies the empty COOKIE ACK payload. / COOKIE ACK의 빈 값을 확인한다.
     * @param chunk expected acknowledgement / 확인할 청크 */
    static void checkCookieAck(Chunk chunk) {
        if (chunk.getType() != COOKIE_ACK || chunk.getValue().length != 0) {
            throw new IllegalArgumentException("Invalid SCTP COOKIE ACK");
        }
    }

    /** Checks whether a peer advertised a chunk-type extension. / 상대가 청크 유형 확장을 알렸는지 확인한다.
     * @param extension extended chunk type / 확장 청크 유형
     * @return true if present in Supported Extensions / 지원 확장 목록에 포함됐는지 여부 */
    boolean supports(int extension) {
        // 지원 확장 TLV의 각 유형을 읽는다.
        for (Parameter parameter : parameters) {
            if (parameter.type == SUPPORTED_EXTENSIONS) {
                // 확장 유형 목록은 한 항목당 한 바이트다.
                for (byte type : parameter.value) {
                    if ((type & 0xff) == extension) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Counts zero bytes needed to reach the next word. / 다음 4바이트 경계까지의 0 패딩 수를 계산한다.
     * @param length value length excluding the header / 헤더를 제외한 값 길이
     * @return required padding length / 필요한 패딩 크기 */
    private static int padding(int length) {
        return -length & 3;
    }

    /** An SCTP type-length-value parameter. / SCTP 유형·길이·값 매개변수. */
    static final class Parameter {
        /** Unsigned parameter type. / 부호 없는 매개변수 유형. */
        final int type;
        /** Parameter value without its padding. / 패딩을 제외한 매개변수 값. */
        private final byte[] value;

        /** Creates an independent parameter value. / 독립 복사본으로 매개변수 값을 만든다.
         * @param type unsigned parameter type / 부호 없는 매개변수 유형
         * @param value unpadded value / 패딩 없는 값 */
        Parameter(int type, byte[] value) {
            if (type < 0 || type > 65535 || value == null || value.length > 65535 - PARAMETER_HEADER) {
                throw new IllegalArgumentException("Invalid SCTP parameter");
            }
            this.type = type;
            this.value = value.clone();
        }

        /** Returns a copy of the raw value. / 원시 값의 복사본을 반환한다.
         * @return independent byte array / 독립 바이트 배열 */
        byte[] getValue() {
            return value.clone();
        }
    }
}
