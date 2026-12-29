#include <jni.h>

#if defined(_M_X64) || defined(__x86_64__)
# define SWP_ARCH "x64"
#elif defined(_M_ARM64) || defined(__aarch64__)
# define SWP_ARCH "arm64"
#else
# error Unsupported architecture
#endif

#if defined(_WIN64)
# define SWP_OS "windows"
#elif defined(__linux__)
# define SWP_OS "linux"
#else
# error Unsupported system
#endif

/** Returns the compiled ABI without opening any device. / 장치를 열지 않고 빌드한 ABI를 확인한다. */
JNIEXPORT jstring JNICALL
Java_org_duckdns_hjow_swingwebpanel_nativebridge_NativeBridgeLoader_identify(JNIEnv *env, jclass type) {
    (void)type;
    return (*env)->NewStringUTF(env, "1:" SWP_OS "-" SWP_ARCH);
}
