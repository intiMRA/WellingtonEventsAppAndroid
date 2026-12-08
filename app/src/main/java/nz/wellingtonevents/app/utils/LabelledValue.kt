package nz.wellingtonevents.app.utils

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme

/** A small [label] over its [value], read as one item by screen readers. */
@Composable
fun LabelledValue(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Preview(name = "LabelledValue light")
@Preview(name = "LabelledValue dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LabelledValuePreview() {
    WellingtonEventsTheme {
        LabelledValue(label = "Address", value = "Te Papa, 55 Cable Street, Wellington")
    }
}
