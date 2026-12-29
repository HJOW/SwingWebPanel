#define WIN32_LEAN_AND_MEAN
#define NOMINMAX
#include <windows.h>
#include <mfapi.h>
#include <mfidl.h>
#include <mfreadwrite.h>
#include <jni.h>
#include <mferror.h>
#include <shlwapi.h>
#include <wrl/client.h>
#include <new>
using Microsoft::WRL::ComPtr;

namespace {
/** Resolves one optional Media Foundation entry point. / 선택 Media Foundation 함수를 하나 찾는다. */
template<class T> T symbol(HMODULE module, const char *name) {
    FARPROC proc = module ? GetProcAddress(module, name) : nullptr;
    T result;
    static_assert(sizeof(result) == sizeof(proc), "function pointer width");
    memcpy(&result, &proc, sizeof(result));
    return result;
}

/** Pairs COM and MF startup on the calling thread. / 호출 스레드에서 COM과 MF를 시작하고 해제한다. */
class MediaPlatform {
    HRESULT apartment;
    HMODULE platform;
    HMODULE reader;
    decltype(&MFShutdown) shutdown;
    bool started;
public:
    decltype(&MFTEnumEx) enumerate;
    decltype(&MFCreateSourceReaderFromByteStream) open;
    decltype(&MFCreateMFByteStreamOnStream) stream;
    decltype(&MFCreateAttributes) attributes;
    decltype(&MFCreateMediaType) type;

    /** Delays system imports until media is requested. / 미디어 요청 시에만 시스템 DLL을 로드한다. */
    MediaPlatform() : apartment(CoInitializeEx(nullptr, COINIT_MULTITHREADED)),
            platform(LoadLibraryExW(L"mfplat.dll", nullptr, LOAD_LIBRARY_SEARCH_SYSTEM32)),
            reader(LoadLibraryExW(L"mfreadwrite.dll", nullptr, LOAD_LIBRARY_SEARCH_SYSTEM32)),
            shutdown(symbol<decltype(&MFShutdown)>(platform, "MFShutdown")), started(false),
            enumerate(symbol<decltype(&MFTEnumEx)>(platform, "MFTEnumEx")),
            open(symbol<decltype(&MFCreateSourceReaderFromByteStream)>(reader, "MFCreateSourceReaderFromByteStream")),
            stream(symbol<decltype(&MFCreateMFByteStreamOnStream)>(platform, "MFCreateMFByteStreamOnStream")),
            attributes(symbol<decltype(&MFCreateAttributes)>(platform, "MFCreateAttributes")),
            type(symbol<decltype(&MFCreateMediaType)>(platform, "MFCreateMediaType")) {
        auto startup = symbol<decltype(&MFStartup)>(platform, "MFStartup");
        // 이미 다른 아파트로 초기화된 스레드의 COM 소유권은 가져오지 않는다.
        if ((SUCCEEDED(apartment) || apartment == RPC_E_CHANGED_MODE) && startup && shutdown
                && open && enumerate && stream && attributes && type) {
            started = SUCCEEDED(startup(MF_VERSION, MFSTARTUP_NOSOCKET));
        }
    }

    /** Releases only successfully acquired services. / 획득한 서비스만 해제한다. */
    ~MediaPlatform() {
        if (started) shutdown();
        if (reader) FreeLibrary(reader);
        if (platform) FreeLibrary(platform);
        if (SUCCEEDED(apartment)) CoUninitialize();
    }

    MediaPlatform(const MediaPlatform &) = delete;
    MediaPlatform &operator=(const MediaPlatform &) = delete;

    /** Checks startup status. / 초기화 성공 여부를 확인한다. */
    bool ready() const { return started; }

    /** Queries decoders for one input subtype without instantiating them.
     * 특정 입력 형식의 디코더를 생성하지 않고 등록 상태만 확인한다. */
    bool supports(const GUID &subtype, bool video) const {
        MFT_REGISTER_TYPE_INFO input = { video ? MFMediaType_Video : MFMediaType_Audio, subtype };
        IMFActivate **items = nullptr;
        UINT32 count = 0;
        HRESULT hr = enumerate(video ? MFT_CATEGORY_VIDEO_DECODER : MFT_CATEGORY_AUDIO_DECODER,
                MFT_ENUM_FLAG_ALL | MFT_ENUM_FLAG_SORTANDFILTER, &input, nullptr, &items, &count);
        if (FAILED(hr)) return false;
        // 열거 결과마다 별도 COM 참조가 있다.
        for (UINT32 i = 0; i < count; ++i) items[i]->Release();
        CoTaskMemFree(items);
        return count != 0;
    }
};
}

/** Reports installed decoder flags, not a guarantee about a particular stream.
 * 설치된 디코더 비트만 반환한다. 개별 스트림은 실제로 열어 검사한다. */
extern "C" JNIEXPORT jint JNICALL
Java_org_duckdns_hjow_swingwebpanel_nativebridge_NativeBridgeLoader_windowsDecoders(JNIEnv *, jclass) {
    MediaPlatform media;
    if (!media.ready()) return 0;
    const GUID *formats[] = { &MFVideoFormat_H264, &MFVideoFormat_HEVC, &MFVideoFormat_VP80,
        &MFVideoFormat_VP90, &MFVideoFormat_AV1, &MFAudioFormat_AAC, &MFAudioFormat_Opus,
        &MFAudioFormat_Vorbis, &MFAudioFormat_MP3, &MFAudioFormat_FLAC };
    jint flags = 0;
    // 앞 다섯 항목은 영상, 나머지는 함께 재생할 음성 코덱이다.
    for (int i = 0; i < 10; ++i) {
        if (media.supports(*formats[i], i < 5)) flags |= 1 << i;
    }
    return flags;
}

namespace {
#define CHECK_MEDIA(expr) do { HRESULT status_ = (expr); if (FAILED(status_)) return status_; } while (0)

/** One synchronous reader per owning media thread. No raw handles cross JNI.
 * 미디어 소유 스레드마다 동기 판독기를 하나 두며 JNI로 포인터를 전달하지 않는다. */
class Movie {
    MediaPlatform media;
    ComPtr<IMFSourceReader> video;
    ComPtr<IMFSourceReader> audio;
    ComPtr<IMFMediaBuffer> block;
    LONGLONG audioStart = 0;
    LONGLONG nextFrame = 0;
    bool audioDone = false;
    ComPtr<IMFSample> current;
    LONGLONG start = -1;
    LONGLONG end = -1;
    LONG stride = 0;
    /** Coded frame height and visible origin. / 저장 프레임 높이와 유효 영상 시작점이다. */
    UINT32 rows = 0, left = 0, top = 0;
    bool tenBit = false;
    bool bt709 = true;
    bool full = false;
    DWORD videoId = static_cast<DWORD>(MF_SOURCE_READER_FIRST_VIDEO_STREAM);

    /** Wraps browser data in a local stream without invoking a URL resolver.
     * URL 해석기를 호출하지 않고 브라우저의 데이터를 지역 스트림으로 감싼다. */
    HRESULT input(JNIEnv *env, jbyteArray bytes, jstring file, IStream **out) {
        if (file) {
            const jsize size = env->GetStringLength(file);
            if (size < 1 || size >= 32767) return E_INVALIDARG;
            WCHAR *name = new (std::nothrow) WCHAR[size + 1];
            if (!name) return E_OUTOFMEMORY;
            env->GetStringRegion(file, 0, size, reinterpret_cast<jchar *>(name));
            name[size] = 0;
            HRESULT result = SHCreateStreamOnFileEx(name, STGM_READ | STGM_SHARE_DENY_WRITE,
                    FILE_ATTRIBUTE_NORMAL, FALSE, nullptr, out);
            delete[] name;
            return result;
        }
        if (!bytes) return E_INVALIDARG;
        jsize length = env->GetArrayLength(bytes);
        jbyte *data = env->GetByteArrayElements(bytes, nullptr);
        if (!data) return E_OUTOFMEMORY;
        *out = SHCreateMemStream(reinterpret_cast<const BYTE *>(data), length);
        env->ReleaseByteArrayElements(bytes, data, JNI_ABORT);
        return *out ? S_OK : E_OUTOFMEMORY;
    }

    /** Opens a separate audio cursor for independent video sampling.
     * 프레임 조회와 독립된 오디오 위치를 유지하기 위해 별도 판독기를 연다. */
    HRESULT configureAudio(JNIEnv *env, jbyteArray bytes, jstring file) {
        const DWORD id = static_cast<DWORD>(MF_SOURCE_READER_FIRST_AUDIO_STREAM);
        ComPtr<IMFMediaType> coded;
        CHECK_MEDIA(video->GetNativeMediaType(id, 0, &coded));
        ComPtr<IStream> source;
        ComPtr<IMFByteStream> stream;
        CHECK_MEDIA(input(env, bytes, file, &source));
        CHECK_MEDIA(media.stream(source.Get(), &stream));
        CHECK_MEDIA(media.open(stream.Get(), nullptr, &audio));
        CHECK_MEDIA(audio->SetStreamSelection(static_cast<DWORD>(MF_SOURCE_READER_ALL_STREAMS), FALSE));
        CHECK_MEDIA(audio->SetStreamSelection(id, TRUE));
        ComPtr<IMFMediaType> pcm, actual;
        CHECK_MEDIA(media.type(&pcm));
        CHECK_MEDIA(pcm->SetGUID(MF_MT_MAJOR_TYPE, MFMediaType_Audio));
        CHECK_MEDIA(pcm->SetGUID(MF_MT_SUBTYPE, MFAudioFormat_PCM));
        CHECK_MEDIA(pcm->SetUINT32(MF_MT_AUDIO_BITS_PER_SAMPLE, 16));
        CHECK_MEDIA(audio->SetCurrentMediaType(id, nullptr, pcm.Get()));
        CHECK_MEDIA(audio->GetCurrentMediaType(id, &actual));
        UINT32 bits = 0;
        CHECK_MEDIA(actual->GetUINT32(MF_MT_AUDIO_BITS_PER_SAMPLE, &bits));
        CHECK_MEDIA(actual->GetUINT32(MF_MT_AUDIO_SAMPLES_PER_SECOND, &rate));
        CHECK_MEDIA(actual->GetUINT32(MF_MT_AUDIO_NUM_CHANNELS, &channels));
        if (bits != 16 || !rate || rate > 384000 || !channels || channels > 8) return MF_E_INVALIDMEDIATYPE;
        return S_OK;
    }

    /** Obtains a timestamped PCM block and keeps unconsumed frames for the next read.
     * PCM 블록 시각을 구하고 아직 읽지 않은 프레임은 다음 호출을 위해 보관한다. */
    HRESULT nextBlock() {
        DWORD flags = 0;
        LONGLONG time = 0;
        ComPtr<IMFSample> sample;
        CHECK_MEDIA(audio->ReadSample(static_cast<DWORD>(MF_SOURCE_READER_FIRST_AUDIO_STREAM),
                0, nullptr, &flags, &time, &sample));
        if (flags & (MF_SOURCE_READERF_ERROR | MF_SOURCE_READERF_CURRENTMEDIATYPECHANGED)) return MF_E_INVALIDMEDIATYPE;
        if (flags & MF_SOURCE_READERF_ENDOFSTREAM) audioDone = true;
        if (sample) {
            if (time < -100000000LL || time > duration + 100000000LL) return MF_E_INVALID_FILE_FORMAT;
            audioStart = (time * rate + (time < 0 ? -5000000 : 5000000)) / 10000000;
            CHECK_MEDIA(sample->ConvertToContiguousBuffer(&block));
        }
        return S_OK;
    }

    static int channel(double value) {
        return value < 0 ? 0 : value > 1 ? 255 : int(value * 255 + 0.5);
    }

    /** Reads a centered 4:2:0 chroma component with 3:1 bilinear weights.
     * 중심 정렬된 4:2:0 색차를 3:1 가중치로 보간한다. */
    static double chroma(const WORD *a, const WORD *b, int x, int neighbor) {
        return (9 * (a[x] >> 6) + 3 * (a[neighbor] >> 6) + 3 * (b[x] >> 6)
                + (b[neighbor] >> 6)) / 16.0;
    }

    /** Converts system-decoded P010 samples using the SDR display matrix.
     * 시스템이 복호한 P010 표본을 SDR 표시 행렬로 변환한다. */
    HRESULT convertP010(JNIEnv *env, jintArray output, const BYTE *base, DWORD size) {
        if (UINT64(stride) * (rows + rows / 2) > size) return MF_E_BUFFERTOOSMALL;
        const BYTE *uv = base + UINT64(stride) * (rows + top / 2) + left * 2;
        base += UINT64(stride) * top + left * 2;
        const double kr = bt709 ? 0.2126 : 0.299;
        const double kb = bt709 ? 0.0722 : 0.114;
        jint *out = new (std::nothrow) jint[width];
        if (!out) return E_OUTOFMEMORY;
        // 행과 열 가장자리에서는 인접 색차 표본을 같은 칸으로 제한한다.
        for (int y = 0; y < int(height); ++y) {
            int cy = y / 2, fy = cy + ((y & 1) ? 1 : -1);
            if (fy < 0 || fy >= int(height / 2)) fy = cy;
            const WORD *luma = reinterpret_cast<const WORD *>(base + UINT64(stride) * y);
            const WORD *a = reinterpret_cast<const WORD *>(uv + UINT64(stride) * cy);
            const WORD *b = reinterpret_cast<const WORD *>(uv + UINT64(stride) * fy);
            // 하위 6비트는 P010의 정렬용 비트이므로 계산에서 제거한다.
            for (int x = 0; x < int(width); ++x) {
                int cx = x & ~1, fx = cx + ((x & 1) ? 2 : -2);
                if (fx < 0 || fx >= int(width)) fx = cx;
                double yy = ((luma[x] >> 6) - (full ? 0 : 64)) / (full ? 1023.0 : 876.0);
                double cb = (chroma(a, b, cx, fx) - 512) / (full ? 1023.0 : 896.0);
                double cr = (chroma(a + 1, b + 1, cx, fx) - 512) / (full ? 1023.0 : 896.0);
                double r = yy + 2 * (1 - kr) * cr;
                double blue = yy + 2 * (1 - kb) * cb;
                double g = (yy - kr * r - kb * blue) / (1 - kr - kb);
                out[x] = channel(r) << 16 | channel(g) << 8 | channel(blue);
            }
            env->SetIntArrayRegion(output, y * width, width, out);
            if (env->ExceptionCheck()) break;
        }
        delete[] out;
        return env->ExceptionCheck() ? E_FAIL : S_OK;
    }

    /** Selects just the video stream and obtains the actual RGB output dimensions.
     * 영상 스트림만 선택하고 RGB 출력의 실제 크기를 얻는다. */
    HRESULT configure() {
        const DWORD id = videoId;
        ComPtr<IMFMediaType> rgb;
        CHECK_MEDIA(video->SetStreamSelection(static_cast<DWORD>(MF_SOURCE_READER_ALL_STREAMS), FALSE));
        CHECK_MEDIA(video->SetStreamSelection(id, TRUE));
        // 이전에 RGB32로 협상한 트랙을 다시 열 때 중복 형식 설정을 피한다.
        if (SUCCEEDED(inspectOutput())) return S_OK;
        CHECK_MEDIA(media.type(&rgb));
        CHECK_MEDIA(rgb->SetGUID(MF_MT_MAJOR_TYPE, MFMediaType_Video));
        CHECK_MEDIA(rgb->SetGUID(MF_MT_SUBTYPE, tenBit ? MFVideoFormat_P010 : MFVideoFormat_RGB32));
        CHECK_MEDIA(video->SetCurrentMediaType(id, nullptr, rgb.Get()));
        return inspectOutput();
    }

    /** Rechecks layout after a decoder reports a new output format.
     * 디코더가 출력 변경을 알리면 형식과 보폭을 다시 검사한다. */
    HRESULT inspectOutput() {
        ComPtr<IMFMediaType> format;
        CHECK_MEDIA(video->GetCurrentMediaType(videoId, &format));
        GUID subtype = {};
        CHECK_MEDIA(format->GetGUID(MF_MT_SUBTYPE, &subtype));
        if (subtype != (tenBit ? MFVideoFormat_P010 : MFVideoFormat_RGB32)) return MF_E_INVALIDMEDIATYPE;
        if (tenBit) {
            UINT32 matrix = MFVideoTransferMatrix_BT709, range = MFNominalRange_16_235;
            format->GetUINT32(MF_MT_YUV_MATRIX, &matrix);
            format->GetUINT32(MF_MT_VIDEO_NOMINAL_RANGE, &range);
            bt709 = matrix != MFVideoTransferMatrix_BT601;
            full = range == MFNominalRange_0_255;
        }
        CHECK_MEDIA(MFGetAttributeSize(format.Get(), MF_MT_FRAME_SIZE, &width, &height));
        // 복호 전에 곱셈 범위와 Java 배열의 크기를 제한한다.
        if (!width || !height || UINT64(width) * height > 64000000) return MF_E_INVALIDMEDIATYPE;
        UINT32 row = 0;
        LONG minimum = LONG(width * (tenBit ? 2 : 4));
        stride = SUCCEEDED(format->GetUINT32(MF_MT_DEFAULT_STRIDE, &row)) ? LONG(row) : minimum;
        if (stride == LONG_MIN || labs(stride) < minimum) return MF_E_INVALIDMEDIATYPE;
        rows = height;
        left = top = 0;
        MFVideoArea area = {};
        UINT32 actual = 0;
        HRESULT aperture = format->GetBlob(MF_MT_MINIMUM_DISPLAY_APERTURE,
                reinterpret_cast<UINT8 *>(&area), sizeof(area), &actual);
        // 디코더의 정렬 패딩이 달라져도 표시할 영역이 같으면 같은 해상도다.
        if (SUCCEEDED(aperture)) {
            if (actual != sizeof(area) || area.OffsetX.value < 0 || area.OffsetY.value < 0
                    || area.OffsetX.fract || area.OffsetY.fract || area.Area.cx <= 0 || area.Area.cy <= 0)
                return MF_E_INVALIDMEDIATYPE;
            left = UINT32(area.OffsetX.value);
            top = UINT32(area.OffsetY.value);
            if (left >= width || top >= height || UINT32(area.Area.cx) > width - left
                    || UINT32(area.Area.cy) > height - top) return MF_E_INVALIDMEDIATYPE;
            width = UINT32(area.Area.cx);
            height = UINT32(area.Area.cy);
        } else if (aperture != MF_E_ATTRIBUTENOTFOUND) return MF_E_INVALIDMEDIATYPE;
        if (tenBit && (stride < 0 || (width | height | rows | left | top | stride) % 2 != 0)) return MF_E_INVALIDMEDIATYPE;
        return S_OK;
    }

    /** Finds the frame at a timestamp, seeking backwards to a keyframe when needed.
     * 필요한 경우 키 프레임으로 되돌아가 요청 시각의 화면을 찾는다. */
    HRESULT advance(LONGLONG target) {
        const DWORD id = videoId;
        if (current && start <= target && target < end) return S_OK;
        // 역방향이나 긴 이동은 판독기의 탐색 기능을 사용한다.
        if (target < start || target - end > 10000000LL) {
            PROPVARIANT pos = {};
            pos.vt = VT_I8;
            pos.hVal.QuadPart = target;
            CHECK_MEDIA(video->SetCurrentPosition(GUID_NULL, pos));
            current.Reset();
        }
        // 시스템은 목표보다 앞선 키 프레임을 반환할 수 있어 표시할 시각까지 읽는다.
        for (int attempts = 0; attempts < 4096; ++attempts) {
            DWORD flags = 0;
            LONGLONG timestamp = 0;
            ComPtr<IMFSample> next;
            CHECK_MEDIA(video->ReadSample(id, 0, nullptr, &flags, &timestamp, &next));
            if (flags & MF_SOURCE_READERF_ERROR) return MF_E_INVALID_FILE_FORMAT;
            if (flags & MF_SOURCE_READERF_CURRENTMEDIATYPECHANGED) {
                // 첫 복호 때 드라이버가 보폭이나 출력 속성을 확정하기도 한다.
                UINT32 oldWidth = width, oldHeight = height;
                CHECK_MEDIA(inspectOutput());
                if (width != oldWidth || height != oldHeight) return MF_E_INVALIDMEDIATYPE;
            }
            if (next) {
                LONGLONG interval = 0;
                if (FAILED(next->GetSampleDuration(&interval)) || interval <= 0) interval = 1;
                if (timestamp < 0) timestamp = 0;
                if (timestamp > LLONG_MAX - interval) return E_INVALIDARG;
                current = next;
                start = timestamp;
                end = start + interval;
                if (target < end) return S_OK;
            }
            if (flags & MF_SOURCE_READERF_ENDOFSTREAM) return current ? S_OK : MF_E_END_OF_STREAM;
        }
        return MF_E_INVALID_FILE_FORMAT;
    }

public:
    UINT32 width = 0;
    UINT32 height = 0;
    LONGLONG duration = 0;
    UINT32 rate = 0;
    UINT32 channels = 0;

    /** Finds a video stream by its order among video tracks. / 영상 트랙 안의 순서로 스트림을 찾는다. */
    HRESULT selectVideo(int index) {
        if (index < 0 || index >= 64) return MF_E_INVALIDSTREAMNUMBER;
        // 소스 판독기의 스트림 번호에는 오디오도 포함되어 있다.
        for (DWORD i = 0; i < 128; ++i) {
            ComPtr<IMFMediaType> type;
            GUID kind;
            CHECK_MEDIA(video->GetNativeMediaType(i, 0, &type));
            CHECK_MEDIA(type->GetMajorType(&kind));
            if (kind != MFMediaType_Video || index-- != 0) continue;
            CHECK_MEDIA(video->Flush(static_cast<DWORD>(MF_SOURCE_READER_ALL_STREAMS)));
            videoId = i;
            current.Reset();
            start = end = -1;
            CHECK_MEDIA(configure());
            PROPVARIANT pos = {};
            pos.vt = VT_I8;
            CHECK_MEDIA(video->SetCurrentPosition(GUID_NULL, pos));
            return advance(0);
        }
        return MF_E_INVALIDSTREAMNUMBER;
    }

    /** Creates the byte stream, decoder and format converter. / 바이트 스트림과 디코더, 형식 변환기를 만든다. */
    HRESULT load(JNIEnv *env, jbyteArray bytes, jstring file, bool requestP010) {
        tenBit = requestP010;
        if (!media.ready()) return MF_E_PLATFORM_NOT_INITIALIZED;
        ComPtr<IStream> source;
        ComPtr<IMFByteStream> stream;
        ComPtr<IMFAttributes> attrs;
        CHECK_MEDIA(input(env, bytes, file, &source));
        CHECK_MEDIA(media.stream(source.Get(), &stream));
        CHECK_MEDIA(media.attributes(&attrs, 1));
        CHECK_MEDIA(attrs->SetUINT32(MF_SOURCE_READER_ENABLE_VIDEO_PROCESSING, TRUE));
        CHECK_MEDIA(media.open(stream.Get(), attrs.Get(), &video));
        PROPVARIANT value = {};
        // 조립 중인 부분 스트림은 첫 장이 나오더라도 이후 탐색과 트랙 전환이 불가능할 수 있다.
        HRESULT caps = video->GetPresentationAttribute(static_cast<DWORD>(MF_SOURCE_READER_MEDIASOURCE),
                MF_SOURCE_READER_MEDIASOURCE_CHARACTERISTICS, &value);
        bool cannotSeek = SUCCEEDED(caps) && value.vt == VT_UI4 && !(value.ulVal & MFMEDIASOURCE_CAN_SEEK);
        PropVariantClear(&value);
        if (cannotSeek) return MF_E_UNSUPPORTED_BYTESTREAM_TYPE;
        HRESULT durationResult = video->GetPresentationAttribute(
                static_cast<DWORD>(MF_SOURCE_READER_MEDIASOURCE), MF_PD_DURATION, &value);
        // 길이가 정해지지 않은 녹화·조립 중인 스트림은 이 판독기가 탐색할 수 없다.
        if (durationResult == MF_E_ATTRIBUTENOTFOUND) return MF_E_UNSUPPORTED_BYTESTREAM_TYPE;
        CHECK_MEDIA(durationResult);
        if (value.vt == VT_UI8 && value.uhVal.QuadPart <= LLONG_MAX) duration = value.uhVal.QuadPart;
        PropVariantClear(&value);
        // 시각과 샘플레이트의 곱셈이 범위를 벗어나는 잘못된 길이를 거부한다.
        if (duration <= 0 || duration > LLONG_MAX / 384000 - 100000001LL) return MF_E_INVALID_FILE_FORMAT;
        CHECK_MEDIA(configure());
        // 판독기가 실제로 첫 화면을 제공해야 이 소스를 선택한다. 미지원이면 호출자가 대체한다.
        CHECK_MEDIA(advance(0));
        HRESULT hr = configureAudio(env, bytes, file);
        if (FAILED(hr)) {
            // 음성 트랙이 없거나 시스템에 맞는 디코더가 없으면 영상 시간축을 유지한다.
            if (hr != MF_E_INVALIDSTREAMNUMBER && hr != MF_E_INVALIDMEDIATYPE
                    && hr != MF_E_TOPO_CODEC_NOT_FOUND && hr != MF_E_NO_MORE_TYPES) return hr;
            audio.Reset();
            rate = channels = 0;
        }
        return S_OK;
    }

    /** Reads aligned signed PCM, padding gaps and the silent tail.
     * 샘플 위치에 맞춰 부호 있는 PCM을 읽고 중간과 끝의 공백을 무음으로 채운다. */
    HRESULT read(JNIEnv *env, LONGLONG position, jbyteArray out, jint offset, jint length) {
        if (!audio || !out || position < 0 || position > (duration * rate + 9999999) / 10000000
                || offset < 0 || length < 0 || length > env->GetArrayLength(out) - offset) return E_INVALIDARG;
        const jint align = jint(channels) * 2;
        if (length % align) return E_INVALIDARG;
        if (nextFrame != position) {
            // 탐색 직전 구간도 읽어 오디오 코덱의 시작 지연을 보정한다.
            PROPVARIANT seek = {};
            seek.vt = VT_I8;
            seek.hVal.QuadPart = position > rate ? (position - rate) * 10000000 / rate : 0;
            CHECK_MEDIA(audio->SetCurrentPosition(GUID_NULL, seek));
            block.Reset();
            audioDone = false;
            nextFrame = position;
        }
        int empty = 0;
        // 앞서 읽은 블록의 남은 프레임을 우선 소비한다.
        while (length > 0) {
            if (!block && !audioDone) {
                if (++empty > 4096) return MF_E_INVALID_FILE_FORMAT;
                CHECK_MEDIA(nextBlock());
                if (!block) continue;
            }
            if (!block || audioStart > nextFrame) {
                jbyte zero[4096] = {};
                jint gap = (length < 4096 ? length : 4096) / align;
                if (block && audioStart - nextFrame < gap) gap = jint(audioStart - nextFrame);
                env->SetByteArrayRegion(out, offset, gap * align, zero);
                if (env->ExceptionCheck()) return E_FAIL;
                length -= gap * align;
                offset += gap * align;
                nextFrame += gap;
                continue;
            }
            BYTE *base = nullptr;
            DWORD size = 0;
            CHECK_MEDIA(block->Lock(&base, nullptr, &size));
            LONGLONG skip = (nextFrame - audioStart) * align;
            jint take = 0;
            if (skip < size) {
                DWORD available = size - DWORD(skip);
                take = available < DWORD(length) ? jint(available) : length;
                take -= take % align;
                env->SetByteArrayRegion(out, offset, take, reinterpret_cast<jbyte *>(base + skip));
            }
            block->Unlock();
            if (env->ExceptionCheck()) return E_FAIL;
            if (size % align) return MF_E_INVALID_FILE_FORMAT;
            if (skip + take >= size) block.Reset();
            if (take > 0) empty = 0;
            nextFrame += take / align;
            offset += take;
            length -= take;
        }
        return S_OK;
    }

    /** Copies one frame as packed BGRX rows for TYPE_INT_RGB.
     * TYPE_INT_RGB용 BGRX 행으로 화면을 복사한다. */
    HRESULT frame(JNIEnv *env, LONGLONG target, jintArray pixels) {
        if (!pixels || target < 0 || target > duration || UINT32(env->GetArrayLength(pixels)) != width * height) {
            return E_INVALIDARG;
        }
        CHECK_MEDIA(advance(target));
        ComPtr<IMFMediaBuffer> buffer;
        CHECK_MEDIA(current->ConvertToContiguousBuffer(&buffer));
        BYTE *base = nullptr;
        DWORD length = 0;
        CHECK_MEDIA(buffer->Lock(&base, nullptr, &length));
        HRESULT hr = S_OK;
        // 음수 보폭은 아래에서 위로 저장된 영상이다. 잠금 길이 밖의 화소는 읽지 않는다.
        UINT64 row = labs(stride);
        if (tenBit) {
            hr = convertP010(env, pixels, base, length);
        } else if (row * (stride < 0 ? rows - top - 1 : top + height - 1) + (left + width) * 4 > length || row % 4 != 0) {
            hr = MF_E_BUFFERTOOSMALL;
        } else {
            // 바이트 순서가 같은 두 플랫폼에서 정수 행을 그대로 전달한다.
            for (UINT32 y = 0; y < height; ++y) {
                UINT64 offset = row * (stride < 0 ? rows - top - 1 - y : top + y) + left * 4;
                env->SetIntArrayRegion(pixels, y * width, width, reinterpret_cast<jint *>(base + offset));
                if (env->ExceptionCheck()) { hr = E_FAIL; break; }
            }
        }
        buffer->Unlock();
        return hr;
    }
};

/** Valid only on the Java media owner thread. / 자바 미디어 소유 스레드에서만 유효하다. */
thread_local Movie *active = nullptr;
}

/** Opens one stream and returns dimensions and duration. / 스트림을 열고 크기와 길이를 알린다. */
extern "C" JNIEXPORT jint JNICALL
Java_org_duckdns_hjow_swingwebpanel_nativebridge_NativeBridgeLoader_windowsOpen(
        JNIEnv *env, jclass, jbyteArray bytes, jstring file, jlongArray meta) {
    if (active || !meta || env->GetArrayLength(meta) < 5 || (!!file == !!bytes)) return E_INVALIDARG;
    Movie *movie = new (std::nothrow) Movie();
    if (!movie) return E_OUTOFMEMORY;
    jlong request = 0;
    if (env->GetArrayLength(meta) > 5) env->GetLongArrayRegion(meta, 5, 1, &request);
    HRESULT hr = movie->load(env, bytes, file, request == 10);
    if (FAILED(hr)) {
        delete movie;
        return hr;
    }
    jlong values[] = { movie->width, movie->height, movie->duration, movie->rate, movie->channels };
    env->SetLongArrayRegion(meta, 0, 5, values);
    active = movie;
    return S_OK;
}

/** Reads a frame on its owning thread. / 소유 스레드에서 화면을 읽는다. */
extern "C" JNIEXPORT jint JNICALL
Java_org_duckdns_hjow_swingwebpanel_nativebridge_NativeBridgeLoader_windowsFrame(
        JNIEnv *env, jclass, jlong target, jintArray pixels) {
    return active ? active->frame(env, target, pixels) : E_UNEXPECTED;
}

/** Copies interleaved PCM on the media thread. / 미디어 스레드에서 채널 교차 PCM을 복사한다. */
extern "C" JNIEXPORT jint JNICALL
Java_org_duckdns_hjow_swingwebpanel_nativebridge_NativeBridgeLoader_windowsAudio(
        JNIEnv *env, jclass, jlong position, jbyteArray output, jint offset, jint length) {
    return active ? active->read(env, position, output, offset, length) : E_UNEXPECTED;
}

/** Releases the reader before shutting down its media platform. / 플랫폼보다 판독기를 먼저 해제한다. */
extern "C" JNIEXPORT void JNICALL
Java_org_duckdns_hjow_swingwebpanel_nativebridge_NativeBridgeLoader_windowsClose(JNIEnv *, jclass) {
    delete active;
    active = nullptr;
}

/** Selects a video track without changing the audio reader. / 음성 판독기를 그대로 두고 영상만 전환한다. */
extern "C" JNIEXPORT jint JNICALL
Java_org_duckdns_hjow_swingwebpanel_nativebridge_NativeBridgeLoader_windowsSelect(
        JNIEnv *env, jclass, jint index, jlongArray meta) {
    if (!active || !meta || env->GetArrayLength(meta) < 2) return E_INVALIDARG;
    CHECK_MEDIA(active->selectVideo(index));
    jlong size[] = { active->width, active->height };
    env->SetLongArrayRegion(meta, 0, 2, size);
    return S_OK;
}
