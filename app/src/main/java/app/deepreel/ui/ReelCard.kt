package app.deepreel.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deepreel.data.Fact
import app.deepreel.data.Origin
import app.deepreel.data.Topics
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val textShadow = Shadow(color = Color.Black.copy(alpha = 0.55f), offset = Offset(0f, 1f), blurRadius = 8f)

/** What the card's buttons do. Shared by the main feed and the saved-reel viewer. */
class ReelActions(
    val onToggleSave: (Fact) -> Unit,
    val onDoubleTapSave: (Fact) -> Unit,
    val onVoice: (Fact) -> Unit,
)

/** One full-screen reel: photo (or topic backdrop), the fact, and a Reels-style action rail. */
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
    val hearts = remember { mutableStateListOf<HeartBurst>() }
    var expanded by rememberSaveable(fact.id) { mutableStateOf(false) }

    // Slow "Ken Burns" zoom while the reel is being read aloud.
    val zoom = remember(fact.id) { Animatable(1f) }
    LaunchedEffect(speaking) {
        if (speaking) {
            val chars = fact.title.length + fact.text.length
            val ms = (chars * 70 / speechRate).roundToInt().coerceIn(6_000, 45_000)
            zoom.animateTo(1.14f, tween(ms, easing = LinearEasing))
        } else {
            zoom.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        }
    }

    Box(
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
        // Backdrop: the topic's colours and icon, so a reel without a photo still looks intentional.
        TopicBackdrop(fact.topic, Modifier.fillMaxSize().graphicsLayer { scaleX = zoom.value; scaleY = zoom.value })
        if (fact.imageUrl != null) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(fact.imageUrl).crossfade(350).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = zoom.value; scaleY = zoom.value },
            )
        }

        // Scrims keep text readable on any photo.
        Box(
            Modifier
                .fillMaxWidth()
                .height(160.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
        )
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.66f)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.35f to Color.Black.copy(alpha = 0.45f),
                        1f to Color.Black.copy(alpha = 0.90f),
                    )
                )
        )

        // Text block
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, end = 84.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OriginChip(fact.origin)
                Text(
                    Topics.get(fact.topic).label.uppercase(),
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.2.sp, shadow = textShadow),
                    color = TextDim,
                )
            }
            fact.kicker?.let {
                Text(it, style = MaterialTheme.typography.labelLarge.copy(shadow = textShadow), color = Accent)
            }
            Text(
                fact.title,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 30.sp, lineHeight = 34.sp, shadow = textShadow,
                ),
                color = Color.White,
            )
            val body = if (expanded && fact.more != null) fact.more else fact.text
            Text(
                buildAnnotatedString {
                    append(body)
                    if (fact.more != null) {
                        withStyle(SpanStyle(color = Accent, fontWeight = FontWeight.SemiBold)) {
                            append(if (expanded) "  less" else "  more")
                        }
                    }
                },
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 25.sp, shadow = textShadow),
                color = TextMain,
                maxLines = if (expanded) 18 else 9,
                overflow = TextOverflow.Ellipsis,
                modifier = if (fact.more != null) Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { expanded = !expanded } else Modifier,
            )
            if (fact.origin == Origin.AI) {
                Text(
                    "Written by AI. It can get things wrong, so check the source.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AiAmber.copy(alpha = 0.85f),
                )
            }
        }

        // Action rail
        Column(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val heartTint by animateColorAsState(if (saved) Heart else Color.White, label = "heart")
            val heartScale by animateFloatAsState(
                if (saved) 1.12f else 1f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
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

@Composable
fun TopicBackdrop(topic: String, modifier: Modifier = Modifier) {
    val look = topicLook(topic)
    Box(modifier.background(Brush.verticalGradient(listOf(look.top, look.bottom)))) {
        Icon(
            look.icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.07f),
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-90).dp)
                .size(260.dp),
        )
    }
}

@Composable
private fun OriginChip(origin: Origin) {
    val (fg, bg) = when (origin) {
        Origin.WIKIPEDIA -> Color.White to Color.White.copy(alpha = 0.14f)
        Origin.LIBRARY -> Color.White to Color.White.copy(alpha = 0.14f)
        Origin.AI -> Color(0xFF241A00) to AiAmber
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (origin == Origin.AI) Icon(Icons.Rounded.AutoAwesome, null, tint = fg, modifier = Modifier.size(13.dp))
        Text(origin.label, style = MaterialTheme.typography.labelMedium, color = fg)
    }
}

@Composable
private fun RailButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = Color.White,
    iconScale: Float = 1f,
) {
    Column(
        Modifier
            .width(64.dp)
            .clip(RoundedCornerShape(Radius.inner))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.28f))
                .border(1.dp, BorderTop, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(26.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale },
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(shadow = textShadow),
            color = Color.White,
            maxLines = 1,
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
