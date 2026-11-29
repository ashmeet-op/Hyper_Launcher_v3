package com.ashmeet.hyperlauncher.extra

import androidx.annotation.NonNull

fun interface ExtraListener<T> {
    fun onValueSet(key: String, @NonNull value: T): Boolean
}
