package com.app.ecos.domain.repository

import com.app.ecos.domain.model.ArTargetMedia
import com.app.ecos.domain.model.NormalizedCropRect
import com.app.ecos.domain.model.PrintFormat
import com.app.ecos.domain.model.PrintOrientation
import kotlinx.coroutines.flow.Flow

data class SaveTargetInput(
    val id: String,
    val title: String,
    val format: PrintFormat,
    val orientation: PrintOrientation = PrintOrientation.PORTRAIT,
    val targetImageFilePath: String,
    val videoFilePath: String,
    val frameTimestampMs: Long,
    val cropRect: NormalizedCropRect,
    val trackingQualityScore: Int
)

interface TargetMediaRepository {
    fun observeActiveAlbumTargets(): Flow<List<ArTargetMedia>>
    suspend fun loadActiveAlbumTargets(): Result<List<ArTargetMedia>>
    suspend fun findById(targetId: String): ArTargetMedia?
    suspend fun saveTarget(input: SaveTargetInput): Result<ArTargetMedia>
    suspend fun deleteTarget(targetId: String): Result<Unit>
}