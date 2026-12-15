package com.lagradost.cloudstream3.ui.settings.extensions

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow

/**
 * Search field for the extension screen.
 *
 * Replaces the settings search composable that lived in the removed settings UI;
 * it only needs the shared [TextFieldState] the screen already owns.
 */
@Composable
fun ExtensionSearchField(
    state: TextFieldState,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = state.text.toString(),
        onValueChange = { state.setTextAndPlaceCursorAtEnd(it) },
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text(text = "Search extensions", maxLines = 1, overflow = TextOverflow.Ellipsis) },
    )
}
