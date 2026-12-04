package nz.wellingtonevents.app.designsystem

import androidx.annotation.RawRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import nz.wellingtonevents.app.R

/** DesignLibrary's `DesignAnimations` used by the app; dark variants live in `res/raw-night`. */
enum class DesignAnimation(@param:RawRes val res: Int) {
    Fountain(R.raw.fountain),
    StandardLoading(R.raw.standard_loading),
}

/** DesignLibrary's `LottieLoopMode` options the app uses. */
enum class LottieLoopMode { Loop, PlayOnce }

/** Port of DesignLibrary's `LottieView`: autoplays [animation], scaled to fit. */
@Composable
fun LottieView(
    animation: DesignAnimation,
    modifier: Modifier = Modifier,
    loopMode: LottieLoopMode = LottieLoopMode.Loop,
) {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(animation.res))
    LottieAnimation(
        composition = composition,
        modifier = modifier,
        iterations = when (loopMode) {
            LottieLoopMode.Loop -> LottieConstants.IterateForever
            LottieLoopMode.PlayOnce -> 1
        },
        contentScale = ContentScale.Fit,
    )
}

@Preview(name = "LottieView light")
@Preview(name = "LottieView dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LottieViewPreview() {
    WellingtonEventsTheme {
        LottieView(
            animation = DesignAnimation.Fountain,
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .fillMaxWidth()
                .aspectRatio(1f),
        )
    }
}
