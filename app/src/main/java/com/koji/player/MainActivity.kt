package com.koji.player

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

data class Channel(val name: String, val url: String)

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val channels = mutableListOf<Channel>()
    private lateinit var playerView: PlayerView
    private lateinit var player: ExoPlayer
    private lateinit var listBox: LinearLayout
    private lateinit var status: TextView
    private lateinit var m3uInput: EditText
    private lateinit var hostInput: EditText
    private lateinit var userInput: EditText
    private lateinit var passInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(12, 14, 20)
        window.navigationBarColor = Color.rgb(12, 14, 20)
        player = ExoPlayer.Builder(this).build()
        buildScreen()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 18, 16, 12)
            setBackgroundColor(Color.rgb(12, 14, 20))
        }
        val title = TextView(this).apply {
            text = "KOJI PLAYER PRO"
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 14)
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        root.addView(title)
        playerView = PlayerView(this).apply {
            player = this@MainActivity.player
            useController = true
        }
        root.addView(playerView, LinearLayout.LayoutParams(-1, 210))
        status = TextView(this).apply {
            text = "أضف قائمة M3U أو بيانات Xtream الخاصة بك"
            textSize = 13f
            setTextColor(Color.LTGRAY)
            setPadding(4, 10, 4, 10)
        }
        root.addView(status)
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val m3uTitle = sectionTitle("إضافة قائمة M3U")
        content.addView(m3uTitle)
        m3uInput = edit("رابط ملف M3U")
        content.addView(m3uInput)
        content.addView(actionButton("تحميل M3U") { loadM3u(m3uInput.text.toString().trim()) })
        content.addView(sectionTitle("اتصال Xtream Codes"))
        hostInput = edit("رابط السيرفر مثال https://server:port")
        userInput = edit("اسم المستخدم")
        passInput = edit("كلمة المرور").apply { inputType = 129 }
        content.addView(hostInput)
        content.addView(userInput)
        content.addView(passInput)
        content.addView(actionButton("تحميل القنوات") {
            loadXtream(hostInput.text.toString().trim(), userInput.text.toString().trim(), passInput.text.toString())
        })
        content.addView(sectionTitle("القنوات"))
        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(listBox)
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun sectionTitle(value: String) = TextView(this).apply {
        text = value
        textSize = 17f
        setTextColor(Color.rgb(235, 65, 75))
        setPadding(2, 18, 2, 8)
        setTypeface(null, android.graphics.Typeface.BOLD)
    }

    private fun edit(hintText: String) = EditText(this).apply {
        hint = hintText
        textSize = 14f
        setSingleLine(true)
        setTextColor(Color.WHITE)
        setHintTextColor(Color.GRAY)
        setPadding(12, 4, 12, 4)
        backgroundTintList = android.content.res.ColorStateList.valueOf(Color.DKGRAY)
    }

    private fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        setOnClickListener { action() }
    }

    private fun setStatus(message: String) { runOnUiThread { status.text = message } }

    private fun loadM3u(address: String) {
        if (address.isBlank()) { setStatus("أدخل رابط M3U أولاً"); return }
        setStatus("جارٍ تحميل القائمة...")
        worker.execute {
            try {
                val text = getText(address)
                val parsed = parseM3u(text)
                runOnUiThread { showChannels(parsed) }
            } catch (e: Exception) { setStatus("تعذر التحميل: ${e.message ?: "تحقق من الرابط والاتصال"}") }
        }
    }

    private fun loadXtream(host: String, username: String, password: String) {
        if (host.isBlank() || username.isBlank() || password.isBlank()) {
            setStatus("أدخل رابط السيرفر واسم المستخدم وكلمة المرور"); return
        }
        setStatus("جارٍ الاتصال بسيرفر Xtream...")
        worker.execute {
            try {
                val base = host.trimEnd('/')
                val u = URLEncoder.encode(username, "UTF-8")
                val p = URLEncoder.encode(password, "UTF-8")
                val json = getText("$base/player_api.php?username=$u&password=$p&action=get_live_streams")
                val array = JSONArray(json)
                val result = mutableListOf<Channel>()
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val id = item.optString("stream_id")
                    val name = item.optString("name", "قناة $id")
                    if (id.isNotBlank()) result.add(Channel(name, "$base/live/$u/$p/$id.ts"))
                }
                runOnUiThread { showChannels(result) }
            } catch (e: Exception) { setStatus("فشل اتصال Xtream: ${e.message ?: "تحقق من البيانات"}") }
        }
    }

    private fun getText(address: String): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 20000
        connection.setRequestProperty("User-Agent", "KOJI-PLAYER/1.0")
        return try {
            if (connection.responseCode !in 200..299) throw Exception("HTTP ${connection.responseCode}")
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { connection.disconnect() }
    }

    private fun parseM3u(text: String): List<Channel> {
        val result = mutableListOf<Channel>()
        var name = "قناة بدون اسم"
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.startsWith("#EXTINF", true)) {
                name = line.substringAfterLast(',', "قناة").trim().ifBlank { "قناة" }
            } else if (line.isNotBlank() && !line.startsWith("#") && (line.startsWith("http://") || line.startsWith("https://"))) {
                result.add(Channel(name, line))
                name = "قناة بدون اسم"
            }
        }
        return result
    }

    private fun showChannels(items: List<Channel>) {
        channels.clear()
        channels.addAll(items)
        listBox.removeAllViews()
        if (items.isEmpty()) {
            setStatus("ما لقيناش قنوات. تحقق من صيغة القائمة أو بيانات السيرفر.")
            return
        }
        setStatus("تم تحميل ${items.size} قناة")
        items.forEachIndexed { index, channel ->
            val button = Button(this).apply {
                text = channel.name
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                textSize = 13f
                setOnClickListener { play(channel) }
            }
            listBox.addView(button, LinearLayout.LayoutParams(-1, -2))
        }
    }

    private fun play(channel: Channel) {
        try {
            player.setMediaItem(MediaItem.fromUri(channel.url))
            player.prepare()
            player.playWhenReady = true
            setStatus("يتم تشغيل: ${channel.name}")
        } catch (e: Exception) { setStatus("تعذر تشغيل القناة: ${e.message}") }
    }

    override fun onStop() {
        super.onStop()
        player.pause()
    }

    override fun onDestroy() {
        player.release()
        worker.shutdown()
        super.onDestroy()
    }
}
