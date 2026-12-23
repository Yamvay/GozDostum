package com.gozdostum.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gozdostum.app.ui.theme.GozColors
import com.gozdostum.core.ai.offline.ObstacleAlert
import com.gozdostum.core.ai.offline.ObstacleSeverity
import com.gozdostum.core.ai.offline.OfflineVisionEngine
import java.util.concurrent.Executors

/**
 * Large thumb-zone primary action button (minimum 68dp tall, high contrast).
 */
@Composable
fun PrimaryThumbButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = GozColors.AccentAmber,
    contentColor: Color = GozColors.OnAmber,
    stateDesc: String? = null
) {
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .semantics {
                role = Role.Button
                if (stateDesc != null) stateDescription = stateDesc
            },
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp, pressedElevation = 1.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Large accessible secondary / mode button (minimum 54dp tall).
 */
@Composable
fun AccessibleModeChip(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (isSelected) GozColors.AccentAmber else GozColors.SurfaceElevated
    val fg = if (isSelected) GozColors.OnAmber else GozColors.HighContrastWhite
    val border = if (isSelected) GozColors.HighContrastWhite.copy(alpha = 0.7f) else GozColors.BorderSubtle

    Surface(
        onClick = onClick,
        modifier = modifier
            .defaultMinSize(minWidth = 88.dp, minHeight = 50.dp)
            .semantics {
                role = Role.Tab
                selected = isSelected
                stateDescription = if (isSelected) "Seçili mod" else "Seçili değil"
            },
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.dp, border),
        tonalElevation = if (isSelected) 4.dp else 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(19.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                color = fg,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

/**
 * TalkBack LiveRegion output card. Tapping anywhere on it repeats the spoken result.
 */
@Composable
fun LiveAnnouncementCard(
    title: String,
    body: String,
    isUrgent: Boolean = false,
    onRepeatClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = if (isUrgent) GozColors.AlertRed else GozColors.AccentAmber
    val borderColor = if (isUrgent) GozColors.AlertRed.copy(alpha = 0.7f) else GozColors.BorderSubtle
    val bgBrush = if (isUrgent) {
        androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF3B0D11), Color(0xFF22070A)))
    } else {
        GozColors.CardSurfaceGradient
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .semantics(mergeDescendants = true) {
                liveRegion = if (isUrgent) LiveRegionMode.Assertive else LiveRegionMode.Polite
                contentDescription = "$title. $body. Tekrar dinlemek için dokunun."
                role = Role.Button
            }
            .clickable(onClick = onRepeatClick),
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .background(bgBrush)
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(accentColor)
            )
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title.uppercase(),
                        style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.9.sp),
                        color = accentColor,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = "Tekrar Oku",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = GozColors.SecondaryText
                    )
                }
                Spacer(Modifier.size(5.dp))
                Text(
                    text = body.ifBlank { "Hazır. Kamerayı nesneye, metne veya ortama doğrultun." },
                    style = MaterialTheme.typography.bodyLarge,
                    color = GozColors.HighContrastWhite
                )
            }
        }
    }
}

/**
 * Visual Radar Overlay showing detected obstacles on the camera feed with directional zones.
 */
@Composable
fun ObstacleRadarOverlay(
    obstacles: List<ObstacleAlert>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Subtle Left / Center / Right radar guide lines
        drawLine(
            color = GozColors.HighContrastWhite.copy(alpha = 0.20f),
            start = Offset(w * 0.36f, 0f),
            end = Offset(w * 0.36f, h),
            strokeWidth = 2f
        )
        drawLine(
            color = GozColors.HighContrastWhite.copy(alpha = 0.20f),
            start = Offset(w * 0.64f, 0f),
            end = Offset(w * 0.64f, h),
            strokeWidth = 2f
        )

        obstacles.filter { it.severity != ObstacleSeverity.NONE }.forEach { alert ->
            val color = if (alert.severity == ObstacleSeverity.URGENT) GozColors.AlertRed else GozColors.AccentAmber
            val box = alert.normalizedBox
            val left = box.left * w
            val top = box.top * h
            val rectW = (box.right - box.left) * w
            val rectH = (box.bottom - box.top) * h
            drawRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(rectW, rectH),
                style = Stroke(width = 6f)
            )
        }
    }
}

/**
 * Single Shared Zero-Lag CameraX host bound once at the shell level.
 * Switching between Smart Camera, Mobility, and HomeCare tabs is instant (0ms)
 * because CameraX stays bound and simply routes frames to the active tab.
 */
@Composable
fun SharedCameraHost(
    hasCameraPermission: Boolean,
    isPaused: Boolean,
    torchEnabled: Boolean,
    visionEngine: OfflineVisionEngine,
    frameIntervalMs: Long,
    onRequestPermission: () -> Unit,
    onTorchActualState: (Boolean) -> Unit,
    onFrameAvailable: (Bitmap) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!hasCameraPermission) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(GozColors.SurfaceDark)
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Kamera izni gerekli",
                    style = MaterialTheme.typography.titleLarge,
                    color = GozColors.AccentAmber
                )
                Text(
                    text = "Çevreyi betimlemek, yazı ve engel algılamak için kameraya erişim vermeniz gerekir.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedButton(
                    onClick = onRequestPermission,
                    modifier = Modifier.heightIn(min = 56.dp),
                    border = BorderStroke(2.dp, GozColors.AccentAmber)
                ) {
                    Text("Kamera İznini Ver", color = GozColors.AccentAmber)
                }
            }
        }
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }

    val currentPaused by rememberUpdatedState(isPaused)
    val currentInterval by rememberUpdatedState(frameIntervalMs)
    val currentOnFrame by rememberUpdatedState(onFrameAvailable)
    val currentTorchCallback by rememberUpdatedState(onTorchActualState)

    // Sync hardware torch reliably whenever camera binds or torchEnabled toggles
    LaunchedEffect(torchEnabled, boundCamera, isPaused) {
        val cam = boundCamera ?: return@LaunchedEffect
        if (!cam.cameraInfo.hasFlashUnit()) {
            currentTorchCallback(false)
            return@LaunchedEffect
        }
        val target = torchEnabled && !isPaused
        runCatching {
            cam.cameraControl.enableTorch(target)
            currentTorchCallback(target)
        }.onFailure {
            currentTorchCallback(false)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                ProcessCameraProvider.getInstance(context).get().unbindAll()
            }
            executor.shutdown()
        }
    }

    AndroidView(
        modifier = modifier.semantics {
            contentDescription = "Canlı kamera görüntüsü"
        },
        factory = { ctx: Context ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                val providerFuture = ProcessCameraProvider.getInstance(ctx)
                providerFuture.addListener(
                    {
                        runCatching {
                            val cameraProvider = providerFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = surfaceProvider
                            }
                            var lastAnalyzedMs = 0L
                            val analysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                                .also { imageAnalysis ->
                                    imageAnalysis.setAnalyzer(executor) { imageProxy ->
                                        try {
                                            if (!currentPaused) {
                                                val now = System.currentTimeMillis()
                                                if (now - lastAnalyzedMs >= currentInterval) {
                                                    lastAnalyzedMs = now
                                                    val bmp = visionEngine.imageProxyToBitmap(imageProxy)
                                                    if (bmp != null) {
                                                        currentOnFrame(bmp)
                                                    }
                                                }
                                            }
                                        } finally {
                                            imageProxy.close()
                                        }
                                    }
                                }

                            cameraProvider.unbindAll()
                            val cam = cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                analysis
                            )
                            boundCamera = cam
                            if (torchEnabled && !currentPaused && cam.cameraInfo.hasFlashUnit()) {
                                cam.cameraControl.enableTorch(true)
                                currentTorchCallback(true)
                            }
                        }
                    },
                    ContextCompat.getMainExecutor(ctx)
                )
            }
        }
    )
}
