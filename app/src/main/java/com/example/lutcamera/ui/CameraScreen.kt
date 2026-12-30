package com.example.lutcamera.ui

import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import androidx.camera.core.CameraSelector
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.lutcamera.camera.CameraController
import com.example.lutcamera.data.LutCube
import com.example.lutcamera.data.LutParams
import com.example.lutcamera.data.LutPreset
import com.example.lutcamera.gl.LutPreviewRenderer
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CameraScreen(
    presets: List<LutPreset>,
    selectedPreset: LutPreset,
    activeCube: LutCube?,
    intensity: Float,
    isCapturing: Boolean,
    isCreatorOpen: Boolean,
    creatorParams: LutParams,
    onSelectPreset: (LutPreset) -> Unit,
    onDeletePreset: (LutPreset) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onImportClick: () -> Unit,
    onToggleCreator: () -> Unit,
    onCreatorParamsChange: (LutParams) -> Unit,
    onSaveCustomLut: (name: String) -> Unit,
    onCapture: (lensFacing: Int) -> Unit,
    onCameraError: (Throwable) -> Unit,
    cameraController: CameraController
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var surfaceTexture by remember { mutableStateOf<SurfaceTexture?>(null) }
    var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }
    var showFlash by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<LutPreset?>(null) }

    val renderer = remember {
        LutPreviewRenderer(
            onSurfaceTextureReady = { st -> surfaceTexture = st },
            onFrameAvailable = { glViewRef?.requestRender() }
        )
    }

    // Push active LUT & intensity into GL renderer
    LaunchedEffect(activeCube) {
        renderer.setLut(activeCube)
        glViewRef?.requestRender()
    }
    LaunchedEffect(intensity) {
        renderer.setIntensity(intensity)
        glViewRef?.requestRender()
    }

    // Bind CameraX whenever SurfaceTexture or lens facing changes
    LaunchedEffect(surfaceTexture, lensFacing, lifecycleOwner) {
        val st = surfaceTexture ?: return@LaunchedEffect
        cameraController.bind(
            lifecycleOwner = lifecycleOwner,
            surfaceTexture = st,
            lensFacing = lensFacing,
            onBufferSize = { w, h -> renderer.setBufferSize(w, h) },
            onError = onCameraError
        )
    }

    // Brief shutter flash feedback
    LaunchedEffect(showFlash) {
        if (showFlash) {
            delay(110)
            showFlash = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            renderer.release()
            cameraController.shutdown()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    setEGLContextClientVersion(3)
                    setRenderer(renderer)
                    renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                    glViewRef = this
                }
            }
        )

        // Subtle shutter flash overlay
        AnimatedVisibility(
            visible = showFlash,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.55f))
            )
        }

        // Top controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (isCreatorOpen) "New Custom LUT" else selectedPreset.name,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = onToggleCreator,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            if (isCreatorOpen) MaterialTheme.colorScheme.primary
                            else Color.Black.copy(alpha = 0.45f)
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Create custom LUT",
                        tint = if (isCreatorOpen) Color(0xFF141414) else Color.White
                    )
                }

                IconButton(
                    onClick = onImportClick,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                ) {
                    Icon(
                        imageVector = Icons.Default.FileOpen,
                        contentDescription = "Import .cube LUT",
                        tint = Color.White
                    )
                }

                IconButton(
                    onClick = {
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                            CameraSelector.LENS_FACING_FRONT
                        } else {
                            CameraSelector.LENS_FACING_BACK
                        }
                    },
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Cameraswitch,
                        contentDescription = "Switch camera",
                        tint = Color.White
                    )
                }
            }
        }

        // Bottom controls or LUT creator panel
        if (isCreatorOpen) {
            LutCreatorPanel(
                params = creatorParams,
                onParamsChange = onCreatorParamsChange,
                onSave = onSaveCustomLut,
                onClose = onToggleCreator,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))
                        )
                    )
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp, top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!selectedPreset.isOriginal) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${(intensity * 100).toInt()}%",
                            color = Color.White,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(end = 10.dp)
                        )
                        Slider(
                            value = intensity,
                            onValueChange = onIntensityChange,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(presets, key = { it.id }) { preset ->
                        val isSelected = preset.id == selectedPreset.id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else Color.White.copy(alpha = 0.16f)
                                )
                                .border(
                                    width = if (isSelected) 0.dp else 1.dp,
                                    color = Color.White.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(50)
                                )
                                .combinedClickable(
                                    onClick = { onSelectPreset(preset) },
                                    onLongClick = {
                                        if (!preset.isBuiltIn && !preset.isOriginal) {
                                            pendingDelete = preset
                                        }
                                    }
                                )
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = preset.name,
                                color = if (isSelected) Color(0xFF141414) else Color.White,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Shutter button
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .border(4.dp, Color.White, CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(if (isCapturing) Color.Gray else Color.White)
                        .combinedClickable(
                            enabled = !isCapturing,
                            onClick = {
                                showFlash = true
                                onCapture(lensFacing)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isCapturing) {
                        CircularProgressIndicator(
                            color = Color.Black,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete LUT?") },
            text = { Text("Remove \"${target.name}\" from imported LUTs?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeletePreset(target)
                    pendingDelete = null
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
