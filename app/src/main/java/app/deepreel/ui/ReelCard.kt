package app.deepreel.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deepreel.data.Fact
import app.deepreel.data.Origin
import app.deepreel.data.Topics
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val textShadow = Shadow(color = Color.Black.copy(alpha = 0.55f), offset = Offset(0f, 1f), blurRadius = 8f)

/** Backing for transparent diagrams (Wikipedia maths pictures are black lines on nothing). */
internal val FrameLight = Color(0xFFF1F3F6)

/** Pictures at least this wide are framed instead of cropped to fill the whole screen. */
internal const val FRAME_FROM_ASPECT = 0.85f
internal const val FRAME_MIN_RATIO = 1.23f
internal const val FRAME_MAX_RATIO = 2.2f

/** Width and shape of a decoded picture, remembered so a reel doesn't change layout when it scrolls back in. */
internal class PhotoInfo(val aspect: Float, val hasAlpha: Boolean)

internal val photoInfoCache = LruCache<String, PhotoInfo>(96)

internal fun photoInfoOf(d: Drawable): PhotoInfo {
    val w = d.intrinsicWidth
    val h = d.intrinsicHeight
    val aspect = if (w > 0 && h > 0) w.toFloat() / h else 0.6f
    val alpha = (d as? BitmapDrawable)?.bitmap?.hasAlpha() ?: false
    return PhotoInfo(aspect, alpha)
}

/** True when the person turned animations off in the system settings. */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        try {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        } catch (e: Exception) {
            false
        }
    }
}

/** What the card's buttons do. Shared by the main feed and the saved-reel viewer. */
class ReelActions(
    val onToggleSave: (Fact) -> Unit,
    val onDoubleTapSave: (Fact) -> Unit,
    val onVoice: (Fact) -> Unit,
)

/**
 * One full-screen reel: photo (or topic backdrop), the fact, and a Reels-style action rail.
 * Portrait photos fill the screen; wide ones and diagrams sit in a frame at the top so nothing is cropped away.
 */
@Composable
fun ReelCard(
    fact: Fact,
    saved: Boolean,
    voiceOn: Boolean,
    speaking: Boolean,
    progress: Float,
    speechRate: Float,
    actions: ReelActions,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val reduceMotion = rememberReduceMotion()
    val hearts = remember { mutableStateListOf<HeartBurst>() }
    var expanded by rememberSaveable(fact.id) { mutableStateOf(false) }
    val url = fact.imageUrl
    var photo by remember(fact.id) { mutableStateOf(url?.let { photoInfoCache.get(it) }) }

    // Slow "Ken Burns" zoom while the reel is being read aloud (not when animations are off).
    val zoom = remember(fact.id) { Animatable(1f) }
    LaunchedEffect(speaking, reduceMotion) {
        if (reduceMotion) {
            zoom.snapTo(1f)
        } else if (speaking) {
            val chars = fact.title.length + fact.text.length
            val ms = (chars * 70 / speechRate).roundToInt().coerceIn(6_000, 45_000)
            zoom.animateTo(1.14f, tween(ms, easing = LinearEasing))
        } else {
            zoom.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        }
    }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(Bg)
            .pointerInput(fact.id) {
                detectTapGestures(
                    onDoubleTap = { at ->
                        hearts.add(HeartBurst(System.nanoTime(), at))
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        actions.onDoubleTapSave(fact)
                    },
                )
            },
    ) {
        val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val frameTop = topInset + 56.dp
        val framed = photo?.let { it.aspect >= FRAME_FROM_ASPECT } == true
        val frameRatio = (photo?.aspect ?: 1.5f).coerceIn(FRAME_MIN_RATIO, FRAME_MAX_RATIO)
        val frameHeight = (maxWidth - 24.dp) / frameRatio
        // The text never grows under the top bar or the picture; if it's longer than that it scrolls.
        val textMax = (maxHeight - (if (framed) frameTop + frameHeight + 8.dp else frameTop)).coerceAtLeast(180.dp)

        // Backdrop: the topic's colours and icon, so a reel without a photo still looks intentional.
        TopicBackdrop(fact.topic, Modifier.fillMaxSize(), showIcon = !framed)

        if (url != null) {
            val request = remember(url) { ImageRequest.Builder(context).data(url).size(Size.ORIGINAL).crossfade(350).build() }
            if (framed && photo?.hasAlpha == false) {
                // Opaque wide photo: a dimmed copy fills the screen behind the frame.
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().alpha(0.30f),
                )
            }
            val frameShape = RoundedCornerShape(Radius.page)
            Box(
                if (framed) {
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = frameTop, start = 12.dp, end = 12.dp)
                        .fillMaxWidth()
                        .aspectRatio(frameRatio)
                        .clip(frameShape)
                        .border(1.dp, BorderTop, frameShape)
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
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { scaleX = zoom.value; scaleY = zoom.value },
                )
            }
        }

        // Scrims keep text readable on any photo.
        Box(
            Modifier
                .fillMaxWidth()
                .height(topInset + 96.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
        )
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.66f)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.35f to Color.Black.copy(alpha = 0.50f),
                        1f to Color.Black.copy(alpha = 0.92f),
                    )
                )
        )

        // Text block
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .animateContentSize(if (reduceMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow))
                .heightIn(max = textMax)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 92.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OriginChip(fact.origin)
                Text(
                    Topics.get(fact.topic).label.uppercase(),
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.2.sp, shadow = textShadow),
                    color = TextMain,
                )
            }
            fact.kicker?.let {
                Text(it, style = MaterialTheme.typography.labelLarge.copy(shadow = textShadow), color = Accent)
            }
            Text(
                fact.title,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 30.sp, lineHeight = 34.sp, shadow = textShadow, lineBreak = LineBreak.Heading,
                ),
                color = Color.White,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            val canExpand = fact.more != null
            val body = if (expanded && fact.more != null) fact.more else fact.text
            Text(
                body,
                style = MaterialTheme.typography.bodyLarge.copy(
                    // Short facts get bigger type; the long "Read more" text stays compact.
                    fontSize = if (body.length <= 120) 20.sp else 17.sp,
                    lineHeight = if (body.length <= 120) 28.sp else 25.sp,
                    shadow = textShadow,
                    lineBreak = LineBreak.Paragraph,
                ),
                color = TextMain,
                maxLines = if (expanded) Int.MAX_VALUE else 8,
                overflow = TextOverflow.Ellipsis,
                modifier = if (canExpand) Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { expanded = !expanded } else Modifier,
            )
            if (canExpand) {
                // A real button, not a tiny inline word: 44dp high, announced as expanded or collapsed.
                Row(
                    Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(Radius.inner))
                        .clickable(role = Role.Button) { expanded = !expanded }
                        .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        if (expanded) "Show less" else "Read more",
                        style = MaterialTheme.typography.labelLarge.copy(shadow = textShadow),
                        color = Accent,
                    )
                    Icon(
                        if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (fact.origin == Origin.AI) {
                Text(
                    "Written by AI. It can get things wrong, so check the source.",
                    style = MaterialTheme.typography.bodySmall.copy(shadow = textShadow),
                    color = AiAmber,
                )
            }
        }

        // Action rail
        Column(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val heartTint by animateColorAsState(if (saved) Heart else Color.White, label = "heart")
            val heartScale by animateFloatAsState(
                if (saved) 1.12f else 1f,
                if (reduceMotion) snap() else spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "heartScale",
            )
            RailButton(
                icon = if (saved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                label = if (saved) "Saved" else "Save",
                tint = heartTint,
                iconScale = heartScale,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    actions.onToggleSave(fact)
                },
            )
            RailButton(
                icon = if (voiceOn) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                label = if (voiceOn) "Voice on" else "Listen",
                tint = if (voiceOn) Accent else Color.White,
                onClick = { actions.onVoice(fact) },
            )
            RailButton(
                icon = Icons.Rounded.Share,
                label = "Share",
                onClick = { shareFact(context, fact) },
            )
            RailButton(
                icon = Icons.AutoMirrored.Rounded.OpenInNew,
                label = when (fact.origin) {
                    Origin.WIKIPEDIA -> "Source"
                    Origin.AI -> "Check"
                    Origin.LIBRARY -> "Look up"
                },
                onClick = { openUrl(context, fact.lookUpUrl()) },
            )
        }

        // Voice progress, like a Reels video bar
        AnimatedVisibility(
            visible = speaking,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            val p by animateFloatAsState(progress, tween(250), label = "progress")
            Box(Modifier.fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.18f))) {
                Box(Modifier.fillMaxWidth(p).height(3.dp).background(Accent))
            }
        }

        // Double-tap hearts
        hearts.forEach { h ->
            key(h.key) { HeartPop(h, onDone = { hearts.remove(h) }) }
        }
    }
}

/** Topic colours with soft rings and a big icon: what a reel looks like before (or without) a photo. */
@Composable
fun TopicBackdrop(topic: String, modifier: Modifier = Modifier, showIcon: Boolean = true) {
    val look = topicLook(topic)
    Box(
        modifier
            .background(Brush.verticalGradient(listOf(look.top, look.bottom)))
            .drawBehind {
                val centre = Offset(size.width / 2f, size.height * 0.30f)
                val step = size.width * 0.22f
                for (i in 1..4) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.045f - i * 0.008f),
                        radius = step * i,
                        center = centre,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }
            },
    ) {
        if (showIcon) {
            Icon(
                look.icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.12f),
                modifier = Modifier
                    .align(BiasAlignment(0f, -0.4f))
                    .fillMaxWidth(0.5f)
                    .aspectRatio(1f),
            )
        }
    }
}

@Composable
private fun OriginChip(origin: Origin) {
    val (fg, bg) = when (origin) {
        Origin.WIKIPEDIA, Origin.LIBRARY -> Color.White to Color.Black.copy(alpha = 0.42f)
        Origin.AI -> Color(0xFF241A00) to AiAmber
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, if (origin == Origin.AI) Color.Transparent else BorderTop, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (origin == Origin.AI) Icon(Icons.Rounded.AutoAwesome, null, tint = fg, modifier = Modifier.size(13.dp))
        Text(origin.label, style = MaterialTheme.typography.labelMedium, color = fg)
    }
}

/**
 * One round button with its label under it. The whole column is the button (one TalkBack stop,
 * announced by its visible label), 72dp wide and taller than 44dp, and it shrinks a little when pressed.
 */
@Composable
private fun RailButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = Color.White,
    iconScale: Float = 1f,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.92f else 1f, tween(110), label = "press")
    Column(
        Modifier
            .width(72.dp)
            .graphicsLayer { scaleX = press; scaleY = press }
            .clip(RoundedCornerShape(Radius.inner))
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = if (pressed) 0.55f else 0.36f))
                .border(1.dp, BorderTop, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            // The heart, the speaker and the like swap with a short crossfade instead of a hard cut.
            Crossfade(targetState = icon, animationSpec = tween(160), label = "railIcon") { shown ->
                Icon(
                    shown,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(26.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale },
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(shadow = textShadow),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

class HeartBurst(val key: Long, val at: Offset)

@Composable
private fun HeartPop(h: HeartBurst, onDone: () -> Unit) {
    val scale = remember(h.key) { Animatable(0.3f) }
    val alpha = remember(h.key) { Animatable(1f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(h.key) {
        scope.launch { scale.animateTo(1.15f, spring(dampingRatio = 0.45f, stiffness = 500f)) }
        kotlinx.coroutines.delay(450)
        alpha.animateTo(0f, tween(300))
        onDone()
    }
    val sizePx = with(LocalDensity.current) { 110.dp.toPx() }
    Icon(
        Icons.Rounded.Favorite,
        contentDescription = null,
        tint = Heart,
        modifier = Modifier
            .offset { IntOffset((h.at.x - sizePx / 2).roundToInt(), (h.at.y - sizePx / 2).roundToInt()) }
            .size(110.dp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
                rotationZ = -12f
            },
    )
}

fun shareFact(context: Context, fact: Fact) {
    val text = buildString {
        append(fact.title).append("\n\n").append(fact.text)
        fact.url?.let { append("\n\n").append(it) }
        append("\n\nShared from DeepReel")
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, null))
}

fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        // No browser installed; nothing sensible to do.
    }
}
