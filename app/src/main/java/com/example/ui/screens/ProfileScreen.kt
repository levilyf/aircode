package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.ui.components.AirCodeMark
import com.example.ui.theme.LocalAirCodeColors

// Only shows what exists today: no account or billing backend, so none is invented.
@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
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
            .background(MaterialTheme.colorScheme.surface)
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
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = ext.textPrimary)
            }
            Text("Profile", style = MaterialTheme.typography.titleLarge, color = ext.textPrimary)
        }

        AirCodeMark(size = 56.dp)
        Text("Air Code", style = MaterialTheme.typography.titleMedium, color = ext.textPrimary)

        Surface(
            onClick = onOpenSettings,
            shape = RoundedCornerShape(16.dp),
            color = ext.subtleSurface,
            modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp)
        ) {
            Row(
                modifier = Modifier.heightIn(min = 56.dp).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Settings, null, tint = ext.textSecondary)
                Spacer(Modifier.width(12.dp))
                Text("Settings", color = ext.textPrimary)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp).heightIn(min = 56.dp).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.Info, null, tint = ext.textSecondary)
            Spacer(Modifier.width(12.dp))
            Text("Version", color = ext.textPrimary, modifier = Modifier.weight(1f))
            Text(version, color = ext.textSecondary)
        }
    }
}
