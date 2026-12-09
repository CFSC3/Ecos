package com.app.ecos.core.ar

import android.graphics.SurfaceTexture
import android.view.Surface
import com.google.android.filament.Engine
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Stream
import com.google.android.filament.Texture
import dev.romainguy.kotlin.math.Quaternion
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.material.setExternalTexture
import io.github.sceneview.math.Direction
import io.github.sceneview.math.Position
import io.github.sceneview.math.Size
import io.github.sceneview.node.PlaneNode
import io.github.sceneview.safeDestroyMaterialInstance
import io.github.sceneview.safeDestroyStream
import io.github.sceneview.safeDestroyTexture
import io.github.sceneview.texture.VideoTexture
import kotlin.math.cos
import kotlin.math.sin

class VideoProjectionPlane(
    private val engine: Engine,
    materialLoader: MaterialLoader
) {
    private val surfaceTexture: SurfaceTexture = SurfaceTexture(0).apply {
        detachFromGLContext()
    }

    val surface: Surface = Surface(surfaceTexture)

    private val stream: Stream = Stream.Builder()
        .stream(surfaceTexture)
        .build(engine)

    private val videoTexture: Texture = VideoTexture.Builder()
        .stream(stream)
        .build(engine)

    private val materialInstance: MaterialInstance = materialLoader
        .createVideoInstance(videoTexture = videoTexture)
        .apply {
            setExternalTexture(videoTexture)
        }

    private var currentPlaneWidthMeters: Float = DEFAULT_WIDTH_METERS
    private var currentPlaneHeightMeters: Float = DEFAULT_HEIGHT_METERS
    private var isReleased: Boolean = false

    val node: PlaneNode = PlaneNode(
        engine = engine,
        size = Size(x = currentPlaneWidthMeters, y = 0f, z = currentPlaneHeightMeters),
        center = Position(x = 0f, y = SURFACE_ELEVATION_METERS, z = 0f),
        normal = Direction(x = 0f, y = 1f, z = 0f),
        materialInstance = materialInstance
    ).apply {
        isVisible = false
    }

    fun updatePoseAndDimensions(
        position: Position,
        poseQuaternion: Quaternion,
        widthMeters: Float,
        heightMeters: Float,
        videoRotationDegrees: Int,
        isVisible: Boolean = true
    ) {
        if (isReleased) return

        val normalizedRotation = ((videoRotationDegrees % 360) + 360) % 360
        val swapsAxes = normalizedRotation == 90 || normalizedRotation == 270

        val planeWidth = if (swapsAxes) heightMeters else widthMeters
        val planeHeight = if (swapsAxes) widthMeters else heightMeters

        val hasSizeChanged = planeWidth != currentPlaneWidthMeters ||
                planeHeight != currentPlaneHeightMeters

        if (hasSizeChanged) {
            currentPlaneWidthMeters = planeWidth
            currentPlaneHeightMeters = planeHeight
            node.updateGeometry(
                size = Size(x = planeWidth, y = 0f, z = planeHeight),
                center = Position(x = 0f, y = SURFACE_ELEVATION_METERS, z = 0f),
                normal = Direction(x = 0f, y = 1f, z = 0f)
            )
        }

        node.position = position
        node.quaternion = if (normalizedRotation == 0) {
            poseQuaternion
        } else {
            poseQuaternion * rotationAroundYDegrees(-normalizedRotation.toFloat())
        }

        if (node.isVisible != isVisible) {
            node.isVisible = isVisible
        }
    }

    fun hide() {
        if (isReleased) return
        if (node.isVisible) {
            node.isVisible = false
        }
    }

    fun release() {
        if (isReleased) return
        isReleased = true

        // Ordem segura no Filament: nó -> material -> textura -> stream -> Surface
        runCatching { node.destroy() }
        runCatching { engine.safeDestroyMaterialInstance(materialInstance) }
        runCatching { engine.safeDestroyTexture(videoTexture) }
        runCatching { engine.safeDestroyStream(stream) }
        runCatching { surface.release() }
        runCatching { surfaceTexture.release() }
    }

    private fun rotationAroundYDegrees(degrees: Float): Quaternion {
        val halfRadians = Math.toRadians(degrees.toDouble()) / 2.0
        return Quaternion(
            x = 0f,
            y = sin(halfRadians).toFloat(),
            z = 0f,
            w = cos(halfRadians).toFloat()
        )
    }

    private companion object {
        const val DEFAULT_WIDTH_METERS = 0.10f
        const val DEFAULT_HEIGHT_METERS = 0.15f
        const val SURFACE_ELEVATION_METERS = 0.001f
    }
}