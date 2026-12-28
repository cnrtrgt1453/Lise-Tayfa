package com.cotx.app.ui.components

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest

private const val MAX_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.5f

// Yakınlaştırınca yazılar net kalsın diye ekrandan büyük yüklenir; üst sınır belleği korur
private const val MAX_IMAGE_PX = 3000

/**
 * Fotoğrafı kırpmadan tam ekran gösterir. İki parmakla ya da çift dokunarak yakınlaştırılır,
 * yakınken sürüklenir; çarpı veya geri tuşuyla kapanır.
 *
 * @param model ImageModelResolver'dan geçmiş görsel
 */
@Composable
fun FullScreenImageViewer(model: Any?, contentDescription: String, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        // Pencere kamera çentiği ve durum çubuğunun altını da kaplasın; yoksa aşağı kayar, fotoğrafın altı kesilir
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.apply {
                setDimAmount(1f)
                addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
                attributes = attributes.apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fitInsetsTypes = 0
                }
            }
        }

        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        var container by remember { mutableStateOf(IntSize.Zero) }
        var imageSize by remember { mutableStateOf(Size.Zero) }
        var state by remember { mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty) }

        // Fotoğraf ekranın dışına kaçmasın: yalnızca taşan kısmı kadar kaydırılabilir
        fun clamp(target: Offset, zoom: Float): Offset {
            if (imageSize.width <= 0f || imageSize.height <= 0f) return Offset.Zero
            val fit = minOf(container.width / imageSize.width, container.height / imageSize.height)
            val maxX = ((imageSize.width * fit * zoom - container.width) / 2f).coerceAtLeast(0f)
            val maxY = ((imageSize.height * fit * zoom - container.height) / 2f).coerceAtLeast(0f)
            return Offset(target.x.coerceIn(-maxX, maxX), target.y.coerceIn(-maxY, maxY))
        }

        // Parmakların altındaki nokta yerinde kalacak şekilde yakınlaştırır
        fun zoomTo(newScale: Float, focus: Offset, pan: Offset = Offset.Zero) {
            val target = newScale.coerceIn(1f, MAX_ZOOM)
            val fromCenter = focus - Offset(container.width / 2f, container.height / 2f)
            offset = clamp(fromCenter - (fromCenter - offset) * (target / scale) + pan, target)
            scale = target
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onSizeChanged {
                    container = it
                    offset = clamp(offset, scale)
                }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { zoomTo(if (scale > 1f) 1f else DOUBLE_TAP_ZOOM, it) })
                }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ -> zoomTo(scale * zoom, centroid, pan) }
                },
            contentAlignment = Alignment.Center
        ) {
            val context = LocalContext.current
            AsyncImage(
                model = remember(model) {
                    ImageRequest.Builder(context).data(model).size(MAX_IMAGE_PX).build()
                },
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                onState = {
                    state = it
                    val size = it.painter?.intrinsicSize
                    if (it is AsyncImagePainter.State.Success && size != null && size.isSpecified) imageSize = size
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )

            when (state) {
                is AsyncImagePainter.State.Loading -> CircularProgressIndicator(color = Color.White)
                is AsyncImagePainter.State.Error -> Text("Fotoğraf yüklenemedi", color = Color.White)
                else -> {}
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .safeDrawingPadding()
                    .padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Kapat", tint = Color.White)
            }
        }
    }
}
