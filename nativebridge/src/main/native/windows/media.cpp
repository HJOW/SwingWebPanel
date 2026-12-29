#define WIN32_LEAN_AND_MEAN
#define NOMINMAX
#include <windows.h>
#include <mfapi.h>
#include <mfidl.h>
#include <mfreadwrite.h>
#include <jni.h>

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

    /** Delays system imports until media is requested. / 미디어 요청 시에만 시스템 DLL을 로드한다. */
    MediaPlatform() : apartment(CoInitializeEx(nullptr, COINIT_MULTITHREADED)),
            platform(LoadLibraryExW(L"mfplat.dll", nullptr, LOAD_LIBRARY_SEARCH_SYSTEM32)),
            reader(LoadLibraryExW(L"mfreadwrite.dll", nullptr, LOAD_LIBRARY_SEARCH_SYSTEM32)),
            shutdown(symbol<decltype(&MFShutdown)>(platform, "MFShutdown")), started(false),
            enumerate(symbol<decltype(&MFTEnumEx)>(platform, "MFTEnumEx")),
            open(symbol<decltype(&MFCreateSourceReaderFromByteStream)>(reader, "MFCreateSourceReaderFromByteStream")) {
        auto startup = symbol<decltype(&MFStartup)>(platform, "MFStartup");
        // 이미 다른 아파트로 초기화된 스레드의 COM 소유권은 가져오지 않는다.
        if ((SUCCEEDED(apartment) || apartment == RPC_E_CHANGED_MODE) && startup && shutdown && open && enumerate) {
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
