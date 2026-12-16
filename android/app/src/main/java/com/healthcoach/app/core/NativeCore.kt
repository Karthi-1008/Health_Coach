package com.healthcoach.app.core

/**
 * JNI bridge to the Rust library (libhealthcore.so). The function names on the Rust side are
 * Java_com_healthcoach_app_core_NativeCore_init / _call. Rename both sides together.
 */
object NativeCore {
    init {
        System.loadLibrary("healthcore")
    }

    external fun init(dbPath: String): String
    external fun call(method: String, argsJson: String): String
}
