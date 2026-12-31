package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.ui.components.AirCodeMark
import com.example.ui.components.AirIconButton
import com.example.ui.components.airPressScale
import com.example.ui.theme.AirCodeType
import com.example.ui.theme.LocalAirCodeColors

// Only shows what exists today: no account or billing backend, so none is invented.
@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenArchived: () -> Unit,
    onOpenMarketplace: () -> Unit = {},
    marketplaceSummary: String = "",
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: "Unknown"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ext.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AirIconButton("Back", onBack) {
                Image(painter = rememberVectorPainter(Icons.AutoMirrored.Rounded.ArrowBack), contentDescription = null, colorFilter = ColorFilter.tint(ext.textPrimary))
            }
            BasicText("Profile", style = AirCodeType.title.copy(color = ext.textPrimary))
        }

        AirCodeMark(size = 56.dp)
        BasicText("Air Code", style = AirCodeType.title.copy(color = ext.textPrimary))

        ProfileRow("MCP & Skills", Icons.Outlined.Extension, onOpenMarketplace, trailing = marketplaceSummary, testTag = "profile_marketplace_row")
        ProfileRow("Settings", Icons.Outlined.Settings, onOpenSettings)
        ProfileRow("Archived conversations", Icons.Outlined.Archive, onOpenArchived)

        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp).heightIn(min = 56.dp).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(painter = rememberVectorPainter(Icons.Outlined.Info), contentDescription = null, colorFilter = ColorFilter.tint(ext.textSecondary))
            Spacer(Modifier.width(12.dp))
            BasicText("Version", style = AirCodeType.body.copy(color = ext.textPrimary), modifier = Modifier.weight(1f))
            BasicText(version, style = AirCodeType.secondary.copy(color = ext.textSecondary))
        }
    }
}


@Composable
private fun ProfileRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    trailing: String = "",
    testTag: String? = null
) {
    val colors = LocalAirCodeColors.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp)
            .airPressScale(interaction)
            .heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp))
            .background(colors.raisedSurface)
            .clickable(interactionSource = interaction, indication = androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(painter = rememberVectorPainter(icon), contentDescription = null, colorFilter = ColorFilter.tint(colors.textSecondary))
        Spacer(Modifier.width(12.dp))
        BasicText(label, style = AirCodeType.rowTitle.copy(color = colors.textPrimary), modifier = Modifier.weight(1f))
        if (trailing.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            BasicText(trailing, style = AirCodeType.secondary.copy(color = colors.textSecondary))
        }
    }
}
