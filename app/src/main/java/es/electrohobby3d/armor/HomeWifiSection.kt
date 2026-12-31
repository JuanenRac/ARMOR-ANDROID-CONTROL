// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/HomeWifiSection.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
package es.electrohobby3d.armor

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** The list of own Wi-Fi networks in the settings, with the button that marks the one the phone is on. */
@Composable
fun HomeWifiSection() {
    val context = LocalContext.current
    val store = remember { PreferencesStore(context.getSharedPreferences("armor-control", Context.MODE_PRIVATE)) }
    var own by remember { mutableStateOf(HomeWifi.load(store)) }
    var unreadable by remember { mutableStateOf(false) }
    fun mark() {
        val wifi = HomeWifi.current(context)
        unreadable = wifi == null
        if (wifi != null) { HomeWifi.add(store, wifi); own = HomeWifi.load(store) }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { mark() }
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("Mi wifi de casa"), fontWeight = FontWeight.SemiBold)
            Text(tr("La sesión solo se copia a la dirección de casa en las wifi marcadas como tuyas. En otra wifi se usa la dirección de fuera. Para que también valga con la pantalla apagada, concede la ubicación «todo el tiempo»."), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted)
            if (own.isEmpty()) Text(tr("Ninguna wifi marcada."), style = MaterialTheme.typography.bodySmall)
            for (wifi in own) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(wifi, Modifier.weight(1f))
                TextButton(onClick = { HomeWifi.remove(store, wifi); own = HomeWifi.load(store) }) { Text(tr("Quitar")) }
            }
            Button(onClick = { if (HomeWifi.current(context) == null) permission.launch(Manifest.permission.ACCESS_FINE_LOCATION) else mark() }, Modifier.fillMaxWidth()) { Text(tr("Marcar esta wifi como mía")) }
            if (unreadable) Text(tr("No se puede leer el nombre de la wifi: conéctate a ella, da el permiso de ubicación y activa la ubicación."), color = ArmorColors.Alert, style = MaterialTheme.typography.bodySmall)
        }
    }
}
