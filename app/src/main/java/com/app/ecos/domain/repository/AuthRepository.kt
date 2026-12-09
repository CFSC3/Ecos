package com.app.ecos.domain.repository

import android.content.Context
import com.app.ecos.domain.model.EcosUser
import kotlinx.coroutines.flow.StateFlow

interface AuthRepository {
    val currentUser: StateFlow<EcosUser?>

    suspend fun signInWithGoogle(activityContext: Context): Result<EcosUser>
    suspend fun signInAnonymously(): Result<EcosUser>
    suspend fun signOut(): Result<Unit>
    fun signOutAnonymousOnColdStart()
}