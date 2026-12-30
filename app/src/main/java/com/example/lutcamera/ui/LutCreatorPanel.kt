package com.example.lutcamera.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lutcamera.data.LutParams
import kotlin.math.roundToInt

@Composable
fun LutCreatorPanel(
    params: LutParams,
    onParamsChange: (LutParams) -> Unit,
    onSave: (name: String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSaveDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(Color.Black.copy(alpha = 0.78f))
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close LUT creator",
                        tint = Color.White
                    )
                }
                Text(
                    text = "Create LUT",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { onParamsChange(LutParams()) },
                    enabled = !params.isIdentity
                ) {
                    Text("Reset")
                }
                TextButton(
                    onClick = { showSaveDialog = true },
                    enabled = !params.isIdentity
                ) {
                    Text(
                        text = "Save",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Compact scrollable slider list so live preview stays visible above
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 260.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 6.dp)
        ) {
            GradingSlider(
                label = "Exposure",
                value = params.exposure,
                valueRange = -1f..1f,
                onValueChange = { onParamsChange(params.copy(exposure = it)) }
            )
            GradingSlider(
                label = "Contrast",
                value = params.contrast,
                valueRange = -1f..1f,
                onValueChange = { onParamsChange(params.copy(contrast = it)) }
            )
            GradingSlider(
                label = "Highlights",
                value = params.highlights,
                valueRange = -1f..1f,
                onValueChange = { onParamsChange(params.copy(highlights = it)) }
            )
            GradingSlider(
                label = "Fade",
                value = params.fade,
                valueRange = 0f..1f,
                onValueChange = { onParamsChange(params.copy(fade = it)) }
            )
            GradingSlider(
                label = "Saturation",
                value = params.saturation,
                valueRange = -1f..1f,
                onValueChange = { onParamsChange(params.copy(saturation = it)) }
            )
            GradingSlider(
                label = "Temperature",
                value = params.temperature,
                valueRange = -1f..1f,
                onValueChange = { onParamsChange(params.copy(temperature = it)) }
            )
            GradingSlider(
                label = "Tint",
                value = params.tint,
                valueRange = -1f..1f,
                onValueChange = { onParamsChange(params.copy(tint = it)) }
            )
            GradingSlider(
                label = "Split Tone",
                value = params.splitTone,
                valueRange = -1f..1f,
                onValueChange = { onParamsChange(params.copy(splitTone = it)) }
            )
        }
    }

    if (showSaveDialog) {
        SaveLutDialog(
            onDismiss = { showSaveDialog = false },
            onConfirm = { name ->
                showSaveDialog = false
                onSave(name)
            }
        )
    }
}

@Composable
private fun GradingSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    val pct = (value * 100f).roundToInt()
    val valueText = if (valueRange.start < 0f && pct > 0) "+$pct" else "$pct"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 12.sp,
            modifier = Modifier.width(84.dp)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
            )
        )
        Text(
            text = valueText,
            color = Color.White.copy(alpha = 0.75f),
            fontSize = 11.sp,
            modifier = Modifier.width(34.dp)
        )
    }
}

@Composable
private fun SaveLutDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String) -> Unit
) {
    var name by remember { mutableStateOf("Custom LUT") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Custom LUT") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Preset name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim().ifEmpty { "Custom LUT" }) }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
