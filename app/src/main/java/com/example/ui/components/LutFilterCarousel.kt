package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LutProfile
import com.example.ui.theme.AlphaOrange
import com.example.ui.theme.CameraBorder
import com.example.ui.theme.CameraSurface
import com.example.ui.theme.CameraSurfaceElevated
import com.example.ui.theme.HudSilver
import com.example.ui.theme.HudWhite
import com.example.ui.theme.ObsidianBlack

/**
 * Instagram-style horizontal real-time LUT & Sony Creative Look filter carousel.
 */
@Composable
fun LutFilterCarousel(
    profiles: List<LutProfile>,
    selectedProfileId: String,
    isOriginalBypass: Boolean,
    previewThumbnails: Map<String, Bitmap>,
    onSelectProfile: (LutProfile) -> Unit,
    onOpenImportVault: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    LaunchedEffect(selectedProfileId) {
        val idx = profiles.indexOfFirst { it.id == selectedProfileId }
        if (idx >= 0) {
            listState.animateScrollToItem((idx - 1).coerceAtLeast(0))
        }
    }

    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Quick "+ LUT/XMP" button right in the IG reel
        item(key = "import_lut_chip") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(60.dp)
                    .clickable(onClick = onOpenImportVault)
                    .testTag("import_lut_carousel_button")
                    .semantics { contentDescription = "Import LUT or Lightroom XMP preset" }
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(CameraSurfaceElevated)
                        .border(1.5.dp, AlphaOrange.copy(alpha = 0.7f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = AlphaOrange,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = "Import",
                    style = MaterialTheme.typography.labelSmall,
                    color = AlphaOrange,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        itemsIndexed(
            items = profiles,
            key = { _, item -> item.id }
        ) { _, profile ->
            val isSelected = if (isOriginalBypass) {
                profile.isOriginalBypass
            } else {
                profile.id == selectedProfileId
            }
            val accent = Color(profile.accentHex)
            val thumb = previewThumbnails[profile.id]

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(64.dp)
                    .clickable { onSelectProfile(profile) }
                    .testTag("lut_item_${profile.code.lowercase()}")
                    .semantics(mergeDescendants = true) {
                        contentDescription = "Apply ${profile.name} filter"
                    }
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) AlphaOrange else CameraBorder,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .padding(2.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CameraSurface),
                    contentAlignment = Alignment.Center
                ) {
                    if (thumb != null && !thumb.isRecycled) {
                        Image(
                            bitmap = thumb.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            accent.copy(alpha = 0.45f),
                                            ObsidianBlack,
                                            accent.copy(alpha = 0.20f)
                                        )
                                    )
                                )
                        )
                    }

                    // Bottom-left Sony Creative Look / LUT code badge
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.56f))
                            .padding(vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = profile.code,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (isSelected) AlphaOrange else HudWhite
                        )
                    }
                }

                Spacer(Modifier.height(5.dp))
                Text(
                    text = profile.name,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (isSelected) HudWhite else HudSilver,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
