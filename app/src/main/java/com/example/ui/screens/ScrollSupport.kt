package com.example.ui.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.ui.Modifier
import androidx.compose.foundation.verticalScroll as foundationVerticalScroll

// Used by AgentWorkspaceScreen, which does not import the foundation version itself.
internal fun Modifier.verticalScroll(state: ScrollState): Modifier = foundationVerticalScroll(state)
