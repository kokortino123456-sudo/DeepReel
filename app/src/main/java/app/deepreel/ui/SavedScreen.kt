package app.deepreel.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.deepreel.AppViewModel
import app.deepreel.data.Fact
import app.deepreel.data.Origin
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun SavedScreen(vm: AppViewModel) {
    // Which saved reel is open full-screen; the list is frozen while you browse, so un-saving doesn't jump.
    var openAt by remember { mutableStateOf<Int?>(null) }
    var frozen by remember { mutableStateOf<List<Fact>>(emptyList()) }

    val open = openAt
    if (open != null && frozen.isNotEmpty()) {
        SavedViewer(vm, frozen, open, onClose = { openAt = null })
        return
    }

    Column(Modifier.fillMaxSize().background(Bg)) {
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Saved", style = MaterialTheme.typography.headlineMedium, color = TextMain)
            if (vm.saved.isNotEmpty()) {
                Text(
                    "${vm.saved.size}",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextMuted,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }
        }
        if (vm.saved.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.FavoriteBorder, null, tint = TextMuted, modifier = Modifier.size(44.dp))
                Text(
                    "Nothing saved yet",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextMain,
                    modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                )
                Text(
                    "Double-tap a reel, or tap its heart, to keep it here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextDim,
                    textAlign = TextAlign.Center,
                )
            }
            return@Column
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(vm.saved, key = { it.id }) { fact ->
                SavedTile(fact) {
                    frozen = vm.saved.toList()
                    openAt = frozen.indexOfFirst { it.id == fact.id }.coerceAtLeast(0)
                }
            }
            item(span = { GridItemSpan(2) }) {
                Text(
                    "Saved reels stay on this phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun SavedTile(fact: Fact, onClick: () -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(Radius.page)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(0.68f)
            .clip(shape)
            .border(1.dp, BorderFlat, shape)
            .clickable(onClick = onClick),
    ) {
        val url = fact.imageUrl
        var photo by remember(fact.id) { mutableStateOf(url?.let { photoInfoCache.get(it) }) }
        // Wide photos and diagrams sit whole in the upper part of the tile instead of being cropped to a sliver.
        val framed = photo?.let { it.aspect >= FRAME_FROM_ASPECT } == true
        TopicBackdrop(fact.topic, Modifier.fillMaxSize(), showIcon = !framed)
        if (url != null) {
            val request = remember(url) { ImageRequest.Builder(context).data(url).size(Size.ORIGINAL).crossfade(250).build() }
            if (framed && photo?.hasAlpha == false) {
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().alpha(0.30f),
                )
            }
            val inner = RoundedCornerShape(Radius.tiny)
            Box(
                if (framed) {
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(8.dp)
                        .fillMaxWidth()
                        .aspectRatio((photo?.aspect ?: 1.5f).coerceIn(FRAME_MIN_RATIO, FRAME_MAX_RATIO))
                        .clip(inner)
                        .background(if (photo?.hasAlpha == true) FrameLight else Color.Black.copy(alpha = 0.25f))
                } else {
                    Modifier.fillMaxSize()
                },
            ) {
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = if (framed) ContentScale.Fit else ContentScale.Crop,
                    onSuccess = { state ->
                        val info = photoInfoOf(state.result.drawable)
                        photoInfoCache.put(url, info)
                        photo = info
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f)))
        )
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            if (fact.origin == Origin.AI) {
                Text("AI-written", style = MaterialTheme.typography.labelSmall, color = AiAmber)
            }
            Text(
                fact.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SavedViewer(vm: AppViewModel, list: List<Fact>, start: Int, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    // Leaving the viewer (back button, or another tab) stops the voice.
    DisposableEffect(Unit) { onDispose { vm.pauseVoice() } }
    val pager = rememberPagerState(initialPage = start.coerceIn(0, list.lastIndex)) { list.size }
    val startRequest = remember { vm.advanceRequest }
    LaunchedEffect(vm.advanceRequest) {
        if (vm.advanceRequest != startRequest && pager.currentPage < list.lastIndex) {
            pager.animateScrollToPage(pager.currentPage + 1)
        }
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { i ->
            list.getOrNull(i)?.let { vm.onSavedShown(it) }
        }
    }
    Box(Modifier.fillMaxSize().background(Bg)) {
        VerticalPager(state = pager, beyondViewportPageCount = 1, key = { list[it].id }) { page ->
            val fact = list[page]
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
        Row(
            Modifier
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.35f)),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to saved", tint = Color.White)
            }
            Text(
                "Saved",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                modifier = Modifier.padding(start = 10.dp),
            )
            Icon(Icons.Rounded.Favorite, null, tint = Heart, modifier = Modifier.padding(start = 6.dp).size(16.dp))
        }
    }
}
