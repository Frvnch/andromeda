#import <Cocoa/Cocoa.h>
#import <QuartzCore/CALayer.h>
#import <dlfcn.h>
#import <locale.h>
#import <pthread.h>
#import <jni.h>
#import <jawt.h>
#import <jawt_md.h>

typedef void (*AndromedaEventCallback)(const char *json);
typedef jboolean (*JAWT_GetAWT_Fn)(JNIEnv *env, JAWT *awt);

extern void andromeda_register_lifecycle_observer(void *windowLayerPtr, AndromedaEventCallback callback);
extern void andromeda_unregister_lifecycle_observer(void);
extern void andromeda_attach_player(void *windowLayerPtr, const char *configJson, AndromedaEventCallback callback);
extern void andromeda_attach_trailer(void *windowLayerPtr, const char *youtubeId, const char *title, AndromedaEventCallback callback);
extern void andromeda_send_command(const char *commandJson);
extern void andromeda_detach(void);

static JavaVM *g_jvm = NULL;
static pthread_mutex_t g_cb_mutex = PTHREAD_MUTEX_INITIALIZER;
static jobject g_callback_ref = NULL;
static jmethodID g_on_event_mid = NULL;
static pthread_mutex_t g_lifecycle_cb_mutex = PTHREAD_MUTEX_INITIALIZER;
static jobject g_lifecycle_cb_ref = NULL;
static jmethodID g_lifecycle_mid = NULL;

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    g_jvm = vm;
    setlocale(LC_NUMERIC, "C");
    return JNI_VERSION_1_8;
}

static void clear_callback(JNIEnv *env) {
    pthread_mutex_lock(&g_cb_mutex);
    jobject oldRef = g_callback_ref;
    g_callback_ref = NULL;
    g_on_event_mid = NULL;
    pthread_mutex_unlock(&g_cb_mutex);

    if (oldRef != NULL && env != NULL) {
        (*env)->DeleteGlobalRef(env, oldRef);
    }
}

static void dispatch_event_to_jvm(const char *json) {
    if (g_jvm == NULL || json == NULL) return;

    JNIEnv *env = NULL;
    jboolean attached = JNI_FALSE;
    jint stat = (*g_jvm)->GetEnv(g_jvm, (void **)&env, JNI_VERSION_1_8);
    if (stat == JNI_EDETACHED) {
        if ((*g_jvm)->AttachCurrentThreadAsDaemon(g_jvm, (void **)&env, NULL) != 0) return;
        attached = JNI_TRUE;
    } else if (stat != JNI_OK) {
        return;
    }

    jobject localCb = NULL;
    jmethodID mid = NULL;
    pthread_mutex_lock(&g_cb_mutex);
    if (g_callback_ref != NULL && g_on_event_mid != NULL) {
        localCb = (*env)->NewLocalRef(env, g_callback_ref);
        mid = g_on_event_mid;
    }
    pthread_mutex_unlock(&g_cb_mutex);

    if (localCb != NULL && mid != NULL) {
        jstring jstr = (*env)->NewStringUTF(env, json);
        if (jstr != NULL) {
            (*env)->CallVoidMethod(env, localCb, mid, jstr);
            (*env)->DeleteLocalRef(env, jstr);
        }
        (*env)->DeleteLocalRef(env, localCb);
        if ((*env)->ExceptionCheck(env)) {
            (*env)->ExceptionClear(env);
        }
    }

    if (attached) {
        (*g_jvm)->DetachCurrentThread(g_jvm);
    }
}

static void *extract_window_layer_retained(JNIEnv *env, jobject awtComponent) {
    if (awtComponent == NULL) return NULL;

    // Resolve JAWT_GetAWT dynamically so this dylib has zero hardcoded JDK path dependencies
    JAWT_GetAWT_Fn getAwtFn = (JAWT_GetAWT_Fn)dlsym(RTLD_DEFAULT, "JAWT_GetAWT");
    if (getAwtFn == NULL) return NULL;

    JAWT awt;
    awt.version = JAWT_VERSION_1_7;
    if (!getAwtFn(env, &awt)) return NULL;

    JAWT_DrawingSurface *ds = awt.GetDrawingSurface(env, awtComponent);
    if (ds == NULL) return NULL;

    void *layerPtr = NULL;
    jint lock = ds->Lock(ds);
    if ((lock & JAWT_LOCK_ERROR) == 0) {
        JAWT_DrawingSurfaceInfo *dsi = ds->GetDrawingSurfaceInfo(ds);
        if (dsi != NULL && dsi->platformInfo != NULL) {
            id<JAWT_SurfaceLayers> surfaceLayers = (__bridge id<JAWT_SurfaceLayers>)dsi->platformInfo;
            CALayer *winLayer = surfaceLayers.windowLayer;
            if (winLayer != NULL) {
                layerPtr = (__bridge_retained void *)winLayer;
            }
            ds->FreeDrawingSurfaceInfo(dsi);
        }
        ds->Unlock(ds);
    }
    awt.FreeDrawingSurface(ds);
    return layerPtr;
}

static void store_callback(JNIEnv *env, jobject callbackObj) {
    jobject newGlobal = NULL;
    jmethodID newMid = NULL;
    if (callbackObj != NULL) {
        jclass cls = (*env)->GetObjectClass(env, callbackObj);
        if (cls != NULL) {
            newMid = (*env)->GetMethodID(env, cls, "onEvent", "(Ljava/lang/String;)V");
            if (newMid != NULL) {
                newGlobal = (*env)->NewGlobalRef(env, callbackObj);
            }
            (*env)->DeleteLocalRef(env, cls);
        }
    }

    pthread_mutex_lock(&g_cb_mutex);
    jobject oldRef = g_callback_ref;
    g_callback_ref = newGlobal;
    g_on_event_mid = newMid;
    pthread_mutex_unlock(&g_cb_mutex);

    if (oldRef != NULL && env != NULL) {
        (*env)->DeleteGlobalRef(env, oldRef);
    }
}

JNIEXPORT jboolean JNICALL Java_dev_couchplay_desktop_player_MacEmbeddedNativeBridge_nativeAttachPlayer(
    JNIEnv *env,
    jclass clazz,
    jobject awtWindow,
    jstring jConfigJson,
    jobject callbackObj
) {
    store_callback(env, callbackObj);
    void *winLayer = extract_window_layer_retained(env, awtWindow);
    const char *cfg = (*env)->GetStringUTFChars(env, jConfigJson, NULL);
    andromeda_attach_player(winLayer, cfg, dispatch_event_to_jvm);
    (*env)->ReleaseStringUTFChars(env, jConfigJson, cfg);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL Java_dev_couchplay_desktop_player_MacEmbeddedNativeBridge_nativeAttachTrailer(
    JNIEnv *env,
    jclass clazz,
    jobject awtWindow,
    jstring jYoutubeId,
    jstring jTitle,
    jobject callbackObj
) {
    store_callback(env, callbackObj);
    void *winLayer = extract_window_layer_retained(env, awtWindow);
    const char *yt = (*env)->GetStringUTFChars(env, jYoutubeId, NULL);
    const char *title = (*env)->GetStringUTFChars(env, jTitle, NULL);
    andromeda_attach_trailer(winLayer, yt, title, dispatch_event_to_jvm);
    (*env)->ReleaseStringUTFChars(env, jYoutubeId, yt);
    (*env)->ReleaseStringUTFChars(env, jTitle, title);
    return JNI_TRUE;
}

JNIEXPORT void JNICALL Java_dev_couchplay_desktop_player_MacEmbeddedNativeBridge_nativeSendCommand(
    JNIEnv *env,
    jclass clazz,
    jstring jCmdJson
) {
    const char *cmd = (*env)->GetStringUTFChars(env, jCmdJson, NULL);
    andromeda_send_command(cmd);
    (*env)->ReleaseStringUTFChars(env, jCmdJson, cmd);
}

static void dispatch_lifecycle_to_jvm(const char *json) {
    if (g_jvm == NULL || json == NULL) return;

    JNIEnv *env = NULL;
    jboolean attached = JNI_FALSE;
    jint stat = (*g_jvm)->GetEnv(g_jvm, (void **)&env, JNI_VERSION_1_8);
    if (stat == JNI_EDETACHED) {
        if ((*g_jvm)->AttachCurrentThreadAsDaemon(g_jvm, (void **)&env, NULL) != 0) return;
        attached = JNI_TRUE;
    } else if (stat != JNI_OK) {
        return;
    }

    jobject localCb = NULL;
    jmethodID mid = NULL;
    pthread_mutex_lock(&g_lifecycle_cb_mutex);
    if (g_lifecycle_cb_ref != NULL && g_lifecycle_mid != NULL) {
        localCb = (*env)->NewLocalRef(env, g_lifecycle_cb_ref);
        mid = g_lifecycle_mid;
    }
    pthread_mutex_unlock(&g_lifecycle_cb_mutex);

    if (localCb != NULL && mid != NULL) {
        jstring jstr = (*env)->NewStringUTF(env, json);
        if (jstr != NULL) {
            (*env)->CallVoidMethod(env, localCb, mid, jstr);
            (*env)->DeleteLocalRef(env, jstr);
        }
        (*env)->DeleteLocalRef(env, localCb);
        if ((*env)->ExceptionCheck(env)) {
            (*env)->ExceptionClear(env);
        }
    }

    if (attached) {
        (*g_jvm)->DetachCurrentThread(g_jvm);
    }
}

static void clear_lifecycle_callback(JNIEnv *env) {
    pthread_mutex_lock(&g_lifecycle_cb_mutex);
    jobject oldRef = g_lifecycle_cb_ref;
    g_lifecycle_cb_ref = NULL;
    g_lifecycle_mid = NULL;
    pthread_mutex_unlock(&g_lifecycle_cb_mutex);

    if (oldRef != NULL && env != NULL) {
        (*env)->DeleteGlobalRef(env, oldRef);
    }
}

static void store_lifecycle_callback(JNIEnv *env, jobject callbackObj) {
    jobject newGlobal = NULL;
    jmethodID newMid = NULL;
    if (callbackObj != NULL) {
        jclass cls = (*env)->GetObjectClass(env, callbackObj);
        if (cls != NULL) {
            newMid = (*env)->GetMethodID(env, cls, "onEvent", "(Ljava/lang/String;)V");
            if (newMid != NULL) {
                newGlobal = (*env)->NewGlobalRef(env, callbackObj);
            }
            (*env)->DeleteLocalRef(env, cls);
        }
    }

    pthread_mutex_lock(&g_lifecycle_cb_mutex);
    jobject oldRef = g_lifecycle_cb_ref;
    g_lifecycle_cb_ref = newGlobal;
    g_lifecycle_mid = newMid;
    pthread_mutex_unlock(&g_lifecycle_cb_mutex);

    if (oldRef != NULL && env != NULL) {
        (*env)->DeleteGlobalRef(env, oldRef);
    }
}

JNIEXPORT void JNICALL Java_dev_couchplay_desktop_player_MacEmbeddedNativeBridge_nativeRegisterLifecycleObserver(
    JNIEnv *env,
    jclass clazz,
    jobject awtWindow,
    jobject callbackObj
) {
    store_lifecycle_callback(env, callbackObj);
    void *winLayer = extract_window_layer_retained(env, awtWindow);
    andromeda_register_lifecycle_observer(winLayer, dispatch_lifecycle_to_jvm);
}

JNIEXPORT void JNICALL Java_dev_couchplay_desktop_player_MacEmbeddedNativeBridge_nativeUnregisterLifecycleObserver(
    JNIEnv *env,
    jclass clazz
) {
    andromeda_unregister_lifecycle_observer();
    clear_lifecycle_callback(env);
}

JNIEXPORT void JNICALL Java_dev_couchplay_desktop_player_MacEmbeddedNativeBridge_nativeDetach(
    JNIEnv *env,
    jclass clazz
) {
    andromeda_detach();
    clear_callback(env);
}
