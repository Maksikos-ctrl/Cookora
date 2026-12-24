package com.cookora.ui.three

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.Matrix
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import android.view.TextureView
import android.view.ViewConfiguration
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.content.edit
import com.cookora.BuildConfig
import com.cookora.R
import com.cookora.ui.theme.LocalMotion
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.View
import com.google.android.filament.android.UiHelper
import com.google.android.filament.utils.Manipulator
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class MascotMood(val still: Int) {
    GREETING(R.drawable.mascot_greeting),
    THINKING(R.drawable.mascot_thinking),
    COOKING(R.drawable.mascot_cooking),
    EXPLAINING(R.drawable.mascot_explaining),
    CELEBRATING(R.drawable.mascot_celebrating),
}

/** The animated 3D chef. Shows a still picture in light mode, with reduced motion, or if 3D is unavailable. */
@Composable
fun Mascot(mood: MascotMood, modifier: Modifier = Modifier) {
    val motion = LocalMotion.current
    Model3d(
        asset = "mascot",
        still = mood.still,
        enabled = motion.use3d && !motion.reduced,
        clip = mood.ordinal,
        camera = CameraPose(height = 0.12, distance = 2.55),
        interactive = false,
        contentDescription = null,
        modifier = modifier,
    )
}

/** A dish that can be turned by dragging sideways. */
@Composable
fun Dish3d(model: String, still: Int, contentDescription: String, modifier: Modifier = Modifier) {
    val motion = LocalMotion.current
    Model3d(
        asset = model,
        still = still,
        enabled = motion.use3d,
        clip = null,
        camera = CameraPose(height = 1.45, distance = 1.75),
        interactive = true,
        spin = !motion.reduced,
        contentDescription = contentDescription,
        modifier = modifier,
    )
}

private data class CameraPose(val height: Double, val distance: Double)

@Composable
private fun Model3d(
    asset: String,
    still: Int,
    enabled: Boolean,
    clip: Int?,
    camera: CameraPose,
    interactive: Boolean,
    contentDescription: String?,
    modifier: Modifier,
    spin: Boolean = false,
) {
    val context = LocalContext.current
    var bytes by remember(asset) { mutableStateOf<ByteArray?>(null) }
    var failed by remember { mutableStateOf(false) }
    var visible by remember(asset) { mutableStateOf(false) }

    val use3d = enabled && remember { CrashGuard.allows3d(context) }

    if (use3d) {
        LaunchedEffect(asset) {
            bytes = withContext(Dispatchers.IO) { context.assets.open("models/$asset.glb").use { it.readBytes() } }
        }
    }

    Box(modifier.semantics { contentDescription?.let { this.contentDescription = it } }) {
        // The picture stays until the first 3D frame is ready, so there is never an empty hole.
        if (!visible || !use3d || failed) {
            Image(painterResource(still), null, Modifier.matchParentSize(), contentScale = ContentScale.Fit)
        }
        val data = bytes
        if (use3d && !failed && data != null) {
            val scene = remember(asset) {
                CrashGuard.starting(context)
                runCatching {
                    FilamentScene(context, data, camera, interactive, spin) {
                        CrashGuard.succeeded(context)
                        visible = true
                    }
                }
                    .onFailure { Log.w("Model3d", "3D is unavailable, showing a picture", it) }
                    .getOrNull()
            }
            if (scene == null) {
                LaunchedEffect(Unit) { failed = true }
            } else {
                scene.clip = clip
                val lifecycle = LocalLifecycleOwner.current.lifecycle
                DisposableEffect(scene, lifecycle) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) scene.resume()
                        if (event == Lifecycle.Event.ON_PAUSE) scene.pause()
                    }
                    lifecycle.addObserver(observer)
                    onDispose {
                        lifecycle.removeObserver(observer)
                        scene.pause()
                    }
                }
                AndroidView(factory = { scene.view }, modifier = Modifier.matchParentSize())
            }
        }
    }
}

/**
 * A broken graphics driver kills the whole process and cannot be caught. When the app has died twice in a row before
 * the first 3D frame, this version of the app shows pictures instead.
 */
private object CrashGuard {
    private const val MAX_ATTEMPTS = 2
    private const val KEY = "attempts_${BuildConfig.VERSION_CODE}"
    private var counted = false

    private fun store(context: Context) = context.getSharedPreferences("graphics", Context.MODE_PRIVATE)

    fun allows3d(context: Context): Boolean = counted || store(context).getInt(KEY, 0) < MAX_ATTEMPTS

    /** Written to disk at once, because the next line may be the last one that runs. */
    fun starting(context: Context) {
        if (counted) return
        counted = true
        store(context).edit(commit = true) { putInt(KEY, store(context).getInt(KEY, 0) + 1) }
    }

    fun succeeded(context: Context) = store(context).edit { remove(KEY) }
}

/** Owns one Filament viewer. [ModelViewer] frees all native resources itself when its view is detached. */
@SuppressLint("ClickableViewAccessibility")
private class FilamentScene(
    context: Context,
    glb: ByteArray,
    camera: CameraPose,
    interactive: Boolean,
    private val spin: Boolean,
    private val onFirstFrame: () -> Unit,
) : Choreographer.FrameCallback {
    val view = TextureView(context).apply { isOpaque = false }
    var clip: Int? = null
        set(value) {
            if (field != value) clipStart = 0L
            field = value
        }

    private val viewer: ModelViewer
    private val choreographer = Choreographer.getInstance()
    private var running = false
    private var clipStart = 0L
    private var lastFrame = 0L
    private var frames = 0
    private var angle = 0f
    private var velocity = if (spin) AUTO_SPEED else 0f

    init {
        val manipulator = Manipulator.Builder()
            .targetPosition(0f, 0f, OBJECT_Z)
            .orbitHomePosition(0f, camera.height.toFloat(), OBJECT_Z + camera.distance.toFloat())
            .viewport(1, 1)
            .build(Manipulator.Mode.ORBIT)
        // Without a transparent swap chain the model stands on a black square.
        val surface = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK).apply { isOpaque = false }
        viewer = ModelViewer(view, uiHelper = surface, manipulator = manipulator)
        viewer.loadModelGlb(ByteBuffer.allocateDirect(glb.size).order(ByteOrder.nativeOrder()).apply { put(glb).rewind() })
        viewer.scene.skybox = null
        viewer.view.blendMode = View.BlendMode.TRANSLUCENT
        viewer.view.isPostProcessingEnabled = true
        viewer.renderer.clearOptions = viewer.renderer.clearOptions.apply {
            clear = true
            clearColor = floatArrayOf(0f, 0f, 0f, 0f)
        }
        viewer.scene.indirectLight = IndirectLight.Builder()
            .irradiance(1, floatArrayOf(0.95f, 0.92f, 0.86f))
            .intensity(26_000f)
            .build(viewer.engine)
        addSun()
        applyRotation()
        if (interactive) view.setOnTouchListener(dragToRotate(context))
        view.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) = Unit
            override fun onViewDetachedFromWindow(v: android.view.View) = pause()
        })
    }

    fun resume() {
        if (running) return
        running = true
        lastFrame = 0L
        choreographer.postFrameCallback(this)
    }

    fun pause() {
        running = false
        choreographer.removeFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running || !view.isAttachedToWindow) {
            running = false
            return
        }
        choreographer.postFrameCallback(this)
        val delta = if (lastFrame == 0L) 0f else (frameTimeNanos - lastFrame) / 1e9f
        lastFrame = frameTimeNanos

        val index = clip
        val animator = viewer.animator
        if (index != null && animator != null && index < animator.animationCount) {
            if (clipStart == 0L) clipStart = frameTimeNanos
            val seconds = (frameTimeNanos - clipStart) / 1e9f
            animator.applyAnimation(index, seconds % animator.getAnimationDuration(index))
            animator.updateBoneMatrices()
        } else if (!dragging) {
            // After a fling the dish settles back into its slow turn.
            val target = if (spin) AUTO_SPEED else 0f
            velocity += (target - velocity) * (delta * 2f).coerceAtMost(1f)
            angle += velocity * delta
            applyRotation()
        }
        viewer.render(frameTimeNanos)
        if (++frames == 3) onFirstFrame()
    }

    private var dragging = false

    private fun dragToRotate(context: Context): android.view.View.OnTouchListener {
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var lastX = 0f
        var lastTime = 0L
        return android.view.View.OnTouchListener { touched, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    lastX = event.x
                    lastTime = event.eventTime
                }
                MotionEvent.ACTION_MOVE -> {
                    val horizontal = abs(event.x - downX) > slop && abs(event.x - downX) > abs(event.y - downY)
                    if (!dragging && horizontal) {
                        dragging = true
                        // From here on the page must not scroll.
                        touched.parent.requestDisallowInterceptTouchEvent(true)
                    }
                    if (dragging) {
                        val moved = (event.x - lastX) / touched.width.coerceAtLeast(1) * 200f
                        val seconds = (event.eventTime - lastTime).coerceAtLeast(1) / 1000f
                        velocity = (moved / seconds).coerceIn(-720f, 720f)
                        angle += moved
                        applyRotation()
                    }
                    lastX = event.x
                    lastTime = event.eventTime
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragging = false
            }
            true
        }
    }

    /** Fits the model into the view and turns it around its own vertical axis. */
    private fun applyRotation() {
        val asset = viewer.asset ?: return
        val center = asset.boundingBox.center
        val scale = MODEL_SIZE / (asset.boundingBox.halfExtent.maxOf { it } * 2f)
        val matrix = FloatArray(16)
        Matrix.setIdentityM(matrix, 0)
        Matrix.translateM(matrix, 0, 0f, 0f, OBJECT_Z)
        Matrix.rotateM(matrix, 0, angle, 0f, 1f, 0f)
        Matrix.scaleM(matrix, 0, scale, scale, scale)
        Matrix.translateM(matrix, 0, -center[0], -center[1], -center[2])
        val transforms = viewer.engine.transformManager
        transforms.setTransform(transforms.getInstance(asset.root), matrix)
    }

    private fun addSun() {
        val sun = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1f, 0.95f, 0.86f)
            .intensity(70_000f)
            .direction(0.5f, -1f, -0.45f)
            .castShadows(true)
            .build(viewer.engine, sun)
        viewer.scene.removeEntity(viewer.light)
        viewer.scene.addEntity(sun)
    }

    private companion object {
        const val OBJECT_Z = -4f
        const val MODEL_SIZE = 1.7f
        const val AUTO_SPEED = 14f

        init {
            Utils.init()
        }
    }
}
