#define WIN32_LEAN_AND_MEAN
#define NOMINMAX
#include <windows.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include "../common/graphics.h"

namespace {
struct Platform {
    HWND window;
    HDC dc;
    HMODULE gl;
    HGLRC context;
    decltype(&wglCreateContext) create;
    decltype(&wglMakeCurrent) make;
    decltype(&wglDeleteContext) release;
    decltype(&wglGetProcAddress) get;
};
thread_local Platform state = {};

template<class T> T castProc(PROC address) {
    T result;
    static_assert(sizeof(T) == sizeof(address), "WGL procedure size");
    memcpy(&result, &address, sizeof(result));
    return result;
}

template<class T> T systemGL(const char *name) {
    return castProc<T>(GetProcAddress(state.gl, name));
}

typedef HGLRC (WINAPI *CreateProfile)(HDC, HGLRC, const int *);
typedef BOOL (WINAPI *PixelAttribute)(HDC, int, int, UINT, const int *, int *);

PROC extension(const char *name) {
    PROC address = state.get(name);
    uintptr_t value = reinterpret_cast<uintptr_t>(address);
    return value <= 3 || value == UINTPTR_MAX ? nullptr : address;
}
}

SwpProc swpProc(const char *name) {
    PROC address = extension(name);
    return address ? castProc<SwpProc>(address) : systemGL<SwpProc>(name);
}

int swpHardware(const char *, const char *) {
    // 현재 컨텍스트를 만들기 전에 WGL_FULL_ACCELERATION_ARB를 검사했다.
    return 1;
}

void swpRelease() {
    if (state.context) {
        state.make(nullptr, nullptr);
        state.release(state.context);
    }
    if (state.dc) ReleaseDC(state.window, state.dc);
    if (state.window) DestroyWindow(state.window);
    if (state.gl) FreeLibrary(state.gl);
    state = {};
}

const char *swpMakeCurrent(int major, char *device, size_t size) {
    state.gl = LoadLibraryExW(L"opengl32.dll", nullptr, LOAD_LIBRARY_SEARCH_SYSTEM32);
    if (!state.gl) return "Missing system OpenGL";
    state.create = systemGL<decltype(state.create)>("wglCreateContext");
    state.make = systemGL<decltype(state.make)>("wglMakeCurrent");
    state.release = systemGL<decltype(state.release)>("wglDeleteContext");
    state.get = systemGL<decltype(state.get)>("wglGetProcAddress");
    if (!state.create || !state.make || !state.release || !state.get) return "Incomplete WGL";
    // 창은 표시하지 않는다. 기본 드로어블은 컨텍스트 생성에만 사용한다.
    state.window = CreateWindowExW(0, L"STATIC", L"", WS_POPUP, 0, 0, 1, 1,
            nullptr, nullptr, GetModuleHandleW(nullptr), nullptr);
    if (!state.window || !(state.dc = GetDC(state.window))) return "No WGL display";
    PIXELFORMATDESCRIPTOR pixel = {};
    pixel.nSize = sizeof(pixel);
    pixel.nVersion = 1;
    pixel.dwFlags = PFD_DRAW_TO_WINDOW | PFD_SUPPORT_OPENGL | PFD_DOUBLEBUFFER;
    pixel.iPixelType = PFD_TYPE_RGBA;
    pixel.cColorBits = 24;
    pixel.cAlphaBits = 8;
    int index = ChoosePixelFormat(state.dc, &pixel);
    if (!index || !DescribePixelFormat(state.dc, index, sizeof(pixel), &pixel)
            || !SetPixelFormat(state.dc, index, &pixel)) return "No WGL pixel format";
    if (pixel.dwFlags & PFD_GENERIC_FORMAT) return "Software GDI";
    state.context = state.create(state.dc);
    if (!state.context || !state.make(state.dc, state.context)) return "WGL bootstrap failed";
    PixelAttribute query = castProc<PixelAttribute>(extension("wglGetPixelFormatAttribivARB"));
    int attr = 0x2003, acceleration = 0; // WGL_ACCELERATION_ARB
    // ICD가 선택한 실제 화소 형식에서 전체 가속을 확인한다.
    if (!query || !query(state.dc, index, 0, 1, &attr, &acceleration) || acceleration != 0x2027)
        return "WGL full acceleration unavailable";
    CreateProfile create = castProc<CreateProfile>(extension("wglCreateContextAttribsARB"));
    if (!create) return "No WGL profile selection";
    // ES 2 또는 ES 3 프로파일을 요청한다. 데스크톱 기본 컨텍스트는 웹에 제공하지 않는다.
    const int attrs[] = { 0x2091, major, 0x2092, 0, 0x9126, 4, 0 };
    HGLRC context = create(state.dc, nullptr, attrs);
    if (!context) return "WGL OpenGL ES profile unavailable";
    if (!state.make(state.dc, context)) {
        state.release(context);
        return "WGL ES activation failed";
    }
    state.release(state.context);
    state.context = context;
    snprintf(device, size, "WGL full acceleration, format %d", index);
    return nullptr;
}
