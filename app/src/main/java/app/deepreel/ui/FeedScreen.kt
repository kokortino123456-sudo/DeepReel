package app.deepreel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.deepreel.AppViewModel
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun FeedScreen(vm: AppViewModel, onOpenSettings: () -> Unit) {
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.pauseVoice() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.resumeVoice() }
    DisposableEffect(Unit) { onDispose { vm.pauseVoice() } }

    Box(Modifier.fillMaxSize().background(Bg)) {
        if (vm.feed.isEmpty()) {
            if (vm.loading) {
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Accent, strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.height(16.dp))
                    Text("Finding something interesting…", color = TextDim, style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                EmptyFeed(onRetry = vm::rebuildFeed, onOpenSettings = onOpenSettings, modifier = Modifier.align(Alignment.Center))
            }
        } else {
            key(vm.feedGeneration) {
                val pager = rememberPagerState(initialPage = vm.currentIndex.coerceIn(0, vm.feed.lastIndex)) { vm.feed.size }

                LaunchedEffect(pager) {
                    snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { vm.onReelShown(it) }
                }
                // "Go to the next reel when it finishes reading"
                val startRequest = remember { vm.advanceRequest }
                LaunchedEffect(vm.advanceRequest) {
                    if (vm.advanceRequest != startRequest && pager.currentPage < vm.feed.lastIndex) {
                        pager.animateScrollToPage(pager.currentPage + 1)
                    }
                }

                VerticalPager(
                    state = pager,
                    beyondViewportPageCount = 1,
                    key = { i -> vm.feed.getOrNull(i)?.id ?: "gap-$i" },
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val fact = vm.feed.getOrNull(page) ?: return@VerticalPager
                    ReelCard(
                        fact = fact,
                        saved = vm.isSaved(fact.id),
                        voiceOn = vm.voiceOn,
                        speaking = vm.narrator.speakingId == fact.id,
                        progress = if (vm.narrator.speakingId == fact.id) vm.narrator.progress else 0f,
                        speechRate = vm.settings.speechRate,
                        actions = vm.reelActions,
                    )
                }
            }
        }

        // Top bar over the reels
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "DeepReel",
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
                color = Color.White,
            )
            if (vm.offline && vm.feed.isNotEmpty()) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.CloudOff, null, tint = TextDim, modifier = Modifier.size(14.dp))
                    Text("Offline: built-in facts", style = MaterialTheme.typography.labelMedium, color = TextDim)
                }
            }
        }
    }
}

@Composable
private fun EmptyFeed(onRetry: () -> Unit, onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Rounded.CloudOff, null, tint = TextMuted, modifier = Modifier.size(40.dp))
        Text("Nothing to show", style = MaterialTheme.typography.titleLarge, color = TextMain)
        Text(
            "Every fact source is switched off, or none could be reached. Turn on the built-in library to keep going offline.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextDim,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Button(onClick = onRetry) { Text("Try again") }
        TextButton(onClick = onOpenSettings) { Text("Open settings", color = Accent) }
    }
}
