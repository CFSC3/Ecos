package com.app.ecos.domain.model

sealed interface MediaSource {
    data class Asset(val relativePath: String) : MediaSource
    data class LocalFile(val absolutePath: String) : MediaSource
    data class RemoteUrl(val url: String) : MediaSource
}