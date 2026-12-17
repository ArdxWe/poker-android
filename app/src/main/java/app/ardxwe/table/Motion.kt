package app.ardxwe.table

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

// Animate only the incoming controls so the outgoing screen cannot receive another tap.
@Composable
fun Modifier.pageEntry(key: Any, backwards: Boolean, distance: Int = 24): Modifier {
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(progress) {
        progress.animateTo(1f, tween(230, easing = LinearOutSlowInEasing))
    }
    return graphicsLayer {
        alpha = progress.value
        translationX = (1f - progress.value) * distance.dp.toPx() * if (backwards) -1 else 1
    }
}

@Composable
private fun Modifier.pressFeedback(source: MutableInteractionSource, down: Float): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (pressed) down else 1f,
        if (pressed) tween(75) else spring(dampingRatio = .74f, stiffness = 650f),
        label = "Press"
    )
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

@Composable
fun ActionButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape, colors: ButtonColors = ButtonDefaults.buttonColors(),
    content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    Button(onClick, modifier.pressFeedback(source, .965f), enabled, shape, colors,
        interactionSource = source, content = content)
}

@Composable
fun ActionIcon(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    IconButton(onClick, modifier.pressFeedback(source, .84f), enabled,
        interactionSource = source, content = content)
}

@Composable
fun TableTotal(value: Long) {
    AnimatedContent(value, contentAlignment = Alignment.Center, label = "Table total",
        transitionSpec = {
            val sign = if (targetState > initialState) 1 else -1
            (slideInVertically(tween(165)) { it * sign / 2 } + fadeIn(tween(145))) togetherWith
                (slideOutVertically(tween(125)) { -it * sign / 2 } + fadeOut(tween(100)))
        }) { amount ->
        Text(amount.amount(), color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium, fontWeight = Bold)
    }
}
