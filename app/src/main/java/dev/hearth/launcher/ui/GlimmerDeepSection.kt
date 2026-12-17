package dev.hearth.launcher.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.hearth.launcher.data.ShizukuBridge
import android.content.Intent
import android.provider.Settings
import dev.hearth.launcher.system.GlimmerDeep
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * ZENITH 22.1, "Tiefer im System" in Glimmer's settings: what Glimmer can do with Shizuku (the rights of ADB, no root) – set itself up
 * in one tap, stay switched on, and take over from the system's own banners. See [GlimmerDeep].
 */
@Composable
internal fun GlimmerDeepSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf(ShizukuBridge.status(context)) }
    var canWrite by remember { mutableStateOf(GlimmerDeep.canWriteSecure(context)) }
    var keep by remember { mutableStateOf(GlimmerDeep.keepAlive(context)) }
    var quiet by remember { mutableStateOf(GlimmerDeep.bannersOff(context)) }
    var report by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var startReport by remember { mutableStateOf<String?>(null) }
    // The Samsung Now Bar: the settings of this phone that look like its switches (null = not looked yet).
    var nowBar by remember { mutableStateOf<List<GlimmerDeep.NowBarSetting>?>(null) }
    var searching by remember { mutableStateOf(false) }
    // (Shizuku is started and allowed outside this screen: looked at again every second while it is open.)
    LaunchedEffect(Unit) {
        while (true) {
            status = ShizukuBridge.status(context)
            canWrite = GlimmerDeep.canWriteSecure(context)
            quiet = GlimmerDeep.bannersOff(context)
            delay(1000)
        }
    }
    val ready = status == ShizukuBridge.Status.Ready

    Section("Tiefer im System (Shizuku)") {
        Note(
            "Mit Shizuku (den Rechten von ADB, ohne Root) richtet sich Glimmer selbst ein, bleibt eingeschaltet und übernimmt die Banner des Systems. " +
                "Shizuku brauchst du nur einmal zum Einrichten: Danach hat Glimmer das Recht selbst, auch nach einem Neustart.",
        )
        ActionRow(
            label = when (status) {
                ShizukuBridge.Status.NotInstalled -> "Shizuku installieren"
                ShizukuBridge.Status.NotRunning -> "Shizuku starten"
                ShizukuBridge.Status.NoPermission -> "Shizuku: Erlaubnis geben"
                ShizukuBridge.Status.Ready -> "Shizuku ist bereit"
            },
            description = when (status) {
                ShizukuBridge.Status.NotInstalled -> "Die App Shizuku fehlt – öffnet ihre Seite"
                ShizukuBridge.Status.NotRunning -> "Shizuku ist installiert, läuft aber nicht (nach jedem Neustart einmal über „Kabelloses Debugging“ starten)"
                ShizukuBridge.Status.NoPermission -> "Shizuku läuft; Glimmer darf es noch nicht benutzen"
                ShizukuBridge.Status.Ready -> if (canWrite) "Glimmer hat auch das Recht, sich selbst einzuschalten" else "Tippe unten auf „Alles einrichten“"
            },
        ) {
            when (status) {
                ShizukuBridge.Status.NoPermission -> ShizukuBridge.requestPermission()
                ShizukuBridge.Status.Ready -> Unit
                else -> ShizukuBridge.openApp(context)
            }
        }
        if (ready) {
            ActionRow(
                label = if (busy) "Richte ein …" else "Alles einrichten",
                description = report
                    ?: "Schaltet Glimmers Bedienungshilfe und den Zugriff auf Benachrichtigungen ein, nimmt Glimmer vom Akkusparen aus und gibt ihm seine Berechtigungen – ohne den Weg durch die Einstellungen",
            ) {
                if (!busy) {
                    busy = true
                    scope.launch {
                        val steps = GlimmerDeep.setUp(context)
                        val failed = steps.filterNot { it.ok }
                        report = if (failed.isEmpty()) {
                            "Fertig: alles ist eingeschaltet"
                        } else {
                            "Nicht gelungen: " + failed.joinToString(", ") { it.name } + ". Der Rest ist eingeschaltet"
                        }
                        canWrite = GlimmerDeep.canWriteSecure(context)
                        busy = false
                    }
                }
            }
        }
        if (canWrite) {
            SwitchRow(
                label = "Glimmer eingeschaltet halten",
                description = "Schaltet Android Glimmers Bedienungshilfe ab (nach einem Absturz, einem Update oder vom Akkusparen), schaltet Glimmer sie beim nächsten Start von selbst wieder ein. Aus: du schaltest sie wie bisher von Hand ein",
                checked = keep,
            ) { v ->
                GlimmerDeep.setKeepAlive(context, v)
                keep = v
            }
        }
        if (ready) {
            ActionRow(
                label = "Shizuku nach dem Neustart selbst starten lassen",
                description = startReport
                    ?: "Gibt Shizuku das Recht, sich nach einem Neustart über das kabellose Debugging wieder zu starten (nötig: neuere Shizuku-Version und WLAN)",
            ) {
                scope.launch {
                    startReport = if (ShizukuBridge.letShizukuStartItself()) {
                        "Shizuku darf sich jetzt selbst starten – in Shizuku dazu „Beim Start von Android starten“ einschalten"
                    } else {
                        "Das hat nicht geklappt – Shizuku ist zu alt oder verweigert es"
                    }
                }
            }
        }
        if (canWrite || ready) {
            SwitchRow(
                label = "Banner des Systems aus",
                description = "Neue Nachrichten schieben sich nicht mehr von oben ins Bild – nur die Insel meldet sie, wie beim iPhone. Gilt für das ganze Handy; ausgeschaltet ist alles wie vorher. Nicht jedes Handy hält sich daran",
                checked = quiet,
            ) { v ->
                scope.launch {
                    if (GlimmerDeep.setBannersOff(context, v)) quiet = GlimmerDeep.bannersOff(context)
                }
            }
        }
    }

    // Samsung: the Now Bar. Glimmer shows what it shows (music, timers, calls, navigation …); removing it is up to Samsung's settings.
    if (GlimmerDeep.isSamsung()) {
        Section("Samsung Now Bar") {
            Note(
                "Glimmer zeigt dieselben Dinge wie die Now Bar (Musik, Timer, Anrufe, Navigation, Fortschritte), weil beide aus denselben Benachrichtigungen kommen. " +
                    "Verschwinden lassen kann eine App die Now Bar aber nicht: Samsung hat dafür keinen Hauptschalter – sie geht nur Kategorie für Kategorie aus, unter " +
                    "Einstellungen → Sperrbildschirm und AOD → Now Bar → Mehr anzeigen.",
            )
            ActionRow(
                label = "Einstellungen öffnen",
                description = "Dort die Kategorien der Now Bar ausschalten, die Glimmer schon zeigt",
            ) {
                runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            if (ready) {
                ActionRow(
                    label = if (searching) "Suche …" else "Nach Now-Bar-Schaltern suchen (Test)",
                    description = when (val list = nowBar) {
                        null -> "Sucht in den Einstellungen dieses Handys nach Schaltern, die wie die der Now Bar heißen. Samsung beschreibt sie nirgends – ob einer wirkt, siehst du beim Ausprobieren"
                        else -> if (list.isEmpty()) "Nichts gefunden – auf diesem Handy gibt es keinen solchen Schalter, den eine App ändern könnte" else "${list.size} gefunden, unten zum Ausprobieren"
                    },
                ) {
                    if (!searching) {
                        searching = true
                        scope.launch {
                            nowBar = GlimmerDeep.findNowBar()
                            searching = false
                        }
                    }
                }
                nowBar.orEmpty().forEach { setting ->
                    SwitchRow(
                        label = setting.key,
                        description = "Einstellung von Samsung (${setting.namespace}) – Glimmer weiß nicht, was genau sie macht; zurückschalten stellt sie wieder her",
                        checked = setting.value == "1",
                    ) { v ->
                        scope.launch {
                            if (GlimmerDeep.setNowBar(setting, v)) nowBar = GlimmerDeep.findNowBar()
                        }
                    }
                }
            }
        }
    }
}
