/* GStreamer 1.x discovery. No mandatory media dependency at library load time. */
#include <jni.h>
#include <dlfcn.h>
#include <pthread.h>
#include <gst/app/gstappsink.h>
#include <gst/app/gstappsrc.h>

#define LOADER(method) Java_org_duckdns_hjow_swingwebpanel_nativebridge_NativeBridgeLoader_##method
#define CORE_API(X) \
    X(gst_init_check) X(gst_element_factory_find) X(gst_object_unref) \
    X(gst_element_factory_list_get_elements) X(gst_element_factory_list_filter) \
    X(gst_caps_from_string) X(gst_caps_unref) X(gst_plugin_feature_list_free)
#define APP_API(X) X(gst_app_sink_try_pull_sample) X(gst_app_src_push_buffer)
#define ENTRY(fn) __typeof__(&fn) fn;
static struct {
    CORE_API(ENTRY)
    APP_API(ENTRY)
} api;
static pthread_once_t once = PTHREAD_ONCE_INIT;
static jint registry;

/* 사용 가능한 요소인지 확인한 뒤 레지스트리 참조를 돌려준다. */
static int available(const char *name) {
    GstElementFactory *factory = api.gst_element_factory_find(name);
    if (!factory) return 0;
    api.gst_object_unref(factory);
    return 1;
}

static int accepts(GList *decoders, const char *format) {
    GstCaps *caps = api.gst_caps_from_string(format);
    if (!caps) return 0;
    GList *matches = api.gst_element_factory_list_filter(decoders, caps, GST_PAD_SINK, FALSE);
    api.gst_caps_unref(caps);
    if (!matches) return 0;
    api.gst_plugin_feature_list_free(matches);
    return 1;
}

static void discover(void) {
    /* GStreamer 형식은 프로세스 전역이므로 사용 후에도 라이브러리를 내리지 않는다. */
    void *core = dlopen("libgstreamer-1.0.so.0", RTLD_NOW | RTLD_LOCAL);
    if (!core) return;
    void *app = dlopen("libgstapp-1.0.so.0", RTLD_NOW | RTLD_LOCAL);
    if (!app) return;
#define CORE(fn) if (!(api.fn = dlsym(core, #fn))) return;
#define APP(fn) if (!(api.fn = dlsym(app, #fn))) return;
    CORE_API(CORE)
    APP_API(APP)
    if (!api.gst_init_check(NULL, NULL, NULL) || !available("appsrc") || !available("appsink")
            || !available("decodebin") || !available("videoconvert")) return;
    int mask = (available("qtdemux") ? 1024 : 0) | (available("matroskademux") ? 2048 : 0);
    if (!mask) return;
    GList *list = api.gst_element_factory_list_get_elements(GST_ELEMENT_FACTORY_TYPE_DECODER,
            GST_RANK_MARGINAL);
    if (!list) return;
    static const char *types[] = { "video/x-h264", "video/x-h265", "video/x-vp8", "video/x-vp9",
            "video/x-av1", "audio/mpeg,mpegversion=(int)4", "audio/x-opus", "audio/x-vorbis",
            "audio/mpeg,mpegversion=(int)1,layer=(int)3", "audio/x-flac" };
    int count = available("audioconvert") ? 10 : 5;
    /* 디코더 이름을 고정하지 않고 해당 코덱의 입력 캡을 비교한다. */
    for (int i = 0; i < count; ++i) {
        if (accepts(list, types[i])) mask |= 1 << i;
    }
    api.gst_plugin_feature_list_free(list);
    registry = mask;
}

JNIEXPORT jint JNICALL LOADER(linuxDecoders)(JNIEnv *env, jclass cls) {
    (void)env;
    (void)cls;
    pthread_once(&once, discover);
    return registry;
}
