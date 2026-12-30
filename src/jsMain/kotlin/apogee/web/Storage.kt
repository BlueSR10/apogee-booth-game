package apogee.web

import apogee.booth.Entry
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
class Settings(
    var volume: Double = 0.7,
    var music: Boolean = true,
    var reduceMotion: Boolean = false,
    var safePalette: Boolean = false,
    var goal: Long = 60000L,
    var courseMode: Int = -1,
    var attract: Boolean = true,
    var publicUrl: String = "",
    var singleDevice: Boolean = true,
    var toggleInput: Boolean = false,
    var pin: String = "",
)

@Serializable
class StoreData(
    var entries: MutableList<Entry> = ArrayList(),
    var ascent: Long = 0L,
    var ascentDay: Int = 0,
    var rounds: Int = 0,
    var aborted: Int = 0,
    var cycleSecondsTotal: Long = 0L,
    var cycles: Int = 0,
    var cycleMax: Long = 0L,
    var rejected: Int = 0,
    var operatorDenied: Int = 0,
    var houseOverrides: MutableMap<Int, String> = HashMap(),
)

/** localStorage-backed persistence. Everything stays on the machine; no server is involved. */
object Persist {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private const val SETTINGS = "apogee.settings.v1"
    private const val STORE = "apogee.store.v1"

    private fun get(key: String): String? = js("window.localStorage.getItem")(key).unsafeCast<String?>().let { it }
    private fun put(key: String, v: String) {
        try {
            js("window.localStorage.setItem")(key, v)
        } catch (e: dynamic) {
            console.warn("storage full or blocked")
        }
    }

    fun loadSettings(): Settings = try {
        get(SETTINGS)?.let { json.decodeFromString<Settings>(it) } ?: Settings()
    } catch (e: Throwable) {
        Settings()
    }

    fun saveSettings(s: Settings) = put(SETTINGS, json.encodeToString(s))

    fun loadStore(): StoreData = try {
        get(STORE)?.let { json.decodeFromString<StoreData>(it) } ?: StoreData()
    } catch (e: Throwable) {
        StoreData()
    }

    fun saveStore(s: StoreData) = put(STORE, json.encodeToString(s))

    fun exportJson(s: StoreData): String = json.encodeToString(s)
    fun importJson(text: String): StoreData? = try {
        json.decodeFromString<StoreData>(text)
    } catch (e: Throwable) {
        null
    }
}

fun nowMs(): Double = js("Date.now()").unsafeCast<Double>()

/** Local calendar day number, used to rotate the course of the day. */
fun dayNumber(): Int {
    val d = js("new Date()")
    return ((d.getFullYear() as Number).toInt() * 372) + ((d.getMonth() as Number).toInt() * 31) + (d.getDate() as Number).toInt()
}
