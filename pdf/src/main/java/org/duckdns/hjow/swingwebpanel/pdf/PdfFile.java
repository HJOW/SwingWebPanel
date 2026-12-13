package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** PDF file structure and lazily loaded indirect objects. / PDF 파일 구조와 필요할 때 읽는 간접 객체. */
final class PdfFile implements Closeable {

    /** A parsed indirect value with an optional binary stream range. / 해석한 간접 값과 선택적인 바이너리 스트림 구간. */
    static final class Indirect {
        /** Direct value stored in the indirect object. / 간접 객체에 저장된 직접 값. */
        final PdfObject value;
        /** Start of stream bytes, or -1 for a non-stream object. / 스트림 바이트 시작 위치 또는 스트림이 없으면 -1. */
        final long streamOffset;
        /** Stream size declared by Length. / Length가 지정한 스트림 크기. */
        final int streamLength;
        /** Indirect object identity, used for the object's decryption key. / 객체의 복호화 키에 사용하는 간접 객체 식별자. */
        final PdfObject.Reference reference;

        /** Associates a direct value with its optional stream. / 직접 값과 선택적인 스트림을 연결한다.
         * @param value parsed value / 해석한 값
         * @param streamOffset first stream byte or -1 / 첫 스트림 바이트 또는 -1
         * @param streamLength number of stream bytes / 스트림 바이트 개수
         * @param reference object identity or null during recovery / 객체 식별자 또는 복구 중이면 null
         */
        Indirect(PdfObject value, long streamOffset, int streamLength, PdfObject.Reference reference) {
            this.value = value;
            this.streamOffset = streamOffset;
            this.streamLength = streamLength;
            this.reference = reference;
        }

        /** Gets the stream's direct Type name when specified. / 지정되어 있으면 스트림의 직접 Type 이름을 얻는다.
         * @return type name or null / Type 이름 또는 null
         */
        String typeName() {
            PdfObject type = value.type == PdfObject.Type.DICTIONARY ? value.entries().get("Type") : null;
            return type != null && type.type == PdfObject.Type.NAME ? type.name() : null;
        }
    }

    /** Maximum acceptable PDF header search window on a prefixed file. / 접두부가 있는 파일에서 PDF 헤더를 찾을 최대 구간. */
    private static final int HEADER_BYTES = 1024;
    /** Bounded suffix searched for the most recent startxref and EOF markers. / 마지막 startxref와 EOF 표식을 찾을 제한된 파일 끝 구간. */
    private static final int TAIL_BYTES = 64 * 1024;
    /** Largest encoded stream length materialized by the basic reader. / 기본 해석기가 메모리로 읽을 수 있는 가장 큰 인코딩 스트림 길이. */
    private static final int MAX_STREAM_BYTES = 32 * 1024 * 1024;
    /** Longest chain allowed when resolving an indirect value. / 간접 값을 확인할 때 허용하는 최대 참조 연쇄 길이. */
    private static final int MAX_REFERENCE_CHAIN = 100;
    /** One character per byte for offset-preserving structural searches. / 오프셋을 보존하는 구조 검색의 일대일 문자셋. */
    private static final Charset BYTE_CHARSET = Charset.forName("ISO-8859-1");
    /** PDF header signature and one standardized file version. / PDF 헤더 서명과 표준 파일 버전. */
    private static final Pattern HEADER = Pattern.compile("%PDF-(1\\.[0-7]|2\\.0)(?=[\\r\\n])");
    /** One structurally complete trailer footer. / 구조가 갖춰진 파일 끝 트레일러 표식. */
    private static final Pattern FOOTER = Pattern.compile("(?m)^[ \\t]*startxref[ \\t\\r\\n]+([0-9]+)[ \\t\\r\\n]+%%EOF[ \\t]*$");

    /** Input owned by this file object. / 이 파일 객체가 소유하는 입력. */
    private final PdfInput input;
    /** Initial version read from the file header. / 파일 헤더에서 읽은 초기 버전. */
    private final String version;
    /** Most recent entries and merged trailer. / 최신 교차 참조 항목과 병합한 트레일러. */
    private final PdfXref xref;
    /** Reference of the plaintext encryption dictionary itself. / 암호화 사전 자체의 평문 참조. */
    private final PdfObject.Reference encryptionReference;
    /** Authenticated decryption state, or null for unencrypted input. / 암호 확인을 마친 복호화 상태 또는 암호화하지 않은 입력이면 null. */
    private final PdfSecurity security;
    /** Most recently decoded object stream, bounded to one entry per document. / 문서마다 하나만 보존하는 마지막 객체 스트림. */
    private PdfObjectStream recentObjectStream;

    /** Reads the header and cross-reference table. The caller has transferred ownership of the input. / 헤더와 교차 참조 표를 읽는다. 호출자는 입력의 소유권을 넘긴다.
     * @param input file or memory input / 파일 또는 메모리 입력
     * @param password optional document password / 선택 문서 암호
     * @throws IOException on a malformed file, a processing limit or an input error / 파일 형식·처리 한도·입력 오류 시
     */
    private PdfFile(PdfInput input, char[] password) throws IOException {
        this.input = input;
        this.version = readVersion(input);
        this.xref = readCrossReferences(input);
        PdfObject encrypt = xref.trailer("Encrypt");
        this.encryptionReference = encrypt != null && encrypt.type == PdfObject.Type.REFERENCE ? encrypt.reference() : null;
        // 암호화 사전은 평문으로 읽어 처리기를 만들며, 그 뒤에 일반 객체를 복호화한다.
        this.security = PdfCatalog.missing(encrypt) ? null : PdfSecurity.open(resolve(encrypt), xref.trailer("ID"), password);
    }

    /** Opens a random-access PDF file. / PDF 파일을 임의 접근으로 연다.
     * @param source PDF file / PDF 파일
     * @return loaded file structure / 불러온 파일 구조
     * @throws IOException if opening or parsing fails / 파일을 열거나 해석하지 못했을 때
     */
    static PdfFile open(File source) throws IOException {
        return open(source, null);
    }

    /** Opens a file and authenticates it with an optional password. / 파일을 열고 선택 암호로 확인한다.
     * @param source PDF file / PDF 파일
     * @param password optional user or owner password / 선택 사용자 또는 소유자 암호
     * @return loaded file / 불러온 파일
     * @throws IOException on parsing, authentication or disk failure / 해석·암호 확인·디스크 오류 시
     */
    static PdfFile open(File source, char[] password) throws IOException {
        return open(PdfInput.open(source), password);
    }

    /** Opens a PDF from caller-owned bytes that stay unchanged while the file is open. / 파일을 사용하는 동안 변경하지 않는 호출자의 PDF 바이트를 연다.
     * @param source complete PDF bytes / 전체 PDF 바이트
     * @return loaded file structure / 불러온 파일 구조
     * @throws IOException if parsing fails / 해석에 실패했을 때
     */
    static PdfFile open(byte[] source) throws IOException {
        return open(source, null);
    }

    /** Opens caller-owned, unchanged PDF bytes with an optional password. / 호출자가 변경하지 않는 PDF 바이트를 선택 암호와 함께 연다.
     * @param source complete PDF bytes / 전체 PDF 바이트
     * @param password optional user or owner password / 선택 사용자 또는 소유자 암호
     * @return loaded file structure / 불러온 파일 구조
     * @throws IOException if parsing or authentication fails / 해석 또는 암호 확인 실패 시
     */
    static PdfFile open(byte[] source, char[] password) throws IOException {
        return open(new PdfInput(source), password);
    }

    /** Opens the owned input, closing it if reading the file structure fails. / 소유권을 넘겨받은 입력을 열고 파일 구조를 읽지 못하면 닫는다.
     * @param input owned input / 소유한 입력
     * @param password optional document password / 선택 문서 암호
     * @return loaded file structure / 불러온 파일 구조
     * @throws IOException if parsing or cleanup fails / 해석 또는 정리에 실패했을 때
     */
    private static PdfFile open(PdfInput input, char[] password) throws IOException {
        boolean opened = false;
        try {
            PdfFile result = new PdfFile(input, password);
            opened = true;
            return result;
        } finally {
            if (!opened) {
                input.close();
            }
        }
    }

    /** Reads the file version from the bounded header area. / 제한한 헤더 구간에서 파일 판본을 읽는다.
     * @param input PDF input / PDF 입력
     * @return header version / 헤더의 판본
     * @throws IOException if the header or input is invalid / 헤더 또는 입력 오류 시
     */
    private static String readVersion(PdfInput input) throws IOException {
        byte[] bytes = input.bytes(0, (int) Math.min(HEADER_BYTES + 8L, input.length()));
        Matcher header = HEADER.matcher(new String(bytes, BYTE_CHARSET));
        if (!header.find() || header.start() >= HEADER_BYTES) {
            throw PdfLexer.error("Missing PDF header", 0);
        }
        return header.group(1);
    }

    /** Finds the xref section named by the last complete footer. / 마지막으로 완결된 파일 끝 표식이 가리키는 교차 참조 구역을 찾는다.
     * @param input PDF input / PDF 입력
     * @return newest xref offset / 최신 교차 참조 구역 오프셋
     * @throws IOException if the footer cannot be read / 파일 끝 표식을 읽지 못했을 때
     */
    static long startXref(PdfInput input) throws IOException {
        long start = Math.max(0, input.length() - TAIL_BYTES);
        byte[] bytes = input.bytes(start, (int) (input.length() - start));
        Matcher footer = FOOTER.matcher(new String(bytes, BYTE_CHARSET));
        String lastOffset = null;
        long lastPosition = start;
        // 증분 갱신은 기존 표식을 그대로 두므로 끝에 가장 가까운 완결 표식을 사용한다.
        while (footer.find()) {
            lastOffset = footer.group(1);
            lastPosition = start + footer.start(1);
        }
        if (lastOffset == null) {
            throw PdfLexer.error("Missing PDF startxref and EOF sequence", start);
        }
        try {
            long offset = Long.parseLong(lastOffset);
            if (offset > 0 && offset < lastPosition) {
                return offset;
            }
        } catch (NumberFormatException e) {
            throw PdfLexer.error("Invalid PDF startxref offset", lastPosition);
        }
        throw PdfLexer.error("Invalid PDF startxref offset", lastPosition);
    }

    /** Loads the normal cross-references first and scans only on repairable damage. / 정상 교차 참조를 먼저 읽고 복구할 수 있는 손상에서만 검색한다.
     * @param input PDF input / PDF 입력
     * @return normal or recovered index / 정상 또는 복구한 인덱스
     * @throws IOException if indexing fails or exceeds its budget / 인덱스 실패 또는 한도 초과 시
     */
    private static PdfXref readCrossReferences(PdfInput input) throws IOException {
        try {
            return PdfXref.load(input, startXref(input));
        } catch (PdfException failure) {
            if (!failure.allowsIndexRecovery()) {
                throw failure;
            }
            PdfXref recovered = PdfRecovery.scan(input);
            if (recovered == null) {
                throw failure;
            }
            return recovered;
        }
    }

    /** Gets the explicit header version of this file. / 파일 헤더에 지정한 판본을 얻는다.
     * @return initial header version / 헤더의 초기 판본
     */
    String version() {
        return version;
    }

    /** Gets the newest trailer value for a document-level key. / 문서 수준 키에 해당하는 최신 트레일러 값을 얻는다.
     * @param key trailer key / 트레일러 키
     * @return object or null if missing / 객체 또는 키가 없으면 null
     */
    PdfObject trailer(String key) {
        return xref.trailer(key);
    }

    /** Reads an indirect object, including a stream range when present. / 간접 객체를 읽고 스트림이 있으면 구간을 찾는다.
     * @param reference requested object number and generation / 요청한 객체 번호와 세대 번호
     * @return indirect object or null if its reference is undefined / 간접 객체 또는 참조 대상이 정의되지 않았으면 null
     * @throws IOException when indexing or parsing fails / 인덱스 또는 객체 해석 오류 시
     */
    Indirect object(PdfObject.Reference reference) throws IOException {
        return object(reference, new HashSet<Integer>());
    }

    /** Resolves a reference chain to a direct value. / 간접 참조 연쇄를 따라가 직접 값을 찾는다.
     * @param value direct value or reference / 직접 값 또는 간접 참조
     * @return direct value, or PDF null for an undefined reference / 직접 값 또는 참조가 정의되지 않았으면 PDF 널
     * @throws IOException when a reference cycle, limit or input error is encountered / 참조 순환·한도·입력 오류 시
     */
    PdfObject resolve(PdfObject value) throws IOException {
        return resolve(value, new HashSet<Integer>());
    }

    /** Copies exactly the encoded bytes of an indirect stream. / 간접 스트림의 인코딩 바이트를 지정한 구간 그대로 복사한다.
     * @param object parsed indirect stream / 해석한 간접 스트림 객체
     * @return encoded stream bytes / 인코딩된 스트림 바이트
     * @throws IOException if the stream is absent or can no longer be read / 스트림이 없거나 더 이상 읽을 수 없을 때
     */
    byte[] encodedStream(Indirect object) throws IOException {
        if (object.streamOffset < 0) {
            throw new PdfException(PdfException.Kind.INVALID_FORMAT, "PDF object has no stream");
        }
        return input.bytes(object.streamOffset, object.streamLength);
    }

    /** Reads a stream through its declared byte filters. / 선언된 바이트 필터를 적용해 스트림을 읽는다.
     * @param object parsed indirect stream / 해석한 간접 스트림 객체
     * @param maximumBytes maximum decoded bytes / 디코딩한 바이트 수의 상한
     * @return decoded stream bytes / 디코딩한 스트림 바이트
     * @throws IOException on malformed stream data, a limit or an input failure / 스트림 형식·한도·입력 오류 시
     */
    byte[] decodedStream(Indirect object, int maximumBytes) throws IOException {
        return decodedStream(object, maximumBytes, Collections.<Integer>emptySet());
    }

    /** Reads an image through its filters using its validated sample layout. / 검증한 샘플 배치를 사용해 이미지 필터를 적용한다.
     * @param object parsed indirect image stream / 해석한 간접 이미지 스트림
     * @param image validated layout and output size / 검증한 배치와 출력 크기
     * @param content optional shared page budget / 선택 공유 쪽 한도
     * @return decoded stream bytes / 디코딩한 스트림 바이트
     * @throws IOException on invalid image data or input failure / 이미지 데이터 또는 입력 오류 시
     */
    byte[] decodedImage(Indirect object, PdfImage image, PdfContent content) throws IOException {
        return decodeStream(object, image.dataLength, Collections.<Integer>emptySet(), image, content);
    }

    /** Opens a native JPEG 2000 image XObject after preceding stream filters. / 선행 스트림 필터를 적용하고 원래 JPEG 2000 이미지 XObject를 연다.
     * @param object parsed indirect image stream / 해석한 간접 이미지 스트림
     * @return JPEG 2000 container or null if the image uses other filters / JPEG 2000 컨테이너 또는 다른 필터의 이미지이면 null
     * @throws IOException if the filter order, container bytes or stream are invalid / 필터 순서·컨테이너 바이트 또는 스트림이 올바르지 않을 때
     */
    PdfJpxContainer jpxImage(Indirect object) throws IOException {
        return jpxImage(object, null);
    }

    /** Opens a JPEG 2000 payload with a shared page read budget. / 공용 쪽 읽기 한도로 JPEG 2000 본문을 연다.
     * @param object parsed indirect image stream / 해석한 간접 이미지 스트림
     * @param content optional page work budget / 선택 쪽 작업 한도
     * @return JPEG 2000 container or null for other images / JPEG 2000 컨테이너 또는 다른 이미지이면 null
     * @throws IOException for invalid filters, stream data or budget exhaustion / 필터·스트림 데이터 오류 또는 한도 초과 시
     */
    PdfJpxContainer jpxImage(Indirect object, PdfContent content) throws IOException {
        PdfObject filter = resolve(object.value.entries().get("Filter"));
        if (!PdfFilters.hasJpx(filter)) {
            return null;
        }
        if (object.streamLength > PdfFilters.outputLimit()) {
            throw PdfLexer.limit("Encoded PDF JPEG 2000 image exceeds its byte limit", object.streamOffset);
        }
        if (content != null) {
            content.chargeImage(object.streamLength, object.streamOffset);
        }
        PdfObject parameters = resolve(object.value.entries().get("DecodeParms"));
        PdfSecurity handler = requiresDecryption(object) ? security : null;
        return PdfJpxContainer.read(PdfFilters.jpxPayload(encodedStream(object), filter, parameters, handler, object.reference,
                object.typeName()));
    }

    /** Reads a filtered stream while protecting indirect filter metadata from reference cycles. / 간접 필터 메타데이터의 순환을 검사하며 스트림을 읽는다.
     * @param object parsed indirect stream / 해석한 간접 스트림 객체
     * @param maximumBytes maximum decoded bytes / 디코딩 바이트 수의 상한
     * @param visited current reference chain / 현재 참조 연쇄
     * @return decoded stream bytes / 디코딩한 스트림 바이트
     * @throws IOException on malformed metadata, filter data or input / 잘못된 메타데이터·필터 데이터·입력 오류 시
     */
    private byte[] decodedStream(Indirect object, int maximumBytes, Set<Integer> visited) throws IOException {
        return decodeStream(object, maximumBytes, visited, null, null);
    }

    /** Resolves stream filter metadata, including the optional image codec context. / 선택 이미지 코덱 정보를 포함해 스트림 필터 메타데이터를 해석한다.
     * @param object parsed indirect stream / 해석한 간접 스트림
     * @param maximumBytes maximum decoded bytes / 디코딩 바이트 수 상한
     * @param visited current reference chain / 현재 참조 연쇄
     * @param image optional image layout / 선택 이미지 배치
     * @param content optional shared page budget / 선택 공유 쪽 한도
     * @return decoded stream bytes / 디코딩한 스트림 바이트
     * @throws IOException on malformed metadata, filter data or input / 메타데이터·필터 데이터·입력 오류 시
     */
    private byte[] decodeStream(Indirect object, int maximumBytes, Set<Integer> visited, PdfImage image, PdfContent content)
            throws IOException {
        if (object.streamOffset < 0) {
            throw new PdfException(PdfException.Kind.INVALID_FORMAT, "PDF object has no stream");
        }
        PdfObject filter = resolve(object.value.entries().get("Filter"), new HashSet<Integer>(visited));
        PdfObject parameters = resolve(object.value.entries().get("DecodeParms"), new HashSet<Integer>(visited));
        PdfSecurity handler = requiresDecryption(object) ? security : null;
        byte[] globals = null;
        PdfJbig2Work work = null;
        if (image != null && PdfFilters.hasJbig2(filter)) {
            if (object.streamLength > PdfFilters.outputLimit()) {
                throw PdfLexer.limit("Encoded PDF JBIG2 image exceeds its byte limit", object.streamOffset);
            }
            parameters = resolvedFilterOptions(parameters, visited, object.streamOffset);
            globals = jbig2Globals(object, PdfFilters.terminalOptions(filter, parameters), content);
            work = new PdfJbig2Work(content, object.streamOffset);
        }
        return PdfFilters.decodeImage(encodedStream(object), filter, parameters, maximumBytes, handler, object.reference,
                object.typeName(), image, globals, work);
    }

    /** Resolves the per-stage dictionary references that can wrap a JBIG2 global stream reference. / JBIG2 전역 스트림 참조를 감싼 단계별 사전 참조를 해석한다.
     * @param options root DecodeParms value / 루트 DecodeParms 값
     * @param visited current reference chain / 현재 참조 연쇄
     * @param offset PDF image position for diagnostics / 진단에 사용할 PDF 이미지 위치
     * @return options with array children resolved one level / 배열 하위 항목을 한 수준 해석한 옵션
     * @throws IOException on reference errors or filter count limit / 참조 오류 또는 필터 수 한도 초과 시
     */
    private PdfObject resolvedFilterOptions(PdfObject options, Set<Integer> visited, long offset) throws IOException {
        if (options == null || options.type != PdfObject.Type.ARRAY) {
            return options;
        }
        List<PdfObject> children = options.items();
        if (children.size() > PdfFilters.MAX_FILTERS) {
            throw PdfLexer.limit("Too many PDF stream filter options", offset);
        }
        List<PdfObject> resolved = new ArrayList<PdfObject>(children.size());
        // 각 단계의 사전만 해석하고 사전 안의 스트림 참조는 그대로 둔다.
        for (PdfObject child : children) {
            resolved.add(resolve(child, new HashSet<Integer>(visited)));
        }
        return PdfObject.array(resolved);
    }

    /** Reads the JBIG2 global segments using the global stream's own filters and security key. / 전역 스트림 고유의 필터와 보안 키로 JBIG2 전역 세그먼트를 읽는다.
     * @param image image stream containing the JBIG2Decode filter / JBIG2Decode 필터를 포함한 이미지 스트림
     * @param options terminal filter options / 마지막 필터 옵션
     * @param content optional page work budget / 선택 쪽 작업 한도
     * @return unwrapped global segments or null if absent / 포장을 푼 전역 세그먼트 또는 생략했으면 null
     * @throws IOException on malformed references, invalid filters or resource limits / 참조 오류·필터 오류 또는 자원 한도 초과 시
     */
    private byte[] jbig2Globals(Indirect image, PdfObject options, PdfContent content) throws IOException {
        if (PdfCatalog.missing(options)) {
            return null;
        }
        if (options.type != PdfObject.Type.DICTIONARY) {
            throw PdfLexer.error("PDF JBIG2Decode parameters must be a dictionary", image.streamOffset);
        }
        PdfObject entry = options.entries().get("JBIG2Globals");
        if (PdfCatalog.missing(entry)) {
            return null;
        }
        if (entry.type != PdfObject.Type.REFERENCE || entry.reference().number == image.reference.number) {
            throw PdfLexer.error("Invalid PDF JBIG2Globals stream reference", image.streamOffset);
        }
        Indirect globals = object(entry.reference());
        if (globals == null || globals.streamOffset < 0) {
            throw PdfLexer.error("PDF JBIG2Globals must refer to a stream", image.streamOffset);
        }
        int limit = PdfFilters.outputLimit();
        if (globals.streamLength > limit) {
            throw PdfLexer.limit("Encoded PDF JBIG2Globals exceeds its byte limit", globals.streamOffset);
        }
        if (content != null) {
            content.chargeImage(globals.streamLength, globals.streamOffset);
        }
        return decodedStream(globals, limit);
    }

    /** Reads an indirect object with the current reference chain. / 현재 참조 연쇄를 이어 간접 객체를 읽는다.
     * @param reference object number and generation / 객체 번호와 세대 번호
     * @param visited all object numbers on the chain / 연쇄에 이미 들어간 객체 번호
     * @return indirect object or null if undefined / 간접 객체 또는 정의되지 않았으면 null
     * @throws IOException on indexing, syntax, limits or input failure / 인덱스·형식·한도·입력 오류 시
     */
    private Indirect object(PdfObject.Reference reference, Set<Integer> visited) throws IOException {
        PdfXref.Entry entry = xref.get(reference);
        if (entry == null) {
            return null;
        }
        if (visited.size() >= MAX_REFERENCE_CHAIN) {
            throw PdfLexer.limit("PDF reference chain limit exceeded", entry.offset);
        }
        if (!visited.add(Integer.valueOf(reference.number))) {
            throw PdfLexer.error("Cyclic indirect PDF reference", entry.offset);
        }
        if (entry.streamIndex >= 0) {
            PdfObjectStream stream = objectStream((int) entry.offset, visited);
            // ObjStm의 바이트를 이미 복호화했으므로 그 안의 문자열은 다시 복호화하지 않는다.
            return new Indirect(stream.object(entry.streamIndex, reference.number), -1, 0, reference);
        }
        Indirect original = readIndirect(input, entry.offset, reference, this, visited);
        if (!requiresDecryption(original)) {
            return original;
        }
        return new Indirect(security.decryptStrings(original.value, reference), original.streamOffset, original.streamLength, reference);
    }

    /** Applies standard-security exclusions to a parsed indirect object. / 해석한 간접 객체에 표준 보안 처리의 평문 예외를 적용한다.
     * @param object parsed indirect object / 해석한 간접 객체
     * @return true when its strings or stream are encrypted / 문자열 또는 스트림이 암호화되었으면 true
     */
    private boolean requiresDecryption(Indirect object) {
        if (security == null || object.reference == null) {
            return false;
        }
        if (encryptionReference != null && object.reference.number == encryptionReference.number
                && object.reference.generation == encryptionReference.generation) {
            return false;
        }
        return !"XRef".equals(object.typeName());
    }

    /** Decodes the current containing object stream or reuses its immutable bytes. / 객체를 담은 현재 스트림을 풀거나 보관된 불변 바이트를 재사용한다.
     * @param number containing object stream number / 객체를 담은 스트림의 객체 번호
     * @param visited current reference chain / 현재 참조 연쇄
     * @return indexed object stream / 위치를 해석한 객체 스트림
     * @throws IOException on invalid indexing, stream data or input failure / 인덱스·스트림·입력 오류 시
     */
    private synchronized PdfObjectStream objectStream(int number, Set<Integer> visited) throws IOException {
        if (recentObjectStream != null && recentObjectStream.number == number) {
            return recentObjectStream;
        }
        PdfObject.Reference reference = xref.container(number);
        if (reference == null) {
            throw new PdfException(PdfException.Kind.INVALID_FORMAT, "Missing PDF object stream " + number);
        }
        Indirect stream = object(reference, visited);
        if (stream.streamOffset < 0) {
            throw PdfLexer.error("Expected PDF object stream", xref.get(reference).offset);
        }
        byte[] bytes = decodedStream(stream, PdfFilters.outputLimit(), visited);
        recentObjectStream = PdfObjectStream.read(number, stream.value, bytes);
        return recentObjectStream;
    }

    /** Reads a cross-reference stream before any indirect objects can be resolved. / 간접 객체를 확인할 수 있기 전에 교차 참조 스트림을 읽는다.
     * @param input PDF byte input / PDF 바이트 입력
     * @param offset indirect stream offset / 간접 스트림 오프셋
     * @return direct cross-reference stream descriptor / 직접 교차 참조 스트림 정보
     * @throws IOException on an invalid stream or input failure / 스트림 형식 또는 입력 오류 시
     */
    static Indirect readXrefStream(PdfInput input, long offset) throws IOException {
        Indirect stream = readIndirect(input, offset, null, null, null);
        if (stream.streamOffset < 0) {
            throw PdfLexer.error("Expected PDF cross-reference stream", offset);
        }
        return stream;
    }

    /** Reads one indirect object at its absolute byte offset. / 절대 바이트 오프셋에서 간접 객체 하나를 읽는다.
     * @param input byte source / 바이트 입력
     * @param offset object header offset / 객체 헤더 오프셋
     * @param expected expected object reference, or null for a bootstrap stream / 기대한 참조 또는 초기화 스트림이면 null
     * @param file document for indirect lengths, or null for direct-only values / 간접 길이를 해석할 문서 또는 직접 값만 허용하면 null
     * @param visited current reference chain, if any / 현재 참조 연쇄
     * @return indirect object and optional encoded stream range / 간접 객체와 선택적인 인코딩 스트림 구간
     * @throws IOException on malformed syntax, limits or input failure / 형식·한도·입력 오류 시
     */
    private static Indirect readIndirect(PdfInput input, long offset, PdfObject.Reference expected,
            PdfFile file, Set<Integer> visited) throws IOException {
        PdfLexer lexer = new PdfLexer(input, offset, input.length());
        PdfObject.Reference reference = readHeader(lexer);
        if (expected != null && (reference.number != expected.number || reference.generation != expected.generation)) {
            throw PdfLexer.error("Cross-reference does not match PDF object header", offset);
        }
        PdfObject value = new PdfObjectReader(lexer).read();
        PdfLexer.Token delimiter = lexer.next();
        if (PdfXref.isWord(delimiter, "endobj")) {
            return new Indirect(value, -1, 0, reference);
        }
        if (value.type != PdfObject.Type.DICTIONARY || !PdfXref.isWord(delimiter, "stream")) {
            throw PdfLexer.error("Expected PDF endobj or a dictionary stream", delimiter.offset);
        }
        PdfObject length = value.entries().get("Length");
        if (file != null) {
            length = file.resolve(length, visited);
        }
        return readStream(value, length, lexer, input.length(), reference);
    }

    /** Reads and validates the three tokens of an indirect object header. / 간접 객체 헤더의 토큰 세 개를 읽고 검증한다.
     * @param lexer positioned at the object header / 간접 객체 헤더에 맞춘 렉서
     * @return object number and generation / 객체 번호와 세대 번호
     * @throws IOException on malformed or missing header / 헤더 형식 오류 또는 누락 시
     */
    static PdfObject.Reference readHeader(PdfLexer lexer) throws IOException {
        PdfLexer.Token header = lexer.next();
        int number = PdfObjectReader.unsigned(header, PdfObjectReader.MAX_OBJECT_NUMBER, "object number");
        int generation = PdfObjectReader.unsigned(lexer.next(), PdfObjectReader.MAX_GENERATION, "generation number");
        if (number == 0 || !PdfXref.isWord(lexer.next(), "obj")) {
            throw PdfLexer.error("Invalid PDF indirect object header", header.offset);
        }
        return new PdfObject.Reference(number, generation);
    }

    /** Bounds an encoded stream by its declared length and checks its closing markers. / 스트림의 선언 길이로 바이트 구간을 제한하고 종료 표식을 확인한다.
     * @param value stream dictionary / 스트림 사전
     * @param length resolved length value / 해석한 길이 값
     * @param lexer positioned after the stream keyword / stream 키워드 뒤의 렉서
     * @param fileLength full source size / 전체 입력 크기
     * @param reference object identity or null during repair / 객체 식별자 또는 복구 중이면 null
     * @return indirect stream descriptor / 간접 스트림 정보
     * @throws IOException on missing length, invalid delimiters or input failure / 길이 누락·구분자·입력 오류 시
     */
    static Indirect readStream(PdfObject value, PdfObject length, PdfLexer lexer, long fileLength, PdfObject.Reference reference)
            throws IOException {
        int eol = lexer.read();
        if (eol == '\r' && lexer.peek() == '\n') {
            lexer.read();
        } else if (eol != '\n') {
            throw PdfLexer.error("Expected LF or CRLF after PDF stream keyword", lexer.position());
        }
        long start = lexer.position();
        if (length == null || length.type != PdfObject.Type.INTEGER || length.integerValue() < 0) {
            throw PdfLexer.error("Invalid PDF stream Length", start);
        }
        long size = length.integerValue();
        if (size > MAX_STREAM_BYTES) {
            throw PdfLexer.limit("PDF encoded stream exceeds 32 MiB", start);
        }
        if (size > fileLength - start) {
            throw PdfLexer.error("Truncated PDF stream", start);
        }
        lexer.seek(start + size);
        // 끝 표식 직전의 줄바꿈은 Length에 포함되거나 구간 바로 뒤에 올 수 있다.
        if (lexer.peek() == '\r') {
            lexer.read();
        }
        if (lexer.peek() == '\n') {
            lexer.read();
        }
        long marker = lexer.position();
        PdfLexer.Token end = lexer.next();
        if (end.offset != marker || !PdfXref.isWord(end, "endstream") || !PdfXref.isWord(lexer.next(), "endobj")) {
            throw PdfLexer.error("Expected PDF endstream and endobj after stream data", marker);
        }
        return new Indirect(value, start, (int) size, reference);
    }

    /** Resolves one chain, keeping all earlier targets for cycle detection. / 참조 연쇄를 따라가며 앞선 대상을 순환 검사에 사용한다.
     * @param value direct value or reference / 직접 값 또는 참조
     * @param visited visited object numbers / 이미 방문한 객체 번호
     * @return resolved value or PDF null for an undefined reference / 해석한 값 또는 미정의 참조이면 PDF 널
     * @throws IOException on invalid references or input failure / 참조·입력 오류 시
     */
    private PdfObject resolve(PdfObject value, Set<Integer> visited) throws IOException {
        // 저장된 값이 참조이면 직접 값이 나올 때까지 주소를 따라간다.
        while (value != null && value.type == PdfObject.Type.REFERENCE) {
            Indirect target = object(value.reference(), visited);
            value = target == null ? PdfObject.NULL : target.value;
        }
        return value;
    }

    /** Releases the underlying PDF input. / 내부 PDF 입력을 해제한다.
     * @throws IOException on close failure / 닫기 실패 시
     */
    public synchronized void close() throws IOException {
        recentObjectStream = null;
        if (security != null) {
            security.close();
        }
        input.close();
    }
}
