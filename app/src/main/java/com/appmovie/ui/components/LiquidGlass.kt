package com.appmovie.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appmovie.ui.theme.GlassCharcoal
import com.appmovie.ui.theme.GlassDarkGrey
import com.appmovie.ui.theme.GlassSoftGrey
import com.appmovie.ui.theme.TextWhite

/**
 * Monochrome transparent Liquid Glass modifier.
 * Uses translucent charcoal/dark-grey layers and soft white edge reflections
 * so the pure black (#000000) background remains visible underneath.
 */
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(20.dp),
    topAlpha: Float = 0.68f,
    bottomAlpha: Float = 0.52f,
    borderAlphaTop: Float = 0.24f,
    borderAlphaBottom: Float = 0.07f,
    borderWidth: Dp = 1.dp,
    highlight: Boolean = false
): Modifier {
    val topColor = if (highlight) GlassDarkGrey.copy(alpha = (topAlpha + 0.14f).coerceAtMost(0.88f))
    else GlassCharcoal.copy(alpha = topAlpha)
    val bottomColor = if (highlight) GlassCharcoal.copy(alpha = (bottomAlpha + 0.12f).coerceAtMost(0.78f))
    else Color(0xFF0E0E0E).copy(alpha = bottomAlpha)

    return this
        .clip(shape)
        .background(
            Brush.verticalGradient(
                colors = listOf(topColor, bottomColor)
            )
        )
        .border(
            width = borderWidth,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (highlight) (borderAlphaTop + 0.12f).coerceAtMost(0.45f) else borderAlphaTop),
                    Color.White.copy(alpha = borderAlphaBottom)
                )
            ),
            shape = shape
        )
}

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    highlight: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier.liquidGlass(
            shape = RoundedCornerShape(cornerRadius),
            highlight = highlight
        ),
        content = content
    )
}

@Composable
fun LiquidGlassBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    highlight: Boolean = false,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.liquidGlass(shape = shape, highlight = highlight),
        contentAlignment = contentAlignment,
        content = content
    )
}

@Composable
fun LiquidGlassTopBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        GlassCharcoal.copy(alpha = 0.72f),
                        Color(0xFF0C0C0C).copy(alpha = 0.56f),
                        Color.Transparent
                    )
                )
            )
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f, fill = false)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .liquidGlass(shape = CircleShape, topAlpha = 0.65f, bottomAlpha = 0.45f)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = TextWhite,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    color = TextWhite,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = GlassSoftGrey,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(10.dp))
            trailingContent()
        }
    }
}
