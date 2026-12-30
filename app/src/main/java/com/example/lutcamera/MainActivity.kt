package com.example.lutcamera

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.lutcamera.camera.CameraController
import com.example.lutcamera.data.LutCube
import com.example.lutcamera.data.LutGenerator
import com.example.lutcamera.data.LutParams
import com.example.lutcamera.data.LutPreset
import com.example.lutcamera.data.LutRepository
import com.example.lutcamera.ui.CameraScreen
import com.example.lutcamera.ui.theme.LutCameraTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val repository = LutRepository(applicationContext)
        val cameraController = CameraController(applicationContext)

        setContent {
            LutCameraTheme {
                val scope = rememberCoroutineScope()
                val requiredPermissions = remember {
                    buildList {
                        add(Manifest.permission.CAMERA)
                        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                            add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        }
                    }.toTypedArray()
                }

                var hasPermissions by remember {
                    mutableStateOf(
                        requiredPermissions.all {
                            ContextCompat.checkSelfPermission(this, it) ==
                                PackageManager.PERMISSION_GRANTED
                        }
                    )
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { result ->
                    hasPermissions = result.values.all { it }
                }

                LaunchedEffect(Unit) {
                    if (!hasPermissions) {
                        permissionLauncher.launch(requiredPermissions)
                    }
                }

                var presets by remember { mutableStateOf(listOf(LutPreset.ORIGINAL)) }
                var selectedPreset by remember { mutableStateOf(LutPreset.ORIGINAL) }
                var activeCube by remember { mutableStateOf<LutCube?>(null) }
                var intensity by remember { mutableFloatStateOf(1f) }
                var isCapturing by remember { mutableStateOf(false) }
                var isCreatorOpen by remember { mutableStateOf(false) }
                var creatorParams by remember { mutableStateOf(LutParams()) }
                var creatorCube by remember { mutableStateOf<LutCube?>(null) }

                val previewCube = if (isCreatorOpen) creatorCube else activeCube
                val previewIntensity = if (isCreatorOpen) 1f else intensity

                LaunchedEffect(Unit) {
                    presets = repository.loadPresets()
                }

                val importLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri == null) return@rememberLauncherForActivityResult
                    scope.launch {
                        repository.importCube(uri)
                            .onSuccess { imported ->
                                presets = repository.loadPresets()
                                selectedPreset = imported
                                activeCube = repository.loadCube(imported)
                                Toast.makeText(
                                    this@MainActivity,
                                    "Imported: ${imported.name}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            .onFailure { err ->
                                Toast.makeText(
                                    this@MainActivity,
                                    "Invalid .cube: ${err.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                    }
                }

                if (!hasPermissions) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Camera permission is required to preview and capture photos with LUTs.",
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { permissionLauncher.launch(requiredPermissions) }) {
                            Text("Grant Permission")
                        }
                    }
                } else {
                    CameraScreen(
                        presets = presets,
                        selectedPreset = selectedPreset,
                        activeCube = previewCube,
                        intensity = previewIntensity,
                        isCapturing = isCapturing,
                        isCreatorOpen = isCreatorOpen,
                        creatorParams = creatorParams,
                        cameraController = cameraController,
                        onSelectPreset = { preset ->
                            selectedPreset = preset
                            scope.launch {
                                runCatching { repository.loadCube(preset) }
                                    .onSuccess { cube -> activeCube = cube }
                                    .onFailure { err ->
                                        Toast.makeText(
                                            this@MainActivity,
                                            "LUT error: ${err.message}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                            }
                        },
                        onDeletePreset = { preset ->
                            scope.launch {
                                repository.deletePreset(preset)
                                presets = repository.loadPresets()
                                if (selectedPreset.id == preset.id) {
                                    selectedPreset = LutPreset.ORIGINAL
                                    activeCube = null
                                }
                            }
                        },
                        onIntensityChange = { intensity = it },
                        onImportClick = { importLauncher.launch(arrayOf("*/*")) },
                        onToggleCreator = { isCreatorOpen = !isCreatorOpen },
                        onCreatorParamsChange = { newParams ->
                            creatorParams = newParams
                            creatorCube = if (newParams.isIdentity) {
                                null
                            } else {
                                LutGenerator.buildCube(newParams)
                            }
                        },
                        onSaveCustomLut = { name ->
                            scope.launch {
                                repository.saveGeneratedCube(name, creatorParams)
                                    .onSuccess { saved ->
                                        presets = repository.loadPresets()
                                        selectedPreset = saved
                                        activeCube = repository.loadCube(saved)
                                        intensity = 1f
                                        isCreatorOpen = false
                                        creatorParams = LutParams()
                                        creatorCube = null
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Saved LUT: ${saved.name}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    .onFailure { err ->
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Save failed: ${err.message}",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                            }
                        },
                        onCapture = { lensFacing ->
                            if (isCapturing) return@CameraScreen
                            isCapturing = true
                            scope.launch {
                                runCatching {
                                    cameraController.captureAndSave(
                                        lut = activeCube,
                                        lutName = selectedPreset.name,
                                        intensity = intensity,
                                        mirrorHorizontal = lensFacing == CameraSelector.LENS_FACING_FRONT
                                    )
                                }.onSuccess {
                                    Toast.makeText(
                                        this@MainActivity,
                                        "Saved to Pictures/LUTCamera",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }.onFailure { err ->
                                    Toast.makeText(
                                        this@MainActivity,
                                        "Capture failed: ${err.message}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                                isCapturing = false
                            }
                        },
                        onCameraError = { err ->
                            Toast.makeText(
                                this@MainActivity,
                                "Camera error: ${err.message}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    )
                }
            }
        }
    }
}
