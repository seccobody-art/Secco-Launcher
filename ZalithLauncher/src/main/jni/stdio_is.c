#include <jni.h>
#include <sys/types.h>
#include <stdbool.h>
#include <unistd.h>
#include <pthread.h>
#include <stdio.h>
#include <fcntl.h>
#include <string.h>
#include <errno.h>
#include <stdlib.h>
#include <environ/environ.h>

#include "stdio_is.h"

//
// Created by maks on 17.02.21.
//

static volatile jobject exitTrap_ctx;
static volatile jclass exitTrap_exitClass;
static volatile jmethodID exitTrap_exitMethod;
static JavaVM *exitTrap_jvm;

static int pfd_out[2];
static int pfd_err[2];
static pthread_t logger_out_thread;
static pthread_t logger_err_thread;
static jmethodID logger_onEventLogged;
static volatile jobject logListener = NULL;
static int latestlog_fd = -1;
static int diag_stdout_fd = -1;
static int diag_stderr_fd = -1;
static pthread_mutex_t latestlog_lock = PTHREAD_MUTEX_INITIALIZER;
static pthread_mutex_t diag_lock = PTHREAD_MUTEX_INITIALIZER;

typedef struct {
    int read_fd;
    bool is_stderr;
} logger_stream_t;

static logger_stream_t out_stream_arg;
static logger_stream_t err_stream_arg;

static bool recordBuffer(char* buf, ssize_t len) {
    if (strstr(buf, "Session ID is")) return false;
    pthread_mutex_lock(&latestlog_lock);
    if (latestlog_fd != -1)
    {
        write(latestlog_fd, buf, len);
        fdatasync(latestlog_fd);
    }
    pthread_mutex_unlock(&latestlog_lock);
    return true;
}

// Write complete stream data to the diagnostics file without fsync.
// A "Session ID is ..." line is kept but its value is redacted.
static void writeDiagnostic(bool is_stderr, const char* buf, ssize_t len) {
    if (len <= 0) return;
    pthread_mutex_lock(&diag_lock);
    int fd = is_stderr ? diag_stderr_fd : diag_stdout_fd;
    if (fd != -1)
    {
        const char* marker = "Session ID is";
        const char* hit = strstr(buf, marker);
        if (hit == NULL)
        {
            write(fd, buf, len);
        }
        else
        {
            static const char redacted_suffix[] = " <redacted>\n";
            size_t prefix_len = (size_t)(hit - buf) + strlen(marker);
            if (prefix_len > (size_t)len) prefix_len = (size_t)len;
            write(fd, buf, prefix_len);
            write(fd, redacted_suffix, sizeof(redacted_suffix) - 1);
            const char* nl = memchr(hit, '\n', (size_t)len - (size_t)(hit - buf));
            if (nl != NULL)
            {
                ssize_t tail_len = len - (nl - buf);
                write(fd, nl, tail_len);
            }
        }
    }
    pthread_mutex_unlock(&diag_lock);
}

static void *logger_thread(void *arg) {
    logger_stream_t args = *(logger_stream_t*)arg;
    int read_fd = args.read_fd;
    bool is_stderr = args.is_stderr;
    JNIEnv *env;
    jstring writeString;

    JavaVM* dvm = pojav_environ->dalvikJavaVMPtr;
    (*dvm)->AttachCurrentThread(dvm, &env, NULL);

    ssize_t  rsize;
    char buf[2050];

    while ((rsize = read(read_fd, buf, sizeof(buf)-1)) > 0)
    {
        writeDiagnostic(is_stderr, buf, rsize);
        bool shouldRecordString = recordBuffer(buf, rsize); //record with newline int latestlog
        if (buf[rsize-1]=='\n')
        {
            rsize=rsize-1; //truncate
        }
        buf[rsize]=0x00;
        if (shouldRecordString && logListener != NULL)
        {
            writeString = (*env)->NewStringUTF(env, buf); //send to app without newline
            (*env)->CallVoidMethod(env, logListener, logger_onEventLogged, writeString);
            (*env)->DeleteLocalRef(env, writeString);
        }
    }
    (*dvm)->DetachCurrentThread(dvm);
    return NULL;
}

JNIEXPORT void JNICALL
Java_com_movtery_zalithlauncher_bridge_LoggerBridge_start(JNIEnv *env, __attribute((unused)) jclass clazz, jstring logPath) {
    if (latestlog_fd != -1)
    {
        int localfd = latestlog_fd;
        latestlog_fd = -1;
        close(localfd);
    }

    if (logger_onEventLogged == NULL)
    {
        jclass eventLogListener = (*env)->FindClass(env, "com/movtery/zalithlauncher/bridge/LoggerBridge$EventLogListener");
        logger_onEventLogged = (*env)->GetMethodID(env, eventLogListener, "onEventLogged", "(Ljava/lang/String;)V");
    }

    jclass ioeClass = (*env)->FindClass(env, "java/io/IOException");


    setvbuf(stdout, 0, _IOLBF, 0); // make stdout line-buffered
    setvbuf(stderr, 0, _IONBF, 0); // make stderr unbuffered

    /* create the pipes and redirect stdout and stderr separately */
    pipe(pfd_out);
    pipe(pfd_err);
    dup2(pfd_out[1], 1);
    dup2(pfd_err[1], 2);
    // fd 1 and 2 now own the pipes; closing these duplicates lets an old logger thread exit
    close(pfd_out[1]);
    close(pfd_err[1]);

    /* open latestlog.txt for writing */
    const char* logFilePath = (*env)->GetStringUTFChars(env, logPath, NULL);
    latestlog_fd = open(logFilePath, O_WRONLY | O_TRUNC);

    if (latestlog_fd == -1)
    {
        latestlog_fd = 0;
        (*env)->ThrowNew(env, ioeClass, strerror(errno));
        return;
    }
    (*env)->ReleaseStringUTFChars(env, logPath, logFilePath);

    /* spawn the logging threads */
    out_stream_arg.read_fd = pfd_out[0];
    out_stream_arg.is_stderr = false;
    err_stream_arg.read_fd = pfd_err[0];
    err_stream_arg.is_stderr = true;

    int result = pthread_create(&logger_out_thread, 0, logger_thread, &out_stream_arg);
    if (result == 0)
    {
        result = pthread_create(&logger_err_thread, 0, logger_thread, &err_stream_arg);
    }

    if (result != 0)
    {
        close(latestlog_fd);
        (*env)->ThrowNew(env, ioeClass, strerror(result));
        return;
    }
    pthread_detach(logger_out_thread);
    pthread_detach(logger_err_thread);
}

JNIEXPORT void JNICALL
Java_com_movtery_zalithlauncher_bridge_LoggerBridge_startDiagnosticCapture(JNIEnv *env, __attribute((unused)) jclass clazz, jstring stdoutPath, jstring stderrPath) {
    pthread_mutex_lock(&diag_lock);
    if (diag_stdout_fd != -1)
    {
        close(diag_stdout_fd);
        diag_stdout_fd = -1;
    }
    if (diag_stderr_fd != -1)
    {
        close(diag_stderr_fd);
        diag_stderr_fd = -1;
    }
    if (stdoutPath != NULL)
    {
        const char* path = (*env)->GetStringUTFChars(env, stdoutPath, NULL);
        if (path != NULL)
        {
            diag_stdout_fd = open(path, O_WRONLY | O_CREAT | O_TRUNC, 0644);
            (*env)->ReleaseStringUTFChars(env, stdoutPath, path);
        }
    }
    if (stderrPath != NULL)
    {
        const char* path = (*env)->GetStringUTFChars(env, stderrPath, NULL);
        if (path != NULL)
        {
            diag_stderr_fd = open(path, O_WRONLY | O_CREAT | O_TRUNC, 0644);
            (*env)->ReleaseStringUTFChars(env, stderrPath, path);
        }
    }
    pthread_mutex_unlock(&diag_lock);
}

JNIEXPORT void JNICALL
Java_com_movtery_zalithlauncher_bridge_LoggerBridge_stopDiagnosticCapture(JNIEnv *env, __attribute((unused)) jclass clazz) {
    pthread_mutex_lock(&diag_lock);
    if (diag_stdout_fd != -1)
    {
        close(diag_stdout_fd);
        diag_stdout_fd = -1;
    }
    if (diag_stderr_fd != -1)
    {
        close(diag_stderr_fd);
        diag_stderr_fd = -1;
    }
    pthread_mutex_unlock(&diag_lock);
}

_Noreturn void nominal_exit(int code, bool is_signal) {
    JNIEnv *env;
    jint errorCode = (*exitTrap_jvm)->GetEnv(exitTrap_jvm, (void**)&env, JNI_VERSION_1_6);

    if (errorCode == JNI_EDETACHED)
        errorCode = (*exitTrap_jvm)->AttachCurrentThread(exitTrap_jvm, &env, NULL);

    if (errorCode != JNI_OK)
        killpg(getpgrp(), SIGTERM);

    (*env)->CallStaticVoidMethod(env, exitTrap_exitClass, exitTrap_exitMethod, code, is_signal);

    // Delete the reference, not gonna need 'em later anyway
    (*env)->DeleteGlobalRef(env, exitTrap_ctx);
    (*env)->DeleteGlobalRef(env, exitTrap_exitClass);

    // A hat trick, if you will
    // Call the Android System.exit() to perform Android's shutdown hooks and do a
    // fully clean exit.
    // After doing this, either of these will happen:
    // 1. Runtime calls exit() for real and it will be handled by ByteHook's recurse handler
    // and redirected back to the OS
    // 2. Zygote sends SIGTERM (no handling necessary, the process perishes)
    // 3. A different thread calls exit() and the hook will go through the exit_tripped path
    jclass systemClass = (*env)->FindClass(env,"java/lang/System");
    jmethodID exitMethod = (*env)->GetStaticMethodID(env, systemClass, "exit", "(I)V");
    (*env)->CallStaticVoidMethod(env, systemClass, exitMethod, 0);
    // System.exit() should not ever return, but the compiler doesn't know about that
    // so put a while loop here
    while(1) {}
}

JNIEXPORT void JNICALL Java_com_movtery_zalithlauncher_bridge_LoggerBridge_append(JNIEnv *env, __attribute((unused)) jclass clazz, jstring text) {
    jsize appendStringLength = (*env)->GetStringUTFLength(env, text);
    char newChars[appendStringLength+2];
    (*env)->GetStringUTFRegion(env, text, 0, (*env)->GetStringLength(env, text), newChars);
    newChars[appendStringLength] = '\n';
    newChars[appendStringLength+1] = 0;
    if (recordBuffer(newChars, appendStringLength+1) && logListener != NULL)
        (*env)->CallVoidMethod(env, logListener, logger_onEventLogged, text);
}

JNIEXPORT void JNICALL
Java_com_movtery_zalithlauncher_bridge_LoggerBridge_setListener(JNIEnv *env, __attribute((unused)) jclass clazz, jobject log_listener) {
    jobject logListenerLocal = logListener;

    if (log_listener == NULL) logListener = NULL;
    else logListener = (*env)->NewGlobalRef(env, log_listener);

    if (logListenerLocal != NULL && logListenerLocal != logListener)
        (*env)->DeleteGlobalRef(env, logListenerLocal);
}

JNIEXPORT void JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_setupExitMethod(JNIEnv *env, jclass clazz,
                                                        jobject context) {
    exitTrap_ctx = (*env)->NewGlobalRef(env,context);
    (*env)->GetJavaVM(env,&exitTrap_jvm);
    exitTrap_exitClass = (*env)->NewGlobalRef(env,(*env)->FindClass(env,"com/movtery/zalithlauncher/bridge/ZLNativeInvoker"));
    exitTrap_exitMethod = (*env)->GetStaticMethodID(env, exitTrap_exitClass, "jvmExit", "(IZ)V");
}
