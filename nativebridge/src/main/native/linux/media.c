/* GStreamer 1.x discovery. No mandatory media dependency at library load time. */
#define _POSIX_C_SOURCE 200809L
#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <stdio.h>
#include <unistd.h>
#include <fcntl.h>
#include <sys/stat.h>
#include <dlfcn.h>
#include <pthread.h>
#include <gst/app/gstappsink.h>
#include <gst/app/gstappsrc.h>

#define LOADER(method) Java_org_duckdns_hjow_swingwebpanel_nativebridge_NativeBridgeLoader_##method
#define CORE_API(X) \
    X(gst_init_check) X(gst_element_factory_find) X(gst_object_unref) \
    X(gst_element_factory_list_get_elements) X(gst_element_factory_list_filter) \
    X(gst_caps_from_string) X(gst_caps_unref) X(gst_plugin_feature_list_free)
#define READER_API(X) \
    X(gst_parse_launch) X(gst_bin_get_by_name) X(g_error_free) X(gst_element_get_static_pad) \
    X(gst_sample_get_segment) X(gst_segment_to_stream_time) X(gst_util_uint64_scale_round) \
    X(gst_element_set_state) X(gst_element_query_duration) X(gst_element_seek_simple) \
    X(gst_buffer_new_allocate) X(gst_buffer_map) X(gst_buffer_unmap) X(gst_buffer_unref) \
    X(gst_sample_unref) X(gst_sample_get_caps) X(gst_caps_get_structure) X(gst_structure_get_int) X(gst_structure_get_string) \
    X(gst_sample_get_buffer) X(gst_element_get_bus) X(gst_bus_pop_filtered) \
    X(gst_message_parse_error) X(gst_message_unref) X(gst_stream_error_quark) X(gst_core_error_quark)
#define APP_API(X) X(gst_app_sink_try_pull_sample) X(gst_app_src_push_buffer) \
    X(gst_app_src_set_callbacks) X(gst_app_src_set_size) X(gst_app_src_end_of_stream) \
    X(gst_app_sink_is_eos)
#define ENTRY(fn) __typeof__(&fn) fn;
static struct {
    CORE_API(ENTRY)
    READER_API(ENTRY)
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
    READER_API(CORE)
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
    int count = available("audioconvert") && available("audioresample") ? 10 : 5;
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

enum { OK = 0, UNSUPPORTED = -1, INVALID = -2, ACCESS = -3, LIMIT = -4 };
typedef struct {
    int fd;
    guint8 *bytes;
    gint64 length;
    int mp4;
} Input;

typedef struct {
    Input *input;
    guint64 offset;
    GstElement *pipeline;
    GstAppSink *sink;
    GstSample *sample;
    int width, height;
    gint64 duration;
    GstClockTime start, end;
} Reader;

typedef struct {
    Input input;
    Reader video, audio;
} Movie;

static __thread Movie *current;

static int read_at(Input *input, guint64 offset, guint8 *out, gsize size) {
    if (offset > (guint64)input->length || size > (guint64)input->length - offset) return 0;
    if (input->bytes) {
        memcpy(out, input->bytes + offset, size);
        return 1;
    }
    /* 공유 파일 위치를 변경하지 않고 요청 구간만 읽는다. */
    while (size) {
        ssize_t n = pread(input->fd, out, size, (off_t)offset);
        if (n <= 0) return 0;
        out += n;
        offset += n;
        size -= n;
    }
    return 1;
}

static void feed(GstAppSrc *src, guint size, gpointer data) {
    Reader *r = data;
    guint64 left = r->input->length - r->offset;
    if (!left || !size) {
        api.gst_app_src_end_of_stream(src);
        return;
    }
    if (size > 1024 * 1024) size = 1024 * 1024;
    if (size > left) size = (guint)left;
    GstBuffer *buffer = api.gst_buffer_new_allocate(NULL, size, NULL);
    GstMapInfo map;
    if (buffer && api.gst_buffer_map(buffer, &map, GST_MAP_WRITE)) {
        int valid = read_at(r->input, r->offset, map.data, size);
        api.gst_buffer_unmap(buffer, &map);
        if (valid) {
            r->offset += size;
            api.gst_app_src_push_buffer(src, buffer);
            return;
        }
    }
    if (buffer) api.gst_buffer_unref(buffer);
    api.gst_app_src_end_of_stream(src);
}

static gboolean reposition(GstAppSrc *src, guint64 offset, gpointer data) {
    (void)src;
    Reader *r = data;
    if (offset > (guint64)r->input->length) return FALSE;
    r->offset = offset;
    return TRUE;
}

static void shutdown_reader(Reader *r) {
    /* 스트리밍 스레드를 먼저 멈추고 콜백에서 참조하는 원본을 나중에 해제한다. */
    if (r->pipeline) api.gst_element_set_state(r->pipeline, GST_STATE_NULL);
    if (r->sample) api.gst_sample_unref(r->sample);
    if (r->sink) api.gst_object_unref(r->sink);
    if (r->pipeline) api.gst_object_unref(r->pipeline);
    memset(r, 0, sizeof(*r));
}

static void destroy_movie(Movie *movie) {
    if (!movie) return;
    shutdown_reader(&movie->audio);
    shutdown_reader(&movie->video);
    if (movie->input.fd >= 0) close(movie->input.fd);
    free(movie->input.bytes);
    free(movie);
}

static int failure(Reader *r) {
    GstBus *bus = api.gst_element_get_bus(r->pipeline);
    GstMessage *message = api.gst_bus_pop_filtered(bus, GST_MESSAGE_ERROR);
    int status = OK;
    if (message) {
        status = INVALID;
        GError *error = NULL;
        api.gst_message_parse_error(message, &error, NULL);
        if (error) {
            if ((error->domain == api.gst_stream_error_quark() && error->code == GST_STREAM_ERROR_CODEC_NOT_FOUND)
                    || (error->domain == api.gst_core_error_quark() && error->code == GST_CORE_ERROR_MISSING_PLUGIN))
                status = UNSUPPORTED;
            api.g_error_free(error);
        }
        api.gst_message_unref(message);
    }
    api.gst_object_unref(bus);
    return status;
}

static int next_sample(Reader *r) {
    GstSample *sample = NULL;
    /* 디코더 누락 등 버스 오류가 발생하면 전체 제한 시간까지 기다리지 않는다. */
    for (int i = 0; !sample && i < 30; ++i) {
        sample = api.gst_app_sink_try_pull_sample(r->sink, 100 * GST_MSECOND);
        if (!sample) {
            int status = failure(r);
            if (status != OK) return status;
            if (api.gst_app_sink_is_eos(r->sink)) return INVALID;
        }
    }
    if (!sample) return INVALID;
    if (r->sample) api.gst_sample_unref(r->sample);
    r->sample = sample;
    GstBuffer *buffer = api.gst_sample_get_buffer(sample);
    if (!buffer || !GST_BUFFER_PTS_IS_VALID(buffer)) return INVALID;
    const GstSegment *segment = api.gst_sample_get_segment(sample);
    r->start = segment ? api.gst_segment_to_stream_time(segment, GST_FORMAT_TIME, GST_BUFFER_PTS(buffer))
                       : GST_BUFFER_PTS(buffer);
    if (r->start == GST_CLOCK_TIME_NONE) return INVALID;
    GstClockTime length = GST_BUFFER_DURATION_IS_VALID(buffer) ? GST_BUFFER_DURATION(buffer) : 1;
    if (length >= GST_CLOCK_TIME_NONE - r->start) return INVALID;
    r->end = r->start + length;
    return OK;
}

static int start_pipeline(Reader *r, Input *input, int audio, int index, int ayuv) {
    /* 사용자 문자열은 파이프라인에 넣지 않는다. 입력은 반드시 로컬 appsrc 하나다. */
    char description[512];
    snprintf(description, sizeof(description),
            "appsrc name=src stream-type=random-access ! %s name=d d.%s_%d ! decodebin ! %s ! "
            "appsink name=out sync=false max-buffers=3 enable-last-sample=false",
            input->mp4 ? "qtdemux" : "matroskademux", audio ? "audio" : "video", index,
            audio ? "audioconvert ! audioresample ! audio/x-raw,format=S16LE,layout=interleaved,channels=2,rate=48000"
                  : ayuv ? "videoconvert ! video/x-raw,format=AYUV" : "videoconvert ! video/x-raw,format=BGRx");
    GError *error = NULL;
    r->input = input;
    r->pipeline = api.gst_parse_launch(description, &error);
    if (error) {
        api.g_error_free(error);
        return UNSUPPORTED;
    }
    if (!r->pipeline) return UNSUPPORTED;
    r->sink = (GstAppSink *)api.gst_bin_get_by_name((GstBin *)r->pipeline, "out");
    GstAppSrc *src = (GstAppSrc *)api.gst_bin_get_by_name((GstBin *)r->pipeline, "src");
    if (!src) return UNSUPPORTED;
    static GstAppSrcCallbacks callbacks = { .need_data = feed, .seek_data = reposition };
    api.gst_app_src_set_size(src, input->length);
    api.gst_app_src_set_callbacks(src, &callbacks, r, NULL);
    api.gst_object_unref(src);
    if (!r->sink) return UNSUPPORTED;
    if (api.gst_element_set_state(r->pipeline, GST_STATE_PLAYING) == GST_STATE_CHANGE_FAILURE) {
        int status = failure(r);
        return status == OK ? INVALID : status;
    }
    int status = next_sample(r);
    if (status != OK || audio) return status;
    GstCaps *caps = api.gst_sample_get_caps(r->sample);
    const GstStructure *format = caps ? api.gst_caps_get_structure(caps, 0) : NULL;
    if (!format || !api.gst_structure_get_int(format, "width", &r->width)
            || !api.gst_structure_get_int(format, "height", &r->height)
            || r->width < 1 || r->height < 1 || (gint64)r->width * r->height > 16777216) return LIMIT;
    if (!api.gst_element_query_duration(r->pipeline, GST_FORMAT_TIME, &r->duration)
            || r->duration < 100) return INVALID;
    return OK;
}

/* Identify the negotiated raw pixel format. / 협상된 비압축 화소 형식을 식별한다. */
static int sample_matrix(GstSample *sample) {
    GstCaps *caps = api.gst_sample_get_caps(sample);
    const GstStructure *structure = caps ? api.gst_caps_get_structure(caps, 0) : NULL;
    if (!structure) return -1;
    const char *format = api.gst_structure_get_string(structure, "format");
    if (format && !strcmp(format, "BGRx")) return 0;
    if (!format || strcmp(format, "AYUV")) return -1;
    const char *color = api.gst_structure_get_string(structure, "colorimetry");
    if (color && !strcmp(color, "bt709")) return 709;
    if (color && !strcmp(color, "bt601")) return 601;
    return -1;
}

static int start_reader(Reader *r, Input *input, int audio, int index) {
    int status = start_pipeline(r, input, audio, index, !audio);
    if (audio || status != OK || sample_matrix(r->sample) >= 0) return status;
    /* 알 수 없는 색상 범위와 행렬은 추정하지 않고 시스템의 기본 RGB 변환을 사용한다. */
    shutdown_reader(r);
    return start_pipeline(r, input, 0, index, 0);
}

static int open_input(JNIEnv *env, Input *input, jbyteArray data, jbyteArray path) {
    if ((!data) == (!path)) return INVALID;
    if (data) {
        input->length = (*env)->GetArrayLength(env, data);
        if (input->length < 12) return INVALID;
        input->bytes = malloc(input->length);
        if (!input->bytes) return LIMIT;
        (*env)->GetByteArrayRegion(env, data, 0, (jsize)input->length, (jbyte *)input->bytes);
    } else {
        char file[4096];
        jsize n = (*env)->GetArrayLength(env, path);
        if (n < 2 || n >= (jsize)sizeof(file)) return ACCESS;
        (*env)->GetByteArrayRegion(env, path, 0, n, (jbyte *)file);
        if (file[0] != '/' || memchr(file, 0, n)) return ACCESS;
        file[n] = 0;
        input->fd = open(file, O_RDONLY | O_CLOEXEC | O_NONBLOCK | O_NOFOLLOW);
        struct stat info;
        if (input->fd < 0 || fstat(input->fd, &info) != 0 || !S_ISREG(info.st_mode)) return ACCESS;
        input->length = info.st_size;
    }
    guint8 signature[12];
    if (!read_at(input, 0, signature, sizeof(signature))) return INVALID;
    input->mp4 = !memcmp(signature + 4, "ftyp", 4);
    if (!input->mp4 && memcmp(signature, "\x1a\x45\xdf\xa3", 4)) return UNSUPPORTED;
    if (!(registry & (input->mp4 ? 1024 : 2048))) return UNSUPPORTED;
    return OK;
}

JNIEXPORT jint JNICALL LOADER(linuxOpen)(JNIEnv *env, jclass cls, jbyteArray data,
                                         jbyteArray path, jlongArray metadata) {
    (void)cls;
    if (current || !metadata || (*env)->GetArrayLength(env, metadata) < 5) return INVALID;
    pthread_once(&once, discover);
    if (!(registry & 31)) return UNSUPPORTED;
    Movie *m = calloc(1, sizeof(Movie));
    if (!m) return LIMIT;
    m->input.fd = -1;
    int status = open_input(env, &m->input, data, path);
    if (status == OK) status = start_reader(&m->video, &m->input, 0, 0);
    if (status != OK) {
        destroy_movie(m);
        return status;
    }
    current = m;
    jlong result[5] = { m->video.width, m->video.height, m->video.duration / 100, 0, 0 };
    /* 비디오 디먹서가 발견한 오디오 패드가 있을 때만 독립 시계를 연다. */
    GstElement *demux = api.gst_bin_get_by_name((GstBin *)m->video.pipeline, "d");
    GstPad *pad = demux ? api.gst_element_get_static_pad(demux, "audio_0") : NULL;
    if (pad) {
        api.gst_object_unref(pad);
        if ((registry & 992) && start_reader(&m->audio, &m->input, 1, 0) == OK) {
            m->audio.duration = m->video.duration;
            result[3] = 48000;
            result[4] = 2;
        } else {
            shutdown_reader(&m->audio);
        }
    }
    if (demux) api.gst_object_unref(demux);
    (*env)->SetLongArrayRegion(env, metadata, 0, 5, result);
    return OK;
}

static int locate(Reader *r, GstClockTime target) {
    /* 짧은 순방향 이동은 큐를 소비한다. 역방향과 긴 이동은 큐를 비우고 다시 디코딩한다. */
    if (target < r->start || (target > r->end && target - r->end > GST_SECOND / 4)) {
        if (!api.gst_element_seek_simple(r->pipeline, GST_FORMAT_TIME,
                GST_SEEK_FLAG_FLUSH | GST_SEEK_FLAG_ACCURATE, target)) return INVALID;
        return next_sample(r);
    }
    for (int i = 0; i < 128 && r->end <= target; ++i) {
        int status = next_sample(r);
        if (status != OK) return api.gst_app_sink_is_eos(r->sink) && target < (guint64)r->duration
                && r->end + GST_MSECOND >= target ? OK : status;
    }
    return r->end <= target ? INVALID : OK;
}

/* Round 16.16 fixed point to a display channel. / 16.16 고정소수점 채널을 반올림한다. */
static int channel(int value) {
    if (value <= 0) return 0;
    if (value >= 255 * 65536) return 255;
    return (value + 32768) / 65536;
}

/* Convert decoded limited-range AYUV to RGB. / 복호된 제한 범위 AYUV를 RGB로 변환한다. */
static int copy_ayuv(JNIEnv *env, jintArray pixels, const guint8 *data, int count, int matrix) {
    /* 휘도 16~235, 색차 16~240을 8비트 표시 범위로 변환한다. */
    int rv = matrix == 709 ? 117489 : 104597;
    int gu = matrix == 709 ? 13975 : 25675;
    int gv = matrix == 709 ? 34925 : 53279;
    int bu = matrix == 709 ? 138438 : 132201;
    jint block[2048];
    /* 큰 영상도 고정 길이 버퍼만 사용하고 Java 메모리를 고정하지 않는다. */
    for (int base = 0; base < count; base += 2048) {
        int n = count - base < 2048 ? count - base : 2048;
        /* GStreamer가 색차 보간을 끝낸 화소에서 색상 행렬을 적용하고 마지막에 한 번만 반올림한다. */
        for (int i = 0; i < n; ++i, data += 4) {
            int y = 76309 * (data[1] - 16), u = data[2] - 128, v = data[3] - 128;
            block[i] = (channel(y + rv * v) << 16) | (channel(y - gu * u - gv * v) << 8) | channel(y + bu * u);
        }
        (*env)->SetIntArrayRegion(env, pixels, base, n, block);
        if ((*env)->ExceptionCheck(env)) return INVALID;
    }
    return OK;
}

JNIEXPORT jint JNICALL LOADER(linuxFrame)(JNIEnv *env, jclass cls, jlong time, jintArray pixels) {
    (void)cls;
    if (!current || time < 0 || !pixels) return INVALID;
    Reader *r = &current->video;
    int count = r->width * r->height;
    if (time >= r->duration / 100 || (*env)->GetArrayLength(env, pixels) < count) return INVALID;
    int status = locate(r, (GstClockTime)time * 100);
    if (status != OK) return status;
    GstBuffer *buffer = api.gst_sample_get_buffer(r->sample);
    GstMapInfo map;
    if (!api.gst_buffer_map(buffer, &map, GST_MAP_READ)) return INVALID;
    int matrix = sample_matrix(r->sample);
    /* 두 지원 ABI는 리틀 엔디언이며 BGRx의 하위 24비트가 Java RGB와 같다. */
    if (map.size != (gsize)count * 4 || matrix < 0) status = INVALID;
    else if (matrix == 0) (*env)->SetIntArrayRegion(env, pixels, 0, count, (const jint *)map.data);
    else status = copy_ayuv(env, pixels, map.data, count, matrix);
    api.gst_buffer_unmap(buffer, &map);
    return status;
}

JNIEXPORT void JNICALL LOADER(linuxClose)(JNIEnv *env, jclass cls) {
    (void)env;
    (void)cls;
    destroy_movie(current);
    current = NULL;
}

JNIEXPORT jint JNICALL LOADER(linuxAudio)(JNIEnv *env, jclass cls, jlong position, jbyteArray output) {
    (void)cls;
    if (!current || !current->audio.pipeline || !output || position < 0) return INVALID;
    Reader *r = &current->audio;
    jsize size = (*env)->GetArrayLength(env, output);
    if (size < 4 || size > 65536 || size % 4) return INVALID;
    guint64 frame = (guint64)position;
    GstClockTime target = api.gst_util_uint64_scale_round(frame, GST_SECOND, 48000);
    if (target >= (guint64)r->duration) return INVALID;
    /* 같은 판독기에서 먼저 읽던 큐를 유지하되 탐색 시 이전 위치의 버퍼를 폐기한다. */
    if (target < r->start || (target > r->end && target - r->end > GST_SECOND / 4)) {
        int status = locate(r, target);
        if (status != OK) return status;
    }
    guint8 block[65536] = { 0 };
    gsize total = size / 4;
    gsize done = 0;
    for (int i = 0; done < total && i < 512; ++i) {
        guint64 first = api.gst_util_uint64_scale_round(r->start, 48000, GST_SECOND);
        /* 먼저 끝난 음성이나 타임스탬프 사이의 공백은 무음으로 채운다. */
        if (first > frame) {
            gsize gap = MIN(first - frame, total - done);
            frame += gap;
            done += gap;
            if (done == total) break;
        }
        GstMapInfo map;
        GstBuffer *buffer = api.gst_sample_get_buffer(r->sample);
        if (!api.gst_buffer_map(buffer, &map, GST_MAP_READ)) return INVALID;
        guint64 skip = frame - first;
        if (skip < map.size / 4) {
            gsize take = MIN(map.size / 4 - skip, total - done);
            memcpy(block + done * 4, map.data + skip * 4, take * 4);
            done += take;
            frame += take;
        }
        api.gst_buffer_unmap(buffer, &map);
        if (done < total && next_sample(r) != OK) {
            if (!api.gst_app_sink_is_eos(r->sink)) return INVALID;
            done = total;
        }
    }
    if (done != total) return INVALID;
    (*env)->SetByteArrayRegion(env, output, 0, size, (const jbyte *)block);
    return OK;
}

JNIEXPORT jint JNICALL LOADER(linuxSelect)(JNIEnv *env, jclass cls, jint index, jlongArray meta) {
    (void)cls;
    if (!current || !meta || index < 0 || index >= 64 || (*env)->GetArrayLength(env, meta) < 2)
        return INVALID;
    /* 콜백의 주소는 고정하고 영상 파이프라인만 교체한다. */
    Reader *video = &current->video;
    shutdown_reader(video);
    int status = start_reader(video, &current->input, 0, index);
    if (status != OK) {
        shutdown_reader(video);
        return status;
    }
    jlong size[] = { video->width, video->height };
    (*env)->SetLongArrayRegion(env, meta, 0, 2, size);
    return OK;
}
