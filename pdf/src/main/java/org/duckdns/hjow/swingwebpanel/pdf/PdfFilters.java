package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/** Applies PDF stream filters with bounded intermediate data. / 중간 데이터 한도를 적용해 PDF 스트림 필터를 처리한다. */
final class PdfFilters {

    /** A source byte range with the first unused offset reported by its decoder. / 디코더가 사용하지 않은 첫 위치를 기록하는 원본 바이트 구간. */
    static final class Source {
        /** Content or stream bytes containing the encoded data. / 인코딩 데이터를 포함하는 콘텐츠 또는 스트림 바이트. */
        final byte[] data;
        /** First byte of the encoded data. / 인코딩 데이터의 첫 바이트. */
        final int start;
        /** End of available input, exclusive. / 읽을 수 있는 입력에서 끝 다음 위치. */
        final int end;
        /** First byte left unused by a successful filter. / 필터가 성공적으로 처리한 뒤 사용하지 않은 첫 바이트. */
        int consumed;

        /** Starts a filter over a range without copying subsequent content. / 이후 콘텐츠를 복사하지 않고 지정 구간에서 필터를 시작한다.
         * @param data complete source bytes / 전체 원본 바이트
         * @param start first encoded byte / 첫 인코딩 바이트 위치
         * @param end first byte beyond available encoded input / 읽을 수 있는 인코딩 입력의 끝 다음 위치
         */
        Source(byte[] data, int start, int end) {
            this.data = data;
            this.start = start;
            this.end = end;
            consumed = start;
        }
    }

    /** Absolute decoded size limit per filter stage. / 필터 단계별 최대 디코딩 한도. */
    private static final int MAX_DECODED = 32 * 1024 * 1024;
    /** Maximum number of filters applied to a stream. / 한 스트림에 적용할 수 있는 최대 필터 수. */
    static final int MAX_FILTERS = 16;
    /** Image-only JPEG 2000 filter with a native sample layout. / 원래 샘플 배치를 사용하는 이미지 전용 JPEG 2000 필터. */
    private static final String JPX = "JPXDecode";
    /** Image XObject filter for JBIG2 monochrome data. / JBIG2 단색 데이터의 이미지 XObject 필터. */
    private static final String JBIG2 = "JBIG2Decode";

    /** Prevents construction of this filter utility. / 필터 도우미 클래스의 인스턴스를 만들 수 없게 한다. */
    private PdfFilters() {
    }

    /** Gets a stream output budget appropriate to the available Java heap. / 사용 가능한 Java 힙에 맞는 스트림 출력 한도를 반환한다.
     * @return maximum bytes in a decoded stream / 디코딩된 스트림의 최대 바이트 수
     */
    static int outputLimit() {
        return (int) Math.min(MAX_DECODED, Runtime.getRuntime().maxMemory() / 8);
    }

    /** Applies the filters specified in a stream dictionary, in declaration order. / 스트림 사전에 기록된 필터를 나열된 순서대로 적용한다.
     * @param encoded raw stream bytes / 스트림의 원시 바이트
     * @param filters resolved Filter value or null / 해석한 Filter 값 또는 null
     * @param parameters resolved DecodeParms value or null / 해석한 DecodeParms 값 또는 null
     * @param maximumBytes caller's maximum final output size / 호출자가 정한 최종 출력 크기 상한
     * @return decoded bytes / 디코딩된 바이트
     * @throws IOException if the filter sequence, data or output size is invalid / 필터 배열·데이터·출력 크기 오류 시
     */
    static byte[] decode(byte[] encoded, PdfObject filters, PdfObject parameters, int maximumBytes) throws IOException {
        return decode(encoded, filters, parameters, maximumBytes, null, null, null);
    }

    /** Decodes a stream with default or explicitly selected document decryption. / 문서의 기본 또는 명시 암호 필터를 적용해 스트림을 해석한다.
     * @param encoded raw stream bytes / 원시 스트림 바이트
     * @param filters stream Filter value or null / 스트림 Filter 값 또는 null
     * @param parameters stream DecodeParms or null / 스트림 DecodeParms 또는 null
     * @param maximumBytes final output budget / 최종 출력 예산
     * @param security authenticated document handler or null / 암호 확인을 마친 문서 처리기 또는 null
     * @param reference stream object identity or null for plaintext data / 스트림 객체 식별자 또는 평문이면 null
     * @param type stream Type name or null / 스트림 Type 이름 또는 null
     * @return decoded bytes / 디코딩한 바이트
     * @throws IOException on malformed, unavailable or excessive filter data / 필터의 형식·미지원·한도 오류 시
     */
    static byte[] decode(byte[] encoded, PdfObject filters, PdfObject parameters, int maximumBytes, PdfSecurity security,
            PdfObject.Reference reference, String type) throws IOException {
        return decode(encoded, filters, parameters, maximumBytes, security, reference, type, null, null, null, false);
    }

    /** Filters a stream and supplies the image layout to its terminal codec when needed. / 스트림을 해제하고 필요한 경우 마지막 코덱에 이미지 배치를 제공한다.
     * @param encoded encoded stream bytes / 인코딩 스트림 바이트
     * @param filters resolved Filter value or null / 해석한 Filter 값 또는 null
     * @param parameters resolved DecodeParms value or null / 해석한 DecodeParms 값 또는 null
     * @param maximumBytes caller's maximum final output size / 호출자가 정한 최종 출력 크기 상한
     * @param security authenticated document handler or null / 암호를 확인한 문서 처리기 또는 null
     * @param reference stream object identity or null for plaintext input / 스트림 객체 식별자 또는 평문 입력이면 null
     * @param type stream Type name or null / 스트림 Type 이름 또는 null
     * @param image optional image layout / 선택 이미지 배치
     * @param globals filtered JBIG2 global segments or null / 필터를 해제한 JBIG2 전역 세그먼트 또는 null
     * @param work JBIG2 image and page work budget or null / JBIG2 이미지와 쪽의 작업 한도 또는 null
     * @return decoded stream bytes / 디코딩한 스트림 바이트
     * @throws IOException on malformed, unavailable or excessive filter data / 필터 형식·미지원·한도 오류 시
     */
    static byte[] decodeImage(byte[] encoded, PdfObject filters, PdfObject parameters, int maximumBytes, PdfSecurity security,
            PdfObject.Reference reference, String type, PdfImage image, byte[] globals, PdfJbig2Work work) throws IOException {
        return decode(encoded, filters, parameters, maximumBytes, security, reference, type, image, globals, work, false);
    }

    /** Gets the JPEG 2000 payload after the ordinary stream and crypt filters. / 일반 스트림 필터와 암호 필터를 적용한 뒤 JPEG 2000 본문을 얻는다.
     * @param encoded encoded image stream bytes / 인코딩한 이미지 스트림 바이트
     * @param filters resolved Filter declaration ending in JPXDecode / JPXDecode로 끝나는 해석한 Filter 선언
     * @param parameters resolved filter arguments / 해석한 필터 인수
     * @param security authenticated security handler or null / 검증된 보안 처리기 또는 null
     * @param reference indirect image identity / 간접 이미지 식별자
     * @param type resolved stream Type name / 해석한 스트림 Type 이름
     * @return JPEG 2000 bytes after all preceding filters / 앞선 필터 처리 뒤 JPEG 2000 바이트
     * @throws IOException when filtering or decryption fails / 필터 또는 복호화가 실패할 때
     */
    static byte[] jpxPayload(byte[] encoded, PdfObject filters, PdfObject parameters, PdfSecurity security,
            PdfObject.Reference reference, String type) throws IOException {
        if (!hasJpx(filters)) {
            throw invalid("PDF image is missing its JPXDecode filter");
        }
        return decode(encoded, filters, parameters, outputLimit(), security, reference, type, null, null, null, true);
    }

    /** Checks for the terminal JPEG 2000 filter in an XObject stream. / XObject 스트림의 마지막 JPEG 2000 필터를 확인한다.
     * @param value image Filter entry or null / 이미지 Filter 항목 또는 null
     * @return whether this image uses a terminal JPXDecode filter / 이미지가 마지막에 JPXDecode를 사용하는지 여부
     * @throws PdfException when JPXDecode occurs at a nonterminal position / JPXDecode가 끝 이외의 위치에 나올 때
     */
    static boolean hasJpx(PdfObject value) throws PdfException {
        return hasTerminalImageFilter(value, JPX);
    }

    /** Checks for terminal JBIG2 in an XObject image filter declaration. / XObject 이미지 필터 선언에 마지막 JBIG2가 있는지 확인한다.
     * @param value image Filter entry or null / 이미지 Filter 항목 또는 null
     * @return whether JBIG2 is present at the end of the sequence / 순서의 맨 끝에 JBIG2가 있는지 여부
     * @throws PdfException on invalid filter ordering / 필터 순서 오류 시
     */
    static boolean hasJbig2(PdfObject value) throws PdfException {
        return hasTerminalImageFilter(value, JBIG2);
    }

    /** Finds the placement of a codec that produces a raster. / 래스터를 생성하는 코덱의 배치를 검사한다.
     * @param value image Filter entry or null / 이미지 Filter 항목 또는 null
     * @param codec filter name to find / 찾을 필터 이름
     * @return whether the named image filter occurs last / 지정한 이미지 필터가 마지막에 있는지 여부
     * @throws PdfException if the codec appears before a later filter / 해당 코덱 뒤에 다른 필터가 나올 때
     */
    private static boolean hasTerminalImageFilter(PdfObject value, String codec) throws PdfException {
        if (PdfCatalog.missing(value)) {
            return false;
        }
        List<PdfObject> names = filterNames(value);
        // 샘플 배치를 사용하는 코덱 뒤에는 바이트 필터가 올 수 없다.
        for (int i = 0; i < names.size(); i++) {
            PdfObject filter = names.get(i);
            if (filter.type == PdfObject.Type.NAME && codec.equals(filter.name())) {
                if (i != names.size() - 1) {
                    throw invalid("PDF " + codec + " must be the last image filter");
                }
                return true;
            }
        }
        return false;
    }

    /** Gets the parameter entry paired with the last filter of a nonempty sequence. / 비어 있지 않은 순서에서 마지막 필터와 대응하는 매개변수를 얻는다.
     * @param filters resolved filter names / 해석한 필터 이름
     * @param parameters resolved filter options / 해석한 필터 옵션
     * @return parameter object of the last stage / 마지막 단계의 매개변수 객체
     * @throws PdfException on invalid options or filter names / 옵션 또는 필터 이름 오류 시
     */
    static PdfObject terminalOptions(PdfObject filters, PdfObject parameters) throws PdfException {
        int count = filterNames(filters).size();
        return filterOptions(parameters, count).get(count - 1);
    }

    /** Applies the validated stream stages and optionally returns native JPEG 2000 payloads. / 검증한 스트림 단계를 적용하고 필요하면 원래 JPEG 2000 본문을 반환한다.
     * @param encoded raw input bytes / 원시 입력 바이트
     * @param filters resolved filter names / 해석한 필터 이름
     * @param parameters resolved filter options / 해석한 필터 옵션
     * @param maximumBytes maximum result bytes / 최대 결과 바이트 수
     * @param security active security handler or null / 적용할 보안 처리기 또는 null
     * @param reference stream identity or null for plaintext / 스트림 객체 식별자 또는 평문이면 null
     * @param type stream Type name or null / 스트림 Type 이름 또는 null
     * @param image optional packed image layout / 선택 압축 이미지 배치
     * @param globals filtered JBIG2 global segments or null / 필터를 해제한 JBIG2 전역 세그먼트 또는 null
     * @param work JBIG2 image and page work budget or null / JBIG2 이미지와 쪽의 작업 한도 또는 null
     * @param retainJpx whether to deliver the native JPEG 2000 payload / 원래 JPEG 2000 본문을 반환하는지 여부
     * @return decoded stream bytes or a JPEG 2000 payload / 해석한 스트림 바이트 또는 JPEG 2000 본문
     * @throws IOException on filter or stream errors / 필터 또는 스트림 오류 시
     */
    private static byte[] decode(byte[] encoded, PdfObject filters, PdfObject parameters, int maximumBytes, PdfSecurity security,
            PdfObject.Reference reference, String type, PdfImage image, byte[] globals, PdfJbig2Work work,
            boolean retainJpx) throws IOException {
        PdfInput.checkInterrupted();
        int budget = outputLimit();
        int limit = Math.min(maximumBytes, budget);
        if (limit < 0) {
            throw new IllegalArgumentException("Negative PDF filter output limit");
        }
        List<PdfObject> names = PdfCatalog.missing(filters) ? Collections.<PdfObject>emptyList() : filterNames(filters);
        if (names.size() > MAX_FILTERS) {
            throw new PdfException(PdfException.Kind.LIMIT_EXCEEDED, "Too many PDF stream filters");
        }
        byte[] current = encoded;
        boolean explicit = !names.isEmpty() && isCrypt(names.get(0));
        if (security != null && !explicit) {
            current = security.decryptStream(current, reference, type, false, null);
        }
        if (names.isEmpty()) {
            checkSize(current.length, limit);
            return current;
        }
        List<PdfObject> options = filterOptions(parameters, names.size());
        // 각 필터의 결과를 이어지는 필터의 입력으로 사용한다.
        for (int i = 0; i < names.size(); i++) {
            PdfInput.checkInterrupted();
            PdfObject filter = names.get(i);
            if (filter.type != PdfObject.Type.NAME) {
                throw invalid("PDF Filter array must contain names");
            }
            PdfObject option = options.get(i);
            if (option != null && option.type != PdfObject.Type.NULL && option.type != PdfObject.Type.DICTIONARY) {
                throw invalid("PDF DecodeParms entries must be dictionaries or null");
            }
            boolean last = i == names.size() - 1;
            int stageLimit = last ? limit : budget;
            if (isCrypt(filter)) {
                if (i != 0) {
                    throw invalid("PDF Crypt must be the first stream filter");
                }
                if (security != null) {
                    current = security.decryptStream(current, reference, type, true, option);
                } else if (!"Identity".equals(PdfCryptFilters.explicitName(option))) {
                    throw invalid("PDF Crypt filter has no document security handler");
                }
                checkSize(current.length, stageLimit);
            } else if (retainJpx && last && JPX.equals(filter.name())) {
                checkSize(current.length, stageLimit);
            } else if (image != null && last && JBIG2.equals(filter.name())) {
                checkSize(current.length, budget);
                checkSize(image.dataLength, stageLimit);
                if (image.components() != 1 || image.precision() != 1) {
                    throw invalid("PDF JBIG2Decode requires one single-bit image component");
                }
                current = PdfJbig2.decode(current, globals, image.width, image.height, work);
            } else {
                current = decodeOne(new Source(current, 0, current.length), filter.name(), option, stageLimit, last ? image : null);
            }
        }
        return current;
    }

    /** Filters a stream embedded in page content and records where its first filter ended. / 쪽 콘텐츠에 포함된 스트림을 해제하고 첫 필터가 끝난 위치를 기록한다.
     * @param initial byte range starting at encoded image data / 인코딩 이미지 데이터에서 시작하는 바이트 구간
     * @param filters nonempty filter declaration / 비어 있지 않은 필터 선언
     * @param parameters optional filter arguments / 선택 필터 인수
     * @param image layout and size limit of the image / 이미지 배치와 크기 상한
     * @param content common budget for the page / 공용 쪽 예산
     * @param offset source position of BI / BI의 원본 위치
     * @return decoded data / 디코딩한 데이터
     * @throws IOException on unreadable filters or exhausted limits / 필터 해석 실패 또는 처리 한도 초과 시
     */
    static byte[] decodeInline(Source initial, PdfObject filters, PdfObject parameters, PdfImage image, PdfContent content, long offset)
            throws IOException {
        List<PdfObject> names = filterNames(filters);
        if (names.isEmpty() || names.size() > MAX_FILTERS) {
            throw invalid("Invalid PDF inline image filter count");
        }
        List<PdfObject> options = filterOptions(parameters, names.size());
        int budget = outputLimit();
        Source source = initial;
        byte[] current = null;
        // 첫 필터만 콘텐츠를 직접 읽는다. 이후 필터는 이전 결과 배열의 범위 안에서 실행한다.
        for (int i = 0; i < names.size(); i++) {
            boolean last = i == names.size() - 1;
            current = decodeOne(source, names.get(i), options.get(i), last ? image.dataLength : budget, last ? image : null);
            content.chargeImage((source.consumed - source.start) + (last ? 0L : current.length), offset);
            source = new Source(current, 0, current.length);
        }
        return current;
    }

    /** Tests whether a filter entry selects Crypt. / 필터 항목이 Crypt를 선택하는지 확인한다.
     * @param value filter value / 필터 값
     * @return true for the Crypt name / Crypt 이름이면 true
     */
    private static boolean isCrypt(PdfObject value) {
        return value.type == PdfObject.Type.NAME && "Crypt".equals(value.name());
    }

    /** Normalizes a single name or array of names. / 단일 이름 또는 이름 배열을 목록으로 바꾼다.
     * @param value Filter object / Filter 객체
     * @return filter name values / 필터 이름 값의 목록
     * @throws PdfException if the filter declaration is invalid / 필터 선언이 잘못되었을 때
     */
    private static List<PdfObject> filterNames(PdfObject value) throws PdfException {
        if (value.type == PdfObject.Type.NAME) {
            return Collections.singletonList(value);
        }
        if (value.type == PdfObject.Type.ARRAY) {
            return value.items();
        }
        throw invalid("PDF Filter must be a name or an array");
    }

    /** Aligns DecodeParms with the filter sequence. / 필터 순서에 맞춰 DecodeParms를 배치한다.
     * @param value parameter value or null / 매개변수 값 또는 null
     * @param count number of filters / 필터 수
     * @return one parameter entry per filter / 필터마다 한 개의 매개변수 항목
     * @throws PdfException if the parameter structure is invalid / 매개변수 구조가 잘못되었을 때
     */
    private static List<PdfObject> filterOptions(PdfObject value, int count) throws PdfException {
        if (value == null || value.type == PdfObject.Type.NULL) {
            return Collections.nCopies(count, PdfObject.NULL);
        }
        if (count == 1 && value.type == PdfObject.Type.DICTIONARY) {
            return Collections.singletonList(value);
        }
        if (value.type == PdfObject.Type.ARRAY && value.items().size() == count) {
            return value.items();
        }
        throw invalid("PDF DecodeParms must match the Filter sequence");
    }

    /** Dispatches one filter, accepting inline image abbreviations. / 인라인 이미지 약어를 포함해 필터 하나를 선택한다.
     * @param source encoded range for this stage / 현재 단계의 인코딩된 구간
     * @param name full or abbreviated filter name / 필터 이름 또는 약어
     * @param parameters optional filter dictionary / 선택 필터 사전
     * @param limit output byte limit / 출력 바이트 한도
     * @param image optional image layout / 선택 이미지 배치
     * @return decoded bytes / 디코딩한 바이트
     * @throws IOException on an unsupported filter or invalid input / 미지원 필터 또는 잘못된 입력 시
     */
    private static byte[] decodeOne(Source source, PdfObject name, PdfObject parameters, int limit, PdfImage image) throws IOException {
        if (name.type != PdfObject.Type.NAME) {
            throw invalid("PDF Filter array must contain names");
        }
        if (parameters != null && parameters.type != PdfObject.Type.NULL && parameters.type != PdfObject.Type.DICTIONARY) {
            throw invalid("PDF DecodeParms entries must be dictionaries or null");
        }
        return decodeOne(source, name.name(), parameters, limit, image);
    }

    /** Applies a recognized filter to a range and records the data end. / 구간에 해당 필터를 적용하고 데이터 끝을 기록한다.
     * @param source encoded range for this stage / 현재 단계의 인코딩된 구간
     * @param name full or abbreviated filter name / 필터 이름 또는 약어
     * @param parameters validated optional parameters / 검증한 선택 매개변수
     * @param limit output byte limit / 출력 바이트 한도
     * @param image optional image layout / 선택 이미지 배치
     * @return decoded bytes / 디코딩한 바이트
     * @throws IOException on an unsupported filter or invalid input / 미지원 필터 또는 잘못된 입력 시
     */
    private static byte[] decodeOne(Source source, String name, PdfObject parameters, int limit, PdfImage image) throws IOException {
        boolean lzw = "LZWDecode".equals(name) || "LZW".equals(name);
        if (lzw || "FlateDecode".equals(name) || "Fl".equals(name)) {
            PdfPredictor predictor = PdfPredictor.read(parameters);
            int decodedLimit = predictor == null ? limit : predictor.inputLimit(limit);
            byte[] decoded;
            if (lzw) {
                long early = PdfPredictor.parameter(parameters, "EarlyChange", 1);
                if (early != 0 && early != 1) {
                    throw invalid("PDF LZW EarlyChange must be 0 or 1");
                }
                decoded = PdfLzw.decode(source, (int) early, decodedLimit);
            } else {
                decoded = flate(source, decodedLimit);
            }
            return predictor == null ? decoded : predictor.undo(decoded, limit);
        }
        if ("ASCIIHexDecode".equals(name) || "AHx".equals(name)) {
            return asciiHex(source, limit);
        }
        if ("ASCII85Decode".equals(name) || "A85".equals(name)) {
            return ascii85(source, limit);
        }
        if ("RunLengthDecode".equals(name) || "RL".equals(name)) {
            return runLength(source, limit);
        }
        if (image != null && ("DCTDecode".equals(name) || "DCT".equals(name))) {
            checkSize(image.dataLength, limit);
            return PdfJpeg.decode(source, parameters, image);
        }
        if (image != null && ("CCITTFaxDecode".equals(name) || "CCF".equals(name))) {
            checkSize(image.dataLength, limit);
            return PdfFax.decode(source, parameters, image);
        }
        throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF filter: " + name);
    }

    /** Decompresses a zlib-wrapped Flate stream. / zlib 형식의 Flate 압축 스트림을 푼다.
     * @param source encoded range / 인코딩 구간
     * @param limit decoded byte limit / 디코딩 바이트 한도
     * @return inflated data / 압축을 푼 데이터
     * @throws IOException on cancellation, invalid or excessive output / 중단되거나 출력이 잘못되었거나 한도를 넘을 때
     */
    private static byte[] flate(Source source, int limit) throws IOException {
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(source.data, source.start, source.end - source.start);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] block = new byte[8192];
            // 작은 블록 단위로 풀고 버퍼를 늘리기 전에 출력 상한을 확인한다.
            while (!inflater.finished()) {
                PdfInput.checkInterrupted();
                int count = inflater.inflate(block);
                if (count == 0 && !inflater.finished()) {
                    throw invalid(inflater.needsDictionary() ? "Unexpected dictionary in PDF Flate stream" : "Truncated PDF Flate stream");
                }
                checkSize(count, limit - output.size());
                output.write(block, 0, count);
            }
            source.consumed = source.start + inflater.getTotalIn();
            return output.toByteArray();
        } catch (DataFormatException e) {
            PdfException failure = invalid("Invalid PDF Flate stream");
            failure.initCause(e);
            throw failure;
        } finally {
            inflater.end();
        }
    }

    /** Decompresses ASCIIHex through its end marker. / 종료 표식까지 ASCIIHex 바이트를 해석한다.
     * @param source encoded range / 인코딩 구간
     * @param limit decoded byte limit / 디코딩 바이트 한도
     * @return decoded bytes / 디코딩한 바이트
     * @throws IOException on cancellation, invalid or excessive output / 중단되거나 출력이 잘못되었거나 한도를 넘을 때
     */
    private static byte[] asciiHex(Source source, int limit) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        int high = -1;
        // 공백을 제외한 두 16진 숫자를 모아 바이트 하나로 바꾼다.
        for (int i = source.start; i < source.end; i++) {
            if ((i & 4095) == 0) {
                PdfInput.checkInterrupted();
            }
            int c = source.data[i] & 0xFF;
            if (PdfLexer.isSpace(c)) {
                continue;
            }
            if (c == '>') {
                if (high >= 0) {
                    checkSize(1, limit - output.size());
                    output.write(high << 4);
                }
                source.consumed = i + 1;
                return output.toByteArray();
            }
            int digit = PdfLexer.hex(c);
            if (digit < 0) {
                throw invalid("Invalid digit in PDF ASCIIHex stream");
            }
            if (high < 0) {
                high = digit;
            } else {
                checkSize(1, limit - output.size());
                output.write((high << 4) | digit);
                high = -1;
            }
        }
        throw invalid("Missing PDF ASCIIHex end marker");
    }

    /** Decodes 85-base groups, the zero shorthand and the final partial group. / 85진 그룹과 0 약어, 마지막 부분 그룹을 해석한다.
     * @param source encoded range / 인코딩 구간
     * @param limit decoded byte limit / 디코딩 바이트 한도
     * @return decoded bytes / 디코딩한 바이트
     * @throws IOException on cancellation, invalid or excessive output / 중단되거나 출력이 잘못되었거나 한도를 넘을 때
     */
    private static byte[] ascii85(Source source, int limit) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        long group = 0;
        int digits = 0;
        // 공백을 건너뛰고 다섯 자릿수 그룹을 읽어 네 바이트를 만든다.
        for (int i = source.start; i < source.end; i++) {
            if ((i & 4095) == 0) {
                PdfInput.checkInterrupted();
            }
            int c = source.data[i] & 0xFF;
            if (PdfLexer.isSpace(c)) {
                continue;
            }
            if (c == '~') {
                if (i + 1 == source.end || source.data[i + 1] != '>' || digits == 1) {
                    throw invalid("Invalid PDF ASCII85 ending");
                }
                if (digits > 1) {
                    // 부분 그룹의 비어 있는 자릿수를 u로 채우고 실제 길이만 출력한다.
                    for (int padding = digits; padding < 5; padding++) {
                        group = group * 85 + 84;
                    }
                    writeAscii85Group(output, group, digits - 1, limit);
                }
                source.consumed = i + 2;
                return output.toByteArray();
            }
            if (c == 'z') {
                if (digits != 0) {
                    throw invalid("PDF ASCII85 z inside a digit group");
                }
                writeAscii85Group(output, 0, 4, limit);
                continue;
            }
            if (c < '!' || c > 'u') {
                throw invalid("Invalid digit in PDF ASCII85 stream");
            }
            group = group * 85 + c - '!';
            if (++digits == 5) {
                writeAscii85Group(output, group, 4, limit);
                group = 0;
                digits = 0;
            }
        }
        throw invalid("Missing PDF ASCII85 end marker");
    }

    /** Writes the high-order bytes of one ASCII85 group. / ASCII85 그룹의 상위 바이트를 쓴다.
     * @param output destination bytes / 출력 바이트
     * @param value unsigned four-byte value / 부호 없는 4바이트 값
     * @param count output byte count / 출력 바이트 수
     * @param limit output byte limit / 출력 바이트 한도
     * @throws IOException on cancellation, invalid or excessive output / 중단되거나 출력이 잘못되었거나 한도를 넘을 때
     */
    private static void writeAscii85Group(ByteArrayOutputStream output, long value, int count, int limit) throws PdfException {
        if (value > 0xFFFFFFFFL) {
            throw invalid("PDF ASCII85 group exceeds 32 bits");
        }
        checkSize(count, limit - output.size());
        // 빅 엔디언 순서로 상위 바이트부터 쓴다.
        for (int i = 0; i < count; i++) {
            output.write((int) (value >>> (24 - 8 * i)));
        }
    }

    /** Expands PDF run-length literals and repeats. / PDF RunLength의 리터럴 구간과 반복을 펼친다.
     * @param source encoded range / 인코딩 구간
     * @param limit decoded byte limit / 디코딩 바이트 한도
     * @return decoded bytes / 디코딩한 바이트
     * @throws PdfException on invalid or excessive output / 잘못되었거나 한도를 넘는 출력 시
     */
    private static byte[] runLength(Source source, int limit) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        int offset = source.start;
        int nextInterruptCheck = offset;
        // 제어 바이트에 따라 리터럴 구간, 반복 바이트, 종료를 구분한다.
        while (offset < source.end) {
            if (offset >= nextInterruptCheck) {
                PdfInput.checkInterrupted();
                nextInterruptCheck = offset + 4096;
            }
            int control = source.data[offset++] & 0xFF;
            if (control == 128) {
                source.consumed = offset;
                return output.toByteArray();
            }
            if (control < 128) {
                int length = control + 1;
                if (length > source.end - offset) {
                    throw invalid("Truncated literal in PDF RunLength stream");
                }
                checkSize(length, limit - output.size());
                output.write(source.data, offset, length);
                offset += length;
            } else {
                if (offset == source.end) {
                    throw invalid("Truncated repetition in PDF RunLength stream");
                }
                int length = 257 - control;
                checkSize(length, limit - output.size());
                int value = source.data[offset++] & 0xFF;
                // 지정된 횟수만큼 같은 바이트를 추가한다.
                for (int i = 0; i < length; i++) {
                    output.write(value);
                }
            }
        }
        throw invalid("Missing PDF RunLength end marker");
    }

    /** Checks that another output segment fits before allocating it. / 출력 구간을 할당하기 전에 남은 한도 안에 들어가는지 확인한다.
     * @param count requested bytes / 추가할 바이트 수
     * @param remaining remaining output budget / 남은 출력 한도
     * @throws PdfException if the output would exceed its limit / 출력 한도를 넘을 때
     */
    static void checkSize(int count, int remaining) throws PdfException {
        if (count > remaining) {
            throw new PdfException(PdfException.Kind.LIMIT_EXCEEDED, "PDF decoded stream exceeds its output budget");
        }
    }

    /** Creates a malformed stream failure. / 형식이 잘못된 스트림 오류를 만든다.
     * @param message diagnostic detail / 진단 메시지
     * @return malformed PDF exception / 잘못된 PDF의 예외
     */
    private static PdfException invalid(String message) {
        return new PdfException(PdfException.Kind.INVALID_FORMAT, message);
    }
}
