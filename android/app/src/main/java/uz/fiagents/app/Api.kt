package uz.fiagents.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Server bilan aloqa: fi-bot (kirish kodi) va fi-ring (qo'ng'iroqlar). Pullik xizmat yo'q. */
object Api {
    private const val BASE = "https://bxymbjigkvdeenqqgxot.supabase.co/functions/v1"
    const val BOT = "$BASE/fi-bot?action=mobile"
    const val RING = "$BASE/fi-ring"
    const val APP_URL = "https://ilxomovcfo-rgb.github.io/fi-ofis/app/"

    class Relogin : Exception("Ulanish eskirgan. Botdan yangi kod oling.")

    fun post(url: String, body: JSONObject): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.doOutput = true
            c.useCaches = false
            c.setRequestProperty("content-type", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else (c.errorStream ?: c.inputStream)
            val txt = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val j = try {
                JSONObject(txt)
            } catch (e: Exception) {
                throw Exception("Server javob bermadi ($code)")
            }
            if (j.optBoolean("relogin")) throw Relogin()
            if (!j.optBoolean("ok")) throw Exception(j.optString("error", "Xato"))
            return j
        } finally {
            c.disconnect()
        }
    }

    /** Botdagi «📱 Ilova» bergan 6 belgili kod → qurilma tokeni. */
    fun login(code: String): String {
        val j = post(BOT, JSONObject().put("op", "login").put("code", code).put("name", "Android ilova (APK)"))
        val t = j.optString("token", "")
        if (t.isEmpty()) throw Exception("Server token bermadi")
        return t
    }

    fun rings(token: String): JSONArray =
        post(RING, JSONObject().put("op", "rings").put("token", token)).optJSONArray("rings") ?: JSONArray()

    fun ringSet(token: String, id: Long, holat: String) {
        post(RING, JSONObject().put("op", "ring_set").put("token", token).put("id", id).put("holat", holat))
    }
}
