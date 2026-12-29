#ifndef SWP_GRAPHICS_H
#define SWP_GRAPHICS_H

#include <jni.h>
#ifdef _WIN32
#define SWP_THREAD __declspec(thread)
#else
#define SWP_THREAD __thread
#endif

#ifdef __cplusplus
extern "C" {
#endif

/* 플랫폼별 컨텍스트와 화소 버퍼는 호출한 전용 스레드 하나가 소유한다. */
typedef void (*SwpProc)(void);
const char *swpMakeCurrent(int major, char *device, size_t size);
SwpProc swpProc(const char *name);
int swpHardware(const char *renderer, const char *device);
void swpRelease(void);

#ifdef __cplusplus
}
#endif
#endif
