package com.cookora.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.cookora.R
import com.cookora.domain.model.Recipe
import com.cookora.ui.label
import com.cookora.ui.theme.Brand
import com.cookora.ui.theme.LocalDarkTheme
import com.cookora.ui.theme.LocalMotion

// ---- shared element transition --------------------------------------------------------------------------------------

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalAnimatedScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** The dish flies from its card to the recipe page. */
@OptIn(ExperimentalSharedTransitionApi::class)
fun Modifier.sharedDish(recipeId: String): Modifier = composed {
    val shared = LocalSharedScope.current
    val animated = LocalAnimatedScope.current
    if (shared == null || animated == null || LocalMotion.current.reduced) {
        this
    } else {
        with(shared) { sharedElement(rememberSharedContentState("dish-$recipeId"), animated) }
    }
}

// ---- backgrounds and surfaces ---------------------------------------------------------------------------------------

/** Page background: a soft gradient with two organic shapes. */
@Composable
fun OrganicBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val dark = LocalDarkTheme.current
    val base = MaterialTheme.colorScheme.background
    val leaf = if (dark) Brand.Forest.copy(alpha = 0.28f) else Color(0xFFDDE9DC).copy(alpha = 0.8f)
    val warm = if (dark) Brand.Apricot.copy(alpha = 0.07f) else Color(0xFFFFE4C6).copy(alpha = 0.55f)
    Box(
        modifier.fillMaxSize().background(base).drawBehind {
            val w = size.width
            val h = size.height
            drawPath(
                Path().apply {
                    moveTo(w * 0.42f, 0f)
                    cubicTo(w * 0.40f, h * 0.10f, w * 0.62f, h * 0.10f, w * 0.70f, h * 0.17f)
                    cubicTo(w * 0.80f, h * 0.25f, w * 0.94f, h * 0.22f, w, h * 0.27f)
                    lineTo(w, 0f)
                    close()
                },
                Brush.verticalGradient(listOf(leaf, leaf.copy(alpha = leaf.alpha * 0.25f)), 0f, h * 0.28f),
            )
            drawPath(
                Path().apply {
                    moveTo(0f, h * 0.62f)
                    cubicTo(w * 0.22f, h * 0.60f, w * 0.20f, h * 0.74f, w * 0.36f, h * 0.80f)
                    cubicTo(w * 0.52f, h * 0.87f, w * 0.40f, h, w * 0.30f, h)
                    lineTo(0f, h)
                    close()
                },
                warm,
            )
        },
        content = content,
    )
}

/** Softly translucent card that lets the organic background shine through. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    val surface = MaterialTheme.colorScheme.surface
    val border = if (LocalDarkTheme.current) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.9f)
    Column(
        modifier
            .clip(shape)
            .background(surface.copy(alpha = 0.82f))
            .border(1.dp, border, shape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

// ---- buttons --------------------------------------------------------------------------------------------------------

@Composable
private fun pressScale(source: MutableInteractionSource): Float {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed && !LocalMotion.current.reduced) 0.96f else 1f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow),
        label = "press",
    )
    return scale
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    val active = enabled && !loading
    Row(
        modifier
            .scale(pressScale(source))
            .clip(CircleShape)
            .background(Brand.action, alpha = if (active) 1f else 0.45f)
            .clickable(source, null, enabled = active, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                onClick()
            }
            .heightIn(min = 56.dp)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(20.dp), Color.White, 2.dp)
        } else if (icon != null) {
            Icon(icon, null, tint = Brand.Apricot)
        }
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
        contentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.4f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        interactionSource = source,
        modifier = modifier.scale(pressScale(source)),
    ) {
        Row(
            Modifier.heightIn(min = 52.dp).padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, null, Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun RoundIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    size: Dp = 48.dp,
) {
    val source = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        contentColor = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        interactionSource = source,
        modifier = modifier.scale(pressScale(source)).size(size),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, description, Modifier.size(22.dp)) }
    }
}

@Composable
fun FavoriteButton(favorite: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(if (favorite) 1f else 0.9f, spring(Spring.DampingRatioHighBouncy), label = "heart")
    Surface(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onToggle()
        },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        modifier = modifier.size(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                stringResource(if (favorite) R.string.favorite_remove else R.string.favorite_add),
                Modifier.scale(scale),
                tint = if (favorite) Color(0xFFE05A47) else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, emoji: String? = null) {
    val haptics = LocalHapticFeedback.current
    val background by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.8f), label = "pill",
    )
    val content = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Row(
        modifier
            .clip(CircleShape)
            .background(background)
            .selectable(selected, role = Role.Checkbox) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            }
            .heightIn(min = 48.dp)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (emoji != null) Text(emoji)
        Text(text, color = content, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun Stepper(value: Int, onChange: (Int) -> Unit, range: IntRange, label: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(Icons.Rounded.Remove, "$label −", { onChange((value - 1).coerceIn(range)) })
        Text(
            value.toString(),
            Modifier.widthIn(min = 44.dp),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        RoundIconButton(Icons.Rounded.Add, "$label +", { onChange((value + 1).coerceIn(range)) })
    }
}

// ---- text and status ------------------------------------------------------------------------------------------------

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        if (action != null) {
            Text(
                action,
                Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onAction).padding(12.dp),
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), onBack)
        Text(
            title,
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

/** Shown wherever sample data stands in for a real service. */
@Composable
fun DemoBanner(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("🧪")
        Text(text, color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun Tag(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        val color = MaterialTheme.colorScheme.onPrimaryContainer
        if (icon != null) Icon(icon, null, Modifier.size(15.dp), tint = color)
        Text(text, color = color, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier, image: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        image()
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}

@Composable
fun Skeleton(modifier: Modifier = Modifier) {
    val alpha = if (LocalMotion.current.reduced) {
        0.7f
    } else {
        val pulse by rememberInfiniteTransition(label = "skeleton").animateFloat(
            0.45f, 1f, infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "alpha",
        )
        pulse
    }
    Box(modifier.clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha)))
}

@Composable
fun ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    stroke: Dp = 8.dp,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val value by animateFloatAsState(progress.coerceIn(0f, 1f), tween(500), label = "ring")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val width = stroke.toPx()
            val arc = Size(size.width - width, size.height - width)
            val start = Offset(width / 2, width / 2)
            drawArc(track, 0f, 360f, false, start, arc, style = Stroke(width))
            drawArc(color, -90f, 360f * value, false, start, arc, style = Stroke(width, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val value by animateFloatAsState(progress.coerceIn(0f, 1f), spring(stiffness = Spring.StiffnessLow), label = "line")
    val track = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier.fillMaxWidth().heightIn(min = 8.dp)) {
        val y = size.height / 2
        val inset = y
        drawLine(track, Offset(inset, y), Offset(size.width - inset, y), size.height, StrokeCap.Round)
        if (value > 0f) {
            drawLine(color, Offset(inset, y), Offset(inset + (size.width - 2 * inset) * value, y), size.height, StrokeCap.Round)
        }
    }
}

// ---- dishes ---------------------------------------------------------------------------------------------------------

fun dishDrawable(model: String?): Int? = when (model) {
    "pasta" -> R.drawable.dish_pasta
    "noodles" -> R.drawable.dish_noodles
    "cheesecake" -> R.drawable.dish_cheesecake
    "salmon" -> R.drawable.dish_salmon
    "tomato_pasta" -> R.drawable.dish_tomato_pasta
    "bowl" -> R.drawable.dish_bowl
    "pancakes" -> R.drawable.dish_pancakes
    "omelette" -> R.drawable.dish_omelette
    "halusky" -> R.drawable.dish_halusky
    "soup_red" -> R.drawable.dish_soup_red
    "soup_orange" -> R.drawable.dish_soup_orange
    "salad" -> R.drawable.dish_salad
    "shuba" -> R.drawable.dish_shuba
    "kholodets" -> R.drawable.dish_kholodets
    "vinegret" -> R.drawable.dish_vinegret
    else -> null
}

/**
 * Built-in dishes have a photo or a render. AI recipes show their main ingredients instead of a picture of something else.
 * A photo fills its frame, everything else keeps the [inset].
 */
@Composable
fun DishImage(recipe: Recipe, modifier: Modifier = Modifier, inset: Dp = 0.dp) {
    val photo = dishPhoto(recipe.id)
    val drawable = dishDrawable(recipe.model)
    if (photo != null) {
        // Whatever size is already in memory is shown until the right one is decoded, so the flying dish never blinks.
        val request = ImageRequest.Builder(LocalContext.current)
            .data(photo.image)
            .memoryCacheKey("dish-${recipe.id}")
            .placeholderMemoryCacheKey("dish-${recipe.id}")
            .build()
        AsyncImage(request, null, modifier, contentScale = ContentScale.Crop)
    } else if (drawable != null) {
        Image(painterResource(drawable), null, modifier.padding(inset), contentScale = ContentScale.Fit)
    } else {
        Box(modifier.padding(inset), contentAlignment = Alignment.Center) {
            Row(
                Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).padding(18.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                recipe.ingredients.take(3).forEach { Text(it.ingredient.emoji, style = MaterialTheme.typography.headlineMedium) }
            }
        }
    }
}

private val plateTints = listOf(Color(0xFFDDE9DC), Color(0xFFFFE4C6), Color(0xFFE9E1F0), Color(0xFFFBDDD2), Color(0xFFDCE8EE))

@Composable
fun dishBrush(recipe: Recipe): Brush {
    val tint = plateTints[(recipe.id.hashCode() and Int.MAX_VALUE) % plateTints.size]
    return if (LocalDarkTheme.current) {
        Brush.linearGradient(listOf(tint.copy(alpha = 0.26f), tint.copy(alpha = 0.07f)))
    } else {
        Brush.linearGradient(listOf(Color.White, tint))
    }
}

@Composable
fun RecipeCard(
    recipe: Recipe,
    favorite: Boolean,
    onClick: () -> Unit,
    onFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    footer: String? = null,
) {
    val source = remember { MutableInteractionSource() }
    Column(
        modifier
            .scale(pressScale(source))
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(source, null, role = Role.Button, onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.15f).background(dishBrush(recipe))) {
            DishImage(recipe, Modifier.fillMaxSize().sharedDish(recipe.id), 8.dp)
            FavoriteButton(favorite, onFavorite, Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(recipe.title, style = MaterialTheme.typography.titleMedium, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(Icons.Rounded.Schedule, null, Modifier.size(15.dp))
                    Text(
                        stringResource(R.string.minutes_short, recipe.totalMinutes) + "  ·  " + (footer ?: stringResource(recipe.difficulty.label)),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Raised round button used in the middle of the navigation bar. */
@Composable
fun ChefNavButton(selected: Boolean, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val ring by animateColorAsState(if (selected) Brand.Apricot else MaterialTheme.colorScheme.surface, label = "ring")
    Box(
        modifier
            .scale(pressScale(source))
            .size(66.dp)
            .shadow(10.dp, CircleShape)
            .clip(CircleShape)
            .background(Brand.action)
            .border(3.dp, ring, CircleShape)
            .selectable(selected, source, null, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_notification), label, Modifier.size(30.dp), tint = Color.White)
    }
}
