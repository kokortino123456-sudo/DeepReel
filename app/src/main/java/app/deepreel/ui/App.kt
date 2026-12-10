package app.deepreel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.deepreel.AppViewModel
import kotlinx.coroutines.flow.filterNotNull

@Composable
fun DeepReelApp(vm: AppViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        snapshotFlow { vm.notice }.filterNotNull().collect { msg ->
            vm.notice = null
            snackbar.showSnackbar(msg)
        }
    }

    Box(Modifier.fillMaxSize().background(Bg)) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                when (tab) {
                    0 -> FeedScreen(vm, onOpenSettings = { tab = 2 })
                    1 -> SavedScreen(vm)
                    else -> SettingsScreen(vm)
                }
            }
            BottomBar(tab, savedCount = vm.saved.size, onSelect = { tab = it })
        }
        SnackbarHost(
            snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 72.dp, start = 12.dp, end = 12.dp),
        ) { data ->
            Snackbar(data, containerColor = Surface3, contentColor = TextMain)
        }
    }
}

@Composable
private fun BottomBar(selected: Int, savedCount: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Bg)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .height(60.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TabItem("Reels", Icons.Rounded.PlayCircle, Icons.Rounded.PlayCircleOutline, selected == 0) { onSelect(0) }
            TabItem(
                if (savedCount > 0) "Saved · $savedCount" else "Saved",
                Icons.Rounded.Favorite, Icons.Rounded.FavoriteBorder, selected == 1,
            ) { onSelect(1) }
            TabItem("Settings", Icons.Rounded.Tune, Icons.Rounded.Tune, selected == 2) { onSelect(2) }
        }
    }
}

@Composable
private fun TabItem(label: String, on: ImageVector, off: ImageVector, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(if (selected) on else off, contentDescription = null, tint = if (selected) TextMain else TextMuted, modifier = Modifier.size(24.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (selected) TextMain else TextMuted)
    }
}
