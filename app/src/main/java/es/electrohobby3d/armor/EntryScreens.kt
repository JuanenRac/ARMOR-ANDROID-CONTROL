// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/EntryScreens.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the screens around the app: the splash, the sign-in, the profile and the About box.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** The first second and a half: the mark appears, then the app. */
@Composable
fun ArmorSplash(onDone: () -> Unit) {
    val appear = remember { Animatable(0f) }
    val leave = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        appear.animateTo(1f, tween(650))
        delay(650)
        leave.animateTo(0f, tween(350))
        onDone()
    }
    Box(
        Modifier.fillMaxSize().alpha(leave.value)
            .background(Brush.radialGradient(listOf(Color(0xFF0B3A47), ArmorColors.Background), radius = 900f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.alpha(appear.value).scale(0.85f + 0.15f * appear.value), horizontalAlignment = Alignment.CenterHorizontally) {
            ArmorLogo(size = 112.dp)
            Spacer(Modifier.height(20.dp))
            Text("A.R.M.O.R.", fontSize = 30.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp, color = ArmorColors.Text)
            Spacer(Modifier.height(6.dp))
            Text(tr("Seguridad de tu perímetro"), color = ArmorColors.Muted, fontSize = 14.sp)
        }
    }
}

/** While the app tries the session kept from the last time: the sign-in is not shown for a moment and then taken away. */
@Composable
fun RestoringScreen() {
    Box(Modifier.fillMaxSize().background(ArmorColors.Background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ArmorLogo(size = 72.dp)
            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
            Text(tr("Conectando con tu servidor…"), color = ArmorColors.Muted)
        }
    }
}

@Composable
fun LoginScreen(
    host: String, port: String, username: String, password: String, busy: Boolean, message: String?,
    onHost: (String) -> Unit, onPort: (String) -> Unit, onUsername: (String) -> Unit, onPassword: (String) -> Unit,
    onLogin: () -> Unit, canLogin: Boolean, onNodeSetup: () -> Unit, onAbout: () -> Unit,
    /** When the account has the second factor on, the sign-in waits for the code: the code step replaces the fields. */
    challenge: Boolean = false, code: String = "", onCode: (String) -> Unit = {}, onSubmitCode: () -> Unit = {}, onCancelCode: () -> Unit = {},
    /** The address typed is outside the home network and has no https://: the sign-in says why it cannot go on and how to get in from outside. */
    needsSecure: Boolean = false, onUseHttps: () -> Unit = {},
    /** The address typed is a public IP address: it works until the operator changes it, so the sign-in suggests a name. */
    publicIpNote: Boolean = false,
    /** "Remember me" (off by default): keeps the user and the password sealed on this phone. */
    remember: Boolean = false, onRemember: (Boolean) -> Unit = {},
    /** The address for away from home (a name that follows the house, or the VPN), optional: with it the app uses the private address at home and this one on mobile data. */
    awayHost: String = "", awayPort: String = "443", onAwayHost: (String) -> Unit = {}, onAwayPort: (String) -> Unit = {},
    /** The servers whose session is kept on this phone (the house, a workshop, a client): one touch goes back to one of them without typing the password. Shown only while there is one. */
    servers: List<String> = emptyList(), serverInUse: String = "", onPickServer: (String) -> Unit = {},
    /** Reads the QR code that sets up the app (made by Studio): the address and the authority of an installation, without any password. */
    onScanEnrolment: () -> Unit = {},
) {
    var visible by rememberSaveable { mutableStateOf(false) }
    var outsideHelp by rememberSaveable { mutableStateOf(false) }
    if (outsideHelp) OutsideHomeDialog(onDismiss = { outsideHelp = false })
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0A2A33), ArmorColors.Background, ArmorColors.Background)))) {
        IconButton(onClick = onAbout, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)) {
            Icon(Icons.Filled.Info, contentDescription = tr("Acerca de"), tint = ArmorColors.Muted)
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            ArmorLogo(size = 84.dp)
            Spacer(Modifier.height(14.dp))
            Text("A.R.M.O.R.", fontSize = 28.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
            Text(tr("Seguridad de tu perímetro"), color = ArmorColors.Muted, fontSize = 13.sp)
            Spacer(Modifier.height(28.dp))
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (challenge) { SignInCodeStep(code, onCode, busy, Friendly.message(message), onSubmitCode, onCancelCode); return@Column }
                    OutlinedButton(onClick = onScanEnrolment, enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("login-scan-enrolment")) {
                        Icon(Icons.Filled.QrCodeScanner, null); Spacer(Modifier.width(8.dp)); Text(tr("Escanear el código de alta"))
                    }
                    if (servers.isNotEmpty()) {
                        Text(tr("Servidores guardados en este teléfono"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (server in servers) FilterChip(
                                selected = server == serverInUse, onClick = { onPickServer(server) }, enabled = !busy,
                                label = { Text(ServerChoice.label(server), maxLines = 1) }, modifier = Modifier.testTag("login-server-choice"),
                            )
                        }
                        Text(tr("Toca uno para entrar sin escribir la contraseña."), color = ArmorColors.Muted, fontSize = 12.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = host, onValueChange = onHost, modifier = Modifier.weight(1f).testTag("login-server"), singleLine = true,
                            label = { Text(tr("Servidor")) }, placeholder = { Text("192.168.0.50") }, leadingIcon = { Icon(Icons.Filled.Dns, null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        )
                        OutlinedTextField(
                            value = port, onValueChange = { onPort(it.filter(Char::isDigit).take(5)) }, modifier = Modifier.width(96.dp).testTag("login-port"), singleLine = true,
                            label = { Text(tr("Puerto")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = awayHost, onValueChange = onAwayHost, modifier = Modifier.weight(1f), singleLine = true,
                            label = { Text(tr("Fuera de casa (opcional)")) }, placeholder = { Text("https://casa.duckdns.org") }, leadingIcon = { Icon(Icons.Filled.Public, null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        )
                        OutlinedTextField(
                            value = awayPort, onValueChange = { onAwayPort(it.filter(Char::isDigit).take(5)) }, modifier = Modifier.width(96.dp), singleLine = true,
                            label = { Text(tr("Puerto")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    }
                    Text(tr("La app usa la de casa en tu wifi y la de fuera con datos móviles o la VPN; si una no responde, prueba la otra. La de fuera puede dejarse vacía."), color = ArmorColors.Muted, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = username, onValueChange = onUsername, modifier = Modifier.fillMaxWidth().testTag("login-user"), singleLine = true,
                        label = { Text(tr("Usuario")) }, leadingIcon = { Icon(Icons.Filled.Person, null) },
                    )
                    OutlinedTextField(
                        value = password, onValueChange = onPassword, modifier = Modifier.fillMaxWidth().testTag("login-password"), singleLine = true,
                        label = { Text(tr("Contraseña")) }, leadingIcon = { Icon(Icons.Filled.Lock, null) },
                        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = { IconButton(onClick = { visible = !visible }) { Icon(if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = if (visible) tr("Ocultar") else tr("Mostrar")) } },
                    )
                    Row(Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Checkbox) { onRemember(!remember) }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = remember, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Recordarme en este móvil"))
                    }
                    if (needsSecure) {
                        Text(tr("Esa dirección está fuera de tu red: sin una conexión cifrada la app no envía tu contraseña. Escribe https:// delante, o entra primero por la VPN de la casa y usa la dirección privada."), color = ArmorColors.Alert, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onUseHttps) { Text(tr("Usar https")) }
                            TextButton(onClick = { outsideHelp = true }) { Text(tr("¿Cómo entro desde fuera?")) }
                        }
                    } else {
                        if (publicIpNote) Text(tr("Esa es una IP pública: si tu operador la cambia, la app dejará de conectar. Usa un nombre de DNS dinámico (por ejemplo https://casa.duckdns.org)."), color = ArmorColors.Muted, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { outsideHelp = true }, Modifier.align(Alignment.CenterHorizontally)) { Text(tr("¿Cómo entro desde fuera de casa?")) }
                    }
                    Button(onClick = onLogin, enabled = canLogin && !busy, modifier = Modifier.fillMaxWidth().height(52.dp).testTag("login-submit"), shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)) {
                        if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        else Icon(Icons.AutoMirrored.Filled.Login, null)
                        Spacer(Modifier.width(10.dp))
                        Text(if (busy) tr("Conectando…") else tr("Entrar"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Friendly.message(message)?.let {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.ErrorOutline, null, tint = ArmorColors.Alert, modifier = Modifier.size(20.dp))
                            Text(it, color = ArmorColors.Alert, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            FilledTonalButton(onClick = onNodeSetup, shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)) {
                Icon(Icons.Filled.Bluetooth, null)
                Spacer(Modifier.width(8.dp))
                Text(tr("Configurar un nodo"))
            }
            Spacer(Modifier.height(10.dp))
            Text(
                if (remember) tr("Con «Recordarme» el usuario y la contraseña se guardan cifrados en este móvil, solo para este servidor. Quita la marca para olvidarlos al momento.")
                else tr("Tu contraseña no se guarda en el móvil. La sesión sí, cifrada, y se renueva mientras uses la app: no tendrás que volver a entrar salvo que caduque o la cierres."),
                color = ArmorColors.Muted, fontSize = 12.sp, textAlign = TextAlign.Center,
            )
        }
    }
}

/** How to reach the server from outside the home network; the sign-in offers it, because from a phone on 4G the home addresses do not work. */
@Composable
fun OutsideHomeDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ArmorColors.SurfaceRaised,
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Cerrar")) } },
        title = { Text(tr("Entrar desde fuera de casa")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr("Con los datos del móvil las direcciones de casa (192.168…, 10…) no existen. Hay dos formas seguras de llegar al servidor; la contraseña nunca viaja en claro por internet."), style = MaterialTheme.typography.bodyMedium)
                Text(tr("Opción A - VPN (la más segura)"), fontWeight = FontWeight.Bold, color = ArmorColors.Cyan)
                Text(tr("1. En ARMOR Studio, Seguridad, Acceso remoto: crea la VPN y añade este móvil. 2. Instala WireGuard en el móvil, importa la configuración (código QR o fichero) y actívala. 3. Con la VPN activa, vuelve aquí y entra con la dirección privada de la casa, por ejemplo 192.168.0.180."), style = MaterialTheme.typography.bodyMedium)
                Text(tr("Opción B - Dirección pública con https"), fontWeight = FontWeight.Bold, color = ArmorColors.Cyan)
                Text(tr("1. En ARMOR Studio, Seguridad, Acceso remoto: configura el nombre que se actualiza solo (DNS dinámico). 2. Abre en el router el puerto del servidor hacia la casa. 3. Aquí escribe https://tu-nombre y el puerto. La conexión debe ser cifrada: con http:// la app no te deja entrar."), style = MaterialTheme.typography.bodyMedium)
                Text(tr("Si ya hiciste lo de arriba y no entra, comprueba en Studio que el acceso remoto está activo y que el servidor responde dentro de casa."), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted)
            }
        },
    )
}

@Composable
fun ProfileDialog(username: String, server: String, connected: Boolean, watching: Boolean, onWatching: (Boolean) -> Unit, onLogout: () -> Unit, onDismiss: () -> Unit, extra: @Composable () -> Unit = {}) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ArmorColors.SurfaceRaised,
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Cerrar")) } },
        title = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { IconBadge(Icons.Filled.Person, size = 44.dp); Text(tr("Mi cuenta")) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                InfoRow(Icons.Filled.Person, tr("Usuario"), username.ifBlank { "—" })
                InfoRow(Icons.Filled.Dns, tr("Servidor"), server.ifBlank { "—" })
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatusDot(if (connected) ArmorColors.Ok else ArmorColors.Alert, 12.dp)
                    Text(if (connected) tr("Conectado") else tr("Sin conexión"), fontWeight = FontWeight.Medium)
                }
                HorizontalDivider(color = ArmorColors.Outline)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Filled.NotificationsActive, null, tint = ArmorColors.Cyan)
                    Column(Modifier.weight(1f)) { Text(tr("Avisos con la app cerrada")); Text(tr("Te avisa de alertas aunque no la tengas abierta."), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted) }
                    Switch(checked = watching, onCheckedChange = onWatching)
                }
                extra()
                FilledTonalButton(onClick = onLogout, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF3A1319), contentColor = Color(0xFFFFD9DD))) {
                    Icon(Icons.AutoMirrored.Filled.Logout, null)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Cerrar sesión"))
                }
            }
        },
    )
}

@Composable
fun InfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, tint = ArmorColors.Cyan)
        Column { Text(label, style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted); Text(value, fontWeight = FontWeight.Medium) }
    }
}

@Composable
fun AboutDialog(onDismiss: () -> Unit, origin: String = "", role: String = "") {
    val context = androidx.compose.ui.platform.LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ArmorColors.SurfaceRaised,
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Cerrar")) } },
        dismissButton = { TextButton(onClick = { shareDiagnostic(context, origin, role) }) { Text(tr("Compartir diagnóstico")) } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ArmorLogo(size = 72.dp)
                Text("A.R.M.O.R.", fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp)
                Text(trf("Versión %s", BuildConfig.VERSION_NAME), color = ArmorColors.Cyan, style = MaterialTheme.typography.labelLarge)
                Text(
                    tr("Vigila tu perímetro desde el móvil: mira quién se acerca, recibe avisos, controla las luces y las sirenas, y ve tus cámaras en directo."),
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = ArmorColors.Muted,
                )
                HorizontalDivider(color = ArmorColors.Outline)
                AboutFeature(Icons.Filled.Shield, tr("Armar y desarmar"), tr("Con un toque, con confirmación."))
                AboutFeature(Icons.Filled.NotificationsActive, tr("Alarmas"), tr("Avisos claros que confirmas cuando los has visto."))
                AboutFeature(Icons.Filled.Videocam, tr("Cámaras"), tr("Directo, foto, grabación y movimiento de cámara."))
                AboutFeature(Icons.Filled.Sensors, tr("Dispositivos"), tr("Sensores, luces, enchufes, cerraduras y sirenas."))
                AboutFeature(Icons.Filled.Bluetooth, tr("Nodos"), tr("Configura un nodo nuevo por Bluetooth."))
                HorizontalDivider(color = ArmorColors.Outline)
                Text(tr("Hecho por"), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted)
                Text("Electro Hobby 3D", fontWeight = FontWeight.Bold, color = ArmorColors.Cyan)
                Text(tr("Software libre, licencia GPL-3.0."), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted)
                Text(tr("«Compartir diagnóstico» prepara un informe sin contraseñas ni datos privados para quien te ayude; tú eliges con qué aplicación enviarlo."), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted, textAlign = TextAlign.Center)
            }
        },
    )
}

/** Builds the report (see DiagnosticReport) and hands it to the sharing sheet of the phone: nothing is sent by the app itself. */
private fun shareDiagnostic(context: android.content.Context, origin: String, role: String) {
    val power = context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
    val preferences = context.getSharedPreferences("armor-control", android.content.Context.MODE_PRIVATE)
    val info = DiagnosticInfo(
        appVersion = BuildConfig.VERSION_NAME, appCode = BuildConfig.VERSION_CODE, androidRelease = android.os.Build.VERSION.RELEASE.orEmpty(), sdk = android.os.Build.VERSION.SDK_INT,
        device = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim(), language = Tr.language, origin = origin, role = role,
        notificationsAllowed = AlarmNotifier.canNotify(context), batteryUnrestricted = power?.isIgnoringBatteryOptimizations(context.packageName),
        watcherOn = if (preferences.contains("watch")) preferences.getBoolean("watch", false) else null,
        recent = DiagnosticLog.recent(), nowMs = System.currentTimeMillis(),
    )
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_SUBJECT, "A.R.M.O.R. diagnostic report")
        putExtra(android.content.Intent.EXTRA_TEXT, DiagnosticReport.render(info))
    }
    context.startActivity(android.content.Intent.createChooser(send, tr("Compartir diagnóstico")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
private fun AboutFeature(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconBadge(icon, size = 38.dp)
        Column { Text(title, fontWeight = FontWeight.SemiBold); Text(text, style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted) }
    }
}
