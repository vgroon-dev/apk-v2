package com.retrivedmods.wclient.router.main

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.retrivedmods.wclient.ui.theme.WColors
import com.retrivedmods.wclient.viewmodel.MainScreenViewModel

@Immutable
enum class MainScreenPages(
    val title: String,
    val icon: ImageVector,
    val content: @Composable () -> Unit
) {
    HomePage("Home", Icons.Rounded.Home, { HomePageContent() }),
    AccountPage("Account", Icons.Rounded.AccountCircle, { AccountPageContent() }),
    ServerPage("Servers", Icons.Rounded.Storage, { ServerPageContent() }),
    SettingsPage("Settings", Icons.Rounded.Settings, { SettingsPageContent() }),
    AboutPage("About", Icons.Rounded.Info, { AboutPageContent() })
}

@Composable
fun MainScreen() {
    val vm: MainScreenViewModel = viewModel()
    val selectedPage by vm.selectedPage.collectAsStateWithLifecycle()
    val pages = remember { MainScreenPages.entries.toList() }

    Scaffold(
        bottomBar = {
            // Hızlı ve modern alt menü
            NavigationBar(
                containerColor = WColors.Surface,
                tonalElevation = 0.dp,
                modifier = Modifier.height(64.dp)
            ) {
                pages.forEach { page ->
                    val isSelected = page == selectedPage
                    NavigationBarItem(
                        selected = isSelected,
                        onClick = { vm.selectPage(page) },
                        icon = {
                            Icon(
                                imageVector = page.icon,
                                contentDescription = page.title,
                                tint = if (isSelected) WColors.Primary else WColors.OnSurfaceVariant
                            )
                        },
                        label = {
                            Text(
                                text = page.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) WColors.Primary else WColors.OnSurfaceVariant
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = WColors.Primary.copy(alpha = 0.15f)
                        )
                    )
                }
            }
        },
        containerColor = WColors.Background
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Animasyonsuz, anında geçiş (hız için)
            AnimatedContent(
                targetState = selectedPage,
                transitionSpec = {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0)) // Sıfır animasyon!
                },
                label = "page_transition"
            ) { page ->
                page.content()
            }
        }
    }
}