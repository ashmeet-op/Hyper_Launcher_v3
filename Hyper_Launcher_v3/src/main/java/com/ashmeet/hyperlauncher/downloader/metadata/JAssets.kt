package com.ashmeet.hyperlauncher.downloader.metadata

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName

@Keep
class JAssets(
    @SerializedName("map_to_resources") val mapToResources: Boolean = false,
    val objects: Map<String, JAssetInfo>? = null,
    val virtual: Boolean = false
)
