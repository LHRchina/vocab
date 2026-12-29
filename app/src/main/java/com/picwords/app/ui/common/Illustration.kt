package com.picwords.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.picwords.app.data.StudyRepository
import com.picwords.app.ui.theme.AppBarBlue
import com.picwords.app.ui.theme.EasyBlue
import com.picwords.app.ui.theme.GoodGreen
import com.picwords.app.ui.theme.HardOrange
import com.picwords.app.ui.theme.TipAmber

/** Pastel gradients used for the generated tile of words that have no picture yet. */
private val PlaceholderGradients = listOf(
    AppBarBlue to EasyBlue,
    GoodGreen to Color(0xFFA5D6A7),
    HardOrange to Color(0xFFFFCC80),
    TipAmber to Color(0xFFFFE082),
    Color(0xFF7E57C2) to Color(0xFFB39DDB),
)

/** A card's illustration: a bundled SVG, a picture the user picked, or a lettered tile. */
@Composable
fun Illustration(
    illustration: String,
    label: String,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
) {
    val context = LocalContext.current
    Box(modifier.clip(shape), contentAlignment = Alignment.Center) {
        if (illustration.isBlank()) {
            LetterTile(label, Modifier.fillMaxSize())
        } else {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(StudyRepository.loadablePath(illustration))
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/** Tinted tile with the word's initial. */
@Composable
fun LetterTile(label: String, modifier: Modifier = Modifier) {
    val colors = PlaceholderGradients[Math.floorMod(label.hashCode(), PlaceholderGradients.size)]
    Box(
        modifier = modifier.background(Brush.linearGradient(listOf(colors.first, colors.second))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label.firstOrNull()?.uppercaseChar()?.toString().orEmpty(),
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
    }
}
