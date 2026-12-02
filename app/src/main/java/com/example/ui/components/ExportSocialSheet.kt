package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gl.ExportOutcome
import com.example.model.ExportFormat
import com.example.model.SocialExportPreset
import com.example.ui.theme.AlphaOrange
import com.example.ui.theme.CameraBorder
import com.example.ui.theme.CameraChassis
import com.example.ui.theme.CameraSurface
import com.example.ui.theme.CameraSurfaceElevated
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.HudSilver
import com.example.ui.theme.HudWhite
import com.example.ui.theme.ObsidianBlack

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportSocialSheet(
    sourceWidth: Int,
    sourceHeight: Int,
    activeProfileName: String,
    isOriginalTone: Boolean,
    selectedPreset: SocialExportPreset,
    selectedFormat: ExportFormat,
    isExporting: Boolean,
    lastExportOutcome: ExportOutcome?,
    onSelectPreset: (SocialExportPreset) -> Unit,
    onSelectFormat: (ExportFormat) -> Unit,
    onExportSaveOnly: () -> Unit,
    onExportAndShare: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CameraChassis,
        contentColor = HudWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "High-Res Social Export",
                        style = MaterialTheme.typography.headlineSmall,
                        color = HudWhite
                    )
                    Text(
                        text = if (isOriginalTone) {
                            "Tone: Original Sensor (ORI) • ${sourceWidth}×${sourceHeight}"
                        } else {
                            "Tone: $activeProfileName • ${sourceWidth}×${sourceHeight}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isOriginalTone) HudSilver else AlphaOrange
                    )
                }
                SonyAlphaMark(size = 24.dp)
            }

            // Last Export Status Banner
            if (lastExportOutcome != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(FocusGreen.copy(alpha = 0.14f))
                        .border(1.dp, FocusGreen.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = FocusGreen
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Saved to Pictures/AlphaLens",
                            style = MaterialTheme.typography.titleSmall,
                            color = HudWhite
                        )
                        Text(
                            text = "${lastExportOutcome.width} × ${lastExportOutcome.height} px • ${lastExportOutcome.fileSizeKb} KB",
                            style = MaterialTheme.typography.labelSmall,
                            color = HudSilver
                        )
                    }
                }
            }

            // Social Resolution Presets
            Text(
                text = "RESOLUTION & ASPECT FOR SOCIAL MEDIA",
                style = MaterialTheme.typography.labelSmall,
                color = HudSilver
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SocialExportPreset.entries.forEach { preset ->
                    val isSelected = preset == selectedPreset
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) AlphaOrange.copy(alpha = 0.14f) else CameraSurface)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) AlphaOrange else CameraBorder,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectPreset(preset) }
                            .padding(horizontal = 14.dp, vertical = 11.dp)
                            .testTag("export_preset_${preset.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isSelected) AlphaOrange else HudWhite
                            )
                            Text(
                                text = if (preset == SocialExportPreset.ORIGINAL_MAX) {
                                    "Full ${sourceWidth} × ${sourceHeight} px native output"
                                } else {
                                    preset.platformHint
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = HudSilver
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSelected) AlphaOrange else CameraSurfaceElevated)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (preset.targetWidth != null) "${preset.targetWidth}w" else "MAX",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isSelected) ObsidianBlack else HudSilver
                            )
                        }
                    }
                }
            }

            // Format & Quality Selector
            Text(
                text = "ENCODING & QUALITY",
                style = MaterialTheme.typography.labelSmall,
                color = HudSilver
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExportFormat.entries.forEach { fmt ->
                    val isSelected = fmt == selectedFormat
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) AlphaOrange else CameraSurface)
                            .border(
                                1.dp,
                                if (isSelected) AlphaOrange else CameraBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelectFormat(fmt) }
                            .padding(vertical = 10.dp, horizontal = 6.dp)
                            .testTag("export_format_${fmt.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = fmt.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (isSelected) ObsidianBlack else HudWhite,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            // Primary Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onExportSaveOnly,
                    enabled = !isExporting,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("export_save_gallery_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HudWhite)
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = AlphaOrange
                        )
                    } else {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save High-Res")
                    }
                }

                Button(
                    onClick = onExportAndShare,
                    enabled = !isExporting,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("export_share_social_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AlphaOrange,
                        contentColor = ObsidianBlack
                    )
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share Social", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
