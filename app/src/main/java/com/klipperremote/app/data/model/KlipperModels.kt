package com.klipperremote.app.data.model

data class TemperatureInfo(
    val name: String,
    val current: Float,
    val target: Float,
    val power: Float = 0f
)

data class KlipperConfig(
    val host: String = "",
    val port: Int = 7125,
    val username: String = "",
    val password: String = "",
    val apiKey: String = ""
)

/**
 * Ein gespeicherter Drucker mit eigener Verbindung und Webcam-Liste. Ermöglicht das
 * Verwalten mehrerer Drucker; der aktuell ausgewählte Drucker bestimmt die aktive
 * Verbindung ([KlipperConfig]) und die angezeigten Webcams.
 */
data class PrinterProfile(
    val id: String,
    val name: String = "Drucker",
    val host: String = "",
    val port: Int = 7125,
    val username: String = "",
    val password: String = "",
    val apiKey: String = "",
    val webcams: List<WebcamConfig> = emptyList()
) {
    fun toKlipperConfig() = KlipperConfig(
        host = host, port = port, username = username, password = password, apiKey = apiKey
    )
}

/**
 * Zentrale App-/Verbindungseinstellungen: steuern, wie viele Anfragen gleichzeitig
 * laufen dürfen und in welchen Intervallen Daten abgerufen werden. Über die
 * Sektion "App Konfiguration" in den Einstellungen veränderbar.
 */
data class AppConfig(
    // Maximale Anzahl gleichzeitig laufender API-Anfragen.
    val maxConcurrentConnections: Int = 1,
    // Intervall der Temperaturabfrage (Vordergrund), in Sekunden.
    val tempIntervalSec: Int = 2,
    // Intervall der übrigen Hintergrunddaten (Vordergrund), in Sekunden.
    val backgroundIntervalSec: Int = 4,
    // Intervall der Power-Geräte-Abfrage (Vordergrund), in Sekunden.
    val powerIntervalSec: Int = 15,
    // Intervall der Benachrichtigungsabfrage, wenn die App im Hintergrund ist, in Sekunden.
    val notifyIntervalSec: Int = 10,
    // Y-Achsen-Bereich des Temperaturverlaufsgraphen in °C.
    val tempGraphMinCelsius: Int = 10,
    val tempGraphMaxCelsius: Int = 300
)

data class KlipperTemperaturesResponse(
    val result: TemperaturesResult?
)

data class TemperaturesResult(
    val status: Map<String, TemperatureStatus>?
)

data class TemperatureStatus(
    val temperature: Float = 0f,
    val target: Float = 0f,
    val power: Float = 0f
)

data class SetTemperatureRequest(
    val method: String,
    val params: Map<String, Any>,
    val id: Int = 1
)

data class PrinterStatusInfo(
    val state: String = "offline",
    val message: String = ""
)

enum class WebcamStreamType(val label: String) {
    MJPEG("MJPEG"),
    WEBRTC("WebRTC"),
    HLS("HLS"),
    CAMERA_STREAMER("Cam-Streamer")
}

data class WebcamConfig(
    val name: String = "cam 1",
    val customUrl: String = "",
    val snapshotUrl: String = "",
    val streamType: WebcamStreamType = WebcamStreamType.MJPEG,
    val fps: Int = 15,
    val rotate: Int = 0,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val stunServer: String = "stun:stun.l.google.com:19302",
    val iceUsername: String = "",
    val icePassword: String = "",
    // Separater Webcam-Port (0 = Moonraker-Port als Fallback)
    val webcamPort: Int = 0,
    // Ob der Moonraker-API-Key als ?apikey= an die Webcam-URLs angehängt wird
    val appendApiToken: Boolean = true
) {
    /** Effektiver Port: webcamPort wenn gesetzt, sonst Moonraker-Port */
    private fun effectivePort(moonrakerPort: Int) = if (webcamPort > 0) webcamPort else moonrakerPort

    /** Hängt den API-Key mit dem richtigen Separator an (? falls noch keine Query vorhanden, sonst &) */
    private fun appendKey(url: String, apiKey: String): String {
        if (apiKey.isBlank()) return url
        val separator = if (url.contains("?")) "&" else "?"
        return "$url${separator}apikey=$apiKey"
    }

    /** Normalisiert einen Nutzer-Pfad: alles außer einer vollen http(s)-URL bekommt ein führendes "/" */
    private fun normalizePath(path: String): String {
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        return if (path.startsWith("/")) path else "/$path"
    }

    fun resolveSnapshotUrl(host: String, moonrakerPort: Int = 7125, apiKey: String = ""): String {
        val snap = normalizePath(snapshotUrl.ifBlank { return "" })
        val ePort = effectivePort(moonrakerPort)
        val effectiveKey = if (appendApiToken) apiKey else ""
        return if (snap.startsWith("/")) {
            appendKey("http://$host:$ePort$snap", effectiveKey)
        } else {
            appendKey(snap, effectiveKey)
        }
    }

    fun resolveStreamUrl(host: String, moonrakerPort: Int = 7125, apiKey: String = ""): String {
        val ePort = effectivePort(moonrakerPort)
        val effectiveKey = if (appendApiToken) apiKey else ""
        if (customUrl.isNotBlank()) {
            val normalized = normalizePath(customUrl)
            return if (normalized.startsWith("/")) {
                // Relativer Pfad → host:effectivePort + Pfad + API-Key
                appendKey("http://$host:$ePort$normalized", effectiveKey)
            } else {
                // Absolute URL (Rückwärtskompatibilität) → unverändert + API-Key
                appendKey(normalized, effectiveKey)
            }
        }
        if (host.isBlank()) return ""
        return when (streamType) {
            WebcamStreamType.MJPEG -> appendKey("http://$host:$ePort/webcam/stream", effectiveKey)
            WebcamStreamType.WEBRTC -> appendKey("http://$host:$ePort/webcam/webrtc", effectiveKey)
            WebcamStreamType.HLS -> appendKey("http://$host:$ePort/webcam/hls/stream.m3u8", effectiveKey)
            WebcamStreamType.CAMERA_STREAMER -> appendKey("http://$host:$ePort/webcam/stream", effectiveKey)
        }
    }
}

data class PrintFile(
    val filename: String,
    val modified: Long = 0L,
    val size: Long = 0L,
    val printDuration: Float = 0f
)

// Ein fertig gerendertes Zeitraffer-Video (moonraker-timelapse Plugin)
data class Timelapse(
    val path: String,          // Moonraker-Pfad inkl. Root, z. B. "timelapse/x.mp4" oder "gcodes/Time-lapse-Video/x.mp4"
    val modified: Long = 0L,
    val size: Long = 0L
) {
    val filename: String get() = path.substringAfterLast('/')
}

data class KlipperPosition(
    val x: Float? = null,
    val y: Float? = null,
    val z: Float? = null
)

data class PowerDevice(
    val name: String,
    val status: String // "on", "off", "error"
)

enum class MoveType { TRAVEL, PRINT, INFILL, SUPPORT }

data class GCodeSegment(
    val x1: Float, val y1: Float,
    val x2: Float, val y2: Float,
    val moveType: MoveType
)

data class GCodeLayer(
    val zHeight: Float,
    val segments: List<GCodeSegment>
)

data class GcodeMetadata(
    val thumbnailUrl: String? = null,
    val estimatedTime: Int? = null  // seconds
)

data class ConfigFile(
    val path: String,          // relativer Pfad inkl. Unterverzeichnisse
    val modified: Long = 0L,
    val size: Long = 0L
) {
    val filename: String get() = path.substringAfterLast('/')
    val directory: String get() = path.substringBeforeLast('/', "")
}

// Eine zum Backup vorbereitete Konfigurationsdatei (Inhalt bereits geladen)
data class BackupConfigFile(
    val name: String,      // reiner Dateiname
    val content: String    // Dateiinhalt
)

data class CrownestCam(
    val name: String,
    val port: Int,
    val mode: String  // "ustreamer" | "camera-streamer"
)

data class PrintStats(
    val filename: String = "",
    val printDuration: Float = 0f,       // Sekunden aktiver Druckzeit
    val progress: Float = 0f,            // 0.0–1.0
    val filamentUsed: Float = 0f,        // mm
    val currentLayer: Int? = null,
    val totalLayers: Int? = null,
    val maxVelocity: Float? = null,      // mm/s aus toolhead.max_velocity
    val volumetricFlow: Float? = null,   // mm³/s (null = nicht verfügbar)
    val speedFactor: Float = 1f,         // Geschwindigkeitsfaktor (1.0 = 100 %)
    val extrudeFactor: Float = 1f,       // Extrusionsfaktor (1.0 = 100 %)
    val message: String = ""             // Klipper-Statusmeldung (z. B. Abbruch-/Fehlergrund)
)

/**
 * Gebündelter Drucker-Status für die Statusanzeige oben in der App. Wird während
 * eines Drucks mit EINER einzigen printer.objects.query-Anfrage befüllt
 * (Temperaturen + Position + Druckfortschritt + Druckstatistik + Tuning), um die
 * Anzahl der API-Anfragen an Moonraker zu minimieren.
 */
data class PrinterSnapshot(
    val temperatures: List<TemperatureInfo> = emptyList(),
    val printerState: String = "offline",
    // Unveränderter Klipper-print_stats.state (standby|printing|paused|complete|cancelled|error),
    // im Gegensatz zu printerState, das complete/cancelled auf "ready" abbildet.
    val rawState: String = "",
    val position: KlipperPosition = KlipperPosition(),
    val printProgress: Float? = null,
    val printSpeedMmPerSec: Float? = null,
    val printStats: PrintStats? = null,
    val tuningData: TuningData = TuningData(),
    val mmuData: MmuData = MmuData()
)

data class ConsoleEntry(
    val message: String,
    val time: Double = 0.0,     // Unix-Zeit (Sekunden) der Meldung
    val type: String = "response" // "command" (gesendeter Befehl) | "response" (Antwort)
)

data class FanInfo(
    val keyName: String,       // Klipper-interner Name, z. B. "heater_fan"
    val displayName: String,   // Anzeigename, z. B. "Heater Fan"
    val speedPercent: Int      // 0–100
)

data class TuningData(
    val speedFactor: Int = 100,
    val extrudeFactor: Int = 100,
    val partCoolingFan: Int = 0,
    val fans: List<FanInfo> = emptyList()
)

// Ein einzelnes Gate (Spule) eines Multi-Filament-Systems (z. B. Anycubic ACE)
data class MmuGateInfo(
    val index: Int,
    val filamentName: String = "",
    val material: String = "",
    val colorHex: String = "",  // "RRGGBBAA" (Klipper-mmu-Format) oder leer wenn unbekannt
    val temperature: Int = 0    // empfohlene Drucktemperatur in °C
)

// Status des Trockners einer Multi-Filament-Einheit (z. B. Anycubic ACE)
data class MmuDryerInfo(
    val status: String = "stop",   // "stop" | "drying" | "heater_err"
    val currentTemp: Int = 0,
    val targetTemp: Int = 0,
    val remainingMinutes: Int = 0,
    val humidity: Int = 0
)

// Gebündelter Status eines Multi-Filament-Systems (MMU, z. B. Anycubic ACE mit 4 Gates)
data class MmuData(
    val available: Boolean = false,
    val activeGate: Int = -1,
    val gates: List<MmuGateInfo> = emptyList(),
    val dryer: MmuDryerInfo = MmuDryerInfo()
)

// Treiber-Einstellungen einer Achse (aus Klipper configfile-Settings gelesen)
data class AxisDriver(
    val axis: String,                  // "X", "Y", "Z"
    val stepperName: String,           // Klipper-Sektion, z. B. "stepper_x"
    val driverType: String = "",       // z. B. "tmc2209" (leer = kein TMC-Treiber erkannt)
    val runCurrent: Float? = null,     // Lauf-Strom in A (live setzbar)
    val holdCurrent: Float? = null,    // Halte-Strom in A (live setzbar)
    val microsteps: Int? = null,       // Microsteps (nur Info – Neustart nötig)
    val rotationDistance: Float? = null // Rotation-Distance in mm (nur Info – Neustart nötig)
)

data class DriverSettings(
    val axes: List<AxisDriver> = emptyList()
)

// Zu speichernde Änderung einer Achse. Jedes Feld != null bedeutet "diesen Wert setzen".
// runCurrent/holdCurrent werden live via SET_TMC_CURRENT angewendet, rotationDistance live
// via SET_ROTATION_DISTANCE. Alle Werte werden zusätzlich in die Config geschrieben.
// microsteps und rotationDistance erfordern einen FIRMWARE_RESTART, damit sie greifen.
data class DriverEdit(
    val stepperName: String,
    val driverType: String = "",
    val runCurrent: Float? = null,
    val holdCurrent: Float? = null,
    val microsteps: Int? = null,
    val rotationDistance: Float? = null
) {
    val needsRestart: Boolean get() = microsteps != null || rotationDistance != null
}

// ── Routinen ───────────────────────────────────────────────────────────────────

const val BLOCK_POWER  = "power"
const val BLOCK_DELAY  = "delay"
const val BLOCK_HOME   = "home"
const val BLOCK_ZTILT  = "ztilt"
const val BLOCK_GOTO   = "goto"
const val BLOCK_MACRO  = "macro"

/**
 * Flache Darstellung eines Routine-Bausteins (JSON-serialisierbar via Gson).
 * Das Feld [type] bestimmt, welche anderen Felder ausgewertet werden.
 */
data class RoutineBlockData(
    val type: String        = BLOCK_DELAY,
    val deviceName: String? = null,
    val turnOn: Boolean     = true,
    val seconds: Float      = 1f,
    val axes: String        = "XYZ",
    val x: Float?           = null,
    val y: Float?           = null,
    val z: Float?           = null,
    val feedrate: Int       = 3000,
    val command: String?    = null
)

data class RoutineData(
    val id: String                  = java.util.UUID.randomUUID().toString(),
    val name: String                = "Routine",
    val blocks: List<RoutineBlockData> = emptyList()
)
