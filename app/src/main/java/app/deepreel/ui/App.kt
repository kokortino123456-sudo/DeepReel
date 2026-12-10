package app.deepreel.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.deepreel.AppViewModel
import kotlinx.coroutines.flow.filterNotNull

private const val TAB_REELS = 0
private const val TAB_SAVED = 1
private const val TAB_SETTINGS = 2

@Composable
fun DeepReelRoot(vm: AppViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(TAB_REELS) }
    val snackbar = remember { SnackbarHostState() }
    val tabState = rememberSaveableStateHolder()

    // Back goes to the reels first, and only then leaves the app.
    BackHandler(enabled = tab != TAB_REELS) { tab = TAB_REELS }

    LaunchedEffect(Unit) {
        snapshotFlow { vm.notice }.filterNotNull().collect { n ->
            vm.notice = null
            val result = snackbar.showSnackbar(
                message = n.text,
                actionLabel = if (n.openSettings) "Settings" else null,
                duration = if (n.openSettings) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) tab = TAB_SETTINGS
        }
    }

    Column(Modifier.fillMaxSize().background(Bg)) {
        Box(Modifier.weight(1f)) {
            // Each tab keeps its scroll position while you visit the others.
            tabState.SaveableStateProvider(tab) {
                when (tab) {
                    TAB_REELS -> FeedScreen(vm, onOpenSettings = { tab = TAB_SETTINGS })
                    TAB_SAVED -> SavedScreen(vm)
                    else -> SettingsScreen(vm)
                }
            }
            SnackbarHost(
                snackbar,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) { data ->
                Snackbar(
                    data,
                    containerColor = Surface3,
                    contentColor = TextMain,
                    actionColor = Accent,
                    shape = RoundedCornerShape(Radius.page),
                )
            }
        }
        BottomBar(tab, savedCount = vm.saved.size, onSelect = { tab = it })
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
                .height(64.dp)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TabItem(
                "Reels", Icons.Rounded.PlayCircle, Icons.Rounded.PlayCircleOutline,
                selected == TAB_REELS, 0, Modifier.weight(1f),
            ) { onSelect(TAB_REELS) }
            TabItem(
                "Saved", Icons.Rounded.Favorite, Icons.Rounded.FavoriteBorder,
                selected == TAB_SAVED, savedCount, Modifier.weight(1f),
            ) { onSelect(TAB_SAVED) }
            TabItem(
                "Settings", Icons.Rounded.Tune, Icons.Rounded.Tune,
                selected == TAB_SETTINGS, 0, Modifier.weight(1f),
            ) { onSelect(TAB_SETTINGS) }
        }
    }
}

@Composable
private fun TabItem(
    label: String,
    on: ImageVector,
    off: ImageVector,
    selected: Boolean,
    badge: Int,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val pill by animateColorAsState(if (selected) Surface3 else Color.Transparent, label = "tabPill")
    val tint by animateColorAsState(if (selected) TextMain else TextMuted, label = "tabTint")
    Column(
        modifier
            .height(64.dp)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .semantics { if (badge > 0) stateDescription = "$badge saved" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .width(60.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(pill),
            contentAlignment = Alignment.Center,
        ) {
            BadgedBox(
                badge = {
                    if (badge > 0) {
                        Badge(containerColor = Accent, contentColor = Ink) {
                            Text(if (badge > 99) "99+" else "$badge")
                        }
                    }
                },
            ) {
                Icon(if (selected) on else off, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}
