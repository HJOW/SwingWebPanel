package org.duckdns.hjow.swingwebpanel.media.encryption;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.Bytes;

/** Reads key identifiers from the Common SystemID version-1 PSSH boxes.
 * 공통 SystemID를 사용하는 버전 1 PSSH 상자에서 키 식별자를 읽는다. */
public final class ProtectionHeaders {
    /** Common SystemID prefix in network order. / 네트워크 순서의 공통 SystemID 앞부분. */
    private static final long PREFIX = 0x1077EFECL;
    /** Common SystemID second word in network order. / 네트워크 순서의 공통 SystemID 두 번째 워드. */
    private static final long SECOND = 0xC0B24D02L;
    /** Common SystemID third word in network order. / 네트워크 순서의 공통 SystemID 세 번째 워드. */
    private static final long THIRD = 0xACE33C1EL;
    /** Common SystemID final word in network order. / 네트워크 순서의 공통 SystemID 마지막 워드. */
    private static final long LAST = 0x52E2FB4BL;
    /** Maximum identifiers transported by this Clear Key implementation. / 현재 Clear Key 구현이 전달할 최대 식별자 수. */
    public static final int MAX_KEYS = 64;

    /** Prevents construction. / 객체 생성을 막는다. */
    private ProtectionHeaders() {
    }

    /** Parses concatenated PSSH boxes, retaining the first supported Common SystemID box.
     * 연속한 PSSH 상자를 구분하고 처음 지원하는 공통 SystemID 상자를 사용한다.
     * @param data cenc initialization data / cenc 초기화 데이터
     * @return ordered 16-byte key identifiers / 순서 있는 16바이트 키 식별자
     * @throws MediaException if no supported header exists or the input is malformed / 지원 헤더가 없거나 입력이 올바르지 않으면 */
    public static List<byte[]> ids(byte[] data) throws MediaException {
        List<byte[]> keys = null;
        int at = 0;
        while (at < data.length) { // 지정한 초기화 데이터에 연결된 PSSH 상자를 차례로 검사한다.
            if (!Bytes.has(data, at, 8) || !Bytes.matches(data, at + 4, "pssh")) {
                throw invalid("invalid PSSH box");
            }
            long size = Bytes.be32(data, at);
            int header = 8;
            if (size == 1) {
                if (!Bytes.has(data, at, 16) || Bytes.be32(data, at + 8) != 0) {
                    throw invalid("invalid extended PSSH length");
                }
                size = Bytes.be32(data, at + 12);
                header = 16;
            } else if (size == 0) {
                size = data.length - at;
            }
            if (size < header + 24 || size > data.length - at) {
                throw invalid("truncated PSSH");
            }
            int end = at + (int) size;
            int body = at + header;
            if ((data[body] & 255) == 1 && common(data, body + 4)) {
                if (body + 28 > end) {
                    throw invalid("truncated Common SystemID PSSH");
                }
                long count = Bytes.be32(data, body + 20);
                if (count == 0 || count > MAX_KEYS || count * 16 > end - body - 28) {
                    throw invalid("invalid Common SystemID key count");
                }
                int keysEnd = body + 24 + (int) count * 16;
                long contentLength = Bytes.be32(data, keysEnd);
                if (contentLength != end - keysEnd - 4) {
                    throw invalid("invalid Common SystemID PSSH data length");
                }
                if (keys == null) {
                    keys = new ArrayList<byte[]>();
                    for (int i = body + 24; i < keysEnd; i += 16) { // 표준 공통 상자의 키를 순서대로 복사한다.
                        keys.add(Arrays.copyOfRange(data, i, i + 16));
                    }
                }
            }
            at = end;
        }
        if (keys == null) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "no supported Common SystemID PSSH");
        }
        return keys;
    }

    /** Tests the standardized Common SystemID. / 표준 공통 SystemID인지 확인한다.
     * @param data whole initialization data / 전체 초기화 데이터
     * @param offset start of the UUID / UUID의 시작 위치
     * @return true for the common identifier / 공통 식별자이면 true */
    private static boolean common(byte[] data, int offset) {
        return Bytes.be32(data, offset) == PREFIX && Bytes.be32(data, offset + 4) == SECOND
                && Bytes.be32(data, offset + 8) == THIRD && Bytes.be32(data, offset + 12) == LAST;
    }

    /** Reports a malformed initialization record. / 손상된 초기화 레코드를 알린다.
     * @param reason structural problem / 구조 오류
     * @return media error / 미디어 오류 */
    private static MediaException invalid(String reason) {
        return new MediaException(MediaException.Kind.CORRUPT, reason);
    }
}
