package app.deepreel.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.deepreel.AppViewModel
import app.deepreel.Footer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun FeedScreen(vm: AppViewModel, onOpenSettings: () -> Unit) {
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.pauseVoice() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.resumeVoice() }
    DisposableEffect(Unit) { onDispose { vm.pauseVoice() } }
    // Settings that change the feed (topics, sources) take effect when you come back to the reels.
    LaunchedEffect(Unit) { vm.refreshIfStale() }

    Box(Modifier.fillMaxSize().background(Bg)) {
        if (vm.feed.isEmpty()) {
            if (vm.loading) {
                ReelSkeleton(Modifier.fillMaxSize())
            } else {
                EmptyFeed(onRetry = vm::retry, onOpenSettings = onOpenSettings, modifier = Modifier.align(Alignment.Center))
            }
        } else {
            key(vm.feedGeneration) {
                val pager = rememberPagerState(initialPage = vm.currentIndex.coerceIn(0, vm.feed.lastIndex)) {
                    vm.feed.size + if (vm.footer != Footer.None) 1 else 0
                }

                // Keyed on the reel's id as well as the page, so a loading page turning into a real reel counts as "shown".
                LaunchedEffect(pager) {
                    snapshotFlow { pager.settledPage.let { it to vm.feed.getOrNull(it)?.id } }
                        .distinctUntilChanged()
                        .collect { (page, id) -> if (id != null) vm.onReelShown(page) }
                }
                // "Go to the next reel when it finishes reading"
                val startRequest = remember { vm.advanceRequest }
                LaunchedEffect(vm.advanceRequest) {
                    if (vm.advanceRequest != startRequest && pager.currentPage < pager.pageCount - 1) {
                        pager.animateScrollToPage(pager.currentPage + 1)
                    }
                }

                VerticalPager(
                    state = pager,
                    beyondViewportPageCount = 1,
                    // The footer's key includes the feed size, so when a new reel arrives where the footer was,
                    // you land on that reel instead of the loading page following its key to the end.
                    key = { i -> vm.feed.getOrNull(i)?.id ?: "footer-${vm.feed.size}" },
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val fact = vm.feed.getOrNull(page)
                    if (fact != null) {
                        ReelCard(
                            fact = fact,
                            saved = vm.isSaved(fact.id),
                            voiceOn = vm.voiceOn,
                            speaking = vm.narrator.speakingId == fact.id,
                            progress = if (vm.narrator.speakingId == fact.id) vm.narrator.progress else 0f,
                            speechRate = vm.settings.speechRate,
                            actions = vm.reelActions,
                        )
                    } else if (vm.footer == Footer.End) {
                        EndOfFeed(onRetry = vm::retry, onOpenSettings = onOpenSettings)
                    } else {
                        ReelSkeleton(Modifier.fillMaxSize())
                    }
                }

                // Up in the top bar's free corner, so it never sits on the picture or the text.
                if (vm.showSwipeHint && !vm.offline) {
                    SwipeHint(
                        pager,
                        Modifier
                            .align(Alignment.TopEnd)
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(top = 10.dp, end = 16.dp),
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
                modifier = Modifier.semantics { heading() },
            )
            if (vm.offline && vm.feed.isNotEmpty()) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.CloudOff, null, tint = TextMain, modifier = Modifier.size(14.dp))
                    Text("Offline: built-in facts", style = MaterialTheme.typography.labelMedium, color = TextMain)
                }
            }
        }
    }
}

/** "Swipe up" on the very first reel, with a gentle bounce; gone as soon as you scroll. */
@Composable
private fun SwipeHint(pager: PagerState, modifier: Modifier = Modifier) {
    val reduceMotion = rememberReduceMotion()
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(1500)
        ready = true
    }
    val visible = ready && pager.currentPage == 0 && !pager.isScrollInProgress
    val bob by rememberInfiniteTransition(label = "hint").animateFloat(
        initialValue = 0f,
        targetValue = -8f,
        animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob",
    )
    AnimatedVisibility(visible = visible, enter = fadeIn(tween(300)), exit = fadeOut(tween(150)), modifier = modifier) {
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(start = 10.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                Icons.Rounded.KeyboardArrowUp,
                contentDescription = null,
                tint = Accent,
                modifier = Modifier.size(24.dp).graphicsLayer { translationY = if (reduceMotion) 0f else bob },
            )
            Text("Swipe up", style = MaterialTheme.typography.labelLarge, color = Color.White)
        }
    }
}

/** What a reel looks like while it loads: the same layout, as soft pulsing blocks. */
@Composable
fun ReelSkeleton(modifier: Modifier = Modifier) {
    val reduceMotion = rememberReduceMotion()
    val pulse by rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 0.07f,
        targetValue = 0.16f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    val block = Color.White.copy(alpha = if (reduceMotion) 0.11f else pulse)
    Box(
        modifier
            .background(Brush.verticalGradient(listOf(Surface2, Bg)))
            .semantics { contentDescription = "Loading the next reel" },
    ) {
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 92.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.width(120.dp).height(24.dp).clip(RoundedCornerShape(50)).background(block))
            Box(Modifier.fillMaxWidth(0.92f).height(30.dp).clip(RoundedCornerShape(Radius.tiny)).background(block))
            Box(Modifier.fillMaxWidth(0.6f).height(30.dp).clip(RoundedCornerShape(Radius.tiny)).background(block))
            Spacer(Modifier.height(2.dp))
            repeat(4) { i ->
                Box(
                    Modifier
                        .fillMaxWidth(if (i == 3) 0.5f else 1f)
                        .height(16.dp)
                        .clip(RoundedCornerShape(Radius.tiny))
                        .background(block),
                )
            }
        }
        Column(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 22.dp, bottom = 34.dp),
            verticalArrangement = Arrangement.spacedBy(30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            repeat(4) { Box(Modifier.size(48.dp).clip(CircleShape).background(block)) }
        }
    }
}

/** The pager's last page when there is nothing more to load right now. */
@Composable
private fun EndOfFeed(onRetry: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Surface2, Bg))).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.CheckCircle, null, tint = Accent, modifier = Modifier.size(44.dp))
        Spacer(Modifier.height(16.dp))
        Text("You're all caught up", style = MaterialTheme.typography.titleLarge, color = TextMain)
        Spacer(Modifier.height(8.dp))
        Text(
            "That's everything your sources have for now. Check your connection, or pick more topics in Settings.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextDim,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onRetry) { Text("Load more") }
        TextButton(onClick = onOpenSettings) { Text("Open settings", color = Accent) }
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
