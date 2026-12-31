/* TinyASR (Apache-2.0) for Kotlin: load a model, transcribe one recording. */
#define _GNU_SOURCE
#include <jni.h>
#include <sched.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "tinyasr.h"

/* Keeps the calling thread (and the ones it starts) on the fast cores; how many there are, 0 when unknown. */
JNIEXPORT jint JNICALL Java_com_gemai_demoui_voice_Tiny_pin(JNIEnv *env, jclass c) {
    int cap[CPU_SETSIZE], n = 0, max = 0, big = 0; cpu_set_t set; CPU_ZERO(&set);
    for (; n < CPU_SETSIZE; n++) {
        char p[64]; snprintf(p, sizeof p, "/sys/devices/system/cpu/cpu%d/cpu_capacity", n);
        FILE *f = fopen(p, "r"); if (!f) break;
        if (fscanf(f, "%d", &cap[n]) != 1) cap[n] = 0;
        fclose(f); if (cap[n] > max) max = cap[n];
    }
    for (int i = 0; i < n; i++) if (max > 0 && cap[i] * 10 >= max * 9) { CPU_SET(i, &set); big++; }
    if (big > 0) sched_setaffinity(0, sizeof set, &set);
    return big;
}

JNIEXPORT jlong JNICALL Java_com_gemai_demoui_voice_Tiny_open(JNIEnv *env, jclass c, jstring model, jstring vad, jint threads) {
    char err[400] = ""; const char *m = (*env)->GetStringUTFChars(env, model, 0), *v = (*env)->GetStringUTFChars(env, vad, 0);
    tinyasr_models *t = tinyasr_load_file(m, v, err, sizeof err);
    (*env)->ReleaseStringUTFChars(env, model, m); (*env)->ReleaseStringUTFChars(env, vad, v);
    if (!t) { (*env)->ThrowNew(env, (*env)->FindClass(env, "java/lang/IllegalStateException"), err); return 0; }
    tinyasr_set_threads(t, threads); return (jlong) (intptr_t) t;
}

/* The pieces' JSON arrays, one per line, as UTF-8. */
JNIEXPORT jbyteArray JNICALL Java_com_gemai_demoui_voice_Tiny_words(JNIEnv *env, jclass c, jlong h, jfloatArray pcm, jstring lang, jbyteArray hint, jfloat weight) {
    char err[400] = ""; const char *l = (*env)->GetStringUTFChars(env, lang, 0);
    tinyasr_file *f = tinyasr_file_new((tinyasr_models *) (intptr_t) h, l, 0, err, sizeof err);
    (*env)->ReleaseStringUTFChars(env, lang, l);
    if (!f) { (*env)->ThrowNew(env, (*env)->FindClass(env, "java/lang/IllegalStateException"), err); return 0; }
    if (weight > 0) {   /* zero-terminated UTF-8 from Kotlin */
        jbyte *k = (*env)->GetByteArrayElements(env, hint, 0);
        if (k) { tinyasr_file_set_context(f, 0, (const char *) k, 0, weight); (*env)->ReleaseByteArrayElements(env, hint, k, JNI_ABORT); }
    }
    jsize n = (*env)->GetArrayLength(env, pcm); float *x = malloc(sizeof(float) * (n ? n : 1));
    if (!x) { tinyasr_file_free(f); return 0; }
    (*env)->GetFloatArrayRegion(env, pcm, 0, n, x); tinyasr_file_push(f, x, n); free(x); tinyasr_file_finish(f);
    char *out = NULL; size_t len = 0; const char *j;
    while ((j = tinyasr_file_next(f))) {
        size_t k = strlen(j); char *o = realloc(out, len + k + 1); if (!o) break;
        out = o; memcpy(out + len, j, k); out[len + k] = '\n'; len += k + 1;
    }
    jbyteArray a = (*env)->NewByteArray(env, (jsize) len); if (a && len) (*env)->SetByteArrayRegion(env, a, 0, (jsize) len, (const jbyte *) out);
    free(out); tinyasr_file_free(f); return a;
}

JNIEXPORT void JNICALL Java_com_gemai_demoui_voice_Tiny_close(JNIEnv *env, jclass c, jlong h) { tinyasr_free((tinyasr_models *) (intptr_t) h); }
