// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.scan

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream

/**
 * Takes a photo of a page, lets the user pull four corners onto the page's corners, flattens it and hands back
 * a JPEG. The photo and the result stay in memory; nothing is written until the caller adds it to a note
 * (where it is encrypted like every other attachment).
 */
@Composable
fun ScannerDialog(onScanned: (ByteArray) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var denied by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; denied = !it }
    var photo by remember { mutableStateOf<Bitmap?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).padding(bottom = 72.dp)) {
            val p = photo
            when {
                p != null -> CropStep(p, onRetake = { photo = null }, onDone = { onScanned(it) })
                granted -> CaptureStep(onCaptured = { photo = it }, onClose = onDismiss)
                else -> Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (denied) "Without the camera permission the scanner cannot work. You can still add photos from your gallery."
                        else "Stashio needs the camera to scan a page. The camera is only on while this screen is open, and the picture never leaves your phone.",
                        color = Color.White,
                    )
                    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!denied) Button(onClick = { ask.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
                        TextButton(onClick = onDismiss) { Text("Close", color = Color.White) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CaptureStep(onCaptured: (Bitmap) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build() }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val preview = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FIT_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }

    androidx.compose.runtime.DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            runCatching {
                val provider = future.get()
                val pv = Preview.Builder().build().also { it.setSurfaceProvider(preview.surfaceProvider) }
                provider.unbindAll()
                provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, pv, capture)
            }.onFailure { failed = true }
        }, ContextCompat.getMainExecutor(ctx))
        onDispose { runCatching { future.get().unbindAll() } }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView({ preview }, Modifier.fillMaxSize())
        if (failed) Text("The camera could not be opened.", color = Color.White, modifier = Modifier.align(Alignment.Center))
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onClose) { Text("Cancel", color = Color.White) }
            Button(enabled = !busy && !failed, onClick = {
                busy = true
                capture.takePicture(ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        val bmp = runCatching {
                            val raw = image.toBitmap()
                            val m = Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }
                            val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                            val k = 2800f / maxOf(rotated.width, rotated.height)
                            if (k < 1f) Bitmap.createScaledBitmap(rotated, (rotated.width * k).toInt(), (rotated.height * k).toInt(), true) else rotated
                        }.getOrNull()
                        image.close()
                        busy = false
                        if (bmp != null) onCaptured(bmp) else failed = true
                    }
                    override fun onError(exception: ImageCaptureException) { busy = false; failed = true }
                })
            }) { Text(if (busy) "Taking the photo" else "Take photo") }
            Box(Modifier.padding(horizontal = 36.dp))
        }
    }
}

@Composable
private fun CropStep(bitmap: Bitmap, onRetake: () -> Unit, onDone: (ByteArray) -> Unit) {
    val w = bitmap.width.toFloat()
    val h = bitmap.height.toFloat()
    var quad by remember(bitmap) {
        mutableStateOf(Quad(Pt(w * .08f, h * .08f), Pt(w * .92f, h * .08f), Pt(w * .92f, h * .92f), Pt(w * .08f, h * .92f)))
    }
    var mono by remember { mutableStateOf(true) }
    var working by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(-1) }
    var area by remember { mutableStateOf(androidx.compose.ui.geometry.Size.Zero) }

    // The photo is drawn "fit" inside the area; these map between screen and bitmap pixels.
    val scale = if (area.width > 0) minOf(area.width / w, area.height / h) else 1f
    val offX = (area.width - w * scale) / 2f
    val offY = (area.height - h * scale) / 2f
    fun toScreen(p: Pt) = Offset(offX + p.x * scale, offY + p.y * scale)

    Column(Modifier.fillMaxSize()) {
        Canvas(
            Modifier.weight(1f).fillMaxWidth().pointerInput(bitmap, scale, offX, offY) {
                detectDragGestures(
                    onDragStart = { start ->
                        val pts = quad.points().map(::toScreen)
                        val nearest = pts.indices.minByOrNull { (pts[it] - start).getDistance() } ?: -1
                        dragging = if (nearest >= 0 && (pts[nearest] - start).getDistance() < 90.dp.toPx()) nearest else -1
                    },
                    onDrag = { change, delta ->
                        if (dragging >= 0) {
                            change.consume()
                            val p = quad.points().toMutableList()
                            val old = p[dragging]
                            p[dragging] = Pt((old.x + delta.x / scale).coerceIn(0f, w), (old.y + delta.y / scale).coerceIn(0f, h))
                            quad = Quad(p[0], p[1], p[2], p[3])
                        }
                    },
                    onDragEnd = { dragging = -1 },
                )
            },
        ) {
            area = size
            drawImage(bitmap.asImageBitmap(), dstOffset = androidx.compose.ui.unit.IntOffset(offX.toInt(), offY.toInt()), dstSize = androidx.compose.ui.unit.IntSize((w * scale).toInt(), (h * scale).toInt()))
            val pts = quad.points().map(::toScreen)
            for (i in 0 until 4) drawLine(Color(0xFF4DD0E1), pts[i], pts[(i + 1) % 4], strokeWidth = 4f)
            for (p in pts) {
                drawCircle(Color.White, 22f, p)
                drawCircle(Color(0xFF0E7490), 22f, p, style = Stroke(6f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onRetake) { Text("Retake", color = Color.White) }
            TextButton(onClick = { mono = !mono }) { Text(if (mono) "Black and white" else "Colour", color = Color.White) }
            Button(enabled = !working && quad.isConvex(), onClick = {
                working = true
                val result = flatten(bitmap, quad, mono)
                val out = ByteArrayOutputStream()
                result.compress(Bitmap.CompressFormat.JPEG, 88, out)
                result.recycle()
                onDone(out.toByteArray())
            }) { Text(if (quad.isConvex()) "Use scan" else "Fix corners") }
        }
        Text("Drag the four corners onto the corners of the page.", color = Color.White, modifier = Modifier.padding(start = 16.dp, bottom = 12.dp))
    }
}

/** Cuts the page out of the photo and stretches it flat (a perspective warp), optionally as high-contrast black and white. */
internal fun flatten(src: Bitmap, q: Quad, mono: Boolean): Bitmap {
    val (tw, th) = q.targetSize()
    val out = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
    val s = floatArrayOf(q.tl.x, q.tl.y, q.tr.x, q.tr.y, q.br.x, q.br.y, q.bl.x, q.bl.y)
    val d = floatArrayOf(0f, 0f, tw.toFloat(), 0f, tw.toFloat(), th.toFloat(), 0f, th.toFloat())
    val m = Matrix()
    m.setPolyToPoly(s, 0, d, 0, 4)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    if (mono) {
        // Grey, then push the contrast so paper turns white and ink turns dark.
        val grey = ColorMatrix().apply { setSaturation(0f) }
        val c = 1.7f
        val t = (-0.5f * c + 0.5f) * 255f - 20f
        grey.postConcat(ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, t, 0f, c, 0f, 0f, t, 0f, 0f, c, 0f, t, 0f, 0f, 0f, 1f, 0f)))
        paint.colorFilter = ColorMatrixColorFilter(grey)
    }
    AndroidCanvas(out).drawBitmap(src, m, paint)
    return out
}
