// Test-only Windows encoder fixture. / Windows 시스템 인코더를 쓰는 시험용 표본 생성 코드다.
#include <windows.h>
#include <mfapi.h>
#include <mfidl.h>
#include <mfreadwrite.h>
#include <wrl/client.h>
#include <cstdio>
using Microsoft::WRL::ComPtr;

#define REQUIRE_OK(call) do { HRESULT hr_ = (call); if (FAILED(hr_)) { \
    fprintf(stderr, "%s: 0x%08lx\n", #call, hr_); return hr_; } } while (0)

/** Sets a two-second, 30 fps reference format. / 2초짜리 초당 30장 기준 형식을 설정한다. */
static HRESULT picture(IMFMediaType *type, const GUID &format) {
    REQUIRE_OK(type->SetGUID(MF_MT_MAJOR_TYPE, MFMediaType_Video));
    REQUIRE_OK(type->SetGUID(MF_MT_SUBTYPE, format));
    REQUIRE_OK(type->SetUINT32(MF_MT_INTERLACE_MODE, MFVideoInterlace_Progressive));
    REQUIRE_OK(MFSetAttributeSize(type, MF_MT_FRAME_SIZE, 160, 96));
    REQUIRE_OK(MFSetAttributeRatio(type, MF_MT_PIXEL_ASPECT_RATIO, 1, 1));
    return MFSetAttributeRatio(type, MF_MT_FRAME_RATE, 30, 1);
}

/** Configures 48 kHz stereo with signed PCM input. / 48 kHz 스테레오 PCM 입력을 설정한다. */
static HRESULT sound(IMFMediaType *type, bool compressed) {
    REQUIRE_OK(type->SetGUID(MF_MT_MAJOR_TYPE, MFMediaType_Audio));
    REQUIRE_OK(type->SetGUID(MF_MT_SUBTYPE, compressed ? MFAudioFormat_AAC : MFAudioFormat_PCM));
    REQUIRE_OK(type->SetUINT32(MF_MT_AUDIO_NUM_CHANNELS, 2));
    REQUIRE_OK(type->SetUINT32(MF_MT_AUDIO_SAMPLES_PER_SECOND, 48000));
    REQUIRE_OK(type->SetUINT32(MF_MT_AUDIO_BITS_PER_SAMPLE, 16));
    if (!compressed) REQUIRE_OK(type->SetUINT32(MF_MT_AUDIO_BLOCK_ALIGNMENT, 4));
    return type->SetUINT32(MF_MT_AUDIO_AVG_BYTES_PER_SECOND, compressed ? 16000 : 192000);
}

/** Writes one timed sample. / 시각이 지정된 표본 하나를 쓴다. */
static HRESULT sample(IMFSinkWriter *writer, DWORD stream, int frame, bool video) {
    ComPtr<IMFMediaBuffer> buffer;
    ComPtr<IMFSample> output;
    DWORD size = video ? 160 * 96 * 4 : 1600 * 4;
    REQUIRE_OK(MFCreateMemoryBuffer(size, &buffer));
    BYTE *data = nullptr;
    REQUIRE_OK(buffer->Lock(&data, nullptr, nullptr));
    if (video) {
        // 첫 1초는 빨강, 다음 1초는 파랑으로 채운다.
        for (DWORD i = 0; i < size / 4; ++i) {
            reinterpret_cast<DWORD *>(data)[i] = frame < 30 ? 0x00ff0000 : 0x000000ff;
        }
    } else {
        // 왼쪽 채널에 두 번의 짧은 시험 펄스를 넣어 시간축을 확인한다.
        ZeroMemory(data, size);
        if (frame == 6 || frame == 36) {
            reinterpret_cast<short *>(data)[0] = 20000;
        }
    }
    REQUIRE_OK(buffer->Unlock());
    REQUIRE_OK(buffer->SetCurrentLength(size));
    REQUIRE_OK(MFCreateSample(&output));
    REQUIRE_OK(output->AddBuffer(buffer.Get()));
    LONGLONG start = frame * 10000000LL / 30;
    REQUIRE_OK(output->SetSampleTime(start));
    REQUIRE_OK(output->SetSampleDuration((frame + 1) * 10000000LL / 30 - start));
    return writer->WriteSample(stream, output.Get());
}

/** Creates H.264 media with optional AAC using installed encoders only.
 * 설치된 인코더로 H.264 단독 또는 AAC 포함 표본을 만든다. */
static HRESULT encode(const wchar_t *file, bool audio) {
    ComPtr<IMFSinkWriter> writer;
    ComPtr<IMFMediaType> raw, coded, pcm, aac;
    DWORD v = 0, a = 0;
    REQUIRE_OK(MFCreateSinkWriterFromURL(file, nullptr, nullptr, &writer));
    REQUIRE_OK(MFCreateMediaType(&coded));
    REQUIRE_OK(picture(coded.Get(), MFVideoFormat_H264));
    REQUIRE_OK(coded->SetUINT32(MF_MT_AVG_BITRATE, 200000));
    REQUIRE_OK(writer->AddStream(coded.Get(), &v));
    if (audio) {
        REQUIRE_OK(MFCreateMediaType(&aac));
        REQUIRE_OK(sound(aac.Get(), true));
        REQUIRE_OK(writer->AddStream(aac.Get(), &a));
        REQUIRE_OK(MFCreateMediaType(&pcm));
        REQUIRE_OK(sound(pcm.Get(), false));
        REQUIRE_OK(writer->SetInputMediaType(a, pcm.Get(), nullptr));
    }
    REQUIRE_OK(MFCreateMediaType(&raw));
    REQUIRE_OK(picture(raw.Get(), MFVideoFormat_RGB32));
    REQUIRE_OK(writer->SetInputMediaType(v, raw.Get(), nullptr));
    REQUIRE_OK(writer->BeginWriting());
    // 같은 구간에 속하는 영상과 소리를 순서대로 쓴다.
    for (int i = 0; i < 60; ++i) {
        REQUIRE_OK(sample(writer.Get(), v, i, true));
        if (audio) REQUIRE_OK(sample(writer.Get(), a, i, false));
    }
    return writer->Finalize();
}

/** Runs in the disposable test output directory. / 임시 시험 출력 디렉터리에서 실행한다. */
int main() {
    if (FAILED(CoInitializeEx(nullptr, COINIT_MULTITHREADED))) return 1;
    HRESULT hr = MFStartup(MF_VERSION, MFSTARTUP_NOSOCKET);
    if (SUCCEEDED(hr)) {
        hr = encode(L"colors.mp4", false);
        if (SUCCEEDED(hr)) hr = encode(L"pulses.mp4", true);
        MFShutdown();
    }
    CoUninitialize();
    return FAILED(hr) ? 1 : 0;
}
