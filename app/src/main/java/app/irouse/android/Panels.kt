package app.irouse.android

import androidx.compose.foundation.layout.*
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** All app-owned forms share the same surface and dismissal behavior. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RousePanel(
    title: String, dismiss: () -> Unit, button: String? = null, enabled: Boolean = true,
    destructive: Boolean = false, submit: () -> Unit = {},
    closeLabel: Int = R.string.cancel, allowClose: Boolean = true, dismissOnSubmit: Boolean = true,
    leadingPane: (@Composable () -> Unit)? = null,
    body: @Composable ColumnScope.(close: (() -> Unit) -> Unit) -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val exit: (() -> Unit) -> Unit = { after ->
        if (!closing) {
            closing = true
            scope.launch {
                try {
                    sheet.hide()
                    after()
                } finally { closing = false }
            }
        }
    }
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = { if (allowClose && !closing) dismiss() },
        sheetState = sheet, sheetMaxWidth = if (leadingPane == null) 530.dp else 600.dp,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        containerColor = colors.background, contentColor = colors.onSurface,
        scrimColor = Color(0xFF070D22).copy(alpha = .34f),
        dragHandle = {
            if (leadingPane == null) BottomSheetDefaults.DragHandle(width = 38.dp, height = 4.dp, color = colors.onSurfaceVariant.copy(alpha = .32f))
        },
    ) {
        val controls: @Composable ColumnScope.() -> Unit = {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center)
            body(exit)
            if (allowClose) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Action(stringResource(closeLabel), { exit(dismiss) }, Modifier.weight(1f), primary = false,
                    enabled = !closing)
                if (button != null) {
                    if (destructive) {
                        Button(onClick = { exit(submit) }, modifier = Modifier.weight(1f).heightIn(min = 54.dp),
                            enabled = !closing && enabled,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError)) {
                            Text(button, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                        }
                    } else Action(button, {
                        if (dismissOnSubmit) exit(submit) else submit()
                    }, Modifier.weight(1f), enabled = !closing && enabled)
                }
            }
        }
        val scroll = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        if (leadingPane != null) {
            Row(scroll.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(.43f)) { leadingPane() }
                Column(Modifier.weight(.57f), verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, content = controls)
            }
        } else {
            Column(
                scroll.then(if (LocalMotionEnabled.current) Modifier.animateContentSize() else Modifier)
                    .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = controls,
            )
        }
    }
}

@Composable
internal fun PanelField(
    value: String, update: (String) -> Unit, label: String,
    modifier: Modifier = Modifier, numeric: Boolean = false, suffix: String? = null, error: Boolean = false,
    keyboard: KeyboardOptions = if (numeric) KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
        else KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default,
) {
    val colors = MaterialTheme.colorScheme
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val current = field.copy(text = value)
    TextField(current, { edited ->
        field = edited
        if (edited.text != value) update(edited.text)
    }, modifier.onFocusChanged {
        if (it.isFocused && keyboard.keyboardType == androidx.compose.ui.text.input.KeyboardType.Number) {
            field = current.copy(selection = TextRange(0, value.length))
        }
    }, singleLine = true, keyboardOptions = keyboard, keyboardActions = actions,
        label = { Text(label) }, isError = error, textStyle = MaterialTheme.typography.bodyLarge,
        suffix = suffix?.let { { Caption(it) } },
        shape = RoundedCornerShape(17.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = colors.surface, unfocusedContainerColor = colors.surface,
            errorContainerColor = colors.error.copy(alpha = .08f),
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
        ))
}
