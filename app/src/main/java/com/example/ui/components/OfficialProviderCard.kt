package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.ViewKanban
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.marketplace.McpConnectionStatus
import com.example.marketplace.McpOAuthUiState
import com.example.marketplace.McpServerConfig
import com.example.marketplace.OfficialMcpProvider
import com.example.marketplace.OfficialMcpRegistry
import com.example.ui.theme.AirCodeCorners
import com.example.ui.theme.AirCodeType
import com.example.ui.theme.LocalAirCodeColors

@Composable
fun OfficialProviderCard(
    provider: OfficialMcpProvider,
    installedServer: McpServerConfig?,
    oauthState: McpOAuthUiState,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val isConnected = installedServer?.installed == true &&
        installedServer.enabled &&
        installedServer.lastStatus == McpConnectionStatus.CONNECTED
    val isOAuthBusy = oauthState is McpOAuthUiState.Discovering ||
        oauthState is McpOAuthUiState.AwaitingBrowser ||
        oauthState is McpOAuthUiState.Exchanging
    val connectReady = OfficialMcpRegistry.isConnectReady(provider)
    val authBadge = OfficialMcpRegistry.authMethodBadgeLabel(provider)
    val liveToolCount = installedServer?.discoveredTools?.size ?: 0
    val errorText = (oauthState as? McpOAuthUiState.Error)?.message
        ?: installedServer?.lastError?.takeIf { installedServer.installed }

    val statusText: String
    val statusColor: Color
    when {
        isConnected -> {
            statusText = "Connected · $liveToolCount ${if (liveToolCount == 1) "tool" else "tools"}"
            statusColor = ext.statusSuccess
        }
        oauthState is McpOAuthUiState.Discovering -> {
            statusText = "Discovering OAuth…"
            statusColor = ext.accentBlue
        }
        oauthState is McpOAuthUiState.AwaitingBrowser -> {
            statusText = "Waiting for browser sign-in…"
            statusColor = ext.accentBlue
        }
        oauthState is McpOAuthUiState.Exchanging -> {
            statusText = "Connecting…"
            statusColor = ext.accentBlue
        }
        installedServer?.needsReauth == true -> {
            statusText = "Needs sign-in"
            statusColor = ext.statusWarning
        }
        errorText != null -> {
            statusText = "Error"
            statusColor = ext.statusDanger
        }
        !connectReady -> {
            statusText = "Setup required"
            statusColor = ext.statusWarning
        }
        else -> {
            statusText = "Ready to connect"
            statusColor = ext.textSecondary
        }
    }

    val cardShape = RoundedCornerShape(AirCodeCorners.card)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(ext.raisedSurface)
            .border(1.dp, ext.hairlineBorder, cardShape)
            .testTag("official_provider_card_${provider.providerId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ext.accentBlueTint),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = rememberVectorPainter(providerIcon(provider.iconKey)),
                        contentDescription = "${provider.displayName} icon",
                        colorFilter = ColorFilter.tint(ext.accentBlue),
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AirText(
                            text = provider.displayName,
                            color = ext.textPrimary,
                            style = AirCodeType.body.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(ext.statusSuccess.copy(alpha = 0.14f))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Image(
                                painter = rememberVectorPainter(Icons.Outlined.VerifiedUser),
                                contentDescription = "Verified Official",
                                colorFilter = ColorFilter.tint(ext.statusSuccess),
                                modifier = Modifier.size(12.dp)
                            )
                            AirText(
                                text = "Verified",
                                color = ext.statusSuccess,
                                style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium)
                            )
                        }
                    }

                    AirText(
                        text = provider.description,
                        color = ext.textSecondary,
                        style = AirCodeType.secondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AirText(
                    text = provider.officialEndpoint,
                    color = ext.textSecondary,
                    style = AirCodeType.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(ext.subtleSurface)
                            .border(1.dp, ext.hairlineBorder, RoundedCornerShape(999.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        AirText(
                            text = authBadge,
                            color = ext.textSecondary,
                            style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isConnected) {
                            Image(
                                painter = rememberVectorPainter(Icons.Outlined.CheckCircle),
                                contentDescription = "Connected",
                                colorFilter = ColorFilter.tint(ext.statusSuccess),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        AirText(
                            text = statusText,
                            color = statusColor,
                            style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (!connectReady && !isConnected) {
                AirText(
                    text = provider.setupNotes,
                    color = ext.statusWarning,
                    style = AirCodeType.secondary
                )
            } else if (errorText != null && !isConnected && !isOAuthBusy) {
                AirText(
                    text = errorText,
                    color = ext.statusDanger,
                    style = AirCodeType.secondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isOAuthBusy) {
                    AirLoadingIndicator(
                        color = ext.accentBlue,
                        size = 18.dp,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                if (isConnected || installedServer?.hasOAuthTokens == true) {
                    AirButton(
                        label = "Disconnect",
                        onClick = onDisconnect,
                        style = AirButtonStyle.QUIET,
                        modifier = Modifier.testTag("official_disconnect_${provider.providerId}")
                    )
                } else {
                    AirButton(
                        label = if (connectReady) "Connect" else "Setup Required",
                        onClick = onConnect,
                        enabled = connectReady && !isOAuthBusy,
                        style = if (connectReady) AirButtonStyle.PRIMARY else AirButtonStyle.QUIET,
                        modifier = Modifier.testTag("official_connect_${provider.providerId}")
                    )
                }
            }
        }
    }
}

private fun providerIcon(iconKey: String): ImageVector = when (iconKey) {
    "github" -> Icons.Outlined.Code
    "notion" -> Icons.Outlined.Description
    "linear" -> Icons.Outlined.ViewKanban
    "sentry" -> Icons.Outlined.BugReport
    "slack" -> Icons.Outlined.Forum
    "google_drive" -> Icons.Outlined.CloudQueue
    else -> Icons.Outlined.VerifiedUser
}
