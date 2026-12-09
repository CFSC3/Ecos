package com.app.ecos.data.remote

object EcosFirebasePaths {
    // Coleções exclusivas do Ecos no Cloud Firestore
    const val COLLECTION_USERS = "ecos_users"
    const val COLLECTION_ALBUMS = "ecos_albums"
    const val SUBCOLLECTION_PHOTOS = "photos"
    const val COLLECTION_GUEST_PASSES = "ecos_guestPasses"
    const val COLLECTION_GUEST_SESSIONS = "ecos_guestSessions"

    // Pasta raiz exclusiva do Ecos no Firebase Storage
    const val STORAGE_ROOT = "ecos"

    fun photoStorageFolder(ownerId: String, albumId: String, photoId: String): String {
        return "$STORAGE_ROOT/users/$ownerId/albums/$albumId/photos/$photoId"
    }
}