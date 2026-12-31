// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.jj.symptomdiary.data.*
import uk.jj.symptomdiary.logic.*
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Reads a kept picture at about the size it will be shown. */
private fun decode(bytes: ByteArray, wanted: Int): ImageBitmap? = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    var n = 1; while (maxOf(o.outWidth, o.outHeight) / (n * 2) >= wanted) n *= 2
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = n })?.asImageBitmap()
}.getOrNull()

@Composable
fun Photo(store: Store, id: Long, wanted: Int, modifier: Modifier = Modifier, fit: ContentScale = ContentScale.Crop) {
    val p = LocalPalette.current
    var done by remember(id) { mutableStateOf(false) }
    val img by produceState<ImageBitmap?>(null, id, wanted) { value = withContext(Dispatchers.IO) { store.photos.open(id)?.let { decode(it, wanted) } }; done = true }
    val i = img
    // One box from the start, so a tap that lands as the picture arrives still counts.
    Box(modifier.then(if (i == null) Modifier.background(p.inset) else Modifier).then(if (i != null || done) Modifier else Modifier.semantics { contentDescription = t("Photo") }), contentAlignment = Alignment.Center) { if (i != null) Image(i, t("Photo"), Modifier.fillMaxSize(), contentScale = fit) else if (done) Icon(Icons.Outlined.BrokenImage, t("This photo can't be opened"), tint = p.inkSoft) }
}

/** Small pictures in a row. Tapping one opens it. */
@Composable
fun PhotoRow(store: Store, ids: List<Long>, onOpen: (Long) -> Unit, onAdd: (() -> Unit)? = null) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ids.forEach { id -> Photo(store, id, 300, Modifier.size(92.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { onOpen(id) }) }
        if (onAdd != null) Column(Modifier.size(92.dp).clip(RoundedCornerShape(20.dp)).background(p.inset).testTag("add_photo").clickable(role = Role.Button, onClick = onAdd), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { Icon(Icons.Outlined.PhotoCamera, null, tint = p.accent); Gap(4.dp); Text(t("Add photo"), style = Type.small.copy(fontSize = Type.small.fontSize * 0.88f), color = p.ink, textAlign = TextAlign.Center) }
    }
}

/** One picture, full screen. Pinch to look closer. */
@Composable
fun PhotoViewer(store: Store, id: Long, onClose: () -> Unit, onDelete: (() -> Unit)? = null) {
    var zoom by remember { mutableFloatStateOf(1f) }; var move by remember { mutableStateOf(Offset.Zero) }; var ask by remember { mutableStateOf(false) }
    OnBack { onClose() }
    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(id) { detectTransformGestures { _, pan, z, _ -> zoom = (zoom * z).coerceIn(1f, 6f); move = if (zoom == 1f) Offset.Zero else (move + pan).let { m -> val mx = size.width * (zoom - 1) / 2; val my = size.height * (zoom - 1) / 2; Offset(m.x.coerceIn(-mx, mx), m.y.coerceIn(-my, my)) } } }) {
        Photo(store, id, 2000, Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = move.x; translationY = move.y }, ContentScale.Fit)
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) { Dark(Icons.Outlined.Close, t("Close"), "photo_close", onClose); if (onDelete != null) Dark(Icons.Outlined.DeleteOutline, t("Delete photo"), "photo_delete") { ask = true } }
    }
    if (ask) Ask(t("Delete this photo?"), t("It's only kept in this app, so it can't be brought back."), t("Delete"), t("Keep it"), danger = true, onNo = { ask = false }) { ask = false; onDelete?.invoke() }
}

@Composable
private fun Dark(icon: ImageVector, label: String, tag: String, onClick: () -> Unit) = Box(Modifier.size(52.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).testTag(tag).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) { Icon(icon, label, tint = Color.White) }

/** Turns what the camera gives into an upright picture of a sensible size, with none of the camera's own details left in it. */
private fun tidy(x: ImageProxy): ByteArray? = runCatching { val b = x.planes[0].buffer; upright(ByteArray(b.remaining()).also { b.get(it) }, x.imageInfo.rotationDegrees) }.getOrNull()

internal fun upright(raw: ByteArray, turn: Int): ByteArray? = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(raw, 0, raw.size, o)
    var n = 1; while (maxOf(o.outWidth, o.outHeight) / (n * 2) >= 1600) n *= 2
    val shot = BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = n })
    val k = (1600f / maxOf(shot.width, shot.height)).coerceAtMost(1f)
    val up = Bitmap.createBitmap(shot, 0, 0, shot.width, shot.height, android.graphics.Matrix().apply { postScale(k, k); postRotate(turn.toFloat()) }, true)
    ByteArrayOutputStream().also { up.compress(Bitmap.CompressFormat.JPEG, 86, it) }.toByteArray()
}.getOrNull()

/** The app's own camera. What it takes goes straight into the diary, never to the gallery. */
@Composable
fun CameraScreen(onShot: (ByteArray) -> Unit, onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current; val owner = LocalLifecycleOwner.current
    var front by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }; var bad by remember { mutableStateOf(false) }; var torch by remember { mutableStateOf(false) }
    val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }
    val view = remember { PreviewView(ctx).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val worker = remember { java.util.concurrent.Executors.newSingleThreadExecutor() }
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }; var both by remember { mutableStateOf(false) }; var light by remember { mutableStateOf(false) }
    OnBack { onClose() }
    LaunchedEffect(Unit) { val f = ProcessCameraProvider.getInstance(ctx); f.addListener({ runCatching { provider = f.get() }.onFailure { bad = true } }, ContextCompat.getMainExecutor(ctx)) }
    LaunchedEffect(provider, front) {
        val pr = provider ?: return@LaunchedEffect
        runCatching {
            val hasBack = pr.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA); val hasFront = pr.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA); both = hasBack && hasFront
            pr.unbindAll(); torch = false
            val cam = pr.bindToLifecycle(owner, if (front && hasFront || !hasBack) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA, Preview.Builder().build().apply { surfaceProvider = view.surfaceProvider }, capture)
            light = cam.cameraInfo.hasFlashUnit(); bad = false
        }.onFailure { bad = true }
    }
    val turn = androidx.compose.ui.platform.LocalConfiguration.current
    LaunchedEffect(turn) { view.display?.let { capture.targetRotation = it.rotation } }
    LaunchedEffect(torch) { capture.flashMode = if (torch) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF }
    DisposableEffect(Unit) { onDispose { runCatching { provider?.unbindAll() }; worker.shutdown() } }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView({ view }, Modifier.fillMaxSize())
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) { Dark(Icons.Outlined.Close, t("Close"), "camera_close", onClose); if (light) Dark(if (torch) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff, if (torch) t("Flash on") else t("Flash off"), "camera_flash") { torch = !torch } }
        if (bad) Text(t("The camera couldn't be opened. Another app may be using it."), style = Type.body, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(32.dp))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))).navigationBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t("Kept in your diary only, never in your gallery"), style = Type.small, color = Color.White, textAlign = TextAlign.Center); Gap(14.dp)
            Box(Modifier.fillMaxWidth()) {
                Box(Modifier.align(Alignment.Center).size(78.dp).clip(CircleShape).border(4.dp, Color.White, CircleShape).padding(8.dp).clip(CircleShape).background(if (busy || bad) Color.Gray else Color.White).clickable(enabled = !busy && !bad && provider != null, role = Role.Button) {
                    busy = true
                    // Straightening and shrinking the picture is done off the screen's own thread.
                    capture.takePicture(worker, object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: ImageProxy) { val j = image.use { tidy(it) }; view.post { busy = false; if (j != null) onShot(j) else bad = true } }
                        override fun onError(e: ImageCaptureException) { view.post { busy = false; bad = true } }
                    })
                }.semantics { contentDescription = t("Take the photo") })
                if (both) Box(Modifier.align(Alignment.CenterEnd)) { Dark(Icons.Outlined.Cameraswitch, t("Switch camera"), "camera_switch") { front = !front } }
            }
        }
    }
}
