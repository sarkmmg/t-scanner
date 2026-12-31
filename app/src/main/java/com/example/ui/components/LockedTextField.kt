package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LockedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    isEditable: Boolean,
    onUnlock: () -> Unit,
    onLock: () -> Unit,
    label: String,
    placeholder: String,
    testTagName: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 3,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var hadFocus by remember { mutableStateOf(false) }

    LaunchedEffect(isEditable) {
        if (isEditable) {
            hadFocus = false
            focusRequester.requestFocus()
            keyboardController?.show()
        } else {
            hadFocus = false
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = { if (isEditable) onValueChange(it) },
            enabled = isEditable,
            readOnly = !isEditable,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged { focusState ->
                    if (focusState.isFocused) {
                        hadFocus = true
                    } else if (hadFocus && isEditable) {
                        hadFocus = false
                        onLock()
                    }
                }
                .testTag(testTagName),
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            singleLine = singleLine,
            maxLines = maxLines,
            visualTransformation = visualTransformation,
            leadingIcon = {
                Icon(
                    imageVector = if (isEditable) Icons.Filled.LockOpen else Icons.Filled.Lock,
                    contentDescription = if (isEditable) "ველის რედაქტირება ჩართულია" else "ველი დაბლოკილია",
                    tint = if (isEditable) ElectricCyan else TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            },
            trailingIcon = trailingAction,
            supportingText = {
                Text(
                    text = if (isEditable) {
                        "რედაქტირება ჩართულია — დასასრულებლად დააჭირეთ Done"
                    } else {
                        "დაბლოკილია — შესაცვლელად ორჯერ შეეხეთ ან დააჭირეთ დიდხანს"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isEditable) ElectricCyan else TextSecondary
                )
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    onLock()
                }
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ElectricCyan,
                unfocusedBorderColor = BorderSubtle,
                disabledTextColor = TextPrimary,
                disabledBorderColor = BorderSubtle,
                disabledLabelColor = TextSecondary,
                disabledPlaceholderColor = TextSecondary,
                disabledLeadingIconColor = TextSecondary,
                disabledTrailingIconColor = TextSecondary,
                disabledSupportingTextColor = TextSecondary
            )
        )

        if (!isEditable) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(end = if (trailingAction != null) 48.dp else 0.dp)
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                        onDoubleClick = onUnlock,
                        onLongClick = onUnlock
                    )
                    .testTag("${testTagName}_unlock_overlay")
            )
        }
    }
}
