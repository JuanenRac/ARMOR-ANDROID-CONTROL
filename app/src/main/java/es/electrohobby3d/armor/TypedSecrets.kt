// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/TypedSecrets.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - a password that is being typed survives a rotation of the phone, in memory only.
package es.electrohobby3d.armor

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel

/** What is being typed in the password fields. It lives as long as the window through its rotations and is never written to disk or to the saved state of the activity. */
class TypedSecrets : ViewModel() {
    private val fields = HashMap<String, MutableState<String>>()

    fun field(key: String): MutableState<String> = fields.getOrPut(key) { mutableStateOf("") }

    /** The field left the screen: what was typed is forgotten, unless the screen is only being drawn again. */
    fun left(key: String, redrawing: Boolean) {
        if (!redrawing) fields.remove(key)?.value = ""
    }

    public override fun onCleared() {
        fields.values.forEach { it.value = "" }
        fields.clear()
    }
}

private tailrec fun Context.activity(): Activity? = this as? Activity ?: (this as? ContextWrapper)?.baseContext?.activity()

/** The text of the password field called [key], kept through a rotation and forgotten when the field is closed. */
@Composable
fun rememberTyped(key: String): MutableState<String> {
    val typed: TypedSecrets = viewModel()
    val activity = LocalContext.current.activity()
    val state = remember(typed, key) { typed.field(key) }
    DisposableEffect(typed, key) { onDispose { typed.left(key, activity?.isChangingConfigurations == true) } }
    return state
}
