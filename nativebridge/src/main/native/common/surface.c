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
    X(void, DeleteTextures, (int, const unsigned *)) X(void, ActiveTexture, (unsigned)) \
    X(void, GetTexParameteriv, (unsigned, unsigned, int *)) X(void, PixelStorei, (unsigned, int)) \
    X(void, TexSubImage2D, (unsigned, int, int, int, int, int, unsigned, unsigned, const void *)) \
    X(void, GenerateMipmap, (unsigned)) \
    X(void, CopyTexSubImage2D, (unsigned, int, int, int, int, int, int, int)) \
    X(void, TexParameteri, (unsigned, unsigned, int)) \
    X(void, TexImage2D, (unsigned, int, int, int, int, int, unsigned, unsigned, const void *)) \
    X(void, GenFramebuffers, (int, unsigned *)) X(void, BindFramebuffer, (unsigned, unsigned)) \
    X(void, FramebufferTexture2D, (unsigned, unsigned, unsigned, unsigned, int)) \
    X(unsigned, CheckFramebufferStatus, (unsigned)) \
    X(void, DeleteFramebuffers, (int, const unsigned *)) X(void, GenRenderbuffers, (int, unsigned *)) \
    X(void, DeleteRenderbuffers, (int, const unsigned *)) X(void, BindRenderbuffer, (unsigned, unsigned)) \
    X(void, RenderbufferStorage, (unsigned, unsigned, int, int)) \
    X(void, FramebufferRenderbuffer, (unsigned, unsigned, unsigned, unsigned)) \
    X(void, GetRenderbufferParameteriv, (unsigned, unsigned, int *)) \
    X(void, ClearDepthf, (float)) X(void, ClearStencil, (int)) X(void, DepthMask, (unsigned char)) \
    X(void, StencilMaskSeparate, (unsigned, unsigned)) X(void, DepthFunc, (unsigned)) \
    X(void, DepthRangef, (float, float)) X(void, FrontFace, (unsigned)) X(void, CullFace, (unsigned)) \
    X(void, StencilFuncSeparate, (unsigned, unsigned, int, unsigned)) \
    X(void, StencilOpSeparate, (unsigned, unsigned, unsigned, unsigned)) \
    X(void, BlendColor, (float, float, float, float)) X(void, BlendEquationSeparate, (unsigned, unsigned)) \
    X(void, BlendFuncSeparate, (unsigned, unsigned, unsigned, unsigned)) X(void, SampleCoverage, (float, unsigned char)) \
    X(void, PolygonOffset, (float, float)) X(void, LineWidth, (float)) X(void, Hint, (unsigned, unsigned)) \
    X(void, GetFloatv, (unsigned, float *)) X(void, Flush, (void)) X(void, Finish, (void)) \
    X(void, GetShaderPrecisionFormat, (unsigned, unsigned, int *, int *)) \
    X(void, VertexAttrib4f, (unsigned, float, float, float, float)) \
    X(void, ColorMask, (unsigned char, unsigned char, unsigned char, unsigned char)) \
    X(unsigned, CreateShader, (unsigned)) X(void, DeleteShader, (unsigned)) \
    X(void, ShaderSource, (unsigned, int, const char *const *, const int *)) \
    X(void, CompileShader, (unsigned)) X(void, GetShaderiv, (unsigned, unsigned, int *)) \
    X(void, GetShaderInfoLog, (unsigned, int, int *, char *)) \
    X(unsigned, CreateProgram, (void)) X(void, DeleteProgram, (unsigned)) \
    X(void, AttachShader, (unsigned, unsigned)) X(void, DetachShader, (unsigned, unsigned)) \
    X(void, LinkProgram, (unsigned)) X(void, UseProgram, (unsigned)) X(void, ValidateProgram, (unsigned)) \
    X(void, GetProgramiv, (unsigned, unsigned, int *)) X(void, GetProgramInfoLog, (unsigned, int, int *, char *)) \
    X(void, BindAttribLocation, (unsigned, unsigned, const char *)) \
    X(int, GetAttribLocation, (unsigned, const char *)) X(int, GetUniformLocation, (unsigned, const char *)) \
    X(void, GenBuffers, (int, unsigned *)) X(void, DeleteBuffers, (int, const unsigned *)) \
    X(void, BindBuffer, (unsigned, unsigned)) X(void, BufferData, (unsigned, intptr_t, const void *, unsigned)) \
    X(void, EnableVertexAttribArray, (unsigned)) X(void, DisableVertexAttribArray, (unsigned)) \
    X(void, VertexAttribPointer, (unsigned, int, unsigned, unsigned char, int, const void *)) \
    X(void, DrawArrays, (unsigned, int, int)) X(void, DrawElements, (unsigned, int, unsigned, const void *)) \
    X(void, GetActiveAttrib, (unsigned, unsigned, int, int *, int *, unsigned *, char *)) \
    X(void, GetActiveUniform, (unsigned, unsigned, int, int *, int *, unsigned *, char *)) \
    X(void, GetUniformiv, (unsigned, int, int *)) X(void, GetUniformfv, (unsigned, int, float *)) \
    X(void, Uniform1fv, (int, int, const float *)) X(void, Uniform2fv, (int, int, const float *)) \
    X(void, Uniform3fv, (int, int, const float *)) X(void, Uniform4fv, (int, int, const float *)) \
    X(void, Uniform1iv, (int, int, const int *)) X(void, Uniform2iv, (int, int, const int *)) \
    X(void, Uniform3iv, (int, int, const int *)) X(void, Uniform4iv, (int, int, const int *)) \
    X(void, UniformMatrix2fv, (int, int, unsigned char, const float *)) \
    X(void, UniformMatrix3fv, (int, int, unsigned char, const float *)) \
    X(void, UniformMatrix4fv, (int, int, unsigned char, const float *)) \
    X(void, ReadPixels, (int, int, int, int, unsigned, unsigned, void *))

#define GL3_API(X) \
    X(void *, FenceSync, (unsigned, unsigned)) X(void, DeleteSync, (void *)) \
    X(unsigned, ClientWaitSync, (void *, unsigned, uint64_t)) X(void, WaitSync, (void *, unsigned, uint64_t)) \
    X(void, GenQueries, (int, unsigned *)) X(void, DeleteQueries, (int, const unsigned *)) \
    X(void, BeginQuery, (unsigned, unsigned)) X(void, EndQuery, (unsigned)) \
    X(void, GetQueryObjectuiv, (unsigned, unsigned, unsigned *)) \
    X(void, BlitFramebuffer, (int, int, int, int, int, int, int, int, unsigned, unsigned)) \
    X(void, GetInternalformativ, (unsigned, unsigned, unsigned, int, int *)) \
    X(void, RenderbufferStorageMultisample, (unsigned, int, unsigned, int, int)) \
    X(void, GetFramebufferAttachmentParameteriv, (unsigned, unsigned, unsigned, int *)) \
    X(void, DrawBuffers, (int, const unsigned *)) X(void, ReadBuffer, (unsigned)) \
    X(void, GenSamplers, (int, unsigned *)) X(void, DeleteSamplers, (int, const unsigned *)) \
    X(void, BindSampler, (unsigned, unsigned)) X(void, SamplerParameteri, (unsigned, unsigned, int)) \
    X(void, SamplerParameterf, (unsigned, unsigned, float)) X(void, TexParameterf, (unsigned, unsigned, float)) \
    X(void, CopyTexSubImage3D, (unsigned, int, int, int, int, int, int, int, int)) \
    X(void, CopyTexImage2D, (unsigned, int, unsigned, int, int, int, int, int)) \
    X(void, TexStorage2D, (unsigned, int, unsigned, int, int)) \
    X(void, TexStorage3D, (unsigned, int, unsigned, int, int, int)) \
    X(void, FramebufferTextureLayer, (unsigned, unsigned, unsigned, int, int)) \
    X(void, TexImage3D, (unsigned, int, int, int, int, int, int, unsigned, unsigned, const void *)) \
    X(void, TexSubImage3D, (unsigned, int, int, int, int, int, int, int, unsigned, unsigned, const void *)) \
    X(void, ClearBufferuiv, (unsigned, int, const unsigned *)) \
    X(void, ClearBufferiv, (unsigned, int, const int *)) \
    X(void, ClearBufferfv, (unsigned, int, const float *)) \
    X(void, ClearBufferfi, (unsigned, int, float, int)) \
    X(void, BeginTransformFeedback, (unsigned)) \
    X(void, EndTransformFeedback, (void)) \
    X(void *, MapBufferRange, (unsigned, intptr_t, intptr_t, unsigned)) \
    X(unsigned char, UnmapBuffer, (unsigned)) \
    X(void, TransformFeedbackVaryings, (unsigned, int, const char *const *, unsigned)) \
    X(void, GetTransformFeedbackVarying, (unsigned, unsigned, int, int *, int *, unsigned *, char *)) \
    X(void, UniformBlockBinding, (unsigned, unsigned, unsigned)) \
    X(void, BindBufferBase, (unsigned, unsigned, unsigned)) \
    X(unsigned, GetUniformBlockIndex, (unsigned, const char *)) \
    X(void, GetUniformIndices, (unsigned, int, const char *const *, unsigned *)) \
    X(void, GetActiveUniformsiv, (unsigned, int, const unsigned *, unsigned, int *)) \
    X(void, GetActiveUniformBlockiv, (unsigned, unsigned, unsigned, int *)) \
    X(void, GetActiveUniformBlockName, (unsigned, unsigned, int, int *, char *)) \
    X(void, VertexAttribDivisor, (unsigned, unsigned)) \
    X(void, DrawArraysInstanced, (unsigned, int, int, int)) \
    X(void, DrawElementsInstanced, (unsigned, int, unsigned, const void *, int)) \
    X(void, VertexAttribI4i, (unsigned, int, int, int, int)) \
    X(void, VertexAttribI4ui, (unsigned, unsigned, unsigned, unsigned, unsigned)) \
    X(void, VertexAttribIPointer, (unsigned, int, unsigned, int, const void *)) \
    X(void, GetInteger64v, (unsigned, int64_t *)) \
    X(int, GetFragDataLocation, (unsigned, const char *)) \
    X(void, GetUniformuiv, (unsigned, int, unsigned *)) \
    X(void, Uniform1uiv, (int, int, const unsigned *)) X(void, Uniform2uiv, (int, int, const unsigned *)) \
    X(void, Uniform3uiv, (int, int, const unsigned *)) X(void, Uniform4uiv, (int, int, const unsigned *)) \
    X(void, UniformMatrix2x3fv, (int, int, unsigned char, const float *)) \
    X(void, UniformMatrix2x4fv, (int, int, unsigned char, const float *)) \
    X(void, UniformMatrix3x2fv, (int, int, unsigned char, const float *)) \
    X(void, UniformMatrix3x4fv, (int, int, unsigned char, const float *)) \
    X(void, UniformMatrix4x2fv, (int, int, unsigned char, const float *)) \
    X(void, UniformMatrix4x3fv, (int, int, unsigned char, const float *))

#define FIELD(type, name, arguments) type (JNICALL *name) arguments;
typedef struct {
    GL_API(FIELD)
    GL3_API(FIELD)
    unsigned fbo, texture, auxiliary, userFbo, readFbo, userRb;
    int backReadDisabled, backDrawDisabled;
    unsigned resolved, multisampleColor;
    int samples;
    int depth, stencil, opaque, textureCaps;
    unsigned char write[4], depthWrite;
    unsigned frontWrite, backWrite;
    float clearDepth;
    int clearStencil;
    unsigned vertex[16], indices;
    int capacity[16], attributes;
    unsigned divisor[16];
    unsigned blocks[256];
    unsigned outputs[256];
    int outputCount, outputBytes, outputLength[256];
    int d3d12, discard, paired, points, runs;
    unsigned pointCorrection;
    /* GLsync 포인터는 이 문맥에만 두고 Java에는 슬롯 번호만 건넨다. */
    void *syncs[4096];
    int width, height, clipped;
    float color[4];
    unsigned char *rgba;
} Surface;

static SWP_THREAD Surface *activeSurface;
enum {
    TEXTURE_2D = 0x0de1, RGBA = 0x1908, UNSIGNED_BYTE = 0x1401,
    FRAMEBUFFER = 0x8d40, COLOR_ATTACHMENT0 = 0x8ce0, COMPLETE = 0x8cd5,
    RENDERBUFFER = 0x8d41, DEPTH_ATTACHMENT = 0x8d00, STENCIL_ATTACHMENT = 0x8d20,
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

/* 확장 이름의 일부만 일치하는 경우는 제외한다. */
static int advertises(const char *list, const char *name) {
    size_t n = strlen(name);
    const char *p = list;
    while (p && (p = strstr(p, name)) != NULL) {
        if ((p == list || p[-1] == ' ') && (p[n] == ' ' || !p[n])) return 1;
        p += n;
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
    // ES 2 전용 장치에서는 상위 버전 함수를 요청하지 않는다.
    if (major >= 3) { GL3_API(LOAD) }
    const char *renderer = (const char *)s->GetString(0x1f01);
    const char *version = (const char *)s->GetString(0x1f02);
    const char *vendor = (const char *)s->GetString(0x1f00);
    if (!renderer || !version || !vendor) return "GL identity missing";
    snprintf(info, count, "%s | %.180s | %.180s | %.180s", device, vendor, renderer, version);
    s->d3d12 = major >= 3 && strstr(renderer, "D3D12") != NULL;
    if (software(renderer)) return "Software renderer";
    if (!swpHardware(renderer, device)) return "No verified GPU acceleration";
    if (strncmp(version, "OpenGL ES ", 10) || version[10] < '0' + major || version[10] > '9')
        return "Insufficient OpenGL ES version";
    const char *extensions = (const char *)s->GetString(0x1f03);
    if (version[10] >= '3' || advertises(extensions, "GL_OES_texture_float")) {
        s->textureCaps = 1;
        if (advertises(extensions, "GL_OES_texture_float_linear")) s->textureCaps |= 2;
    }
    s->GetIntegerv(0x8869, &s->attributes);
    if (s->attributes < 8) return "Insufficient vertex attributes";
    if (s->attributes > 16) s->attributes = 16;
    int maxTexture = 0;
    s->GetIntegerv(0x0d33, &maxTexture);
    if (s->width > maxTexture || s->height > maxTexture) return "Texture too large";
    memset(s->write, 1, sizeof(s->write));
    s->frontWrite = s->backWrite = ~0u;
    s->depthWrite = 1;
    s->clearDepth = 1;
    s->PixelStorei(0x0cf5, 1);
    if (version[10] >= '3') s->textureCaps |= 4;
#ifdef _WIN32
    /* Windows Radeon의 가변 부분 밉 체인에만 별도 표본 읽기를 사용한다. */
    if (major >= 3 && strstr(vendor, "ATI Technologies") && strstr(renderer, "Radeon")) s->textureCaps |= 8;
#endif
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

static void restoreMasks(Surface *s) {
    s->ColorMask(s->write[0], s->write[1], s->write[2], (unsigned char)(s->write[3] && (s->userFbo || !s->opaque)));
    s->DepthMask(s->depthWrite);
    s->StencilMaskSeparate(0x404, s->frontWrite);
    s->StencilMaskSeparate(0x405, s->backWrite);
}

/* 새 저장 공간은 클리핑과 쓰기 제한이 있어도 전부 초기화한다. */
static void initializeStorage(Surface *s, int opaque) {
    if (s->clipped) s->Disable(SCISSOR_TEST);
    s->ColorMask(1, 1, 1, 1);
    s->DepthMask(1);
    s->StencilMaskSeparate(0x408, ~0u);
    s->ClearColor(0, 0, 0, opaque ? 1.0f : 0.0f);
    s->ClearDepthf(1);
    s->ClearStencil(0);
    s->Clear(0x4500);
    s->ClearColor(s->color[0], s->color[1], s->color[2], s->color[3]);
    s->ClearDepthf(s->clearDepth);
    s->ClearStencil(s->clearStencil);
    restoreMasks(s);
    if (s->clipped) s->Enable(SCISSOR_TEST);
}

/* 임시 저장소나 합성을 위해 바꾼 두 대상을 각각 원래대로 되돌린다. */
static void restoreFrames(Surface *s) {
    s->BindFramebuffer(FRAMEBUFFER, s->userFbo ? s->userFbo : s->fbo);
    if (s->readFbo != s->userFbo) s->BindFramebuffer(0x8ca8, s->readFbo ? s->readFbo : s->fbo);
}

static void clearBackBuffer(Surface *s) {
    unsigned selected = COLOR_ATTACHMENT0;
    if (s->backDrawDisabled) s->DrawBuffers(1, &selected);
    initializeStorage(s, s->opaque);
    selected = 0;
    if (s->backDrawDisabled) s->DrawBuffers(1, &selected);
}

static int defaultStorage(Surface *s) {
    s->BindFramebuffer(FRAMEBUFFER, s->fbo);
    if (s->samples) {
        if ((int64_t)s->width * s->height * s->samples > 33554432) return 0;
        s->BindRenderbuffer(RENDERBUFFER, s->multisampleColor);
        s->RenderbufferStorageMultisample(RENDERBUFFER, s->samples, s->opaque ? 0x8051 : 0x8058, s->width, s->height);
        s->FramebufferRenderbuffer(FRAMEBUFFER, COLOR_ATTACHMENT0, RENDERBUFFER, s->multisampleColor);
        s->GetRenderbufferParameteriv(RENDERBUFFER, 0x8cab, &s->samples);
        s->BindRenderbuffer(RENDERBUFFER, s->userRb);
    }
    if (s->depth || s->stencil) {
        if (!s->auxiliary) s->GenRenderbuffers(1, &s->auxiliary);
        s->BindRenderbuffer(RENDERBUFFER, s->auxiliary);
        unsigned format = s->depth ? (s->stencil ? 0x88f0 : 0x81a5) : 0x8d48;
        if (s->samples) s->RenderbufferStorageMultisample(RENDERBUFFER, s->samples, format, s->width, s->height);
        else s->RenderbufferStorage(RENDERBUFFER, format, s->width, s->height);
        if (s->depth) s->FramebufferRenderbuffer(FRAMEBUFFER, DEPTH_ATTACHMENT, RENDERBUFFER, s->auxiliary);
        if (s->stencil) s->FramebufferRenderbuffer(FRAMEBUFFER, STENCIL_ATTACHMENT, RENDERBUFFER, s->auxiliary);
        s->BindRenderbuffer(RENDERBUFFER, s->userRb);
    }
    int valid = s->CheckFramebufferStatus(FRAMEBUFFER) == COMPLETE;
    if (valid) clearBackBuffer(s);
    restoreFrames(s);
    return valid && !s->GetError();
}

/* 기본 화면을 읽을 때만 표본을 합친다. 사용자 대상과 가위 영역은 보존한다. */
static int resolveColor(Surface *s) {
    if (!s->samples) return 1;
    if (s->clipped) s->Disable(SCISSOR_TEST);
    s->BindFramebuffer(0x8ca9, s->resolved);
    s->BlitFramebuffer(0, 0, s->width, s->height, 0, 0, s->width, s->height, COLOR_BUFFER_BIT, 0x2600);
    s->BindFramebuffer(0x8ca9, s->userFbo ? s->userFbo : s->fbo);
    if (s->clipped) s->Enable(SCISSOR_TEST);
    if (s->GetError()) return 0;
    s->BindFramebuffer(0x8ca8, s->resolved);
    return !s->GetError();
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
    if (s->opaque && s->BlitFramebuffer)
        s->TexImage2D(TEXTURE_2D, 0, 0x8051, width, height, 0, 0x1907, UNSIGNED_BYTE, NULL);
    else s->TexImage2D(TEXTURE_2D, 0, RGBA, width, height, 0, RGBA, UNSIGNED_BYTE, NULL);
    s->BindTexture(TEXTURE_2D, (unsigned)binding);
    return defaultStorage(s) ? JNI_TRUE : JNI_FALSE;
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
    if (!s || s->userFbo || !pixels || (*env)->GetArrayLength(env, pixels) != s->width * s->height) return JNI_FALSE;
    if (s->readFbo) s->BindFramebuffer(0x8ca8, s->fbo);
    if (s->backReadDisabled) s->ReadBuffer(COLOR_ATTACHMENT0);
    if (!resolveColor(s)) return JNI_FALSE;
    s->ReadPixels(0, 0, s->width, s->height, RGBA, UNSIGNED_BYTE, s->rgba);
    if (s->samples) s->BindFramebuffer(0x8ca8, s->fbo);
    if (s->backReadDisabled) s->ReadBuffer(0);
    if (s->readFbo) s->BindFramebuffer(0x8ca8, s->readFbo);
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

/* 진단 문자열은 드라이버가 보낸 길이를 그대로 신뢰하지 않는다. */
JNIEXPORT jstring JNICALL LOADER(gpuLog)(JNIEnv *env, jclass cls, jboolean program, jint id) {
    (void)cls;
    Surface *s = activeSurface;
    if (!s) return NULL;
    char buffer[8192] = { 0 };
    int length = 0;
    if (program) s->GetProgramInfoLog((unsigned)id, 8191, &length, buffer);
    else s->GetShaderInfoLog((unsigned)id, 8191, &length, buffer);
    if (s->GetError() || length < 0 || length > 8191) return NULL;
    // 수정 UTF-8에 맞지 않는 드라이버 진단 바이트를 대체한다.
    for (int i = 0; i < length; ++i) {
        if ((unsigned char)buffer[i] >= 127) buffer[i] = '?';
    }
    buffer[length] = 0;
    return (*env)->NewStringUTF(env, buffer);
}

/* 정점 속성은 자체 VBO에 복사하며 웹 입력을 네이티브 주소로 해석하지 않는다. */
static int vertexInput(JNIEnv *env, Surface *s, const jint *v, jbyteArray data) {
    int index = v[0], size = v[1], type = v[2], stride = v[4], offset = v[5];
    if (index < 0 || index >= s->attributes || !data || size < 1 || size > 4
            || stride < 0 || stride > 255 || offset < 0) return 0x0501;
    int integer = v[3] == 2;
    if (v[3] < 0 || v[3] > 2 || (integer && (!s->VertexAttribIPointer || type == 0x1406))) return 0x0502;
    int unit = type == 0x1406 || (s->VertexAttribIPointer && (type == 0x1404 || type == 0x1405)) ? 4 : (type == 0x1402 || type == 0x1403) ? 2
            : (type == 0x1400 || type == 0x1401) ? 1 : 0;
    int packed = type == 0x8d9f || type == 0x8368;
    if (s->VertexAttribIPointer && !integer) {
        if (type == 0x140b) unit = 2;
        if (packed && size == 4) unit = 4;
    }
    int bytesPerVertex = packed ? 4 : unit * size;
    int length = (*env)->GetArrayLength(env, data);
    if (!unit || offset % unit || stride % unit || length > 16777216 || offset > length - bytesPerVertex)
        return 0x0502;
    if (!s->vertex[index]) s->GenBuffers(1, &s->vertex[index]);
    if (!s->vertex[index]) return 0x0505;
    s->BindBuffer(0x8892, s->vertex[index]);
    if (s->GetError()) return 0x0502;
    jbyte *bytes = (*env)->GetByteArrayElements(env, data, NULL);
    if (!bytes) return -1;
    if (s->d3d12) {
        // 홀수 점 기록의 마지막 짝을 위해 최대 정점 간격만큼 0을 덧붙인다. 공개 용량은 바꾸지 않는다.
        unsigned char *padded = (unsigned char *)calloc((size_t)length + 256, 1);
        if (!padded) {
            (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
            return 0x505;
        }
        memcpy(padded, bytes, (size_t)length);
        s->BufferData(0x8892, length + 256, padded, 0x88e4);
        free(padded);
    } else s->BufferData(0x8892, length, bytes, 0x88e4);
    (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
    if (s->GetError()) return 0x0505;
    if (integer) s->VertexAttribIPointer((unsigned)index, size, (unsigned)type, stride, (const void *)(intptr_t)offset);
    else s->VertexAttribPointer((unsigned)index, size, (unsigned)type, (unsigned char)(v[3] != 0), stride,
            (const void *)(intptr_t)offset);
    s->EnableVertexAttribArray((unsigned)index);
    if (s->GetError()) return -1;
    s->capacity[index] = 1 + (length - offset - bytesPerVertex) / (stride ? stride : bytesPerVertex);
    return 0;
}

/* 마지막으로 읽을 정점이 각 버퍼의 유효 범위 안에 있는지 다시 확인한다. */
static int drawVertices(JNIEnv *env, Surface *s, int indexed, const jint *v, jbyteArray data, int instanced) {
    int instances = instanced ? v[4] : 1;
    if (instanced && !s->DrawArraysInstanced) return 0x0502;
    int mode = v[0], count = v[1], first = v[2], type = v[3];
    if (mode < 0 || mode > 6) return 0x0500;
    if (count < 0 || instances < 0 || first < 0 || count > 4194304 || (int64_t)count * instances > 16777216) return 0x0501;
    if (!count || !instances) return 0;
    int64_t last = (int64_t)first + count - 1;
    if (!indexed && last > INT32_MAX) return 0x0501;
    if (indexed) {
        int unit = type == 0x1401 ? 1 : type == 0x1403 ? 2 : instanced && type == 0x1405 ? 4 : 0;
        if (!unit || !data || first % unit || first > (*env)->GetArrayLength(env, data) - count * unit)
            return 0x0502;
        if (!s->indices) s->GenBuffers(1, &s->indices);
        if (!s->indices) return 0x0505;
        s->BindBuffer(0x8893, s->indices);
        if (s->GetError()) return 0x0502;
        jbyte *bytes = (*env)->GetByteArrayElements(env, data, NULL);
        if (!bytes) return -1;
        const unsigned char *start = (const unsigned char *)bytes + first;
        last = 0;
        // 지원하는 네 대상은 모두 리틀 엔디언이다.
        for (int i = 0; i < count; ++i) {
            uint32_t value = 0;
            memcpy(&value, start + i * unit, (size_t)unit);
            // ES 3 명령에서 각 형식의 최댓값은 정점 번호가 아닌 기본 도형 재시작 표지다.
            if (instanced && value == (unit == 1 ? 255u : unit == 2 ? 65535u : UINT32_MAX)) continue;
            if (value > last) last = value;
        }
        s->BufferData(0x8893, count * unit, start, 0x88e0);
        (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
        if (s->GetError()) return 0x0505;
    }
    // 웹 페이지가 선언한 개수와 무관하게 실제 올린 속성별 용량을 기준으로 한다.
    for (int i = 0; i < s->attributes; ++i) {
        int64_t end = s->divisor[i] ? (unsigned)(instances - 1) / s->divisor[i] : last;
        if (s->capacity[i] && end >= s->capacity[i]) return 0x0502;
    }
    // WebGL 2의 단일 인덱스 그리기도 인스턴스 한 개로 이 경로에 들어온다.
    if (instanced && indexed) {
        s->Enable(0x8d69);
        if (s->GetError()) return 0x0502;
    }
    if (s->paired) {
        if (indexed || mode || count != s->points || count == INT32_MAX || last >= INT32_MAX) return 0x502;
        // Mesa D3D12의 점 확장 경로에서 출력이 뒤섞이는 것을 피한다. 화면에는 본래 도형만 그린다.
        if (!s->discard) {
            if (instanced) s->DrawArraysInstanced(0, first, count, instances);
            else s->DrawArrays(0, first, count);
            if (s->GetError()) return 0x502;
            s->Enable(0x8c89);
        }
        s->BeginTransformFeedback(1);
        unsigned error = s->GetError();
        if (!error) {
            // 선의 두 끝점도 정점 셰이더를 같은 순서로 거치며 추가한 끝점은 읽기에서 제외한다.
            s->DrawArraysInstanced(1, first, count + (count & 1), instances);
            s->EndTransformFeedback();
            error = s->GetError();
        }
        if (!s->discard) s->Disable(0x8c89);
        // 선으로 기록한 점은 한 쌍마다 기본 요소 한 개를 더 보고한다.
        if (!error) s->pointCorrection += (unsigned)(count / 2) * (unsigned)instances;
        s->runs = instances;
        return (int)error;
    }
    if (instanced && indexed) s->DrawElementsInstanced((unsigned)mode, count, (unsigned)type, NULL, instances);
    else if (instanced) s->DrawArraysInstanced((unsigned)mode, first, count, instances);
    else if (indexed) s->DrawElements((unsigned)mode, count, (unsigned)type, NULL);
    else s->DrawArrays((unsigned)mode, first, count);
    return (int)s->GetError();
}

/* 변수 정보와 값은 한 위치 단위의 고정 크기 임시 배열로 반환한다. */
static jint queryVariable(JNIEnv *env, Surface *s, int op, unsigned program, int index,
        jintArray out, jbyteArray data) {
    if (index < 0 || !data) return 0x0501;
    int limit = (*env)->GetArrayLength(env, data);
    if (op == 30 || op == 31 || op == 122) {
        int length = 0, size = 0;
        unsigned type = 0;
        char name[4096] = { 0 };
        if (op == 30) s->GetActiveAttrib(program, (unsigned)index, (int)sizeof(name), &length, &size, &type, name);
        else if (op == 122) s->GetTransformFeedbackVarying(program, (unsigned)index, (int)sizeof(name), &length, &size, &type, name);
        else s->GetActiveUniform(program, (unsigned)index, (int)sizeof(name), &length, &size, &type, name);
        unsigned error = s->GetError();
        if (error) return (jint)error;
        if (length < 1 || length > limit || length >= (int)sizeof(name)) return 0x0501;
        jint info[2] = { (jint)size, (jint)type };
        (*env)->SetIntArrayRegion(env, out, 0, 2, info);
        (*env)->SetByteArrayRegion(env, data, 0, length, (const jbyte *)name);
        return 0;
    }
    if (limit != 64) return 0x0501;
    union { int i[16]; float f[16]; unsigned u[16]; } values = { { 0 } };
    if (op == 32) s->GetUniformfv(program, index, values.f);
    else if (op == 37) {
        if (!s->GetUniformuiv) return 0x0502;
        s->GetUniformuiv(program, index, values.u);
    } else s->GetUniformiv(program, index, values.i);
    unsigned error = s->GetError();
    if (error) return (jint)error;
    (*env)->SetByteArrayRegion(env, data, 0, 64, (const jbyte *)&values);
    return 0;
}

/* 균일 변수의 성분 수와 배열 길이를 검사한 뒤 정렬된 저장소에서 전달한다. */
static jint setVariable(JNIEnv *env, Surface *s, int op, int location, int width, jbyteArray data) {
    if (!data || location < 0) return 0x0501;
    if (op == 39) {
        if (!s->UniformMatrix2x3fv) return 0x0502;
        if (width != 23 && width != 24 && width != 32 && width != 34 && width != 42 && width != 43) return 0x0501;
    } else if (width < 1 || width > 4 || (op == 36 && width == 1)) return 0x0501;
    int length = (*env)->GetArrayLength(env, data);
    if (op == 38 && !s->Uniform1uiv) return 0x0502;
    int step = 4 * (op == 39 ? (width / 10) * (width % 10) : op == 36 ? width * width : width);
    if (!length || length > 262144 || length % step) return 0x0501;
    void *bytes = malloc((size_t)length);
    if (!bytes) return 0x0505;
    (*env)->GetByteArrayRegion(env, data, 0, length, (jbyte *)bytes);
    if ((*env)->ExceptionCheck(env)) {
        free(bytes);
        return -1;
    }
    int n = length / step;
    if (op == 34) {
        if (width == 1) s->Uniform1fv(location, n, bytes);
        else if (width == 2) s->Uniform2fv(location, n, bytes);
        else if (width == 3) s->Uniform3fv(location, n, bytes);
        else s->Uniform4fv(location, n, bytes);
    } else if (op == 39) {
        if (width == 23) s->UniformMatrix2x3fv(location, n, 0, bytes);
        else if (width == 24) s->UniformMatrix2x4fv(location, n, 0, bytes);
        else if (width == 32) s->UniformMatrix3x2fv(location, n, 0, bytes);
        else if (width == 34) s->UniformMatrix3x4fv(location, n, 0, bytes);
        else if (width == 42) s->UniformMatrix4x2fv(location, n, 0, bytes);
        else if (width == 43) s->UniformMatrix4x3fv(location, n, 0, bytes);
    } else if (op == 38) {
        if (width == 1) s->Uniform1uiv(location, n, bytes);
        else if (width == 2) s->Uniform2uiv(location, n, bytes);
        else if (width == 3) s->Uniform3uiv(location, n, bytes);
        else s->Uniform4uiv(location, n, bytes);
    } else if (op == 35) {
        if (width == 1) s->Uniform1iv(location, n, bytes);
        else if (width == 2) s->Uniform2iv(location, n, bytes);
        else if (width == 3) s->Uniform3iv(location, n, bytes);
        else s->Uniform4iv(location, n, bytes);
    } else {
        if (width == 2) s->UniformMatrix2fv(location, n, 0, bytes);
        else if (width == 3) s->UniformMatrix3fv(location, n, 0, bytes);
        else s->UniformMatrix4fv(location, n, 0, bytes);
    }
    free(bytes);
    return (jint)s->GetError();
}

/* Restore depth independently of the uploaded stencil plane on Mesa D3D12.
 * Mesa D3D12에서 스텐실 비트가 깊이에 섞이지 않도록 깊이 평면만 다시 복사한다. */
static int restorePackedDepth(Surface *s, unsigned texture, unsigned target, int level,
        int x, int y, int z, int w, int h, int layers, const jbyte *bytes) {
    enum { READ_FB = 0x8ca8, DRAW_FB = 0x8ca9, BASE = 0x813c, MAX_LEVEL = 0x813d };
    unsigned bind = target == TEXTURE_2D || target == 0x8c1a ? target : 0x8513;
    int count = w * h, base = 0, max = 0, read = 0, draw = 0;
    unsigned tmp = 0, fbo[2] = { 0, 0 };
    // 전체 입력 크기는 uploadTexture에서 64 MiB 이하로 확인했다.
    int length = count * layers * 4;
    int i = 0;
    while (i < length && !bytes[i]) i += 4;
    if (i == length) return 0;
    jbyte *plane = (jbyte *)malloc((size_t)count * 4);
    if (!plane) return 0x505;
    s->GetIntegerv(0x8caa, &read);
    s->GetIntegerv(0x8ca6, &draw);
    s->GetTexParameteriv(bind, BASE, &base);
    s->GetTexParameteriv(bind, MAX_LEVEL, &max);
    s->GenFramebuffers(2, fbo);
    s->GenTextures(1, &tmp);
    int error = (int)s->GetError();
    if (!error && (!tmp || !fbo[0] || !fbo[1])) error = 0x505;
    if (!error) {
        // 아직 다른 밉을 정의하지 않았어도 현재 단계만 첨부할 수 있게 한다.
        s->TexParameteri(bind, BASE, level);
        s->TexParameteri(bind, MAX_LEVEL, level);
        s->BindFramebuffer(READ_FB, fbo[0]);
        s->BindFramebuffer(DRAW_FB, fbo[1]);
        if (s->clipped) s->Disable(SCISSOR_TEST);
        int previous = 0;
        s->GetIntegerv(0x8069, &previous);
        s->BindTexture(TEXTURE_2D, tmp);
        // Java 측 원본과 목적지의 스텐실을 유지하고, 한 층씩 임시 텍스처를 재사용한다.
        for (int layer = 0; layer < layers && !error; ++layer) {
            memcpy(plane, bytes + layer * count * 4, (size_t)count * 4);
            // 지원하는 네 플랫폼은 리틀 엔디언이므로 각 워드의 첫 바이트가 스텐실이다.
            for (int j = 0; j < count * 4; j += 4) plane[j] = 0;
            s->TexImage2D(TEXTURE_2D, 0, 0x88f0, w, h, 0, 0x84f9, 0x84fa, plane);
            s->FramebufferTexture2D(READ_FB, DEPTH_ATTACHMENT, TEXTURE_2D, tmp, 0);
            if (target == 0x8c1a)
                s->FramebufferTextureLayer(DRAW_FB, DEPTH_ATTACHMENT, texture, level, z + layer);
            else s->FramebufferTexture2D(DRAW_FB, DEPTH_ATTACHMENT, target, texture, level);
            error = (int)s->GetError();
            if (!error && (s->CheckFramebufferStatus(READ_FB) != COMPLETE
                    || s->CheckFramebufferStatus(DRAW_FB) != COMPLETE)) error = 0x506;
            if (!error) {
                s->BlitFramebuffer(0, 0, w, h, x, y, x + w, y + h, 0x100, 0x2600);
                error = (int)s->GetError();
            }
        }
        s->BindTexture(TEXTURE_2D, (unsigned)previous);
        s->TexParameteri(bind, BASE, base);
        s->TexParameteri(bind, MAX_LEVEL, max);
        s->BindFramebuffer(READ_FB, (unsigned)read);
        s->BindFramebuffer(DRAW_FB, (unsigned)draw);
        if (s->clipped) s->Enable(SCISSOR_TEST);
    }
    s->DeleteFramebuffers(2, fbo);
    s->DeleteTextures(1, &tmp);
    free(plane);
    int cleanup = (int)s->GetError();
    return error ? error : cleanup;
}

/* 업로드의 행 정렬과 반전은 Java에서 처리한다. 드라이버에는 완전한 연속 자료만 보낸다. */
static int uploadTexture(JNIEnv *env, Surface *s, int sub, const jint *v, jbyteArray data, unsigned sized, int volume) {
    unsigned target = (unsigned)v[0], format = (unsigned)v[6], type = (unsigned)v[7];
    int level = v[1], x = v[2], y = v[3], w = v[4], h = v[5];
    int z = volume ? v[9] : 0, d = volume ? v[10] : 1;
    if (volume) {
        if (!s->TexImage3D || (target != 0x806f && target != 0x8c1a)) return 0x0500;
        if (z < 0 || d < 0 || z > 4096 - d) return 0x0501;
    } else if (target != TEXTURE_2D && (target < 0x8515 || target > 0x851a)) return 0x0500;
    if (level < 0 || level > 12 || x < 0 || y < 0 || w < 0 || h < 0
            || w > (4096 >> level) || h > (4096 >> level) || x > 4096 - w || y > 4096 - h) return 0x0501;
    /* ES 3은 sRGB 저장 형식과 선형 입력 성분의 열거값을 구분한다. */
    unsigned storage = format;
    if (sized) {
        if (!s->GetInteger64v || sub) return 0x502;
        // 포인터로 읽을 크기는 입력 성분으로 정하며 저장소 열거값도 허용 목록으로 제한한다.
        switch (sized) {
            case 0x8231: case 0x8232: case 0x8233: case 0x8234:
            case 0x8235: case 0x8236: case 0x8237: case 0x8238:
            case 0x8239: case 0x823a: case 0x823b: case 0x823c:
            case 0x8d8f: case 0x8d7d: case 0x8d89: case 0x8d77:
            case 0x8d83: case 0x8d71: case 0x8d8e: case 0x8d7c:
            case 0x8d88: case 0x8d76: case 0x8d82: case 0x8d70:
            case 0x906f:
            case 0x8229: case 0x822b: case 0x8051: case 0x8058: case 0x8c41: case 0x8c43:
            case 0x8f94: case 0x8f95: case 0x8f96: case 0x8f97:
            case 0x822d: case 0x822e: case 0x822f: case 0x8230:
            case 0x8814: case 0x8815: case 0x881a: case 0x881b:
            case 0x8056: case 0x8057: case 0x8d62: case 0x8059: case 0x8c3a: case 0x8c3d:
            case 0x81a5: case 0x81a6: case 0x8cac: case 0x88f0: case 0x8cad:
                storage = sized;
                break;
            default: return 0x502;
        }
    }
    if (format == 0x8c40 || format == 0x8c42) {
        if (!(s->textureCaps & 4) || type != UNSIGNED_BYTE) return 0x0500;
        storage = format == 0x8c40 ? 0x8c41 : 0x8c43;
        format = format == 0x8c40 ? 0x1907 : RGBA;
    }
    int size = format == RGBA ? 4 : format == 0x1907 ? 3 : format == 0x190a ? 2
            : (format == 0x1906 || format == 0x1909) ? 1 : 0;
    if (s->GetInteger64v && (format == 0x1903 || format == 0x8227)) size = format == 0x1903 ? 1 : 2;
    if (s->GetInteger64v && format == 0x1902) {
        if (type == 0x1403) size = 2;
        else if (type == 0x1405 || type == 0x1406) size = 4;
        else return 0x502;
    } else if (s->GetInteger64v && format == 0x84f9) {
        if (type == 0x84fa) size = 4;
        else if (type == 0x8dad) size = 8;
        else return 0x502;
    } else if (s->GetInteger64v && (format == 0x8d94 || format == 0x8228 || format == 0x8d98 || format == 0x8d99)) {
        size = format == 0x8d94 ? 1 : format == 0x8228 ? 2 : format == 0x8d98 ? 3 : 4;
        if (type >= 0x1400 && type <= 0x1405) size *= 1 << ((type - 0x1400) / 2);
        else if (type != 0x8368 || format != 0x8d99) return 0x502;
    } else if (!size) return 0x0500;
    else if (s->GetInteger64v && ((format == RGBA && type == 0x8368)
            || (format == 0x1907 && (type == 0x8c3b || type == 0x8c3e)))) size = 4;
    else if (s->GetInteger64v && type == 0x140b) size *= 2;
    else if (s->GetInteger64v && type == 0x1400) { /* 부호 있는 정규화 바이트 */ }
    else if (type == 0x1406 && (s->textureCaps & 1)) {
        size *= 4;
        if ((int64_t)w * h * 16 > 67108864) return 0x0505;
    } else if (type != UNSIGNED_BYTE) {
        if ((format == RGBA && (type == 0x8033 || type == 0x8034))
                || (format == 0x1907 && type == 0x8363)) size = 2;
        else return 0x0502;
    }
    int binding = 0;
    s->GetIntegerv(volume ? (target == 0x806f ? 0x806a : 0x8c1d)
            : (target == TEXTURE_2D ? 0x8069 : 0x8514), &binding);
    if (!binding || (unsigned)binding == s->texture) return 0x0502;
    if ((int64_t)w * h * d * size > 67108864) return 0x505;
    int length = w * h * d * size;
    if (sub != 2 && (!data || (*env)->GetArrayLength(env, data) != length)) return 0x0501;
    jbyte *bytes = sub == 2 ? (jbyte *)calloc((size_t)length, 1)
            : length ? (*env)->GetByteArrayElements(env, data, NULL) : NULL;
    if (length && !bytes) return -1;
    if (volume && sub) s->TexSubImage3D(target, level, x, y, z, w, h, d, format, type, bytes);
    else if (volume) s->TexImage3D(target, level, (int)storage, w, h, d, 0, format, type, bytes);
    else if (sub) s->TexSubImage2D(target, level, x, y, w, h, format, type, bytes);
    else s->TexImage2D(target, level, (int)storage, w, h, 0, format, type, bytes);
    int error = (int)s->GetError();
    // D3D12의 24+8 업로드에서만 깊이 평면을 독립적으로 복원한다.
    if (!error && s->d3d12 && length && format == 0x84f9 && type == 0x84fa && target != 0x806f)
        error = restorePackedDepth(s, (unsigned)binding, target, level, x, y, z, w, h, d, bytes);
    if (sub == 2) free(bytes);
    else if (bytes) (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
    return error;
}

/* Allocate immutable storage and initialize every face and slice before returning.
 * 불변 저장소의 모든 면과 층을 초기화한 후에만 호출자에게 돌려준다. */
static int immutableTexture(JNIEnv *env, Surface *s, const jint *v) {
    unsigned target = (unsigned)v[0], storage = (unsigned)v[2];
    int levels = v[1], w = v[3], h = v[4], d = v[5], binding = 0;
    int volume = target == 0x806f || target == 0x8c1a;
    int cube = target == 0x8513;
    if (!s->TexStorage2D || (!volume && !cube && target != TEXTURE_2D)) return 0x0500;
    if (levels < 1 || levels > 13 || w < 1 || w > 4096 || h < 1 || h > 4096 || d < 1 || d > 4096
            || (!volume && d != 1) || (cube && w != h) || (int64_t)w * h * d * (cube ? 6 : 1) > 16777216) return 0x0501;
    s->GetIntegerv(volume ? (target == 0x806f ? 0x806a : 0x8c1d) : (cube ? 0x8514 : 0x8069), &binding);
    if (!binding || (unsigned)binding == s->texture) return 0x0502;
    if (volume) s->TexStorage3D(target, levels, storage, w, h, d);
    else s->TexStorage2D(target, levels, storage, w, h);
    int error = (int)s->GetError();
    if (error) return error;
    // 할당 이후 실패하면 초기화되지 않은 저장소를 다시 사용하지 않도록 문맥을 폐기한다.
    for (int level = 0; level < levels; level++) {
        jint params[11] = { (jint)target, level, 0, 0, w, h, v[6], v[7], 0, 0, d };
        // 배열은 한 번에 모든 층을 채우고 큐브는 면마다 한 번씩 채운다.
        for (int i = 0; i < (cube ? 6 : 1); i++) {
            if (cube) params[0] = 0x8515 + i;
            if (uploadTexture(env, s, 2, params, NULL, 0, volume)) return -1;
        }
        if (w > 1) w /= 2;
        if (h > 1) h /= 2;
        if (target == 0x806f && d > 1) d /= 2;
    }
    return 0;
}

/* 저장 후 임시 대상에 붙여 초기화한다. 부분 실패한 저장 공간은 절대로 사용하지 않는다. */
static int allocateRenderbuffer(Surface *s, unsigned format, int width, int height, int samples) {
    unsigned point;
    int integer = 0;
    if (!s->userRb) return 0x0502;
    if (width < 0 || height < 0 || width > 4096 || height > 4096) return 0x0501;
    switch (format) {
        case 0x8c43:
            if (!(s->textureCaps & 4)) return 0x0500;
            point = COLOR_ATTACHMENT0;
            break;
        case 0x8231: case 0x8233: case 0x8235: case 0x8237:
        case 0x8239: case 0x823b: case 0x8d8e: case 0x8d88:
        case 0x8d82:
            if (!s->GetInteger64v) return 0x500;
            point = COLOR_ATTACHMENT0;
            integer = 1;
            break;
        case 0x8232: case 0x8234: case 0x8236: case 0x8238:
        case 0x823a: case 0x823c: case 0x8d7c: case 0x8d76:
        case 0x8d70: case 0x906f:
            if (!s->GetInteger64v) return 0x500;
            point = COLOR_ATTACHMENT0;
            integer = 2;
            break;
        case 0x8229: case 0x822b: case 0x8051: case 0x8058: case 0x8059:
            if (!s->GetInteger64v) return 0x0500;
            point = COLOR_ATTACHMENT0;
            break;
        case 0x8056: case 0x8057: case 0x8d62: point = COLOR_ATTACHMENT0; break;
        case 0x81a6: case 0x8cac: case 0x88f0: case 0x8cad:
            if (!s->GetInteger64v) return 0x500;
            point = DEPTH_ATTACHMENT;
            break;
        case 0x81a5: point = DEPTH_ATTACHMENT; break;
        case 0x8d48: point = STENCIL_ATTACHMENT; break;
        case 0x84f9: format = 0x88f0; point = DEPTH_ATTACHMENT; break;
        default: return 0x0500;
    }
    if (samples) {
        if (!s->RenderbufferStorageMultisample || integer || samples < 0 || samples > 64) return 0x502;
        if ((int64_t)samples * width * height > 16777216) return 0x505;
        s->RenderbufferStorageMultisample(RENDERBUFFER, samples, format, width, height);
    } else s->RenderbufferStorage(RENDERBUFFER, format, width, height);
    int error = (int)s->GetError();
    if (error) return error;
    if (!width || !height) return 0;
    unsigned temp = 0;
    s->GenFramebuffers(1, &temp);
    if (!temp) return -1;
    s->BindFramebuffer(FRAMEBUFFER, temp);
    s->FramebufferRenderbuffer(FRAMEBUFFER, point, RENDERBUFFER, s->userRb);
    if (format == 0x88f0 || format == 0x8cad) s->FramebufferRenderbuffer(FRAMEBUFFER, STENCIL_ATTACHMENT, RENDERBUFFER, s->userRb);
    int valid = s->CheckFramebufferStatus(FRAMEBUFFER) == COMPLETE;
    if (valid && integer) {
        int zero[4] = { 0 };
        // 첫 사용 전에 색상 마스크와 가위 영역에 관계없이 정수 저장소를 모두 지운다.
        if (s->clipped) s->Disable(SCISSOR_TEST);
        s->ColorMask(1, 1, 1, 1);
        if (integer == 1) s->ClearBufferiv(0x1800, 0, zero);
        else s->ClearBufferuiv(0x1800, 0, (const unsigned *)zero);
        restoreMasks(s);
        if (s->clipped) s->Enable(SCISSOR_TEST);
    } else if (valid) initializeStorage(s, 0);
    restoreFrames(s);
    s->DeleteFramebuffers(1, &temp);
    return valid && !s->GetError() ? 0 : -1;
}

static float realValue(jint bits) {
    float value;
    memcpy(&value, &bits, sizeof(value));
    return value;
}

/* WebGLContext의 명령별 인수 크기와 조회 대상을 제한한다. */
JNIEXPORT jint JNICALL LOADER(gpuCommand)(JNIEnv *env, jclass cls, jint op, jintArray values,
        jbyteArray data, jstring text) {
    (void)cls;
    (void)data;
    Surface *s = activeSurface;
    if (!s) return -1;
    int count = values ? (*env)->GetArrayLength(env, values) : 0;
    // 인수가 모자랄 때 나머지 칸을 암묵적인 0으로 해석하지 않는다.
    int arity = 2;
    switch (op) {
        case 146: case 140: case 141: case 142: case 150: case 126: case 119: case 116: case 117: case 54: case 60: case 67: case 69: case 102: arity = 3; break;
        case 148: case 133: case 130: case 123: case 22: case 23: case 24: case 40: case 83: case 90: case 91:
        case 92: case 94: arity = 4; break;
        case 143: case 72: case 103: case 108: case 109: case 110: case 111: arity = 5; break;
        case 160: case 128: case 20: arity = 6; break;
        case 136: case 134: case 129: case 55: case 56: case 104: arity = 8; break;
        case 135: case 113: arity = 9; break;
        case 131: case 132: arity = 11; break;
        case 147: arity = 16; break;
        case 149: arity = 10; break;
        default: break;
    }
    if (count != arity) return 0x0501;
    jint v[16] = { 0 };
    (*env)->GetIntArrayRegion(env, values, 0, count, v);
    if ((*env)->ExceptionCheck(env)) return -1;
    unsigned object = (unsigned)v[0], param = (unsigned)v[1];
    int result = 0;
    const char *source = NULL;
    if (op >= 156 && op <= 159 && (!s->FenceSync || !s->ClientWaitSync || !s->DeleteSync || !s->WaitSync)) return 0x502;
    if (op >= 151 && op <= 155 && !s->GenQueries) return 0x502;
    if (op >= 137 && op <= 142 && !s->GenSamplers) return 0x502;
    if (op >= 121 && op <= 127 && !s->TransformFeedbackVaryings) return 0x502;
    if (op == 17 && !s->GetFragDataLocation) return 0x502;
    if (op >= 114 && op <= 118 && !s->GetUniformBlockIndex) return 0x502;
    if (op == 2 || (op >= 14 && op <= 17) || op == 114 || op == 115) {
        /* Java의 공개 이름은 버전에 따라 256자 또는 1024자까지다. 내부 치환 후에도 활성 이름 버퍼 안에서만 허용한다. */
        if (!text || (*env)->GetStringLength(env, text) > (op == 2 ? 65536 : 4095)) return 0x0501;
        source = (*env)->GetStringUTFChars(env, text, NULL);
        if (!source) return -1;
    }
    // 포인터나 임의의 함수 주소를 받지 않고 정해진 명령만 실행한다.
    switch (op) {
        case 1: result = (int)s->CreateShader(object); break;
        case 2:
            s->ShaderSource(object, 1, &source, NULL);
            s->CompileShader(object);
            s->GetShaderiv(object, 0x8b81, &result);
            break;
        case 3: s->DeleteShader(object); break;
        case 4: result = (int)s->CreateProgram(); break;
        case 5: s->DeleteProgram(object); break;
        case 6: s->AttachShader(object, param); break;
        case 7: s->DetachShader(object, param); break;
        case 8:
            s->LinkProgram(object);
            s->GetProgramiv(object, 0x8b82, &result);
            break;
        case 9: s->UseProgram(object); break;
        case 10: s->ValidateProgram(object); break;
        case 11:
            if (param != 0x8b83 && param != 0x8b86 && param != 0x8b89
                    && !((param == 0x8a36 || param == 0x8c83 || param == 0x8c7f) && s->GetUniformBlockIndex)) return 0x0500;
            s->GetProgramiv(object, param, &result);
            break;
        case 123: {
            if ((int)object != s->outputCount || object >= 256 || !param || param > (unsigned)(67108864 - s->outputBytes))
                return 0x501;
            int limit = 0;
            s->GetIntegerv(0x8c8b, &limit);
            if ((int)object >= limit) return 0x501;
            if (v[3] <= 0 || v[3] > 4194304) return 0x501;
            s->points = v[3];
            s->paired = s->d3d12 && !v[2];
            unsigned length = param;
            if (s->paired && (s->points & 1)) length += param / (unsigned)s->points;
            s->outputLength[object] = (int)length;
            s->GenBuffers(1, &s->outputs[object]);
            if (!s->outputs[object]) return 0x505;
            s->outputCount++;
            s->outputBytes += (int)param;
            s->BindBuffer(0x8c8e, s->outputs[object]);
            if (s->GetError()) return 0x502;
            // 기록하지 않은 성분에서도 이전 장치 메모리가 노출되지 않게 초기화한다.
            void *zero = calloc(length, 1);
            if (!zero) return 0x505;
            s->BufferData(0x8c8e, length, zero, 0x88e1);
            free(zero);
            if (s->GetError()) return 0x505;
            s->BindBufferBase(0x8c8e, object, s->outputs[object]);
            break;
        }
        case 124:
            if (!s->outputCount || (object != 0 && object != 1 && object != 4)) return 0x502;
            if (!s->paired) s->BeginTransformFeedback(object);
            break;
        case 125:
            if (!s->paired) s->EndTransformFeedback();
            break;
        case 126: {
            if (!data || object >= (unsigned)s->outputCount || v[1] < 0 || v[2] <= 0
                    || v[1] > (*env)->GetArrayLength(env, data) - v[2]) return 0x501;
            s->BindBuffer(0x8c8e, s->outputs[object]);
            if (s->GetError()) return 0x502;
            int length = s->outputLength[object];
            if (v[2] > length || (length != v[2] && (!s->paired || s->runs <= 0 || length % s->runs || v[2] % s->runs)))
                return 0x501;
            const jbyte *mapped = (const jbyte *)s->MapBufferRange(0x8c8e, 0, length, 1);
            if (!mapped) {
                unsigned error = s->GetError();
                return error ? (int)error : 0x505;
            }
            // 정확한 결과 구간만 전송하고 매핑이 유효하지 않으면 문맥을 닫는다.
            if (length == v[2]) (*env)->SetByteArrayRegion(env, data, v[1], v[2], mapped);
            else {
                jbyte *packed = (jbyte *)malloc((size_t)v[2]);
                if (!packed) { s->UnmapBuffer(0x8c8e); return 0x505; }
                int stride = length / s->runs, bytes = v[2] / s->runs;
                // 인스턴스마다 마지막에 덧붙인 정점 하나를 제외한다.
                for (int i = 0; i < s->runs; i++) memcpy(packed + i * bytes, mapped + i * stride, (size_t)bytes);
                (*env)->SetByteArrayRegion(env, data, v[1], v[2], packed);
                free(packed);
            }
            if (!s->UnmapBuffer(0x8c8e)) return -1;
            break;
        }
        case 127:
            if (s->outputCount) s->DeleteBuffers(s->outputCount, s->outputs);
            memset(s->outputs, 0, sizeof(s->outputs));
            s->outputCount = s->outputBytes = s->paired = s->runs = 0;
            break;
        case 121: {
            if (!data || (param != 0x8c8c && param != 0x8c8d)) return 0x501;
            int bytes = (*env)->GetArrayLength(env, data);
            if (bytes < 0 || bytes > 65536) return 0x501;
            const char *names[256] = { NULL };
            char *list = bytes ? (char *)malloc((size_t)bytes) : NULL;
            if (bytes && !list) return 0x505;
            if (bytes) (*env)->GetByteArrayRegion(env, data, 0, bytes, (jbyte *)list);
            int varyingCount = 0, start = 0;
            // 모든 이름은 전송한 구간 안에서 끝나야 하며 빈 목록은 이전 지정을 지운다.
            for (int i = 0; i < bytes; i++) {
                if (list[i]) continue;
                if (varyingCount >= 256 || i - start > 4095) { free(list); return 0x501; }
                names[varyingCount++] = list + start;
                start = i + 1;
            }
            if (start != bytes) { free(list); return 0x501; }
            s->TransformFeedbackVaryings(object, varyingCount, names, param);
            free(list);
            break;
        }
        case 119:
            if (!s->UniformBlockBinding || v[2] < 0 || v[2] >= 256) return 0x501;
            s->UniformBlockBinding(object, param, (unsigned)v[2]);
            break;
        case 120: {
            if (!s->BindBufferBase || object >= 256 || !data) return 0x501;
            int limit = 0;
            s->GetIntegerv(0x8a2f, &limit);
            int length = (*env)->GetArrayLength(env, data);
            if ((int)object >= limit || length <= 0 || length > 262144) return 0x501;
            // 사용자가 지정한 주소를 전달하지 않고 검증한 블록의 복사본만 올린다.
            if (!s->blocks[object]) s->GenBuffers(1, &s->blocks[object]);
            if (!s->blocks[object]) return 0x505;
            s->BindBuffer(0x8a11, s->blocks[object]);
            if (s->GetError()) return 0x502;
            jbyte *bytes = (*env)->GetByteArrayElements(env, data, NULL);
            if (!bytes) return -1;
            s->BufferData(0x8a11, length, bytes, 0x88e8);
            (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
            if (s->GetError()) return 0x505;
            s->BindBufferBase(0x8a11, object, s->blocks[object]);
            break;
        }
        case 114: result = (int)s->GetUniformBlockIndex(object, source); break;
        case 115: {
            unsigned index = ~0u;
            s->GetUniformIndices(object, 1, &source, &index);
            result = (int)index;
            break;
        }
        case 116:
            if (v[2] < 0x8a37 || v[2] > 0x8a3e || v[2] == 0x8a39) return 0x500;
            s->GetActiveUniformsiv(object, 1, &param, (unsigned)v[2], &result);
            break;
        case 117:
            if (v[2] == 0x8a43) {
                int n = 0;
                s->GetActiveUniformBlockiv(object, param, 0x8a42, &n);
                if (s->GetError() || !data || n < 0 || n > 16384 || (*env)->GetArrayLength(env, data) != n * 4) return 0x501;
                if (n == 0) return 0;
                // 장치에서 확인한 원소 수만큼 별도 메모리에 받고 Java 배열과 길이가 같을 때만 복사한다.
                int *indices = calloc((size_t)n, sizeof(int));
                if (!indices) return 0x505;
                s->GetActiveUniformBlockiv(object, param, 0x8a43, indices);
                unsigned error = s->GetError();
                if (!error) (*env)->SetByteArrayRegion(env, data, 0, n * 4, (const jbyte *)indices);
                free(indices);
                return (jint)error;
            }
            if (v[2] != 0x8a3f && v[2] != 0x8a40 && v[2] != 0x8a42 && v[2] != 0x8a44 && v[2] != 0x8a46) return 0x500;
            s->GetActiveUniformBlockiv(object, param, (unsigned)v[2], &result);
            break;
        case 118: {
            char name[4096] = { 0 };
            if (!data || (*env)->GetArrayLength(env, data) != (int)sizeof(name)) return 0x501;
            s->GetActiveUniformBlockName(object, param, (int)sizeof(name), &result, name);
            if (result > 0 && result < (int)sizeof(name)) (*env)->SetByteArrayRegion(env, data, 0, result, (const jbyte *)name);
            break;
        }
        case 14: s->BindAttribLocation(object, param, source); break;
        case 15: result = s->GetAttribLocation(object, source); break;
        case 16: result = s->GetUniformLocation(object, source); break;
        case 17: result = s->GetFragDataLocation(object, source); break;
        case 20: return count == 6 ? vertexInput(env, s, v, data) : 0x0501;
        case 21:
            if (object >= (unsigned)s->attributes) return 0x0501;
            s->DisableVertexAttribArray(object);
            s->capacity[object] = 0;
            break;
        case 22: case 23: return drawVertices(env, s, op == 23, v, data, 0);
        case 110: case 111: return drawVertices(env, s, op == 111, v, data, 1);
        case 112:
            if (object >= (unsigned)s->attributes || !s->VertexAttribDivisor) return 0x501;
            s->VertexAttribDivisor(object, param);
            s->divisor[object] = param;
            break;
        case 24:
            if (count != 4 || v[2] < 0 || v[3] < 0) return 0x0501;
            s->Viewport(v[0], v[1], v[2], v[3]);
            break;
        case 25: result = s->attributes; break;
        case 30: case 31: case 32: case 33: case 37: case 122: return queryVariable(env, s, op, object, v[1], values, data);
        case 34: case 35: case 36: case 38: case 39: return setVariable(env, s, op, v[0], v[1], data);
        case 129: {
            if (!s->ClearBufferuiv || v[2] < 0 || v[2] >= 16 || param < 0x1800 || (param > 0x1802 && param != 0x84f9)) return 0x501;
            int components[4];
            memcpy(components, v + 3, sizeof(components));
            if (object == 0) s->ClearBufferiv(param, v[2], components);
            else if (object == 1) s->ClearBufferuiv(param, v[2], (const unsigned *)components);
            else if (object == 2) {
                float values4[4];
                memcpy(values4, v + 3, sizeof(values4));
                s->ClearBufferfv(param, v[2], values4);
            } else if (object == 3) s->ClearBufferfi(param, v[2], realValue(v[3]), v[4]);
            else return 0x501;
            break;
        }
        case 128:
        case 40: {
            unsigned format = op == 40 ? RGBA : (unsigned)v[4], type = op == 40 ? UNSIGNED_BYTE : (unsigned)v[5];
            int pixelBytes = 4;
            if (op == 128) {
                if (!s->GetInteger64v || !s->readFbo) return 0x502;
                if (format == 0x8d99 && (type == 0x1404 || type == 0x1405)) pixelBytes = 16;
                else if (format != RGBA || type != 0x8368) return 0x502;
            }
            // 교집합만 읽어 임시 배열에 복사한다. 영역 밖과 행 패딩은 Java에서 처리한다.
            if (!data || v[0] < 0 || v[1] < 0 || v[2] < 1 || v[3] < 1
                    || v[0] > (s->readFbo ? 4096 : s->width) - v[2]
                    || v[1] > (s->readFbo ? 4096 : s->height) - v[3]
                    || (int64_t)v[2] * v[3] * pixelBytes != (*env)->GetArrayLength(env, data)) return 0x0501;
            // 사용자 대상이 기본 캔버스보다 클 수 있으므로 별도 영 초기화 공간을 쓴다.
            int length = v[2] * v[3] * pixelBytes;
            if (length > 67108864) return 0x505;
            unsigned char *dest = s->readFbo ? calloc((size_t)length, 1) : s->rgba;
            if (!dest) return 0x0505;
            if (!s->readFbo && !resolveColor(s)) return -1;
            s->ReadPixels(v[0], v[1], v[2], v[3], format, type, dest);
            if (!s->readFbo && s->samples) s->BindFramebuffer(0x8ca8, s->fbo);
            unsigned status = s->GetError();
            if (!status) (*env)->SetByteArrayRegion(env, data, 0, length, (const jbyte *)dest);
            if (s->readFbo) free(dest);
            return (jint)status;
        }
        case 50: {
            unsigned name = 0;
            s->GenTextures(1, &name);
            result = (int)name;
            break;
        }
        case 51:
            if (object == s->texture) return 0x0502;
            s->DeleteTextures(1, &object);
            break;
        case 52:
            if (param == s->texture) return 0x0502;
            s->BindTexture(object, param);
            break;
        case 53: s->ActiveTexture(object); break;
        case 160: {
            /* 비영 기준 단계부터 연속한 RGBA8 범위만 임시 불변 저장소에 복사한다. */
            int base = v[0], levels = v[1], w = v[2], h = v[3], binding = 0, settings[4];
            unsigned keys[] = { 0x2800, 0x2801, 0x2802, 0x2803 }, temp = 0, copy = 0;
            if (!(s->textureCaps & 8) || !s->TexStorage2D) return 0x502;
            if (base < 1 || base >= 12 || levels < 2 || levels > 13 - base || w < 1 || h < 1
                    || w > (4096 >> base) || h > (4096 >> base) || (w | h) < (1 << (levels - 1))) return 0x501;
            s->GetIntegerv(0x8069, &binding);
            if (!binding || (unsigned)binding == s->texture) return 0x502;
            for (int i = 0; i < 4; ++i) s->GetTexParameteriv(TEXTURE_2D, keys[i], &settings[i]);
            s->GenFramebuffers(1, &temp);
            s->GenTextures(1, &copy);
            int error = (int)s->GetError();
            if (!error && (!temp || !copy)) error = 0x505;
            if (!error) {
                s->BindFramebuffer(0x8ca8, temp);
                s->BindTexture(TEXTURE_2D, copy);
                error = (int)s->GetError();
            }
            if (!error) {
                s->TexStorage2D(TEXTURE_2D, levels, 0x8058, w, h);
                for (int i = 0; i < 4; ++i) s->TexParameteri(TEXTURE_2D, keys[i], settings[i]);
                float low, high;
                memcpy(&low, &v[4], sizeof(low));
                memcpy(&high, &v[5], sizeof(high));
                s->TexParameterf(TEXTURE_2D, 0x813a, low);
                s->TexParameterf(TEXTURE_2D, 0x813b, high);
                error = (int)s->GetError();
            }
            /* 각 단계가 읽기 가능한지 확인한 후 전체를 복사한다. 일부만 채운 복사본은 공개하지 않는다. */
            for (int i = 0; !error && i < levels; i++) {
                s->FramebufferTexture2D(0x8ca8, COLOR_ATTACHMENT0, TEXTURE_2D, (unsigned)binding, base + i);
                error = (int)s->GetError();
                if (!error && s->CheckFramebufferStatus(0x8ca8) != COMPLETE) error = 0x506;
                if (error) break;
                s->CopyTexSubImage2D(TEXTURE_2D, i, 0, 0, 0, 0, w, h);
                error = (int)s->GetError();
                if (w > 1) w /= 2;
                if (h > 1) h /= 2;
            }
            s->BindFramebuffer(0x8ca8, s->readFbo ? s->readFbo : s->fbo);
            if (temp) s->DeleteFramebuffers(1, &temp);
            if (s->GetError()) return -1;
            if (error) {
                s->BindTexture(TEXTURE_2D, (unsigned)binding);
                if (copy) s->DeleteTextures(1, &copy);
                return error == 0x507 ? -1 : error;
            }
            result = (int)copy;
            break;
        }
        case 54:
            if (count != 3) return 0x0501;
            s->TexParameteri(object, param, v[2]);
            break;
        case 55: case 56: return uploadTexture(env, s, op == 56, v, data, 0, 0);
        case 113: return v[8] ? uploadTexture(env, s, 0, v, data, (unsigned)v[8], 0) : 0x0500;
        case 156: {
            /* 비어 있는 슬롯만 사용하고 종료를 기다리지 않고 명령을 제출한다. */
            unsigned i = 0;
            while (i < 4096 && s->syncs[i]) i++;
            if (i == 4096) return 0x505;
            s->syncs[i] = s->FenceSync(0x9117, 0);
            if (s->syncs[i]) {
                result = (int)i + 1;
                s->Flush();
            }
            break;
        }
        case 157: case 158: case 159: {
            if (!object || object > 4096 || !s->syncs[object - 1]) return 0x502;
            void *sync = s->syncs[object - 1];
            if (op == 157) {
                s->DeleteSync(sync);
                s->syncs[object - 1] = NULL;
            } else if (op == 158) {
                if (param > 1) return 0x502;
                result = (int)s->ClientWaitSync(sync, param, 0);
            } else {
                /* GPU 명령 순서만 지정하며 CPU 쪽에는 대기를 걸지 않는다. */
                s->WaitSync(sync, 0, (uint64_t)-1);
            }
            break;
        }
        case 151: {
            unsigned name = 0;
            s->GenQueries(1, &name);
            result = (int)name;
            break;
        }
        case 152: s->DeleteQueries(1, &object); break;
        case 153:
            s->BeginQuery(object, param);
            if (object == 0x8c88) s->pointCorrection = 0;
            break;
        case 154:
            s->EndQuery(object);
            if (object == 0x8c88) result = (int)s->pointCorrection;
            s->Flush();
            break;
        case 155: {
            if (param != 0x8866 && param != 0x8867) return 0x500;
            unsigned value = 0;
            s->GetQueryObjectuiv(object, param, &value);
            result = (int)value;
            break;
        }
        case 137: {
            unsigned name = 0;
            s->GenSamplers(1, &name);
            result = (int)name;
            break;
        }
        case 138: s->DeleteSamplers(1, &object); break;
        case 139: s->BindSampler(object, param); break;
        case 140: s->SamplerParameteri(object, param, v[2]); break;
        case 141: case 142: {
            if (param != 0x813a && param != 0x813b) return 0x500;
            float lod;
            memcpy(&lod, v + 2, sizeof(lod));
            if (op == 141) s->SamplerParameterf(object, param, lod);
            else s->TexParameterf(object, param, lod);
            break;
        }
        case 134: return immutableTexture(env, s, v);
        case 131: case 132: return uploadTexture(env, s, op == 132, v, data, (unsigned)v[8], 1);
        case 57: s->GenerateMipmap(object); break;
        case 58:
            if (object != 0x0d33 && object != 0x851c && object != 0x8b4d && object != 0x8872 && object != 0x8b4c)
                return 0x0500;
            s->GetIntegerv(object, &result);
            break;
        case 59:
            if (param != 0x2800 && param != 0x2801 && param != 0x2802 && param != 0x2803
                    && !(s->GetInteger64v && (param == 0x8072 || param == 0x884c || param == 0x884d))) return 0x0500;
            s->GetTexParameteriv(object, param, &result);
            break;
        case 150: case 60:
            if (count != 3 || s->auxiliary || s->userFbo || s->resolved) return 0x0502;
            s->depth = v[0];
            s->stencil = v[1];
            s->opaque = v[2];
            if (s->opaque && s->BlitFramebuffer) {
                // 불투명 WebGL 2의 기본 저장 형식은 RGB8 멀티샘플 해소와 일치시킨다.
                s->BindTexture(TEXTURE_2D, s->texture);
                s->TexImage2D(TEXTURE_2D, 0, 0x8051, s->width, s->height, 0, 0x1907, UNSIGNED_BYTE, NULL);
                s->BindTexture(TEXTURE_2D, 0);
            }
            // 새 문맥에 한해 4배 표본 저장소를 시도하고 할당할 수 없으면 단일 표본으로 되돌린다.
            if (op == 150 && s->BlitFramebuffer && (int64_t)s->width * s->height <= 8388608) {
                int limit = 0;
                s->GetIntegerv(0x8d57, &limit);
                if (limit >= 4) {
                    s->resolved = s->fbo;
                    s->fbo = 0;
                    s->GenFramebuffers(1, &s->fbo);
                    s->GenRenderbuffers(1, &s->multisampleColor);
                    s->samples = 4;
                    if (s->fbo && s->multisampleColor && defaultStorage(s) && s->samples > 0) {
                        result = s->samples;
                        break;
                    }
                    s->GetError();
                    if (s->fbo) s->DeleteFramebuffers(1, &s->fbo);
                    if (s->multisampleColor) s->DeleteRenderbuffers(1, &s->multisampleColor);
                    s->fbo = s->resolved;
                    s->resolved = s->multisampleColor = 0;
                    s->samples = 0;
                }
            }
            if (!defaultStorage(s)) return -1;
            break;
        case 61: case 64: {
            unsigned name = 0;
            if (op == 61) s->GenFramebuffers(1, &name);
            else s->GenRenderbuffers(1, &name);
            result = (int)name;
            break;
        }
        case 62:
            if (object == s->fbo) return 0x0502;
            if (!param) param = FRAMEBUFFER;
            if (param != FRAMEBUFFER && (!s->GetInteger64v || (param != 0x8ca8 && param != 0x8ca9))) return 0x500;
            s->BindFramebuffer(param, object ? object : s->fbo);
            if (s->GetError()) return 0x0502;
            if (param != 0x8ca8) s->userFbo = object;
            if (param != 0x8ca9) s->readFbo = object;
            restoreMasks(s);
            break;
        case 63:
            if (object == s->fbo || object == s->userFbo || object == s->readFbo) return 0x0502;
            s->DeleteFramebuffers(1, &object);
            break;
        case 65:
            if (object && object == s->auxiliary) return 0x0502;
            s->BindRenderbuffer(RENDERBUFFER, object);
            if (s->GetError()) return 0x0502;
            s->userRb = object;
            break;
        case 66:
            if (object == s->auxiliary) return 0x0502;
            if (s->userRb == object) s->userRb = 0;
            s->DeleteRenderbuffers(1, &object);
            break;
        case 67: return allocateRenderbuffer(s, object, v[1], v[2], 0);
        case 147: {
            if (!s->GetInternalformativ) return 0x502;
            int n = 0;
            s->GetInternalformativ(RENDERBUFFER, object, 0x9380, 1, &n);
            int error = (int)s->GetError();
            if (error) return error;
            if (n < 0 || n > 15) return 0x505;
            v[0] = n;
            int supported[15] = { 0 };
            if (n) s->GetInternalformativ(RENDERBUFFER, object, 0x80a9, n, supported);
            // Windows의 jint와 GL 정수는 같은 크기지만 포인터 자료형이 다르다.
            for (int i = 0; i < n; i++) v[i + 1] = supported[i];
            (*env)->SetIntArrayRegion(env, values, 0, n + 1, v);
            return (int)s->GetError();
        }
        case 148: {
            if (!s->RenderbufferStorageMultisample) return 0x502;
            int error = allocateRenderbuffer(s, object, v[1], v[2], v[3]);
            if (error) return error;
            s->GetRenderbufferParameteriv(RENDERBUFFER, 0x8cab, &result);
            break;
        }
        case 68:
            if (!s->userFbo || (param && param == s->auxiliary)) return 0x0502;
            if (object == 0x821a) {
                s->FramebufferRenderbuffer(FRAMEBUFFER, DEPTH_ATTACHMENT, RENDERBUFFER, param);
                s->FramebufferRenderbuffer(FRAMEBUFFER, STENCIL_ATTACHMENT, RENDERBUFFER, param);
            } else s->FramebufferRenderbuffer(FRAMEBUFFER, object, RENDERBUFFER, param);
            break;
        case 133:
            if (!s->FramebufferTextureLayer || !s->userFbo || param == s->texture) return 0x502;
            if (v[2] < 0 || v[2] > 12 || v[3] < 0 || v[3] >= 4096) return 0x501;
            s->FramebufferTextureLayer(FRAMEBUFFER, object, param, v[2], v[3]);
            break;
        case 130:
            if (!s->GetInteger64v || !s->userFbo || param == s->texture || v[3] < 0 || v[3] > 12) return 0x502;
            s->FramebufferTexture2D(FRAMEBUFFER, object, (unsigned)v[2], param, v[3]);
            break;
        case 69:
            if (!s->userFbo || count != 3 || param == s->texture) return 0x0502;
            s->FramebufferTexture2D(FRAMEBUFFER, object, (unsigned)v[2], param, 0);
            break;
        case 146:
            if (!s->GetFramebufferAttachmentParameteriv || (object != 0x8ca8 && object != 0x8ca9)
                    || v[2] < 0x8210 || v[2] > 0x8217) return 0x500;
            if (v[2] == 0x8215 && s->opaque && !(object == 0x8ca8 ? s->readFbo : s->userFbo)) result = 0;
            else s->GetFramebufferAttachmentParameteriv(object, param, (unsigned)v[2], &result);
            break;
        case 149:
            if (!s->BlitFramebuffer || (v[8] & ~0x4500) || (v[9] != 0x2600 && v[9] != 0x2601)) return 0x501;
            // 각 축의 부호 있는 차가 장치 정수의 범위를 초과하지 않도록 한다.
            for (int i = 0; i < 8; i += 4) {
                if (llabs((int64_t)v[i + 2] - v[i]) > INT32_MAX || llabs((int64_t)v[i + 3] - v[i + 1]) > INT32_MAX) return 0x501;
            }
            s->BlitFramebuffer(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], (unsigned)v[8], (unsigned)v[9]);
            break;
        case 144: {
            if (!s->DrawBuffers || param > 16 || (!s->userFbo && param != 1)) return 0x502;
            unsigned buffers[16] = { 0 };
            // 각 위치는 같은 번호의 색상 연결 또는 NONE만 선택할 수 있다.
            for (unsigned i = 0; i < param; i++) buffers[i] = (object & (1u << i)) ? COLOR_ATTACHMENT0 + i : 0;
            s->DrawBuffers((int)param, buffers);
            int error = (int)s->GetError();
            if (!error && !s->userFbo) s->backDrawDisabled = !object;
            return error;
        }
        case 145: {
            if (!s->ReadBuffer || (object && (object < COLOR_ATTACHMENT0 || object >= COLOR_ATTACHMENT0 + 16))) return 0x500;
            s->ReadBuffer(object);
            int error = (int)s->GetError();
            if (!error && !s->readFbo) s->backReadDisabled = !object;
            return error;
        }
        case 143:
            if (!s->FramebufferTextureLayer || !s->readFbo) return 0x502;
            if (v[2] == RENDERBUFFER) {
                if (param && param == s->auxiliary) return 0x502;
                s->FramebufferRenderbuffer(0x8ca8, object, RENDERBUFFER, param);
            } else {
                if (param == s->texture || v[3] < 0 || v[3] > 12 || v[4] < 0 || v[4] >= 4096) return 0x502;
                if (v[2] == 0x806f || v[2] == 0x8c1a || !v[2])
                    s->FramebufferTextureLayer(0x8ca8, object, param, v[3], v[4]);
                else s->FramebufferTexture2D(0x8ca8, object, (unsigned)v[2], param, v[3]);
            }
            break;
        case 70: result = (int)s->CheckFramebufferStatus(object == 0x8ca8 ? 0x8ca8 : FRAMEBUFFER); break;
        case 71:
            if (!s->userRb || object < 0x8d50 || object > 0x8d55) return 0x0500;
            s->GetRenderbufferParameteriv(RENDERBUFFER, object, &result);
            break;
        case 72:
            if (count != 5 || (object & ~0x4500u)) return 0x0501;
            memcpy(s->color, &v[1], sizeof(s->color));
            s->ClearColor(s->color[0], s->color[1], s->color[2], s->color[3]);
            s->Clear(object);
            break;
        case 73:
            if ((object < 0x0d52 || object > 0x0d57) && object != 0x84e8) return 0x0500;
            s->GetIntegerv(object, &result);
            if (object == 0x0d55 && s->opaque && !s->userFbo) result = 0;
            break;
        case 80:
            switch (object) {
                case 0x0b44: case 0x0b71: case 0x0b90: case 0x0bd0: case 0x0be2:
                case 0x8037: case 0x809e: case 0x80a0: case 0x8c89:
                    if (object == 0x8c89 && !s->GetInteger64v) return 0x500;
                    if (object == 0x8c89) s->discard = param != 0;
                    if (param) s->Enable(object);
                    else s->Disable(object);
                    break;
                default: return 0x500;
            }
            break;
        case 81: s->clearDepth = realValue(v[0]); s->ClearDepthf(s->clearDepth); break;
        case 82: s->clearStencil = v[0]; s->ClearStencil(v[0]); break;
        case 83:
            if (count != 4) return 0x501;
            // 기본 버퍼의 고정 알파를 제외한 쓰기 상태는 바인딩과 독립적이다.
            for (int i = 0; i < 4; ++i) s->write[i] = (unsigned char)(v[i] != 0);
            restoreMasks(s);
            break;
        case 84: s->depthWrite = (unsigned char)(object != 0); s->DepthMask(s->depthWrite); break;
        case 85: s->DepthFunc(object); break;
        case 86: s->DepthRangef(realValue(v[0]), realValue(v[1])); break;
        case 87: s->FrontFace(object); break;
        case 88: s->CullFace(object); break;
        case 89:
            s->StencilMaskSeparate(object, param);
            if (object == 0x404 || object == 0x408) s->frontWrite = param;
            if (object == 0x405 || object == 0x408) s->backWrite = param;
            break;
        case 90:
            if (count != 4) return 0x501;
            s->StencilFuncSeparate(object, param, v[2], (unsigned)v[3]);
            break;
        case 91:
            if (count != 4) return 0x501;
            s->StencilOpSeparate(object, param, (unsigned)v[2], (unsigned)v[3]);
            break;
        case 92:
            if (count != 4) return 0x501;
            s->BlendColor(realValue(v[0]), realValue(v[1]), realValue(v[2]), realValue(v[3]));
            break;
        case 93: s->BlendEquationSeparate(object, param); break;
        case 94:
            if (count != 4) return 0x501;
            s->BlendFuncSeparate(object, param, (unsigned)v[2], (unsigned)v[3]);
            break;
        case 95: s->SampleCoverage(realValue(v[0]), (unsigned char)(param != 0)); break;
        case 96: s->PolygonOffset(realValue(v[0]), realValue(v[1])); break;
        case 97: s->LineWidth(realValue(v[0])); break;
        case 98:
            if (object != 0x8192 && (object != 0x8b8b || !s->GetInteger64v)) return 0x500;
            s->Hint(object, param);
            break;
        case 99: {
            if (object != 0x846d && object != 0x846e && !(object == 0x84fd && s->GetInteger64v)) return 0x500;
            float bounds[2] = { 0, 0 };
            s->GetFloatv(object, bounds);
            memcpy(v, bounds, sizeof(bounds));
            (*env)->SetIntArrayRegion(env, values, 0, 2, v);
            return (jint)s->GetError();
        }
        case 100:
            if (object) s->Finish();
            else s->Flush();
            break;
        case 101: {
            int limits[2] = { 0, 0 };
            // MAX_VIEWPORT_DIMS 두 값과 단일 정수 한도만 허용한다.
            if (object != 0x0d3a && object != 0x0d50 && object != 0x8dfb
                    && object != 0x8dfc && object != 0x8dfd) {
                if (!s->GetFragDataLocation) return 0x500;
                // ES 3에서도 스칼라로 반환하는 정수 한도만 허용한다.
                switch (object) {
                    case 0x8073: case 0x88ff: case 0x8a2e: case 0x8a2d: case 0x8a2b:
                    case 0x8d57: case 0x8c8a: case 0x8c8b: case 0x8c80: case 0x8a2f:
                    case 0x8a34: case 0x80e8: case 0x80e9:
                    case 0x8824: case 0x8cdf: case 0x9122: case 0x9125:
                    case 0x8904: case 0x8905: case 0x8b4b: case 0x8b49: case 0x8b4a:
                        break;
                    default: return 0x500;
                }
            }
            s->GetIntegerv(object, limits);
            v[0] = limits[0];
            v[1] = limits[1];
            (*env)->SetIntArrayRegion(env, values, 0, 2, v);
            return (jint)s->GetError();
        }
        case 102: {
            int precision[3] = { 0, 0, 0 };
            if ((object != 0x8b30 && object != 0x8b31) || param < 0x8df0 || param > 0x8df5) return 0x500;
            s->GetShaderPrecisionFormat(object, param, precision, precision + 2);
            v[0] = precision[0];
            v[1] = precision[1];
            v[2] = precision[2];
            (*env)->SetIntArrayRegion(env, values, 0, 3, v);
            return (jint)s->GetError();
        }
        case 108: case 109:
            if (object >= (unsigned)s->attributes || !s->VertexAttribI4i) return 0x501;
            if (op == 108) s->VertexAttribI4i(object, v[1], v[2], v[3], v[4]);
            else s->VertexAttribI4ui(object, (unsigned)v[1], (unsigned)v[2], (unsigned)v[3], (unsigned)v[4]);
            break;
        case 103:
            if (object >= (unsigned)s->attributes) return 0x501;
            s->VertexAttrib4f(object, realValue(v[1]), realValue(v[2]), realValue(v[3]), realValue(v[4]));
            break;
        case 107: {
            // 단일 64비트 정수만 허용하고 상하위 워드를 분리해 반환한다.
            if (!s->GetInteger64v || (object != 0x8d6b && object != 0x9111 && object != 0x8a30
                    && object != 0x8a31 && object != 0x8a33)) return 0x500;
            int64_t limit = 0;
            s->GetInteger64v(object, &limit);
            v[0] = (jint)((uint64_t)limit >> 32);
            v[1] = (jint)((uint64_t)limit & 0xffffffffu);
            (*env)->SetIntArrayRegion(env, values, 0, 2, v);
            return (jint)s->GetError();
        }
        case 106:
            result = s->textureCaps;
            break;
        case 105:
            /* 화면에 합성한 기본 버퍼만 지우고 사용자 바인딩과 쓰기 상태를 유지한다. */
            if (s->userFbo) s->BindFramebuffer(FRAMEBUFFER, s->fbo);
            clearBackBuffer(s);
            if (s->userFbo) restoreFrames(s);
            break;


        case 135: case 136: case 104: {
            int volume = op == 135, define = op == 136;
            if (op != 104 && !s->CopyTexSubImage3D) return 0x502;
            if (volume ? object != 0x806f && object != 0x8c1a : object != TEXTURE_2D && (object < 0x8515 || object > 0x851a)) return 0x500;
            if (volume && (v[8] < 0 || v[8] >= 4096)) return 0x501;
            if (param > 12 || v[2] < 0 || v[3] < 0 || v[4] < 0 || v[5] < 0 || v[6] < 1 || v[7] < 1
                    || (define ? v[6] > (4096 >> param) : v[2] > (4096 >> param) - v[6]) || v[3] > (4096 >> param) - v[7]
                    || v[4] > (s->readFbo ? 4096 : s->width) - v[6]
                    || v[5] > (s->readFbo ? 4096 : s->height) - v[7]) return 0x501;
            int binding = 0;
            s->GetIntegerv(volume ? (object == 0x806f ? 0x806a : 0x8c1d)
                    : (object == TEXTURE_2D ? 0x8069 : 0x8514), &binding);
            if (!binding || (unsigned)binding == s->texture) return 0x502;
            if (!s->readFbo && !resolveColor(s)) return -1;
            if (volume) s->CopyTexSubImage3D(object, v[1], v[2], v[3], v[8], v[4], v[5], v[6], v[7]);
            else if (define) s->CopyTexImage2D(object, v[1], (unsigned)v[2], v[4], v[5], v[6], v[7], 0);
            else s->CopyTexSubImage2D(object, v[1], v[2], v[3], v[4], v[5], v[6], v[7]);
            if (!s->readFbo && s->samples) s->BindFramebuffer(0x8ca8, s->fbo);
            break;
        }
        default: return 0x0500;
    }
    if (source) (*env)->ReleaseStringUTFChars(env, text, source);
    unsigned error = s->GetError();
    if (error == 0x0507) return -1;
    v[0] = (jint)result;
    (*env)->SetIntArrayRegion(env, values, 0, 1, v);
    return (jint)error;
}
