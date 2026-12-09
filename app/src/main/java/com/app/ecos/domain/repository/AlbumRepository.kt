package com.app.ecos.domain.repository

import com.app.ecos.domain.model.EcosAlbum
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface AlbumRepository {
    val activeAlbumId: StateFlow<String?>

    fun observeOwnerAlbums(ownerId: String): Flow<List<EcosAlbum>>
    fun selectActiveAlbum(albumId: String?)

    suspend fun createAlbum(ownerId: String, name: String): Result<EcosAlbum>
    suspend fun renameAlbum(albumId: String, newName: String): Result<Unit>
    suspend fun setSharingEnabled(albumId: String, enabled: Boolean): Result<Unit>
    suspend fun regenerateShareCode(albumId: String): Result<String>
    suspend fun deleteAlbum(albumId: String): Result<Unit>
}