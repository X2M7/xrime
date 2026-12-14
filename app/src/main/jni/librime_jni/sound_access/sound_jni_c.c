#include "sound_open_c.h"
#include <dirent.h>
#include <jni.h>

/* Return UTF-8 bytes in the encoding used by Android JNI for Java paths. */
static int safe_string(JNIEnv* env, jstring s, const char** out) {
    if (!s) return 0;
    jsize n = (*env)->GetStringLength(env, s);
    if ((*env)->ExceptionCheck(env) || n < 0 || n > 32768) return 0;
    const jchar* chars = (*env)->GetStringChars(env, s, NULL);
    if (!chars) return 0;
    int valid = 1;
    for (jsize i = 0; i < n; ++i) if (chars[i] == 0) { valid = 0; break; }
    (*env)->ReleaseStringChars(env, s, chars);
    if (!valid || (*env)->ExceptionCheck(env)) return 0;
    *out = (*env)->GetStringUTFChars(env, s, NULL);
    return *out != NULL && !(*env)->ExceptionCheck(env);
}
JNIEXPORT jint JNICALL Java_com_osfans_trime_data_soundeffect_SoundFileAccess_openNative(
    JNIEnv* env, jclass clazz, jstring root, jstring folder, jstring name) {
    (void)clazz;
    const char *r = NULL, *f = NULL, *n = NULL;
    int fd = -1;
    if ((*env)->ExceptionCheck(env)) return -1;
    if (!safe_string(env, root, &r) || !safe_string(env, folder, &f) || !safe_string(env, name, &n)) goto done;
    struct sound_ops_c ops = {NULL, sound_default_root, sound_default_child, sound_default_inspect, NULL};
    fd = sound_open_c(&ops, r, f, n);
done:
    if (n) (*env)->ReleaseStringUTFChars(env, name, n);
    if (f) (*env)->ReleaseStringUTFChars(env, folder, f);
    if (r) (*env)->ReleaseStringUTFChars(env, root, r);
    return fd;
}
JNIEXPORT void JNICALL Java_com_osfans_trime_data_soundeffect_SoundFileAccess_closeNative(JNIEnv* env, jclass clazz, jint fd) {
    (void)env; (void)clazz;
    if (fd >= 0) close(fd);
}

/* Directory names are filesystem bytes, not JNI modified UTF-8. Pass only
 * descriptor candidates to Kotlin, which decodes each one independently. */
JNIEXPORT jboolean JNICALL Java_com_osfans_trime_data_soundeffect_SoundFileAccess_listNative(
    JNIEnv* env, jclass clazz, jstring root, jobject names) {
    (void)clazz;
    jclass list = (*env)->GetObjectClass(env, names);
    if (!list) return JNI_FALSE;
    jmethodID add = (*env)->GetMethodID(env, list, "add", "(Ljava/lang/Object;)Z");
    if (!add) return JNI_FALSE;

    const char* path = NULL;
    if (!safe_string(env, root, &path)) {
        if (path) (*env)->ReleaseStringUTFChars(env, root, path);
        return JNI_FALSE;
    }
    int fd = sound_default_root(NULL, path);
    (*env)->ReleaseStringUTFChars(env, root, path);
    if (fd < 0) return JNI_FALSE;
    DIR* dir = fdopendir(fd);
    if (!dir) {
        close(fd);
        return JNI_FALSE;
    }

    jboolean success = JNI_FALSE;
    static const char suffix[] = "sound.yaml";
    const size_t suffix_len = sizeof(suffix) - 1;
    for (;;) {
        errno = 0;
        const struct dirent* entry = readdir(dir);
        if (!entry) {
            success = errno == 0;
            break;
        }
        const char* name = entry->d_name;
        size_t len = strlen(name);
        if (len < suffix_len || memcmp(name + len - suffix_len, suffix, suffix_len)) continue;
        jbyteArray bytes = (*env)->NewByteArray(env, (jsize)len);
        if (!bytes) break;
        (*env)->SetByteArrayRegion(env, bytes, 0, (jsize)len, (const jbyte*)name);
        if (!(*env)->ExceptionCheck(env)) (*env)->CallBooleanMethod(env, names, add, bytes);
        (*env)->DeleteLocalRef(env, bytes);
        if ((*env)->ExceptionCheck(env)) break;
    }
    closedir(dir);
    return success;
}
