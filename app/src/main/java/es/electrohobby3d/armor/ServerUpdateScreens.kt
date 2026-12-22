// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/ServerUpdateScreens.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the update that comes from the server of the house, without GitHub: the card in More > Updates and the notice when the app connects.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import es.electrohobby3d.armor.update.ServerUpdateState
import es.electrohobby3d.armor.update.WatchStep

/** Shown only while the server holds a newer phone app or a newer watch app. Nothing is downloaded until a button is pressed. */
@Composable
fun ServerUpdateCard(state: ServerUpdateState, onInstall: () -> Unit, onOpenInstallSettings: () -> Unit, onUpdateWatch: () -> Unit) {
    val phone = state.phone
    val watch = state.watch
    val watchShown = watch != null && state.watchStep != WatchStep.NONE
    if (phone == null && !watchShown) return
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("Desde tu servidor"), style = MaterialTheme.typography.titleMedium)
            if (phone != null) {
                Text(trf("El servidor tiene una versión más nueva: %s", phone.versionName), fontWeight = FontWeight.SemiBold, color = ArmorColors.Cyan)
                val progress = state.progress
                if (progress != null) {
                    Text(trf("Descargando… %s%%", progress))
                    LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                } else if (state.needsPermission) {
                    Text(tr("Para instalar la actualización, Android necesita tu permiso para instalar aplicaciones desde esta app."))
                    Button(onClick = onOpenInstallSettings, modifier = Modifier.fillMaxWidth()) { Text(tr("Conceder permiso")) }
                } else {
                    Button(onClick = onInstall, modifier = Modifier.fillMaxWidth()) { Text(tr("Descargar e instalar")) }
                }
            }
            if (watch != null && watchShown) {
                Text(trf("Reloj: tiene la versión %s y el servidor la %s", state.watchInstalled, watch.versionName), color = ArmorColors.Muted)
                when (state.watchStep) {
                    WatchStep.SENDING -> Text(tr("Enviando la actualización al reloj…"))
                    WatchStep.WAITING_ON_WATCH -> Text(tr("El reloj ya la tiene: pulsa Instalar en el reloj."), color = ArmorColors.Ok)
                    WatchStep.FAILED -> {
                        Text(tr("No se pudo pasar la actualización al reloj."), color = ArmorColors.Alert)
                        Button(onClick = onUpdateWatch, modifier = Modifier.fillMaxWidth()) { Text(tr("Actualizar el reloj")) }
                    }
                    else -> Button(onClick = onUpdateWatch, modifier = Modifier.fillMaxWidth()) { Text(tr("Actualizar el reloj")) }
                }
            }
            state.message?.let { Text(it, color = ArmorColors.Alert) }
        }
    }
}

/** The notice when the app connects and the server holds a newer version of it. */
@Composable
fun ServerUpdateNotice(version: String, onInstall: () -> Unit, onLater: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLater,
        containerColor = ArmorColors.SurfaceRaised,
        title = { Text(tr("Nueva versión disponible")) },
        text = { Text(trf("El servidor tiene una versión más nueva: %s", version)) },
        confirmButton = { TextButton(onClick = onInstall) { Text(tr("Descargar e instalar")) } },
        dismissButton = { TextButton(onClick = onLater) { Text(tr("Más tarde")) } },
    )
}
