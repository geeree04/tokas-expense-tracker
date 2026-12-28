package io.github.geeree04.tokas.screens.statement

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.screens.LocalBackHandler
import io.github.geeree04.tokas.screens.look.LocalTokasColors
import io.github.geeree04.tokas.screens.parts.Card
import io.github.geeree04.tokas.screens.parts.CardTitle
import io.github.geeree04.tokas.screens.parts.Pill

/** Banks often lock their statements. The password is used once, and only in memory. */
@Suppress("DEPRECATION") // The same text field as everywhere else.
@Composable
internal fun PasswordQuestion(wasWrong: Boolean, onOpen: (String) -> Unit, onCancel: () -> Unit) {
    val colors = LocalTokasColors.current
    // Not rememberSaveable: Android would write it to the disk.
    var password by remember { mutableStateOf("") }
    val field = remember { FocusRequester() }
    val open = { if (password.isNotEmpty()) onOpen(password) }
    LaunchedEffect(Unit) { field.requestFocus() }
    LocalBackHandler.current { onCancel() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            // Nothing behind it can be tapped.
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
            .imePadding()
            .padding(16.dp),
        Alignment.Center,
    ) {
        Card {
            CardTitle(if (wasWrong) "That password did not open it" else "This PDF has a password")
            Text(
                "Your bank tells you what it is. ToKas uses it once and does not save it.",
                Modifier.padding(top = 4.dp, bottom = 12.dp),
                color = colors.quietInk,
                fontSize = 15.sp,
            )
            BasicTextField(
                value = password,
                onValueChange = { password = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(field)
                    .semantics { contentDescription = "Password" },
                textStyle = LocalTextStyle.current.copy(color = colors.ink, fontSize = 16.sp),
                singleLine = true,
                cursorBrush = SolidColor(colors.accent),
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password, imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { open() }),
                decorationBox = { field ->
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.line)
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) { field() }
                },
            )
            Row(
                Modifier.padding(top = 12.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Answer("Open it", colors.selected, colors.card, open)
                Answer("Cancel", colors.line, colors.ink, onCancel)
            }
        }
    }
}

@Composable
private fun Answer(text: String, background: Color, ink: Color, onClick: () -> Unit) =
    Pill(onClick, background = background) {
        Text(text, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
