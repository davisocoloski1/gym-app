package com.davi.gymapp.training.ui

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import com.davi.gymapp.training.data.Exercise

internal const val IMAGE_BASE_URL =
    "https://raw.githubusercontent.com/davisocoloski1/gym-app/main/android/app/src/main/assets/exercise_images/"

@Composable
fun ExerciseIllustration(
    exercise: Exercise,
    modifier: Modifier = Modifier,
) {
    val url = exercise.imageUrl ?: return
    val context = LocalContext.current
    val file = "${exercise.id}.webp"
    val model = remember(url, file, context) {
        if (url == "$IMAGE_BASE_URL$file" && file in context.assets.list("exercise_images").orEmpty()) {
            "file:///android_asset/exercise_images/$file"
        } else {
            url
        }
    }
    AsyncImage(
        model = model,
        contentDescription = "Ilustração de ${exercise.name}",
        contentScale = ContentScale.Fit,
        modifier = modifier.background(Color.White),
    )
}
