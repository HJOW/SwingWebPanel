package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Page.Region;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;

/** Reconstructs PDF-embedded JBIG2 segments in decoding order. / PDF 내장 JBIG2 세그먼트를 디코딩 순서대로 복원한다. */
final class PdfJbig2 {
    /** Out-of-band result distinct from all Huffman and arithmetic integer values. / 모든 허프만·산술 정수값과 구별되는 OOB 결과. */
    static final long OOB = Long.MIN_VALUE;
    /** Symbol dictionary segment shared with text and other dictionaries. / 문자 영역과 다른 사전이 공유하는 심벌 사전 세그먼트. */
    private static final int SYMBOL_DICTIONARY = 0;
    /** Intermediate text region retained for a refinement. / 개선을 위해 보관하는 중간 문자 영역. */
    private static final int INTERMEDIATE_TEXT = 4;
    /** Immediate text region. / 즉시 문자 영역. */
    private static final int IMMEDIATE_TEXT = 6;
    /** Immediate lossless text region. / 즉시 무손실 문자 영역. */
    private static final int LOSSLESS_TEXT = 7;
    /** User-defined Huffman table segment. / 사용자 정의 허프만 표 세그먼트. */
    private static final int TABLE = 53;
    /** Pattern dictionary segment used by a halftone. / 하프톤이 사용하는 패턴 사전 세그먼트. */
    private static final int PATTERN_DICTIONARY = 16;
    /** Intermediate halftone retained for a refinement. / 개선에 쓰도록 보관하는 중간 하프톤. */
    private static final int INTERMEDIATE_HALFTONE = 20;
    /** Immediate halftone segment. / 즉시 하프톤 세그먼트. */
    private static final int IMMEDIATE_HALFTONE = 22;
    /** Immediate lossless halftone segment. / 즉시 무손실 하프톤 세그먼트. */
    private static final int LOSSLESS_HALFTONE = 23;
    /** Intermediate generic bitmap consumed through a refinement reference. / 개선 참조로 소비되는 중간 일반 비트맵. */
    private static final int INTERMEDIATE_GENERIC = 36;
    /** Lossless immediate generic bitmap combined with the page. / 쪽과 합성되는 무손실 즉시 일반 비트맵. */
    private static final int LOSSLESS_GENERIC = 39;
    /** JBIG2 intermediate refinement segment type. / JBIG2 중간 개선 영역 세그먼트 유형. */
    private static final int INTERMEDIATE_REFINEMENT = 40;
    /** JBIG2 immediate refinement segment type. / JBIG2 즉시 개선 영역 세그먼트 유형. */
    private static final int IMMEDIATE_REFINEMENT = 42;
    /** JBIG2 lossless immediate refinement segment type. / JBIG2 무손실 즉시 개선 영역 세그먼트 유형. */
    private static final int LOSSLESS_REFINEMENT = 43;
    /** Maximum number of profile identifiers retained from one payload. / 본문 하나에서 유지하는 최대 프로필 식별자 수. */
    private static final int MAX_PROFILES = 4096;
    /** Width of the expected PDF image. / 기대 PDF 이미지 너비. */
    private final int width;
    /** Height of the expected PDF image. / 기대 PDF 이미지 높이. */
    private final int height;
    /** Bitmap accumulations that remain inputs to later refinement segments. / 이후 개선 세그먼트의 입력으로 남은 비트맵. */
    private final Map<PdfJbig2Segment, Auxiliary> auxiliary = new HashMap<PdfJbig2Segment, Auxiliary>();
    /** Shared patterns keyed by the dictionary segments that define them. / 패턴을 정의하는 사전 세그먼트를 키로 사용하는 공유 패턴. */
    private final Map<PdfJbig2Segment, PdfJbig2Patterns> patterns = new HashMap<PdfJbig2Segment, PdfJbig2Patterns>();
    /** Previously decoded symbol dictionaries by segment identity. / 세그먼트 식별자로 구분한 앞서 해석한 심벌 사전. */
    private final Map<PdfJbig2Segment, PdfJbig2SymbolDictionary> dictionaries = new HashMap<PdfJbig2Segment, PdfJbig2SymbolDictionary>();
    /** Previously decoded user-defined tables by segment identity. / 세그먼트 식별자로 구분한 앞서 해석한 사용자 정의 표. */
    private final Map<PdfJbig2Segment, PdfJbig2Huffman> tables = new HashMap<PdfJbig2Segment, PdfJbig2Huffman>();
    /** Shared sample budget for decoding the embedded image. / 내장 이미지 디코딩에 공유하는 샘플 작업량. */
    private final PdfJbig2Work work;
    /** Current page created from its page information segment. / 쪽 정보 세그먼트에서 만든 현재 쪽. */
    private PdfJbig2Page page;
    /** Sorted global profile declarations, when present. / 선언한 전역 프로필이 있을 경우 정렬한 목록. */
    private long[] globalProfiles;

    /** Starts work for one expected PDF image. / 기대 PDF 이미지 하나의 작업을 시작한다.
     * @param width image width from the PDF dictionary / PDF 사전의 이미지 너비
     * @param height image height from the PDF dictionary / PDF 사전의 이미지 높이
     * @param work remaining image and page work allowance / 남은 이미지 및 쪽 작업 한도
     */
    private PdfJbig2(int width, int height, PdfJbig2Work work) {
        this.width = width;
        this.height = height;
        this.work = work;
    }

    /** Decodes the one page described by the PDF image dictionary and its embedded streams. / PDF 이미지 사전과 내장 스트림의 한 쪽을 디코딩한다.
     * @param pageBytes page-associated segments / 쪽 연관 세그먼트
     * @param globals optional global segments / 선택 전역 세그먼트
     * @param width PDF image width / PDF 이미지 너비
     * @param height PDF image height / PDF 이미지 높이
     * @return packed PDF image samples in top-down order / 위에서 아래 순서의 압축 PDF 이미지 샘플
     * @throws IOException on unsupported, malformed or excessive image data, or cancellation / 미지원·형식 오류·과도한 이미지 데이터 또는 중단 시
     */
    static byte[] decode(byte[] pageBytes, byte[] globals, int width, int height) throws IOException {
        return decode(pageBytes, globals, width, height, new PdfJbig2Work());
    }

    /** Reconstructs one embedded page within the shared document image budget. / 공유 문서 이미지 한도에서 내장 쪽 하나를 복원한다.
     * @param pageBytes page-associated segments / 쪽 연관 세그먼트
     * @param globals optional global segments / 선택 전역 세그먼트
     * @param width PDF image width / PDF 이미지 너비
     * @param height PDF image height / PDF 이미지 높이
     * @param work remaining image and page work allowance / 남은 이미지 및 쪽 작업 한도
     * @return packed black-is-zero PDF samples / 검정이 0인 압축 PDF 샘플
     * @throws IOException on invalid or excessive data or cancellation / 데이터 오류·한도 초과 또는 작업 중단 시
     */
    static byte[] decode(byte[] pageBytes, byte[] globals, int width, int height, PdfJbig2Work work) throws IOException {
        work.reserve(pageBytes.length + (globals == null ? 0L : globals.length), 0);
        PdfJbig2 decoder = new PdfJbig2(width, height, work);
        // 검증한 번호 순서로 쪽 초기화, 영역 해석과 줄무늬 종료를 실행한다.
        for (PdfJbig2Segment segment : PdfJbig2Segment.read(pageBytes, globals)) {
            decoder.apply(segment);
        }
        return decoder.page.finish();
    }

    /** Runs one validated segment against the page and auxiliary bitmaps. / 검증한 세그먼트 하나를 쪽과 보조 비트맵에 실행한다.
     * @param segment complete embedded segment / 완전한 내장 세그먼트
     * @throws IOException on unsupported or malformed segments or cancellation / 미지원 세그먼트·형식 오류 또는 중단 시
     */
    private void apply(PdfJbig2Segment segment) throws IOException {
        PdfInput.checkInterrupted();
        Cursor input = segment.data();
        switch (segment.type) {
            case SYMBOL_DICTIONARY:
                SymbolReferences refs = new SymbolReferences(segment);
                dictionaries.put(segment, PdfJbig2SymbolDictionary.read(input, refs.dictionaries, refs.tables, work));
                break;
            case INTERMEDIATE_TEXT:
            case IMMEDIATE_TEXT:
            case LOSSLESS_TEXT:
                Region text = new Region(input);
                SymbolReferences textRefs = new SymbolReferences(segment);
                output(segment, text, PdfJbig2Text.read(input, text, textRefs.dictionaries, textRefs.tables, work), false);
                break;
            case TABLE:
                PdfJbig2Huffman table = PdfJbig2Huffman.read(input);
                work.reserveSymbols(table.retainedBytes(), input.position);
                tables.put(segment, table);
                break;
            case PdfJbig2Segment.PROFILES:
                profiles(input, segment.page == 0);
                break;
            case PdfJbig2Segment.EXTENSION:
                extension(input);
                break;
            case PdfJbig2Segment.PAGE_INFORMATION:
                page = new PdfJbig2Page(input, width, height);
                break;
            case PdfJbig2Segment.END_STRIPE:
                page.endStripe(input);
                break;
            case PATTERN_DICTIONARY:
                patterns.put(segment, PdfJbig2Patterns.read(input, work));
                break;
            case INTERMEDIATE_HALFTONE:
            case IMMEDIATE_HALFTONE:
            case LOSSLESS_HALFTONE:
                Region halftone = new Region(input);
                PdfJbig2Patterns dictionary = patterns.get(segment.references[0]);
                output(segment, halftone, PdfJbig2Halftone.read(input, halftone, dictionary, work), false);
                break;
            case INTERMEDIATE_GENERIC:
            case PdfJbig2Segment.IMMEDIATE_GENERIC:
            case LOSSLESS_GENERIC:
                Region generic = new Region(input);
                int rows = segment.rows < 0 ? generic.height : (int) segment.rows;
                work.reserve((generic.width + 1L) * rows, generic.offset);
                output(segment, generic, PdfJbig2Generic.readRegion(input, generic.width, rows, segment.rows >= 0), false);
                break;
            case INTERMEDIATE_REFINEMENT:
            case IMMEDIATE_REFINEMENT:
            case LOSSLESS_REFINEMENT:
                refine(segment, input, new Region(input));
                break;
            default:
                throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF JBIG2 segment type " + segment.type);
        }
    }

    /** Reads advisory profile declarations and verifies a page list retains the global profiles. / 권고 프로필을 읽고 쪽 목록에 전역 프로필이 유지되는지 확인한다.
     * @param input bounded profiles segment body / 한정 프로필 세그먼트 본문
     * @param global whether it is the initial global profile declaration / 처음의 전역 프로필 선언인지 여부
     * @throws IOException on malformed or excessive metadata or cancellation / 메타데이터 오류·한도 초과 또는 작업 중단 시
     */
    private void profiles(Cursor input, boolean global) throws IOException {
        int offset = input.position;
        long count = input.read(4);
        if (count * 4 != input.remaining()) {
            throw PdfLexer.error("Invalid PDF JBIG2 profile count", offset);
        }
        if (count > MAX_PROFILES) {
            throw PdfLexer.limit("Too many PDF JBIG2 profiles", offset);
        }
        long[] list = new long[(int) count];
        // 프로필 번호는 부호 없는 순서로 보존하여 쪽 목록과 대조한다.
        for (int i = 0; i < list.length; i++) {
            list[i] = input.read(4);
        }
        Arrays.sort(list);
        if (global) {
            globalProfiles = list;
        } else {
            // 쪽이 전역 선언보다 좁은 프로필을 추가하더라도 모든 전역 번호는 포함해야 한다.
            for (long profile : globalProfiles) {
                if (Arrays.binarySearch(list, profile) < 0) {
                    throw PdfLexer.error("PDF JBIG2 page profile list omits a global profile", offset);
                }
            }
        }
    }

    /** Skips optional extension metadata and reports a required unknown extension. / 선택 확장 메타데이터를 건너뛰고 필요한 미확인 확장을 보고한다.
     * @param input bounded extension segment body / 한정 확장 세그먼트 본문
     * @throws PdfException on a malformed or required unsupported extension / 형식 오류 또는 지원하지 않는 필수 확장 시
     */
    private static void extension(Cursor input) throws PdfException {
        long type = input.read(4);
        // 필수 확장이 없으면 이 세그먼트는 쪽 화소의 해석에 영향을 주지 않는다.
        if ((type & 0x80000000L) != 0) {
            if ((type & 0x20000000L) == 0) {
                throw PdfLexer.error("Invalid PDF JBIG2 required extension type", input.position - 4);
            }
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported required PDF JBIG2 extension 0x" + Long.toHexString(type));
        }
    }

    /** Collects decoded dictionary and table imports in their individual reference order. / 해석한 사전과 표 가져오기를 각 참조 순서대로 모은다. */
    private final class SymbolReferences {
        /** Referred symbol dictionaries in header order. / 머리부 순서의 참조 심벌 사전. */
        final List<PdfJbig2SymbolDictionary> dictionaries = new ArrayList<PdfJbig2SymbolDictionary>();
        /** Referred user tables in header order. / 머리부 순서의 참조 사용자 표. */
        final List<PdfJbig2Huffman> tables = new ArrayList<PdfJbig2Huffman>();

        /** Collects the references already bound and type-checked by the segment directory. / 세그먼트 목록에서 이미 연결하고 유형을 검사한 참조를 수집한다.
         * @param segment segment whose imports will be used / 가져오기를 사용할 세그먼트
         */
        SymbolReferences(PdfJbig2Segment segment) {
            // 참조마다 사전과 표를 서로 다른 목록에 넣어 각각의 선언 순서를 유지한다.
            for (PdfJbig2Segment reference : segment.references) {
                if (reference.type == SYMBOL_DICTIONARY) {
                    dictionaries.add(PdfJbig2.this.dictionaries.get(reference));
                } else {
                    tables.add(PdfJbig2.this.tables.get(reference));
                }
            }
        }
    }

    /** Refines one stored intermediate bitmap or a snapshot of a page region. / 보관한 중간 비트맵이나 쪽 영역의 스냅샷을 개선한다.
     * @param segment refinement segment with its bound references / 연결한 참조가 있는 개선 세그먼트
     * @param input cursor after the region information / 영역 정보 다음의 커서
     * @param region new region placement / 새 영역 배치
     * @throws IOException on incompatible regions or invalid coding / 영역 불일치나 부호 오류 시
     */
    private void refine(PdfJbig2Segment segment, Cursor input, Region region) throws IOException {
        int flags = (int) input.read(1);
        if ((flags & 0xfc) != 0) {
            throw PdfLexer.error("Invalid PDF JBIG2 refinement region flags", input.position - 1);
        }
        PdfJbig2Refinement refinement = PdfJbig2Refinement.read(input, flags & 1, (flags & 2) != 0);
        PdfMqDecoder mq = PdfJbig2Arithmetic.open(input);
        work.reserve((region.width + 1L) * region.height, region.offset);
        boolean fromPage = segment.references.length == 0;
        PdfJbig2Bitmap reference;
        // 쪽 참조는 지정 사각형의 현재 값으로 고정한다. 다른 참조는 한 번 개선하면 원래 연결을 버린다.
        if (fromPage) {
            work.reserve((long) region.width * region.height, region.offset);
            reference = page.bitmap.slice(region.x, region.y, region.width, region.height);
        } else {
            Auxiliary source = auxiliary.remove(segment.references[0]);
            if (source == null || !region.matches(source.region)) {
                throw PdfLexer.error("PDF JBIG2 refinement region disagrees with its reference area", region.offset);
            }
            reference = source.bitmap;
        }
        PdfJbig2Bitmap bitmap = refinement.decode(mq, refinement.newContexts(), reference, region.width, region.height, 0, 0);
        PdfJbig2Arithmetic.finish(input, mq);
        output(segment, region, bitmap, fromPage);
    }

    /** Stores an intermediate result when needed or paints an immediate region. / 필요한 중간 결과를 보관하거나 즉시 영역을 그린다.
     * @param segment current image region segment / 현재 이미지 영역 세그먼트
     * @param region placement shared by the bitmap and its refinements / 원본과 개선 비트맵이 공유하는 배치
     * @param bitmap decoded samples / 해석한 샘플
     * @param refinePage whether the bitmap replaces its page reference / 비트맵이 쪽 참조를 교체하는지 여부
     * @throws IOException on invalid output placement or cancellation / 출력 배치 오류 또는 중단 시
     */
    private void output(PdfJbig2Segment segment, Region region, PdfJbig2Bitmap bitmap, boolean refinePage) throws IOException {
        if (segment.isIntermediate()) {
            if (segment.needsAuxiliaryBitmap()) {
                auxiliary.put(segment, new Auxiliary(region, bitmap));
            }
        } else {
            page.paint(region, bitmap, refinePage);
        }
    }

    /** Holds a decoded region until its one non-extension consumer requests the bitmap. / 확장이 아닌 소비 작업 하나가 요청할 때까지 해석한 영역을 보관한다. */
    private static final class Auxiliary {
        /** The location, size and external combination information. / 위치, 크기 및 외부 합성 정보. */
        final Region region;
        /** Fully decoded native reference bitmap. / 완전히 디코딩한 원래 참조 비트맵. */
        final PdfJbig2Bitmap bitmap;

        /** Links a placement to its native reconstructed samples. / 배치와 그에 대응하는 원래 복원 샘플을 연결한다.
         * @param region original region data / 원래 영역 데이터
         * @param bitmap decoded bitmap / 디코딩한 비트맵
         */
        Auxiliary(Region region, PdfJbig2Bitmap bitmap) {
            this.region = region;
            this.bitmap = bitmap;
        }
    }
}
