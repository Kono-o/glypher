package dev.glypher.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.glypher.app.ui.theme.GlypherColors as C

@Composable
fun SearchField(hint: String, value: String, change: (String) -> Unit) {
    val focus = LocalFocusManager.current
    TextField(
        value, change, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        singleLine = true, shape = CircleShape, placeholder = { Text(hint) },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = C.Card, unfocusedContainerColor = C.Card,
            focusedIndicatorColor = C.Black, unfocusedIndicatorColor = C.Black,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        trailingIcon = { if (value.isNotEmpty()) IconTap("Clear search", { change("") }) { Text("×") } },
    )
}

@Composable
fun Choices(labels: List<String>, selected: Int, select: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed { index, label -> Pill(label, selected = index == selected) { select(index) } }
    }
}
