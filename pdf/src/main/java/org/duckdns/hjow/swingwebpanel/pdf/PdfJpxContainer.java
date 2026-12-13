package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Locates a JPEG 2000 codestream inside its JP2 or JPX source container. / JP2 또는 JPX 원본 컨테이너의 JPEG 2000 코드스트림을 찾는다. */
final class PdfJpxContainer {
    /** JPEG 2000 signature box type. / JPEG 2000 시그니처 상자 유형. */
    private static final int SIGNATURE = code("jP  ");
    /** File Type box type. / 파일 유형 상자 유형. */
    private static final int FILE_TYPE = code("ftyp");
    /** JP2 header containing image metadata. / 이미지 메타데이터를 담은 JP2 머리부. */
    private static final int HEADER = code("jp2h");
    /** Required Image Header box within the JP2 header. / JP2 머리부 안의 필수 이미지 머리부 상자. */
    private static final int IMAGE_HEADER = code("ihdr");
    /** Variable component depth box within the header. / 머리부 안의 가변 성분 깊이 상자. */
    private static final int COMPONENT_BITS = code("bpcc");
    /** Contiguous codestream box type. / 연속 코드스트림 상자 유형. */
    private static final int CODESTREAM = code("jp2c");
    /** JPEG 2000 codestream split into fragments. / 조각으로 나눈 JPEG 2000 코드스트림. */
    private static final int FRAGMENT_TABLE = code("ftbl");
    /** Ordered fragments forming one payload. / 본문 하나를 구성하는 순서 있는 조각. */
    private static final int FRAGMENT_LIST = code("flst");
    /** A box stored by reference to other file ranges. / 파일의 다른 구간에 대한 참조로 저장한 상자. */
    private static final int CROSS_REFERENCE = code("cref");
    /** Top-level payload containing codestream fragments. / 코드스트림 조각을 담은 최상위 본문. */
    private static final int MEDIA_DATA = code("mdat");
    /** Per-codestream header box type. / 코드스트림별 머리부 상자 유형. */
    private static final int CODESTREAM_HEADER = code("jpch");
    /** Per-layer header box type. / 계층별 머리부 상자 유형. */
    private static final int LAYER_HEADER = code("jplh");
    /** Colour alternatives for one layer. / 한 계층의 색 공간 대안. */
    private static final int COLOUR_GROUP = code("cgrp");
    /** Description of the codestreams contributing to a layer. / 계층에 사용하는 코드스트림 선언. */
    private static final int REGISTRATION = code("creg");
    /** Colour specification box type. / 색 공간 명세 상자 유형. */
    private static final int COLOUR = code("colr");
    /** Layer channel definition box type. / 계층 채널 정의 상자 유형. */
    private static final int CHANNELS = code("cdef");
    /** Codestream palette box type. / 코드스트림 팔레트 상자 유형. */
    private static final int PALETTE = code("pclr");
    /** Codestream component mapping box type. / 코드스트림 성분 매핑 상자 유형. */
    private static final int MAPPING = code("cmap");
    /** Compatibility brand for JP2. / JP2 호환 브랜드. */
    private static final int JP2 = code("jp2 ");
    /** Compatibility brand for JPX. / JPX 호환 브랜드. */
    private static final int JPX = code("jpx ");
    /** Compatibility brand for the JPX baseline. / JPX 기본 집합 호환 브랜드. */
    private static final int JPX_BASELINE = code("jpxb");
    /** Marker introducing a codestream. / 코드스트림을 시작하는 표식. */
    private static final int SOC = 0xFF4F;
    /** Number of boxes allowed per parsed level. / 해석 단계마다 허용하는 상자 수. */
    private static final int MAX_BOXES = 4096;
    /** Upper bound on component count before pixel allocations. / 화소 메모리를 할당하기 전에 확인하는 성분 수의 상한. */
    private static final int MAX_COMPONENTS = 32;
    /** Upper bound on dimensions admitted by the PDF image decoder. / PDF 이미지 디코더가 허용할 변 길이의 상한. */
    private static final int MAX_SIDE = 32768;

    /** Container image width, or zero for a raw codestream. / 컨테이너 이미지 너비 또는 원시 코드스트림이면 0. */
    final int width;
    /** Container image height, or zero for a raw codestream. / 컨테이너 이미지 높이 또는 원시 코드스트림이면 0. */
    final int height;
    /** The original bit-depth fields including their signedness flags, or null for a raw codestream. / 부호 플래그를 포함한 원래 비트 수 필드 또는 원시 코드스트림이면 null. */
    final int[] componentBits;
    /** Colour, palette and channel declarations from the active file header. / 적용한 파일 머리부의 색·팔레트·채널 선언. */
    final PdfJpxMetadata metadata;
    /** Codestream range whose cursor is kept at its start. / 커서를 시작 위치에 둔 코드스트림 구간. */
    private final PdfJpxCursor codestream;

    /** Captures the codestream and validated enclosing information. / 코드스트림과 검증한 바깥 정보를 보관한다.
     * @param codestream complete codestream range / 전체 코드스트림 구간
     * @param width image header width or zero / 이미지 머리부 너비 또는 0
     * @param height image header height or zero / 이미지 머리부 높이 또는 0
     * @param componentBits bit-depth declarations or null / 비트 수 선언 또는 null
     * @param metadata optional colour and channel declarations / 선택 색 및 채널 선언
     */
    private PdfJpxContainer(PdfJpxCursor codestream, int width, int height, int[] componentBits, PdfJpxMetadata metadata) {
        this.codestream = codestream;
        this.width = width;
        this.height = height;
        this.componentBits = componentBits;
        this.metadata = metadata;
    }

    /** Selects the first codestream and the declarations for its compositing layer. / 첫 코드스트림과 해당 합성 계층의 선언을 선택한다.
     * @param data complete JPEG 2000 bytes / 전체 JPEG 2000 바이트
     * @return enclosed or raw codestream and available header / 내부 또는 원시 코드스트림과 사용 가능한 머리부
     * @throws IOException on missing signature, invalid box lengths or unsupported container types / 시그니처 누락·상자 길이 오류·컨테이너 유형 미지원 시
     */
    static PdfJpxContainer read(byte[] data) throws IOException {
        PdfJpxCursor input = new PdfJpxCursor(data);
        if (input.peek16() == SOC) {
            return new PdfJpxContainer(input, 0, 0, null, new PdfJpxMetadata());
        }
        Box signature = new Box(input);
        if (signature.type != SIGNATURE || signature.data.remaining() != 4 || signature.data.u32() != 0x0D0A870AL) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 signature", 0);
        }
        Box fileType = new Box(input);
        if (fileType.type != FILE_TYPE) {
            throw PdfLexer.error("Missing PDF JPEG 2000 file type box", fileType.data.position());
        }
        boolean jpx = isJpx(fileType.data);
        PdfJpxCursor header = null;
        PdfJpxCursor streamHeader = null;
        PdfJpxCursor layer = null;
        Box primary = null;
        Fragments fragments = new Fragments(data);
        int streams = 0;
        int streamHeaders = 0;
        // JPX의 스트림·스트림 머리부·계층은 각각 파일 내 순서로 번호를 매긴다.
        for (int count = 0; input.remaining() != 0; count++) {
            Box box = boundedBox(input, count);
            if (box.type == HEADER) {
                if (header != null || !jpx && streams != 0) {
                    throw PdfLexer.error("Duplicate or misplaced PDF JPEG 2000 header", box.data.position());
                }
                header = box.data;
            } else if (box.type == CODESTREAM || jpx && box.type == FRAGMENT_TABLE) {
                // JPX 기본 집합에서는 첫 스트림만 표시하고 나머지는 구간만 건너뛴다.
                if (streams++ == 0) {
                    primary = box;
                } else if (!jpx) {
                    throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Multiple PDF JPEG 2000 codestreams");
                }
            } else if (jpx && box.type == CODESTREAM_HEADER) {
                if (streamHeaders++ == 0) {
                    streamHeader = box.data;
                }
            } else if (jpx && box.type == LAYER_HEADER && layer == null) {
                layer = box.data;
            } else if (jpx && box.type == MEDIA_DATA) {
                fragments.media.add(box);
            }
        }
        PdfJpxCursor stream = primary == null ? null : fragments.codestream(primary);
        if ((header == null && streamHeader == null) || stream == null || stream.peek16() != SOC) {
            throw PdfLexer.error("Missing PDF JPEG 2000 header or codestream", input.position());
        }
        if (streamHeaders != 0 && streamHeaders != streams) {
            throw PdfLexer.error("PDF JPEG 2000 codestream header count does not match its streams", input.position());
        }
        Header defaults = new Header(header, true, !jpx, fragments);
        Header specific = new Header(streamHeader, false, false, fragments);
        PdfJpxMetadata metadata = defaults.metadata;
        if (specific.metadata.palette != null) {
            metadata.palette = specific.metadata.palette;
        }
        if (specific.metadata.mappings != null) {
            metadata.mappings = specific.metadata.mappings;
        }
        if (layer != null) {
            readLayer(layer, metadata, fragments);
        }
        PdfJpxCursor image = specific.image == null ? defaults.image : specific.image;
        PdfJpxCursor depths = specific.image == null && specific.depths == null ? defaults.depths : specific.depths;
        return readImage(image, depths, defaults.depths, stream, metadata);
    }

    /** Gets an independent cursor over the bounded codestream bytes. / 제한한 코드스트림 바이트의 독립 커서를 반환한다.
     * @return codestream cursor ready to read SOC / SOC를 읽을 수 있는 코드스트림 커서
     */
    PdfJpxCursor codestream() {
        return codestream.copy();
    }

    /** Determines whether the container declares JPX while checking all brands. / 모든 브랜드를 확인하며 JPX 선언 여부를 판단한다.
     * @param fileType contents of the ftyp box / ftyp 상자 내용
     * @return true for a JPX container and false for JP2 / JPX면 true, JP2면 false
     * @throws PdfException on missing or unsupported compatibility / 호환 선언 누락 또는 미지원 시
     */
    private static boolean isJpx(PdfJpxCursor fileType) throws PdfException {
        int major = (int) fileType.u32();
        fileType.u32();
        boolean jp2 = major == JP2;
        boolean jpx = major == JPX || major == JPX_BASELINE;
        // 호환 목록 항목은 각각 네 바이트이며 마지막 항목까지 형식을 확인한다.
        while (fileType.remaining() != 0) {
            int brand = (int) fileType.u32();
            jp2 |= brand == JP2;
            jpx |= brand == JPX || brand == JPX_BASELINE;
        }
        if (!jp2 && !jpx) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF JPEG 2000 file type");
        }
        return jpx;
    }

    /** Reads the first compositing layer over the file-wide defaults. / 파일 전체 기본값 위에 첫 합성 계층을 적용한다.
     * @param layer first compositing layer's boxes / 첫 합성 계층의 상자들
     * @param metadata effective color and channel declarations / 적용할 색 및 채널 선언
     * @param fragments local metadata fragment resolver / 파일 내 메타데이터 조각 해석기
     * @throws IOException for malformed layer declarations / 계층 선언이 올바르지 않을 때
     */
    private static void readLayer(PdfJpxCursor layer, PdfJpxMetadata metadata, Fragments fragments) throws IOException {
        PdfJpxMetadata local = new PdfJpxMetadata();
        boolean colours = false;
        boolean registered = false;
        // 레이어가 개별 선언을 제공하면 같은 종류의 기본 선언을 교체한다.
        for (int i = 0; layer.remaining() != 0; i++) {
            Box box = boundedBox(layer, i);
            if (box.type == CROSS_REFERENCE) {
                int target = (int) box.data.u32();
                if (target != COLOUR_GROUP && target != CHANNELS && target != REGISTRATION && target != PdfJpxMetadata.OPCT) {
                    continue;
                }
                box = fragments.reference(target, box.data);
            }
            if (box.type == COLOUR_GROUP) {
                if (colours) {
                    throw PdfLexer.error("Duplicate PDF JPEG 2000 colour group", box.data.position());
                }
                colours = true;
                // 색 그룹 안에 있는 색 명세만 후보에 넣는다.
                for (int j = 0; box.data.remaining() != 0; j++) {
                    Box specification = boundedBox(box.data, j);
                    if (specification.type == COLOUR) {
                        local.read(COLOUR, specification.data);
                    }
                }
                if (local.colors.isEmpty()) {
                    throw PdfLexer.error("Empty PDF JPEG 2000 colour group", box.data.position());
                }
            } else if (box.type == CHANNELS || box.type == PdfJpxMetadata.OPCT) {
                local.read(box.type, box.data);
            } else if (box.type == REGISTRATION) {
                if (registered) {
                    throw PdfLexer.error("Duplicate PDF JPEG 2000 codestream registration", box.data.position());
                }
                readRegistration(box.data);
                registered = true;
            }
        }
        if (colours) {
            metadata.colors.clear();
            metadata.colors.addAll(local.colors);
        }
        if (local.opacity != null) {
            if (local.definitions != null) {
                throw PdfLexer.error("Conflicting PDF JPEG 2000 channel and opacity declarations", layer.position());
            }
            metadata.opacity = local.opacity;
            metadata.definitions = null;
        } else if (local.definitions != null) {
            metadata.definitions = local.definitions;
        }
    }

    /** Verifies that the primary layer contains just codestream zero. / 첫 계층이 0번 코드스트림만 포함하는지 확인한다.
     * @param registration layer registration box payload / 계층 등록 상자 내용
     * @throws PdfException for invalid or non-baseline registration / 등록이 올바르지 않거나 기본 집합을 벗어날 때
     */
    private static void readRegistration(PdfJpxCursor registration) throws PdfException {
        int size = registration.remaining();
        if (size < 10 || (size - 4) % 6 != 0) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 codestream registration length", registration.position());
        }
        int horizontalGrid = registration.u16();
        int verticalGrid = registration.u16();
        int index = registration.u16();
        if (size != 10 || index != 0) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "PDF JPEG 2000 first layer must use only its first codestream");
        }
        int horizontalStep = registration.u8();
        int verticalStep = registration.u8();
        registration.u8();
        registration.u8();
        if (horizontalGrid == 0 || verticalGrid == 0 || horizontalStep == 0 || verticalStep == 0) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 codestream registration grid", registration.position());
        }
    }

    /** Reads required image metadata and effective component depths. / 필수 이미지 메타데이터와 적용할 성분 깊이를 읽는다.
     * @param image effective image header payload / 적용할 이미지 머리부 내용
     * @param componentDepths effective variable depths payload or null / 적용할 가변 정밀도 내용 또는 null
     * @param defaultDepths inherited variable depths payload or null / 물려받을 가변 정밀도 내용 또는 null
     * @param stream validated codestream range / 검증한 코드스트림 구간
     * @param metadata effective image metadata / 적용할 이미지 메타데이터
     * @return bounded container data / 구간을 제한한 컨테이너 데이터
     * @throws IOException if the declaring boxes are malformed or oversized / 선언 상자가 잘못되거나 너무 클 때
     */
    private static PdfJpxContainer readImage(PdfJpxCursor image, PdfJpxCursor componentDepths, PdfJpxCursor defaultDepths,
            PdfJpxCursor stream, PdfJpxMetadata metadata) throws PdfException {
        if (image == null || image.remaining() != 14) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 image header", stream.position());
        }
        long height = image.u32();
        long width = image.u32();
        int count = image.u16();
        int uniform = image.u8();
        int compression = image.u8();
        int unknownColour = image.u8();
        int intellectualProperty = image.u8();
        if (width == 0 || height == 0 || count == 0 || compression != 7 || unknownColour > 1 || intellectualProperty > 1) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 image dimensions or header flags", image.position());
        }
        if (width > MAX_SIDE || height > MAX_SIDE || count > MAX_COMPONENTS) {
            throw PdfLexer.limit("PDF JPEG 2000 dimensions exceed their limits", image.position());
        }
        int[] depths = new int[count];
        // 공통 깊이가 없는 경우에만 성분마다 깊이 필드 한 바이트를 읽는다.
        if (uniform == 255) {
            if (componentDepths == null) {
                componentDepths = defaultDepths;
            }
            if (componentDepths == null || componentDepths.remaining() != count) {
                throw PdfLexer.error("Missing or invalid PDF JPEG 2000 component depths box", image.position());
            }
            // 부호 플래그를 포함하는 원래 깊이 필드를 저장한다.
            for (int i = 0; i < count; i++) {
                depths[i] = componentDepths.u8();
            }
        } else {
            if (componentDepths != null) {
                throw PdfLexer.error("Unexpected PDF JPEG 2000 component depths box", componentDepths.position());
            }
            Arrays.fill(depths, uniform);
        }
        // 플래그 아래의 7비트는 성분 정밀도에서 하나를 뺀 값이다.
        for (int depth : depths) {
            if ((depth & 127) >= 38) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 component precision", image.position());
            }
        }
        metadata.validate(count);
        return new PdfJpxContainer(stream, (int) width, (int) height, depths, metadata);
    }

    /** Reads one box after checking the interruption and per-level limit. / 취소와 단계별 한도를 확인한 뒤 상자 하나를 읽는다.
     * @param range bytes in the containing box / 바깥 상자의 바이트
     * @param count boxes already read at this level / 같은 단계에서 이미 읽은 상자 수
     * @return next bounded box / 범위를 제한한 다음 상자
     * @throws IOException on interruption or invalid boundaries / 취소되거나 범위가 올바르지 않을 때
     */
    private static Box boundedBox(PdfJpxCursor range, int count) throws IOException {
        PdfInput.checkInterrupted();
        if (count == MAX_BOXES) {
            throw PdfLexer.limit("Too many PDF JPEG 2000 boxes", range.position());
        }
        return new Box(range);
    }

    /** Converts a four-character box code to its big-endian integer. / 네 글자 상자 부호를 상위 바이트 우선 정수로 바꾼다.
     * @param name four ASCII characters / ASCII 네 글자
     * @return box code / 상자 부호
     */
    static int code(String name) {
        return name.charAt(0) << 24 | name.charAt(1) << 16 | name.charAt(2) << 8 | name.charAt(3);
    }

    /** Captures declarations within one file or codestream header. / 한 파일 또는 코드스트림 머리부의 선언을 보관한다. */
    private static final class Header {
        /** Optional image header payload. / 선택 이미지 머리부 내용. */
        PdfJpxCursor image;
        /** Optional variable depth payload. / 선택 가변 정밀도 내용. */
        PdfJpxCursor depths;
        /** Declarations belonging to this header. / 이 머리부에 속한 선언. */
        final PdfJpxMetadata metadata = new PdfJpxMetadata();

        /** Reads a header scope without resolving inheritance. / 상속을 확정하기 전에 한 머리부 범위를 읽는다.
         * @param contents header body or null when absent / 머리부 내용 또는 없으면 null
         * @param global true for a file-wide header / 파일 전체 머리부이면 true
         * @param jp2 true for a traditional JP2 header / 기존 JP2 머리부이면 true
         * @param fragments local metadata fragment resolver / 파일 내 메타데이터 조각 해석기
         * @throws IOException for invalid box structures / 상자 구조가 올바르지 않을 때
         */
        Header(PdfJpxCursor contents, boolean global, boolean jp2, Fragments fragments) throws IOException {
            if (contents == null) {
                return;
            }
            // 기본 상자와 개별 상자를 모두 읽은 뒤 실제 이미지에 적용한다.
            for (int i = 0; contents.remaining() != 0; i++) {
                Box box = boundedBox(contents, i);
                if (jp2 && i == 0 && box.type != IMAGE_HEADER) {
                    throw PdfLexer.error("Misplaced PDF JPEG 2000 image header", box.data.position());
                }
                if (!global && box.type == CROSS_REFERENCE) {
                    int target = (int) box.data.u32();
                    if (target != IMAGE_HEADER && target != COMPONENT_BITS && target != PALETTE && target != MAPPING) {
                        continue;
                    }
                    box = fragments.reference(target, box.data);
                }
                if (box.type == IMAGE_HEADER) {
                    if (image != null) {
                        throw PdfLexer.error("Duplicate PDF JPEG 2000 image header", box.data.position());
                    }
                    image = box.data;
                } else if (box.type == COMPONENT_BITS) {
                    if (depths != null) {
                        throw PdfLexer.error("Duplicate PDF JPEG 2000 component depths box", box.data.position());
                    }
                    depths = box.data;
                } else if (global && box.type != PdfJpxMetadata.OPCT || box.type == PALETTE || box.type == MAPPING) {
                    metadata.read(box.type, box.data);
                }
            }
        }
    }

    /** Reassembles ordered fragments from a single, bounded JPX input. / 하나의 제한된 JPX 입력에서 순서 있는 조각을 결합한다. */
    private static final class Fragments {
        /** Complete, unfiltered JPX container bytes. / 필터되지 않은 JPX 컨테이너 바이트 전부. */
        private final byte[] source;
        /** Top-level media payloads in file order. / 파일 순서로 놓인 최상위 미디어 본문. */
        final List<Box> media = new ArrayList<Box>();
        /** First byte of the first codestream container, after referenced metadata. / 참조 메타데이터 뒤 첫 코드스트림 컨테이너의 위치. */
        private int metadataEnd;
        /** Remaining cumulative copy allowance for assembled metadata. / 조립하는 메타데이터의 나머지 누적 복사 허용량. */
        private int metadataBytes = PdfFilters.outputLimit();

        /** Creates a fragment resolver over the original input. / 원래 입력을 사용하는 조각 해석기를 만든다.
         * @param source original file bytes / 원래 파일 바이트
         */
        Fragments(byte[] source) {
            this.source = source;
        }

        /** Opens a primary contiguous or fragmented codestream and sets the metadata boundary. / 첫 연속 또는 조각난 코드스트림을 열고 메타데이터 경계를 정한다.
         * @param primary first codestream carrier box / 첫 코드스트림을 운반하는 상자
         * @return complete stream cursor positioned at SOC / SOC 위치의 전체 스트림 커서
         * @throws IOException on invalid fragment tables or bytes / 조각 표나 바이트가 올바르지 않을 때
         */
        PdfJpxCursor codestream(Box primary) throws IOException {
            if (primary.type == CODESTREAM) {
                metadataEnd = primary.start;
                return primary.data;
            }
            PdfJpxCursor list = null;
            // 조각 표는 목록 하나와 추가 상자를 포함할 수 있다.
            for (int i = 0; primary.data.remaining() != 0; i++) {
                Box box = boundedBox(primary.data, i);
                if (box.type == FRAGMENT_LIST) {
                    if (list != null) {
                        throw PdfLexer.error("Duplicate PDF JPEG 2000 fragment list", box.start);
                    }
                    list = box.data;
                }
            }
            if (list == null) {
                throw PdfLexer.error("Missing PDF JPEG 2000 fragment list", primary.start);
            }
            return assemble(list, true);
        }

        /** Opens a referenced box from its declared payload ranges. / 선언된 본문 구간에서 참조 상자를 연다.
         * @param type referenced box type / 참조한 상자 유형
         * @param reference bytes after the referenced type / 참조 유형 뒤의 바이트
         * @return reconstructed box / 재구성한 상자
         * @throws IOException on invalid reference or payload / 참조 또는 본문이 올바르지 않을 때
         */
        Box reference(int type, PdfJpxCursor reference) throws IOException {
            Box list = new Box(reference);
            if (list.type != FRAGMENT_LIST || reference.remaining() != 0) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 cross-reference list", list.start);
            }
            return new Box(type, assemble(list.data, false));
        }

        /** Joins file-ordered local ranges after checking their bounds. / 경계를 검사한 뒤 파일 순서로 놓인 로컬 구간을 결합한다.
         * @param list fragment list payload / 조각 목록 본문
         * @param codestream true for media data and false for referenced metadata / 코드스트림 미디어면 true, 참조 메타데이터이면 false
         * @return bounded reassembled payload / 구간을 제한한 재조립 본문
         * @throws IOException if a fragment escapes its allowed source range / 조각이 허용 원본 구간을 벗어날 때
         */
        private PdfJpxCursor assemble(PdfJpxCursor list, boolean codestream) throws IOException {
            int count = list.u16();
            if (count == 0 || list.remaining() != count * 14) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 fragment count", list.position());
            }
            int[] offsets = new int[count];
            int[] lengths = new int[count];
            int end = 12;
            int total = 0;
            int mediaIndex = 0;
            int limit = codestream ? source.length : metadataEnd;
            int budget = codestream ? PdfFilters.outputLimit() : metadataBytes;
            // 오프셋과 길이를 확인하고 정렬된 미디어 상자를 한 번씩 순회한다.
            for (int i = 0; i < count; i++) {
                PdfInput.checkInterrupted();
                long high = list.u32();
                long offset = list.u32();
                long length = list.u32();
                int external = list.u16();
                if (external != 0) {
                    throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "External PDF JPEG 2000 fragment");
                }
                if (high != 0 || offset < end || offset + length > limit) {
                    throw PdfLexer.error("Invalid PDF JPEG 2000 fragment range", list.position());
                }
                end = (int) (offset + length);
                if (codestream) {
                    // 각 코드스트림 조각은 머리부를 제외한 미디어 본문 안에 있어야 한다.
                    while (mediaIndex < media.size() && media.get(mediaIndex).end() <= offset) {
                        mediaIndex++;
                    }
                    if (mediaIndex == media.size() || offset < media.get(mediaIndex).data.position()
                            || end > media.get(mediaIndex).end()) {
                        throw PdfLexer.error("PDF JPEG 2000 fragment outside media data", list.position());
                    }
                    if (i == 0) {
                        metadataEnd = media.get(mediaIndex).start;
                    }
                }
                if (length > budget - total) {
                    throw PdfLexer.limit("PDF JPEG 2000 fragments exceed their byte limit", list.position());
                }
                offsets[i] = (int) offset;
                lengths[i] = (int) length;
                total += (int) length;
            }
            if (count == 1) {
                return new PdfJpxCursor(source, offsets[0], offsets[0] + lengths[0]);
            }
            if (!codestream) {
                metadataBytes -= total;
            }
            byte[] joined = new byte[total];
            int written = 0;
            // 검증을 모두 마친 조각만 새 버퍼에 복사한다.
            for (int i = 0; i < count; i++) {
                System.arraycopy(source, offsets[i], joined, written, lengths[i]);
                written += lengths[i];
            }
            return new PdfJpxCursor(joined);
        }
    }

    /** One bounded JPEG 2000 box. / 구간을 제한한 JPEG 2000 상자 하나. */
    private static final class Box {
        /** Absolute offset of the header in its input. / 입력 안에서 머리부의 절대 위치. */
        final int start;
        /** Box's four-byte type code. / 상자의 네 바이트 유형 부호. */
        final int type;
        /** Box body without length and type fields. / 길이와 유형 필드를 제외한 상자 본문. */
        final PdfJpxCursor data;

        /** Reads a box including either an ordinary, extended or to-end length. / 일반 길이·확장 길이·끝까지의 길이 중 하나를 포함한 상자를 읽는다.
         * @param parent enclosing byte range / 바깥 바이트 구간
         * @throws PdfException if its size exceeds or underflows its enclosing range / 크기가 바깥 구간을 벗어나거나 너무 작을 때
         */
        Box(PdfJpxCursor parent) throws PdfException {
            start = parent.position();
            long length = parent.u32();
            type = (int) parent.u32();
            if (length == 1) {
                long high = parent.u32();
                length = parent.u32();
                if (high != 0) {
                    throw PdfLexer.limit("PDF JPEG 2000 box exceeds its length limit", start);
                }
            } else if (length == 0) {
                length = parent.remaining() + 8L;
            }
            long payload = length - (parent.position() - start);
            if (payload < 0 || payload > parent.remaining()) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 box length", start);
            }
            data = parent.take((int) payload);
        }

        /** Wraps a reassembled box identified by its cross-reference. / 교차 참조로 식별한 재조립 상자를 감싼다.
         * @param type referenced box type / 참조한 상자 유형
         * @param data assembled box contents / 조립한 상자 내용
         */
        Box(int type, PdfJpxCursor data) {
            this.start = data.position();
            this.type = type;
            this.data = data;
        }

        /** Returns the offset after the box's payload. / 상자 본문 뒤의 위치를 반환한다.
         * @return exclusive end offset / 마지막 바이트 다음 위치
         */
        int end() {
            return data.position() + data.remaining();
        }
    }
}
