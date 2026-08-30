/*
 * JNI marshalling for the probe engine. All the networking lives in andmtr_core.c so it can be
 * compiled and exercised on a normal Linux host as well as inside the app.
 */

#include <jni.h>
#include <errno.h>
#include <stdint.h>

#include "andmtr_core.h"

/*
 * Returns the handle, or 0 on failure with errno in out_err[0].
 *
 * The handle is a pointer and must never be sign-checked on the Kotlin side: Android's allocator
 * hands out addresses such as 0xb400007..., whose top bit is set, so a perfectly good socket
 * arrives in Kotlin as a negative Long. Zero is the only safe sentinel here.
 */
JNIEXPORT jlong JNICALL
Java_io_github_diegocarlesso_andmtr_core_NativeProbe_nativeOpen(JNIEnv *env, jclass clazz,
                                                                jint ipv6, jint mode,
                                                                jintArray out_err) {
    (void) clazz;
    int err = 0;
    andmtr_sock *sock = andmtr_open(ipv6, mode, &err);
    if (sock == NULL) {
        jint reported = err != 0 ? err : EPERM;
        (*env)->SetIntArrayRegion(env, out_err, 0, 1, &reported);
        return 0;
    }
    return (jlong) (intptr_t) sock;
}

JNIEXPORT void JNICALL
Java_io_github_diegocarlesso_andmtr_core_NativeProbe_nativeClose(JNIEnv *env, jclass clazz,
                                                                 jlong handle) {
    (void) env;
    (void) clazz;
    andmtr_close((andmtr_sock *) (intptr_t) handle);
}

JNIEXPORT jint JNICALL
Java_io_github_diegocarlesso_andmtr_core_NativeProbe_nativeProbe(JNIEnv *env, jclass clazz,
                                                                 jlong handle, jbyteArray dest,
                                                                 jint ttl, jint seq,
                                                                 jint payload_size,
                                                                 jint timeout_ms,
                                                                 jbyteArray out_addr,
                                                                 jintArray out_info) {
    (void) clazz;
    andmtr_sock *sock = (andmtr_sock *) (intptr_t) handle;
    if (sock == NULL) return -EINVAL;

    uint8_t addr[16];
    jsize dest_len = (*env)->GetArrayLength(env, dest);
    if (dest_len != 4 && dest_len != 16) return -EAFNOSUPPORT;
    (*env)->GetByteArrayRegion(env, dest, 0, dest_len, (jbyte *) addr);

    andmtr_result result;
    int status = andmtr_probe(sock, addr, ttl, seq, payload_size, timeout_ms, &result);
    if (status < 0) return status;

    jint info[4] = {result.rtt_us, result.icmp_type, result.icmp_code, result.addr_len};
    (*env)->SetIntArrayRegion(env, out_info, 0, 4, info);
    if (result.addr_len > 0) {
        (*env)->SetByteArrayRegion(env, out_addr, 0, result.addr_len, (const jbyte *) result.addr);
    }
    return status;
}

JNIEXPORT jint JNICALL
Java_io_github_diegocarlesso_andmtr_core_NativeProbe_nativeSelfTest(JNIEnv *env, jclass clazz,
                                                                    jint ipv6) {
    (void) env;
    (void) clazz;
    return andmtr_self_test(ipv6);
}
