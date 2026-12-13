package org.csu.lightcompanion.app.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.csu.lightcompanion.app.data.ApiClient
import org.csu.lightcompanion.app.data.Store

private enum class Tab(val label: String, val glyph: String) {
    Today("今日", "今"),
    Suggestions("建议", "荐"),
    Timeline("时间线", "线"),
    Interests("兴趣", "趣"),
    Profile("我的", "我")
}

private enum class Overlay { Record, Plans }

@Composable
fun AppRoot(startWith: String? = null) {
    val context = LocalContext.current
    val store = remember { Store(context) }
    var token by remember { mutableStateOf(store.token) }
    var tab by remember { mutableStateOf(Tab.Today) }
    var overlay by remember { mutableStateOf<Overlay?>(null) }

    // 通知「去打卡」：登录后直接进记录页（1 步）
    LaunchedEffect(startWith, token) {
        if (startWith == "record" && !token.isNullOrBlank()) overlay = Overlay.Record
    }

    if (token.isNullOrBlank()) {
        LoginScreen(
            initialServer = store.baseUrl,
            onLogged = { newToken ->
                token = newToken
                store.token = newToken
                ApiClient.token = newToken
            }
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 10.dp
            ) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    Tab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item && overlay == null,
                            onClick = {
                                overlay = null
                                tab = item
                            },
                            icon = { Text(item.glyph, style = MaterialTheme.typography.titleMedium) },
                            label = { Text(item.label) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                Tab.Today -> TodayScreen(
                    onRecord = { overlay = Overlay.Record },
                    onPlans = { overlay = Overlay.Plans },
                    onLogout = {
                        store.token = null
                        ApiClient.token = null
                        token = null
                    }
                )
                Tab.Suggestions -> SuggestionsScreen()
                Tab.Timeline -> TimelineScreen()
                Tab.Interests -> InterestsScreen()
                Tab.Profile -> ProfileScreen(
                    onLogout = {
                        store.token = null
                        ApiClient.token = null
                        token = null
                    }
                )
            }
        }
    }

    when (overlay) {
        Overlay.Record -> Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.safeDrawingPadding()) {
                RecordScreen(onClose = { overlay = null })
            }
        }
        Overlay.Plans -> Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.safeDrawingPadding()) {
                PlansScreen(onClose = { overlay = null })
            }
        }
        null -> Unit
    }

    BackHandler(enabled = overlay != null) { overlay = null }
}
