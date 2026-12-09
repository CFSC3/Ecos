package com.app.ecos.domain.model

data class EcosAlbum(
    val id: String,
    val ownerId: String,
    val name: String,
    val shareCode: String,
    val isSharingEnabled: Boolean = true,
    val photoCount: Int = 0,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
)