package com.descargo.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.Build
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.text.style.TextOverflow
import com.descargo.app.data.Cookies
import com.descargo.app.engine.Presets
import com.descargo.app.data.FolderMode
import com.descargo.app.data.NameTemplate
import com.descargo.app.data.ThemeMode
import com.descargo.app.work.Storage
import com.descargo.app.engine.EngineState
import com.descargo.app.engine.Kind

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val s by vm.settings.collectAsState()
    val engine by vm.engineState.collectAsState()
    var subLangs by remember(s.subLangs) { mutableStateOf(s.subLangs) }
    val sites = remember(vm.screen) { Cookies.loggedInSites() }
    val subs by vm.subscriptions.collectAsState()
    val presetChoices = remember { Presets.all.map { it.label to it.label } }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { vm.exportBackup(it) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { vm.importBackup(it) }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { vm.onFolderPicked(it) }
    var folder by remember(s.folderName) { mutableStateOf(s.folderName) }

    var more by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item { Text("Ajustes", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(16.dp)) }

        // ---------- Lo esencial ----------
        item { Section("Calidad") }
        item {
            Choice(
                "Calidad de video", s.videoHeight,
                listOf(0 to "La mejor posible", 1080 to "Alta (1080p)", 720 to "Media (720p)", 480 to "Baja, ahorra datos (480p)"),
            ) { v -> vm.updateSettings { it.copy(videoHeight = v) } }
        }
        item {
            Choice(
                "Calidad de música (MP3)", s.mp3Kbps,
                listOf(320 to "Alta (320 kbps)", 192 to "Normal (192 kbps)", 128 to "Ahorra espacio (128 kbps)"),
            ) { v -> vm.updateSettings { it.copy(mp3Kbps = v) } }
        }
        item {
            Choice(
                "Al abrir un enlace, mostrar", s.openTab,
                listOf(Kind.VIDEO to "Video", Kind.MP3 to "Música (MP3)", Kind.FLAC to "Música sin pérdida (FLAC)"),
            ) { v -> vm.updateSettings { it.copy(openTab = v) } }
        }

        item { Section("Descargas") }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Dónde se guardan")
                    Text(
                        if (s.treeUri.isNotBlank()) Storage.treeLabel(s.treeUri)
                        else "Música: ${Storage.describeTarget(Kind.MP3)}\nVideos: ${Storage.describeTarget(Kind.VIDEO)}",
                        style = MaterialTheme.typography.bodySmall, color = Muted,
                    )
                }
                TextButton(onClick = { pickFolder.launch(null) }) { Text("Cambiar") }
            }
        }
        item {
            Toggle("Solo con Wi-Fi", "No gasta tus datos móviles: las descargas esperan al Wi-Fi", s.wifiOnly) { v ->
                vm.updateSettings { it.copy(wifiOnly = v) }
            }
        }
        item {
            Toggle("Avisar al copiar un enlace", "Si copias un enlace de video, Descargo te ofrece bajarlo", s.watchClipboard) { v ->
                vm.updateSettings { it.copy(watchClipboard = v) }
            }
        }
        item {
            Toggle(
                "Descarga rápida al compartir",
                "Al compartir un enlace con Descargo, baja directo sin preguntar el formato",
                s.quickShare,
            ) { v -> vm.updateSettings { it.copy(quickShare = v) } }
        }
        if (s.quickShare) {
            item { Choice("   Formato para YouTube", s.presetYouTube, presetChoices) { v -> vm.updateSettings { it.copy(presetYouTube = v) } } }
            item { Choice("   Formato para TikTok, Instagram, Facebook y X", s.presetShort, presetChoices) { v -> vm.updateSettings { it.copy(presetShort = v) } } }
            item { Choice("   Formato para otros sitios", s.presetOther, presetChoices) { v -> vm.updateSettings { it.copy(presetOther = v) } } }
        }

        item { Section("Música") }
        item {
            Toggle(
                "Nombre, artista y portada correctos",
                "Corrige el título y agrega álbum, año, portada y letra buscando la canción en internet",
                s.autoTags,
            ) { v -> vm.updateSettings { it.copy(autoTags = v) } }
        }
        item {
            Toggle("Mismo volumen en todas", "Evita que unas canciones suenen más fuerte que otras", s.normalize) { v ->
                vm.updateSettings { it.copy(normalize = v) }
            }
        }

        item { Section("Videos") }
        item {
            Toggle(
                "Saltar publicidad dentro del video",
                "En YouTube, quita las partes donde el creador promociona marcas o pide suscribirse",
                s.sponsorBlock,
            ) { v -> vm.updateSettings { it.copy(sponsorBlock = v) } }
        }
        item {
            Toggle("Agregar subtítulos", "Si el video los tiene, quedan dentro del archivo (español e inglés)", s.embedSubs) { v ->
                vm.updateSettings { it.copy(embedSubs = v) }
            }
        }

        item { Section("Cuentas") }
        item {
            Toggle(
                "Usar mis cuentas",
                "Para videos privados o con límite de edad. Entra a tu cuenta en el Navegador. " +
                    (if (sites.isNotEmpty()) "Sesión iniciada en: ${sites.joinToString()}." else "Aún no entraste a ninguna."),
                s.useCookies,
            ) { v -> vm.updateSettings { it.copy(useCookies = v) } }
        }
        if (sites.isNotEmpty()) item {
            TextButton(onClick = vm::clearSession, modifier = Modifier.padding(horizontal = 8.dp)) { Text("Cerrar todas las sesiones") }
        }

        if (subs.isNotEmpty()) {
            item { Section("Canales que sigues") }
            items(subs, key = { it.id }) { sub ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(sub.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val last = if (sub.lastCheck > 0) "revisado ${formatDate(sub.lastCheck)}" else "sin revisar"
                        Text("${sub.presetLabel} · $last", style = MaterialTheme.typography.bodySmall, color = Muted)
                        sub.lastError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Primary, maxLines = 2) }
                    }
                    TextButton(onClick = { vm.unsubscribe(sub.id) }) { Text("Dejar de seguir", color = Muted) }
                }
            }
            item {
                Choice("Buscar videos nuevos cada", s.subsIntervalH, listOf(1, 3, 6, 12, 24).map { it to if (it == 1) "1 hora" else "$it horas" }) { v ->
                    vm.updateSettings { it.copy(subsIntervalH = v) }
                }
            }
            item { TextButton(onClick = vm::checkSubscriptionsNow, modifier = Modifier.padding(horizontal = 8.dp)) { Text("Buscar ahora") } }
        }

        item { Section("Apariencia") }
        item {
            Choice("Tema", s.theme, ThemeMode.entries.map { it to it.label }) { v -> vm.updateSettings { it.copy(theme = v) } }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) item {
            Toggle("Colores de mi fondo de pantalla", "La app toma los colores de tu fondo", s.dynamicColor) { v ->
                vm.updateSettings { it.copy(dynamicColor = v) }
            }
        }

        item { Section("Acerca de") }
        item {
            val engineText = when (val e = engine) {
                is EngineState.Ready -> "Motor de descargas al día (${e.version ?: "?"})"
                is EngineState.Updating -> "Actualizando motor de descargas…"
                EngineState.Starting -> "Iniciando motor de descargas…"
                is EngineState.Failed -> "El motor de descargas falló"
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Descargo ${com.descargo.app.data.Updater.currentVersion(LocalContext.current)}")
                    Text(engineText, style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                TextButton(onClick = { vm.checkForUpdate(manual = true); vm.updateEngine() }, enabled = engine is EngineState.Ready) {
                    Text("Buscar actualización")
                }
            }
        }

        // ---------- Más opciones (cerrado) ----------
        item {
            Row(
                Modifier.fillMaxWidth().clickable { more = !more }.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Más opciones", color = Primary, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(if (more) "Ocultar" else "Mostrar", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (more) {
            item {
                Choice("Descargas al mismo tiempo", s.maxConcurrent, (1..5).map { it to if (it == 1) "1 a la vez" else "$it a la vez" }) { v ->
                    vm.updateSettings { it.copy(maxConcurrent = v) }
                }
            }
            item {
                Choice(
                    "Limitar velocidad", s.rateLimit,
                    listOf("" to "Sin límite", "500K" to "Lenta (500 KB/s)", "1M" to "1 MB/s", "2M" to "2 MB/s", "5M" to "5 MB/s"),
                ) { v -> vm.updateSettings { it.copy(rateLimit = v) } }
            }
            item {
                Choice("Nombre de los archivos", s.nameTemplate, NameTemplate.entries.map { it to it.label }) { v ->
                    vm.updateSettings { it.copy(nameTemplate = v) }
                }
            }
            item {
                Toggle("Separar por sitio", "Una carpeta para cada sitio, ej. Música/YouTube", s.bySite) { v ->
                    vm.updateSettings { it.copy(bySite = v) }
                }
            }
            if (s.treeUri.isNotBlank()) {
                item {
                    Row(Modifier.padding(horizontal = 8.dp)) {
                        TextButton(onClick = vm::countMovable, enabled = !vm.moving) {
                            Text(if (vm.moving) "Moviendo…" else "Mover descargas anteriores aquí")
                        }
                        TextButton(onClick = vm::useDefaultFolder) { Text("Volver a la carpeta normal", color = Muted) }
                    }
                }
            } else {
                item {
                    Choice("Carpeta normal", s.folderMode, FolderMode.entries.map { it to it.label }) { v ->
                        vm.updateSettings { it.copy(folderMode = v) }
                    }
                }
                item {
                    OutlinedTextField(
                        value = folder,
                        onValueChange = { folder = it; vm.updateSettings { st -> st.copy(folderName = it) } },
                        label = { Text("Nombre de la carpeta") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }
            item {
                Toggle("Marcar capítulos en videos", "Si el video tiene capítulos, puedes saltar entre ellos en el reproductor", s.chapters) { v ->
                    vm.updateSettings { it.copy(chapters = v) }
                }
            }
            if (s.embedSubs) {
                item {
                    Toggle("Subtítulos automáticos", "Usar los que genera YouTube cuando no hay otros", s.autoSubs) { v ->
                        vm.updateSettings { it.copy(autoSubs = v) }
                    }
                }
                item {
                    OutlinedTextField(
                        value = subLangs,
                        onValueChange = { subLangs = it; vm.updateSettings { st -> st.copy(subLangs = it) } },
                        label = { Text("Idiomas de subtítulos (es = español, en = inglés)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }
            item {
                Toggle(
                    "Motor en versión de prueba",
                    "Recibe arreglos antes cuando un sitio deja de funcionar; puede ser menos estable",
                    s.nightlyEngine,
                ) { v -> vm.updateSettings { it.copy(nightlyEngine = v) } }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Copia de seguridad")
                        Text("Ajustes, biblioteca y canales (no los archivos)", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    TextButton(onClick = { exportLauncher.launch("descargo-respaldo.json") }) { Text("Guardar") }
                    TextButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) {
                        Text("Restaurar")
                    }
                }
            }
            item { Note("Descargo usa yt-dlp, ffmpeg y youtubedl-android (licencia GPL-3.0).") }
        }
    }
}

@Composable
private fun Section(title: String) {
    Column {
        HorizontalDivider(color = Divider, modifier = Modifier.padding(top = 8.dp))
        Text(title, color = Primary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp))
    }
}

@Composable
private fun Toggle(title: String, desc: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Switch(checked = value, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = Primary))
    }
}

@Composable
private fun <T> Choice(title: String, value: T, options: List<Pair<T, String>>, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(title)
        Text(options.firstOrNull { it.first == value }?.second ?: "$value", style = MaterialTheme.typography.bodySmall, color = Muted)
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (v, label) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onSelect(v); open = false }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = v == value, onClick = { onSelect(v); open = false })
                        Text(label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Cerrar") } },
    )
}
