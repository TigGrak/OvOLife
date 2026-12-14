package com.sztu.life.net

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

object HttpClients {
    fun base(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()
}
