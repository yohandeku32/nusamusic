package com.yohandeku32.nusamusic.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.*
import java.util.Locale

private val MiniPlayerHeight = 64.dp
private val MiniNavigationHeight = 58.dp
private val MiniDockGap = 8.dp
private val MiniDockBottom = 10.dp
internal val ImmersiveMiniDockHeight = MiniPlayerHeight + MiniNavigationHeight + MiniDockGap + MiniDockBottom

private fun dockText(id: String, en: String) = if (Locale.getDefault().language == "id") id else en

@Composable
internal fun ImmersiveMiniPlayerDock(
    title: String,
    artist: String,
    artwork: @Composable (Modifier) -> Unit,
    hasSong: Boolean,
    isPlaying: Boolean,
    librarySelected: Boolean,
    lightMode: Boolean,
    enabled: Boolean,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onDiscover: () -> Unit,
    onLibrary: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ink = if (lightMode) Color(0xFF1B211F) else Color(0xFFF2F5F3)
    val plate = if (lightMode) Color(0xFFF1F5F2) else Color(0xFF202925)
    val rail = if (lightMode) Color(0xFFF9FBF9) else Color(0xFF151C19)
    val accent = if (lightMode) Color(0xFF22664F) else Color(0xFF9DE5C4)
    val outline = BorderStroke(1.dp, ink.copy(alpha = 0.12f))

    Column(
        modifier.widthIn(max = 560.dp).fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = MiniDockBottom),
        verticalArrangement = Arrangement.spacedBy(MiniDockGap)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().height(MiniPlayerHeight),
            shape = RoundedCornerShape(18.dp),
            color = plate,
            border = outline
        ) {
            Row(
                Modifier.padding(start = 9.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val expandLabel = dockText("Buka pemutar", "Expand player")
                Row(
                    Modifier.weight(1f).fillMaxHeight()
                        .clickable(enabled = enabled, role = Role.Button, onClick = onExpand)
                        .semantics { contentDescription = expandLabel },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(9.dp))
                            .background(ink.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (hasSong) artwork(Modifier.matchParentSize())
                        else Icon(Lucide.Music, null, Modifier.size(18.dp), tint = ink.copy(alpha = 0.64f))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, color = ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(artist, color = ink.copy(alpha = 0.7f), fontSize = 12.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(onClick = onPlayPause, enabled = enabled && hasSong) {
                    Icon(
                        if (isPlaying) NusaPlayerIcons.Pause else NusaPlayerIcons.Play,
                        if (isPlaying) dockText("Jeda", "Pause") else dockText("Putar", "Play"),
                        Modifier.size(25.dp), tint = ink.copy(alpha = if (enabled && hasSong) 1f else 0.38f)
                    )
                }
                IconButton(onClick = onNext, enabled = enabled && hasSong) {
                    Icon(NusaPlayerIcons.Next, dockText("Berikutnya", "Next"),
                        Modifier.size(25.dp), tint = ink.copy(alpha = if (enabled && hasSong) 1f else 0.38f))
                }
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth().height(MiniNavigationHeight),
            shape = RoundedCornerShape(20.dp),
            color = rail,
            border = outline
        ) {
            Row(
                Modifier.fillMaxSize().selectableGroup().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockDestination(dockText("Jelajahi", "Discover"), NusaNavigationIcons.Discover,
                    !librarySelected, enabled, ink, accent, onDiscover)
                DockDestination(dockText("Koleksi", "Library"), NusaNavigationIcons.Library,
                    librarySelected, enabled, ink, accent, onLibrary)
                DockDestination(dockText("Cari", "Search"), Lucide.Search,
                    false, enabled, ink, accent, onSearch)
                DockDestination(dockText("Pengaturan", "Settings"), Lucide.Settings,
                    false, enabled, ink, accent, onSettings)
            }
        }
    }
}

@Composable
private fun RowScope.DockDestination(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    ink: Color,
    accent: Color,
    onClick: () -> Unit
) {
    val tint = if (selected) accent else ink.copy(alpha = 0.76f)
    Column(
        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(15.dp))
            .selectable(selected = selected, enabled = enabled, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier.size(width = 42.dp, height = 25.dp)
                .background(if (selected) accent.copy(alpha = 0.12f) else Color.Transparent, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, Modifier.size(20.dp), tint = tint)
        }
        Text(label, color = tint, fontSize = 10.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
