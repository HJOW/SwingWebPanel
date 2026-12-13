package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Arrays;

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

    /** Extracts the single contiguous codestream offered by the PDF image input. / PDF 이미지 입력이 제공하는 연속 코드스트림 하나를 꺼낸다.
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
        requireCompatibleBrand(fileType.data);
        PdfJpxCursor header = null;
        PdfJpxCursor stream = null;
        // 파일의 상자들은 부모 구간을 벗어날 수 없고 코드스트림은 머리부 뒤에서 읽는다.
        for (int count = 0; input.remaining() != 0; count++) {
            PdfInput.checkInterrupted();
            if (count == MAX_BOXES) {
                throw PdfLexer.limit("Too many PDF JPEG 2000 boxes", input.position());
            }
            Box box = new Box(input);
            if (box.type == HEADER) {
                if (header != null || stream != null) {
                    throw PdfLexer.error("Duplicate or misplaced PDF JPEG 2000 header", box.data.position());
                }
                header = box.data;
            } else if (box.type == CODESTREAM) {
                if (stream != null) {
                    throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Multiple PDF JPEG 2000 codestreams");
                }
                stream = box.data;
            }
        }
        if (header == null || stream == null || stream.peek16() != SOC) {
            throw PdfLexer.error("Missing PDF JPEG 2000 header or codestream", input.position());
        }
        return readHeader(header, stream);
    }

    /** Gets an independent cursor over the bounded codestream bytes. / 제한한 코드스트림 바이트의 독립 커서를 반환한다.
     * @return codestream cursor ready to read SOC / SOC를 읽을 수 있는 코드스트림 커서
     */
    PdfJpxCursor codestream() {
        return codestream.copy();
    }

    /** Accepts a compatible JP2 or JPX type and checks the complete compatibility list. / 호환하는 JP2 또는 JPX 유형을 받아 전체 호환 목록을 확인한다.
     * @param fileType contents of the ftyp box / ftyp 상자 내용
     * @throws PdfException on missing or unsupported compatibility / 호환 선언 누락 또는 미지원 시
     */
    private static void requireCompatibleBrand(PdfJpxCursor fileType) throws PdfException {
        int major = (int) fileType.u32();
        fileType.u32();
        boolean compatible = major == JP2 || major == JPX || major == JPX_BASELINE;
        // 호환 목록 항목은 각각 네 바이트이며 마지막 항목까지 형식을 확인한다.
        while (fileType.remaining() != 0) {
            int brand = (int) fileType.u32();
            compatible |= brand == JP2 || brand == JPX || brand == JPX_BASELINE;
        }
        if (!compatible) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF JPEG 2000 file type");
        }
    }

    /** Reads required image metadata and component depths from the container header. / 컨테이너 머리부에서 필수 이미지 메타데이터와 성분 깊이를 읽는다.
     * @param header contents of the jp2h box / jp2h 상자 내용
     * @param stream validated codestream range / 검증한 코드스트림 구간
     * @return bounded container data / 구간을 제한한 컨테이너 데이터
     * @throws IOException if the declaring boxes are malformed or oversized / 선언 상자가 잘못되거나 너무 클 때
     */
    private static PdfJpxContainer readHeader(PdfJpxCursor header, PdfJpxCursor stream) throws IOException {
        Box image = new Box(header);
        if (image.type != IMAGE_HEADER || image.data.remaining() != 14) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 image header", image.data.position());
        }
        long height = image.data.u32();
        long width = image.data.u32();
        int count = image.data.u16();
        int uniform = image.data.u8();
        int compression = image.data.u8();
        int unknownColour = image.data.u8();
        int intellectualProperty = image.data.u8();
        if (width == 0 || height == 0 || count == 0 || compression != 7 || unknownColour > 1 || intellectualProperty > 1) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 image dimensions or header flags", image.data.position());
        }
        if (width > MAX_SIDE || height > MAX_SIDE || count > MAX_COMPONENTS) {
            throw PdfLexer.limit("PDF JPEG 2000 dimensions exceed their limits", image.data.position());
        }
        int[] depths = new int[count];
        Arrays.fill(depths, uniform);
        boolean foundDepths = false;
        PdfJpxMetadata metadata = new PdfJpxMetadata();
        // 공통 깊이가 없는 경우에만 각 성분의 원래 부호 있는 필드를 읽는다.
        for (int boxes = 0; header.remaining() != 0; boxes++) {
            PdfInput.checkInterrupted();
            if (boxes == MAX_BOXES) {
                throw PdfLexer.limit("Too many PDF JPEG 2000 header boxes", header.position());
            }
            Box box = new Box(header);
            if (box.type == IMAGE_HEADER) {
                throw PdfLexer.error("Duplicate PDF JPEG 2000 image header", box.data.position());
            }
            if (box.type == COMPONENT_BITS) {
                if (foundDepths || uniform != 255 || box.data.remaining() != count) {
                    throw PdfLexer.error("Invalid PDF JPEG 2000 component depths box", box.data.position());
                }
                // 깊이 필드는 이미지 성분마다 한 바이트씩 존재한다.
                for (int i = 0; i < count; i++) {
                    depths[i] = box.data.u8();
                }
                foundDepths = true;
            } else {
                metadata.read(box.type, box.data);
            }
        }
        if (uniform == 255 && !foundDepths) {
            throw PdfLexer.error("Missing PDF JPEG 2000 component depths box", header.position());
        }
        // 플래그 아래의 7비트는 성분 정밀도에서 하나를 뺀 값이다.
        for (int depth : depths) {
            if ((depth & 127) >= 38) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 component precision", header.position());
            }
        }
        metadata.validate(count);
        return new PdfJpxContainer(stream, (int) width, (int) height, depths, metadata);
    }

    /** Converts a four-character box code to its big-endian integer. / 네 글자 상자 부호를 상위 바이트 우선 정수로 바꾼다.
     * @param name four ASCII characters / ASCII 네 글자
     * @return box code / 상자 부호
     */
    static int code(String name) {
        return name.charAt(0) << 24 | name.charAt(1) << 16 | name.charAt(2) << 8 | name.charAt(3);
    }

    /** One bounded JPEG 2000 box. / 구간을 제한한 JPEG 2000 상자 하나. */
    private static final class Box {
        /** Box's four-byte type code. / 상자의 네 바이트 유형 부호. */
        final int type;
        /** Box body without length and type fields. / 길이와 유형 필드를 제외한 상자 본문. */
        final PdfJpxCursor data;

        /** Reads a box including either an ordinary, extended or to-end length. / 일반 길이·확장 길이·끝까지의 길이 중 하나를 포함한 상자를 읽는다.
         * @param parent enclosing byte range / 바깥 바이트 구간
         * @throws PdfException if its size exceeds or underflows its enclosing range / 크기가 바깥 구간을 벗어나거나 너무 작을 때
         */
        Box(PdfJpxCursor parent) throws PdfException {
            int start = parent.position();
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
    }
}
