package com.example.runtime

object NodeNativeBridge {
    private var loaded = false
    private var loadError: Throwable? = null

    @Synchronized
    fun ensureLoaded(): Result<Unit> {
        if (loaded) return Result.success(Unit)
        loadError?.let { return Result.failure(it) }
        return try {
            System.loadLibrary("node")
            System.loadLibrary("aircode_node")
            loaded = true
            Result.success(Unit)
        } catch (t: Throwable) {
            loadError = t
            Result.failure(t)
        }
    }

    external fun nativeSetEnv(key: String, value: String)
    external fun nativeStartNodeWithArguments(arguments: Array<String>): Int
}
