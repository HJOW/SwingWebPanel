/* EGL on a private X11 display. No mandatory GL or X11 dependencies at load time. */
#define _GNU_SOURCE
#define EGL_NO_X11 1
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <dlfcn.h>
#include <stdio.h>
#include <string.h>
#include "../common/graphics.h"

#define EGL_API(X) \
    X(eglGetDisplay) X(eglInitialize) X(eglTerminate) X(eglBindAPI) \
    X(eglChooseConfig) X(eglCreateContext) X(eglCreatePbufferSurface) \
    X(eglDestroyContext) X(eglDestroySurface) X(eglMakeCurrent) \
    X(eglGetProcAddress) X(eglQueryString) X(eglReleaseThread)
#define MEMBER(fn) __typeof__(&fn) fn;
typedef struct {
    void *egl, *gles, *x11, *connection, *glx;
    void *(*openDisplay)(const char *);
    int (*closeDisplay)(void *);
    EGL_API(MEMBER)
    EGLDisplay display;
    EGLContext context;
    EGLSurface pbuffer;
} Platform;

static SWP_THREAD Platform platform;

SwpProc swpProc(const char *name) {
    SwpProc address = platform.gles ? dlsym(platform.gles, name) : NULL;
    return address ? address : platform.eglGetProcAddress(name);
}

void swpRelease(void) {
    Platform *s = &platform;
    /* 다른 UI나 영상 파이프라인이 사용하는 공유 디스플레이에는 접근하지 않는다. */
    if (s->display) {
        s->eglMakeCurrent(s->display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        if (s->context) s->eglDestroyContext(s->display, s->context);
        if (s->pbuffer) s->eglDestroySurface(s->display, s->pbuffer);
        s->eglTerminate(s->display);
        s->eglReleaseThread();
    }
    if (s->connection) s->closeDisplay(s->connection);
    if (s->glx) dlclose(s->glx);
    if (s->gles) dlclose(s->gles);
    if (s->egl) dlclose(s->egl);
    if (s->x11) dlclose(s->x11);
    memset(s, 0, sizeof(*s));
}

const char *swpMakeCurrent(int major, char *device, size_t size) {
    Platform *s = &platform;
    s->egl = dlopen("libEGL.so.1", RTLD_NOW | RTLD_LOCAL | RTLD_NODELETE);
    if (!s->egl) return "No EGL runtime";
    s->gles = dlopen("libGLESv2.so.2", RTLD_NOW | RTLD_LOCAL | RTLD_NODELETE);
    s->x11 = dlopen("libX11.so.6", RTLD_NOW | RTLD_LOCAL);
    if (!s->x11) return "No X11 runtime";
    s->openDisplay = dlsym(s->x11, "XOpenDisplay");
    s->closeDisplay = dlsym(s->x11, "XCloseDisplay");
    if (!s->openDisplay || !s->closeDisplay) return "Incomplete X11 runtime";
#define RESOLVE(fn) if (!(s->fn = dlsym(s->egl, #fn))) return "Missing " #fn;
    EGL_API(RESOLVE)
    s->connection = s->openDisplay(NULL);
    if (!s->connection) return "No X11 display";
    /* EGL_PLATFORM 환경 변수가 가리키는 다른 플랫폼에 X11 포인터를 전달하지 않는다. */
    PFNEGLGETPLATFORMDISPLAYPROC getDisplay = dlsym(s->egl, "eglGetPlatformDisplay");
    if (!getDisplay) return "EGL 1.5 required";
    EGLDisplay display = getDisplay(EGL_PLATFORM_X11_KHR, s->connection, NULL);
    EGLint a, b;
    if (!display || !s->eglInitialize(display, &a, &b)) return "No EGL X11 display";
    s->display = display;
    if (!s->eglBindAPI(EGL_OPENGL_ES_API)) return "No OpenGL ES API";
    EGLint configAttrs[] = {
        EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_CONFIG_CAVEAT, EGL_NONE,
        EGL_RENDERABLE_TYPE, major == 3 ? EGL_OPENGL_ES3_BIT : EGL_OPENGL_ES2_BIT,
        EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8, EGL_NONE
    };
    EGLConfig config;
    EGLint count = 0;
    if (!s->eglChooseConfig(display, configAttrs, &config, 1, &count) || !count) return "No EGL pbuffer format";
    const EGLint pbufferAttrs[] = { EGL_WIDTH, 1, EGL_HEIGHT, 1, EGL_NONE };
    s->pbuffer = s->eglCreatePbufferSurface(display, config, pbufferAttrs);
    if (!s->pbuffer) return "EGL pbuffer allocation failed";
    EGLint attrs[] = { EGL_CONTEXT_CLIENT_VERSION, major, EGL_NONE };
    s->context = s->eglCreateContext(display, config, EGL_NO_CONTEXT, attrs);
    if (!s->context || !s->eglMakeCurrent(display, s->pbuffer, s->pbuffer, s->context)) return "EGL ES activation failed";
    const char *extensions = s->eglQueryString(display, EGL_EXTENSIONS);
    const char *driver = NULL;
    if (extensions && strstr(extensions, "EGL_MESA_query_driver")) {
        PFNEGLGETDISPLAYDRIVERNAMEPROC name =
                (PFNEGLGETDISPLAYDRIVERNAMEPROC)s->eglGetProcAddress("eglGetDisplayDriverName");
        if (name) driver = name(display);
    }
    snprintf(device, size, "EGL %d.%d %s", a, b, driver ? driver : "unknown");
    return NULL;
}

int swpHardware(const char *renderer, const char *device) {
    Platform *s = &platform;
    if (strstr(renderer, "D3D12 (")) {
        // WSL의 드라이버가 EGL 종료 후에도 내부 작업을 마칠 수 있게 이미 열린 런타임 코드만 유지한다.
        const char *libraries[] = { "libdxcore.so", "libd3d12.so", "libd3d12core.so" };
        for (unsigned i = 0; i < sizeof(libraries) / sizeof(libraries[0]); ++i) {
            void *module = dlopen(libraries[i], RTLD_NOLOAD | RTLD_NOW | RTLD_NODELETE);
            if (module) dlclose(module);
        }
    }
    // Mesa의 EGL 로더 이름이 swrast여도 실제 장치는 WSL의 D3D12일 수 있다.
    s->glx = dlopen("libGLX.so.0", RTLD_NOW | RTLD_LOCAL | RTLD_NODELETE);
    if (s->glx) {
        int (*screen)(void *) = dlsym(s->x11, "XDefaultScreen");
        void *(*proc)(const char *) = dlsym(s->glx, "glXGetProcAddress");
        const char *(*extensions)(void *, int) = dlsym(s->glx, "glXQueryExtensionsString");
        const char *list = screen && extensions ? extensions(s->connection, screen(s->connection)) : NULL;
        if (screen && proc && list && strstr(list, "GLX_MESA_query_renderer")) {
            int (*query)(void *, int, int, int, unsigned *) = proc("glXQueryRendererIntegerMESA");
            const char *(*name)(void *, int, int, int) = proc("glXQueryRendererStringMESA");
            int n = screen(s->connection);
            unsigned accelerated = 0;
            if (query && name && query(s->connection, n, 0, 0x8186, &accelerated)) {
                const char *model = name(s->connection, n, 0, 0x8184);
                if (model && !strcmp(model, renderer)) return accelerated == 1;
            }
        }
    }
    // 명시적인 하드웨어 드라이버에 한정한다. 이름이 불명확하면 지원으로 간주하지 않는다.
    const char *drivers[] = { "iris", "i965", "crocus", "radeonsi", "r600", "nouveau",
            "asahi", "panfrost", "freedreno", "v3d", "etnaviv" };
    const char *id = strrchr(device, ' ');
    for (unsigned i = 0; i < sizeof(drivers) / sizeof(drivers[0]); ++i) {
        if (id && !strcmp(id + 1, drivers[i])) return 1;
    }
    return !strncmp(renderer, "NVIDIA ", 7) && !strstr(device, "swrast");
}
