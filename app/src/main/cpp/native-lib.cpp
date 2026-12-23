#include <jni.h>
#include <android/log.h>
#include <cstdlib>
#include <cstring>
#include <pthread.h>
#include <unistd.h>
#include <vector>
#include <string>
#include "node.h"

#define LOG_TAG "AirCodeNode"

namespace {
int pfd_stdout[2];
int pfd_stderr[2];

void* log_thread_func(void* arg) {
    int* info = static_cast<int*>(arg);
    int fd = info[0];
    int prio = info[1];
    delete[] info;

    ssize_t rdsz;
    char buf[1024];
    while ((rdsz = read(fd, buf, sizeof(buf) - 1)) > 0) {
        if (buf[rdsz - 1] == '\n') --rdsz;
        buf[rdsz] = '\0';
        __android_log_write(prio, LOG_TAG, buf);
    }
    return nullptr;
}

void start_redirect_stdout_stderr() {
    setvbuf(stdout, nullptr, _IOLBF, 0);
    setvbuf(stderr, nullptr, _IONBF, 0);

    if (pipe(pfd_stdout) == 0) {
        dup2(pfd_stdout[1], STDOUT_FILENO);
        close(pfd_stdout[1]);
        pthread_t thr;
        int* args = new int[2]{pfd_stdout[0], ANDROID_LOG_INFO};
        if (pthread_create(&thr, nullptr, log_thread_func, args) == 0) {
            pthread_detach(thr);
        } else {
            delete[] args;
        }
    }

    if (pipe(pfd_stderr) == 0) {
        dup2(pfd_stderr[1], STDERR_FILENO);
        close(pfd_stderr[1]);
        pthread_t thr;
        int* args = new int[2]{pfd_stderr[0], ANDROID_LOG_WARN};
        if (pthread_create(&thr, nullptr, log_thread_func, args) == 0) {
            pthread_detach(thr);
        } else {
            delete[] args;
        }
    }
}
} // namespace

extern "C" JNIEXPORT void JNICALL
Java_com_example_runtime_NodeNativeBridge_nativeSetEnv(
    JNIEnv* env,
    jobject /* this */,
    jstring key,
    jstring value
) {
    const char* k = env->GetStringUTFChars(key, nullptr);
    const char* v = env->GetStringUTFChars(value, nullptr);
    if (k && v) {
        setenv(k, v, 1);
    }
    if (k) env->ReleaseStringUTFChars(key, k);
    if (v) env->ReleaseStringUTFChars(value, v);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_runtime_NodeNativeBridge_nativeStartNodeWithArguments(
    JNIEnv* env,
    jobject /* this */,
    jobjectArray arguments
) {
    static bool redirected = false;
    if (!redirected) {
        start_redirect_stdout_stderr();
        redirected = true;
    }

    jsize argc = env->GetArrayLength(arguments);
    std::vector<std::string> argStrings;
    argStrings.reserve(argc);

    size_t totalLength = 0;
    for (jsize i = 0; i < argc; i++) {
        auto jArg = static_cast<jstring>(env->GetObjectArrayElement(arguments, i));
        const char* cArg = env->GetStringUTFChars(jArg, nullptr);
        std::string s(cArg ? cArg : "");
        if (cArg) env->ReleaseStringUTFChars(jArg, cArg);
        env->DeleteLocalRef(jArg);
        totalLength += s.size() + 1;
        argStrings.push_back(std::move(s));
    }

    std::vector<char> argsBuffer(totalLength);
    // node::Start follows the C argv contract: argv[argc] must be nullptr.
    // The previous argc-sized vector left that sentinel out of bounds, allowing
    // native argument parsing to read past the vector and potentially crash.
    std::vector<char*> argv(static_cast<size_t>(argc) + 1, nullptr);
    char* current = argsBuffer.data();
    for (jsize i = 0; i < argc; i++) {
        std::memcpy(current, argStrings[i].c_str(), argStrings[i].size() + 1);
        argv[i] = current;
        current += argStrings[i].size() + 1;
    }

    __android_log_print(ANDROID_LOG_INFO, LOG_TAG, "Starting embedded Node.js runtime with %d args", argc);
    int exitCode = node::Start(argc, argv.data());
    __android_log_print(ANDROID_LOG_INFO, LOG_TAG, "Embedded Node.js exited with code %d", exitCode);
    return exitCode;
}
