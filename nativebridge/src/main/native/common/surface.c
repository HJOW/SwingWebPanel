/* The owning Java worker is the only thread allowed to use its current context. */
#include "graphics.h"
#include <stdio.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

#define LOADER(method) Java_org_duckdns_hjow_swingwebpanel_nativebridge_NativeBridgeLoader_##method
#define GL_API(X) \
    X(const unsigned char *, GetString, (unsigned)) \
    X(unsigned, GetError, (void)) X(void, GetIntegerv, (unsigned, int *)) \
    X(void, ClearColor, (float, float, float, float)) X(void, Clear, (unsigned)) \
    X(void, Viewport, (int, int, int, int)) X(void, Scissor, (int, int, int, int)) \
    X(void, Enable, (unsigned)) X(void, Disable, (unsigned)) \
    X(void, GenTextures, (int, unsigned *)) X(void, BindTexture, (unsigned, unsigned)) \
    X(void, TexParameteri, (unsigned, unsigned, int)) \
    X(void, TexImage2D, (unsigned, int, int, int, int, int, unsigned, unsigned, const void *)) \
    X(void, GenFramebuffers, (int, unsigned *)) X(void, BindFramebuffer, (unsigned, unsigned)) \
    X(void, FramebufferTexture2D, (unsigned, unsigned, unsigned, unsigned, int)) \
    X(unsigned, CheckFramebufferStatus, (unsigned)) \
    X(void, ReadPixels, (int, int, int, int, unsigned, unsigned, void *))

#define FIELD(type, name, arguments) type (JNICALL *name) arguments;
typedef struct {
    GL_API(FIELD)
    unsigned fbo, texture;
    int width, height, clipped;
    float color[4];
    unsigned char *rgba;
} Surface;

static SWP_THREAD Surface *activeSurface;
enum {
    TEXTURE_2D = 0x0de1, RGBA = 0x1908, UNSIGNED_BYTE = 0x1401,
    FRAMEBUFFER = 0x8d40, COLOR_ATTACHMENT0 = 0x8ce0, COMPLETE = 0x8cd5,
    COLOR_BUFFER_BIT = 0x4000, SCISSOR_TEST = 0x0c11
};

static void closeSurface(void) {
    if (activeSurface) {
        /* 컨텍스트는 공유하지 않으므로 해제 시 해당 객체 전체가 파기된다. */
        swpRelease();
        free(activeSurface->rgba);
        free(activeSurface);
        activeSurface = NULL;
    }
}

static int software(const char *name) {
    static const char *markers[] = { "llvmpipe", "softpipe", "swrast", "swiftshader",
            "software", "microsoft basic", "gdi generic", "lavapipe", "warp" };
    char lower[512];
    size_t i;
    if (!name || !*name || strlen(name) >= sizeof(lower)) return 1;
    // 운영체제와 Mesa에서 사용하는 소프트웨어 렌더러 표기를 걸러낸다.
    for (i = 0; name[i]; ++i) {
        char c = name[i];
        lower[i] = c >= 'A' && c <= 'Z' ? (char)(c + 'a' - 'A') : c;
    }
    lower[i] = 0;
    for (i = 0; i < sizeof(markers) / sizeof(markers[0]); ++i) {
        if (strstr(lower, markers[i])) return 1;
    }
    return 0;
}

static const char *configure(Surface *s, int major, char *info, size_t count) {
    char device[128] = { 0 };
    const char *error = swpMakeCurrent(major, device, sizeof(device));
    if (error) return error;
#define LOAD(type, name, args) { SwpProc address = swpProc("gl" #name); \
    if (!address) { return "Missing gl" #name; } memcpy(&s->name, &address, sizeof(address)); }
    GL_API(LOAD)
    const char *renderer = (const char *)s->GetString(0x1f01);
    const char *version = (const char *)s->GetString(0x1f02);
    const char *vendor = (const char *)s->GetString(0x1f00);
    if (!renderer || !version || !vendor) return "GL identity missing";
    snprintf(info, count, "%s | %.180s | %.180s | %.180s", device, vendor, renderer, version);
    if (software(renderer)) return "Software renderer";
    if (!swpHardware(renderer, device)) return "No verified GPU acceleration";
    if (strncmp(version, "OpenGL ES ", 10) || version[10] < '0' + major || version[10] > '9')
        return "Insufficient OpenGL ES version";
    int maxTexture = 0;
    s->GetIntegerv(0x0d33, &maxTexture);
    if (s->width > maxTexture || s->height > maxTexture) return "Texture too large";
    s->GenTextures(1, &s->texture);
    s->BindTexture(TEXTURE_2D, s->texture);
    s->TexParameteri(TEXTURE_2D, 0x2801, 0x2600);
    s->TexParameteri(TEXTURE_2D, 0x2800, 0x2600);
    s->TexImage2D(TEXTURE_2D, 0, RGBA, s->width, s->height, 0, RGBA, UNSIGNED_BYTE, NULL);
    s->GenFramebuffers(1, &s->fbo);
    s->BindFramebuffer(FRAMEBUFFER, s->fbo);
    s->FramebufferTexture2D(FRAMEBUFFER, COLOR_ATTACHMENT0, TEXTURE_2D, s->texture, 0);
    s->BindTexture(TEXTURE_2D, 0);
    if (!s->texture || !s->fbo || s->CheckFramebufferStatus(FRAMEBUFFER) != COMPLETE)
        return "Incomplete offscreen framebuffer";
    s->Viewport(0, 0, s->width, s->height);
    /* 직접 읽은 시험 화소를 검증한 뒤 새 캔버스는 투명 검정으로 초기화한다. */
    unsigned char pixel[4] = { 0 };
    s->ClearColor(1, 0, 1, 1);
    s->Clear(COLOR_BUFFER_BIT);
    s->ReadPixels(0, 0, 1, 1, RGBA, UNSIGNED_BYTE, pixel);
    s->ClearColor(0, 0, 0, 0);
    s->Clear(COLOR_BUFFER_BIT);
    if (s->GetError() || pixel[0] != 255 || pixel[1] || pixel[2] != 255 || pixel[3] != 255)
        return "Invalid offscreen pixel";
    return NULL;
}

JNIEXPORT jstring JNICALL LOADER(gpuOpen)(JNIEnv *env, jclass cls, jint major, jint width, jint height) {
    (void)cls;
    if (activeSurface || (major != 2 && major != 3) || width < 1 || height < 1
            || (int64_t)width * height > 16777216)
        return (*env)->NewStringUTF(env, "Invalid context request");
    activeSurface = calloc(1, sizeof(Surface));
    if (!activeSurface) return (*env)->NewStringUTF(env, "Out of memory");
    Surface *s = activeSurface;
    s->width = width;
    s->height = height;
    s->rgba = malloc((size_t)width * height * 4);
    char info[720] = { 0 }, description[850];
    const char *error = s->rgba ? configure(s, major, info, sizeof(info)) : "Out of memory";
    if (error) closeSurface();
    snprintf(description, sizeof(description), "%s | %s", error ? error : "OK", info);
    // 드라이버 문자열에서 JNI의 수정 UTF-8로 표현할 수 없는 바이트를 제거한다.
    for (size_t i = 0; description[i]; ++i) {
        if ((unsigned char)description[i] >= 127) description[i] = '?';
    }
    return (*env)->NewStringUTF(env, description);
}

JNIEXPORT void JNICALL LOADER(gpuClose)(JNIEnv *env, jclass cls) {
    (void)env;
    (void)cls;
    closeSurface();
}

JNIEXPORT jboolean JNICALL LOADER(gpuResize)(JNIEnv *env, jclass cls, jint width, jint height) {
    (void)env;
    (void)cls;
    Surface *s = activeSurface;
    if (!s || width < 1 || height < 1 || (int64_t)width * height > 16777216) return JNI_FALSE;
    int limit = 0;
    s->GetIntegerv(0x0d33, &limit);
    if (width > limit || height > limit) return JNI_FALSE;
    unsigned char *next = realloc(s->rgba, (size_t)width * height * 4);
    if (!next) return JNI_FALSE;
    s->rgba = next;
    s->width = width;
    s->height = height;
    // 기존 컨텍스트의 프로그램과 뷰포트를 유지하고 새 화소 전체를 초기화한다.
    int binding = 0;
    s->GetIntegerv(0x8069, &binding);
    s->BindTexture(TEXTURE_2D, s->texture);
    s->TexImage2D(TEXTURE_2D, 0, RGBA, width, height, 0, RGBA, UNSIGNED_BYTE, NULL);
    s->BindTexture(TEXTURE_2D, (unsigned)binding);
    if (s->CheckFramebufferStatus(FRAMEBUFFER) != COMPLETE) return JNI_FALSE;
    if (s->clipped) s->Disable(SCISSOR_TEST);
    s->ClearColor(0, 0, 0, 0);
    s->Clear(COLOR_BUFFER_BIT);
    s->ClearColor(s->color[0], s->color[1], s->color[2], s->color[3]);
    if (s->clipped) s->Enable(SCISSOR_TEST);
    return s->GetError() == 0;
}

JNIEXPORT jboolean JNICALL LOADER(gpuScissor)(JNIEnv *env, jclass cls, jboolean enabled, jint x, jint y,
        jint width, jint height) {
    (void)env;
    (void)cls;
    Surface *s = activeSurface;
    if (!s || width < 0 || height < 0) return JNI_FALSE;
    s->clipped = enabled;
    if (enabled) s->Enable(SCISSOR_TEST);
    else s->Disable(SCISSOR_TEST);
    s->Scissor(x, y, width, height);
    return s->GetError() == 0;
}

JNIEXPORT jboolean JNICALL LOADER(gpuClear)(JNIEnv *env, jclass cls, jfloat r, jfloat g, jfloat b, jfloat a) {
    (void)env;
    (void)cls;
    Surface *s = activeSurface;
    if (!s) return JNI_FALSE;
    s->color[0] = r;
    s->color[1] = g;
    s->color[2] = b;
    s->color[3] = a;
    s->ClearColor(r, g, b, a);
    s->Clear(COLOR_BUFFER_BIT);
    return s->GetError() == 0;
}

JNIEXPORT jboolean JNICALL LOADER(gpuRead)(JNIEnv *env, jclass cls, jintArray pixels) {
    (void)cls;
    Surface *s = activeSurface;
    if (!s || !pixels || (*env)->GetArrayLength(env, pixels) != s->width * s->height) return JNI_FALSE;
    s->ReadPixels(0, 0, s->width, s->height, RGBA, UNSIGNED_BYTE, s->rgba);
    if (s->GetError()) return JNI_FALSE;
    jint *dest = (*env)->GetIntArrayElements(env, pixels, NULL);
    if (!dest) return JNI_FALSE;
    // OpenGL의 아래쪽 첫 행을 Swing에서 쓰는 위쪽 첫 행과 ARGB 순서로 바꾼다.
    for (int y = 0; y < s->height; ++y) {
        const unsigned char *row = s->rgba + 4 * s->width * (s->height - y - 1);
        for (int x = 0; x < s->width; ++x, row += 4) {
            dest[y * s->width + x] = (jint)(((unsigned)row[3] << 24) | (row[0] << 16) | (row[1] << 8) | row[2]);
        }
    }
    (*env)->ReleaseIntArrayElements(env, pixels, dest, 0);
    return JNI_TRUE;
}
