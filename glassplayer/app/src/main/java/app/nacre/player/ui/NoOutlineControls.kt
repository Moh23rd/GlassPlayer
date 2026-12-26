package app.nacre.player.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip as MaterialAssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip as MaterialFilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch as MaterialSwitch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextField as MaterialTextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

/**
 * The app's controls use flat tonal fills instead of outlines.
 *
 * These wrappers keep the Material 3 behaviour, size and slots, but draw no
 * stroke around the shape. Screens in this package call them by the Material
 * names, so no screen needs its own border-free styling.
 *
 * The fills are a light ink tint of the surface behind the control, not an
 * opaque container colour. Inside a dialog the background is
 * `surfaceContainerHigh`; a control filled with that same colour would vanish,
 * while a tint keeps the same contrast on pages, sheets and dialogs.
 */

/** Ink tint of the fill behind buttons and fields. */
private const val CONTROL_FILL_ALPHA = 0.10f

/** Ink tint of the fill behind an unselected chip, one step below the selected chip. */
private const val CHIP_FILL_ALPHA = 0.08f

/** Ink tint of a fill behind a disabled control. */
private const val CONTROL_FILL_DISABLED_ALPHA = 0.04f

/** A choice chip with a tonal fill and no outline; the selected chip uses the secondary container. */
@Composable
fun FilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    MaterialFilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = modifier,
        enabled = enabled,
        border = null,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = scheme.onSurface.copy(alpha = CHIP_FILL_ALPHA),
            labelColor = scheme.onSurfaceVariant,
            disabledContainerColor = scheme.onSurface.copy(alpha = CONTROL_FILL_DISABLED_ALPHA),
            disabledLabelColor = scheme.onSurface.copy(alpha = 0.38f),
            selectedContainerColor = scheme.secondaryContainer,
            selectedLabelColor = scheme.onSecondaryContainer,
        ),
    )
}

/** An action chip with a tonal fill and no outline. */
@Composable
fun AssistChip(
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    MaterialAssistChip(
        onClick = onClick,
        label = label,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = leadingIcon,
        border = null,
        colors = AssistChipDefaults.assistChipColors(
            containerColor = scheme.onSurface.copy(alpha = CHIP_FILL_ALPHA),
            labelColor = scheme.onSurfaceVariant,
            leadingIconContentColor = scheme.onSurfaceVariant,
            disabledContainerColor = scheme.onSurface.copy(alpha = CONTROL_FILL_DISABLED_ALPHA),
            disabledLabelColor = scheme.onSurface.copy(alpha = 0.38f),
            disabledLeadingIconContentColor = scheme.onSurface.copy(alpha = 0.38f),
        ),
    )
}

/** A filled tonal button that replaces the outlined button style. */
@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = scheme.onSurface.copy(alpha = CONTROL_FILL_ALPHA),
            contentColor = scheme.onSurface,
            disabledContainerColor = scheme.onSurface.copy(alpha = CONTROL_FILL_DISABLED_ALPHA),
            disabledContentColor = scheme.onSurface.copy(alpha = 0.38f),
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            focusedElevation = 0.dp,
            hoveredElevation = 0.dp,
            disabledElevation = 0.dp,
        ),
        content = content,
    )
}

/** A borderless switch: a tonal track with no stroke in either state. */
@Composable
fun Switch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    MaterialSwitch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            uncheckedTrackColor = scheme.onSurface.copy(alpha = 0.12f),
            checkedBorderColor = Color.Transparent,
            uncheckedBorderColor = Color.Transparent,
            disabledCheckedBorderColor = Color.Transparent,
            disabledUncheckedBorderColor = Color.Transparent,
        ),
    )
}

/** A filled text field with rounded corners and no outline or underline. */
@Composable
fun OutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    shape: Shape = RoundedCornerShape(16.dp),
) {
    val scheme = MaterialTheme.colorScheme
    MaterialTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        supportingText = supportingText,
        isError = isError,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        shape = shape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = scheme.onSurface.copy(alpha = CONTROL_FILL_ALPHA),
            unfocusedContainerColor = scheme.onSurface.copy(alpha = CONTROL_FILL_ALPHA),
            disabledContainerColor = scheme.onSurface.copy(alpha = CONTROL_FILL_DISABLED_ALPHA),
            errorContainerColor = scheme.onSurface.copy(alpha = CONTROL_FILL_ALPHA),
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
        ),
    )
}
