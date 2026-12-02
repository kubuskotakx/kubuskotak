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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import com.example.model.LutProfile
import com.example.model.LutSourceType
import com.example.ui.theme.AlertRed
import com.example.ui.theme.AlphaOrange
import com.example.ui.theme.CameraBorder
import com.example.ui.theme.CameraChassis
import com.example.ui.theme.CameraSurface
import com.example.ui.theme.CameraSurfaceElevated
import com.example.ui.theme.HudSilver
import com.example.ui.theme.HudWhite
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalCyan

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LutVaultSheet(
    profiles: List<LutProfile>,
    selectedProfileId: String,
    onSelectProfile: (LutProfile) -> Unit,
    onImportFileClick: () -> Unit,
    onDeleteImported: (LutProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val importedProfiles = profiles.filter { it.filePath != null }
    val builtinProfiles = profiles.filter { it.filePath == null }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CameraChassis,
        contentColor = HudWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LUT & Lightroom Vault",
                        style = MaterialTheme.typography.headlineSmall,
                        color = HudWhite
                    )
                    Text(
                        text = "Supports .cube (1D/3D), .3dl, and Adobe Lightroom .xmp profiles",
                        style = MaterialTheme.typography.bodySmall,
                        color = HudSilver
                    )
                }
                SonyLutCubeIcon(tint = AlphaOrange, size = 26.dp)
            }

            Button(
                onClick = onImportFileClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("vault_import_file_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AlphaOrange,
                    contentColor = ObsidianBlack
                )
            ) {
                Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Import .CUBE / .3DL / Lightroom .XMP", fontWeight = FontWeight.Bold)
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (importedProfiles.isNotEmpty()) {
                    item {
                        Text(
                            text = "IMPORTED USER LUTS & PRESETS (${importedProfiles.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = OpticalCyan,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(importedProfiles, key = { it.id }) { profile ->
                        LutVaultRow(
                            profile = profile,
                            isSelected = profile.id == selectedProfileId,
                            canDelete = true,
                            onSelect = {
                                onSelectProfile(profile)
                                onDismiss()
                            },
                            onDelete = { onDeleteImported(profile) }
                        )
                    }
                }

                item {
                    Text(
                        text = "SONY CREATIVE LOOKS & CINEMA PROFILES",
                        style = MaterialTheme.typography.labelSmall,
                        color = HudSilver,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(builtinProfiles, key = { it.id }) { profile ->
                    LutVaultRow(
                        profile = profile,
                        isSelected = profile.id == selectedProfileId,
                        canDelete = false,
                        onSelect = {
                            onSelectProfile(profile)
                            onDismiss()
                        },
                        onDelete = {}
                    )
                }
            }
        }
    }
}

@Composable
private fun LutVaultRow(
    profile: LutProfile,
    isSelected: Boolean,
    canDelete: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = Color(profile.accentHex)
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
            .clickable(onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.18f))
                .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = profile.code,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = profile.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isSelected) AlphaOrange else HudWhite
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(CameraSurfaceElevated)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = profile.sourceType.badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (profile.sourceType == LutSourceType.IMPORTED_XMP) OpticalCyan else HudSilver
                    )
                }
            }
            Text(
                text = profile.description,
                style = MaterialTheme.typography.bodySmall,
                color = HudSilver
            )
        }

        if (canDelete) {
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete imported LUT",
                    tint = AlertRed.copy(alpha = 0.85f)
                )
            }
        }
    }
}
