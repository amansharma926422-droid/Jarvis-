package com.jarvis.assistant

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private var recognizer: SpeechRecognizer? = null
    private lateinit var status: TextView
    private lateinit var log: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var mic: Button
    private var listening = false
    private var torchOn = false
    private val ui = Handler(Looper.getMainLooper())

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        buildUi()
        tts = TextToSpeech(this, this)
        requestPermissions(arrayOf(
            Manifest.permission.RECORD_AUDIO, Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CONTACTS), 1)
    }

    override fun onInit(s: Int) {
        tts.language = Locale("hi", "IN")
        say("Namaste! Main Jarvis hu. Mic dabao aur bolo.")
    }

    // ---------- UI ----------
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#050B14"))
            setPadding(dp(16), dp(40), dp(16), dp(16))
            gravity = Gravity.CENTER_HORIZONTAL
        }
        root.addView(TextView(this).apply {
            text = "J A R V I S"; textSize = 22f; setTextColor(Color.parseColor("#2FD2FF"))
            gravity = Gravity.CENTER
        })
        status = TextView(this).apply {
            text = "Mic dabao aur bolo"; setTextColor(Color.parseColor("#6F8CA8"))
            gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(16))
        }
        root.addView(status)
        mic = Button(this).apply {
            text = "🎙"; textSize = 38f
            setBackgroundResource(android.R.drawable.btn_default)
            background.setTint(Color.parseColor("#2FD2FF"))
            layoutParams = LinearLayout.LayoutParams(dp(130), dp(130))
            setOnClickListener { toggleListen() }
        }
        root.addView(mic)
        scroll = ScrollView(this)
        log = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(log)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(16) })
        val row = LinearLayout(this)
        val input = EditText(this).apply {
            hint = "Ya yahan type karo"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
            isSingleLine = true
        }
        row.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(Button(this).apply {
            text = "Bhejo"
            setOnClickListener { val t = input.text.toString(); input.setText(""); handle(t) }
        })
        root.addView(row)
        setContentView(root)
    }

    private fun addMsg(t: String, user: Boolean) {
        log.addView(TextView(this).apply {
            text = t; textSize = 16f
            setTextColor(if (user) Color.WHITE else Color.parseColor("#2FD2FF"))
            gravity = if (user) Gravity.END else Gravity.START
            setPadding(0, dp(6), 0, dp(6))
        })
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun say(t: String) {
        addMsg(t, false)
        val hindi = t.any { it in '\u0900'..'\u097F' }
        tts.language = if (hindi) Locale("hi", "IN") else Locale("en", "IN")
        tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "j")
    }

    // ---------- Speech ----------
    private fun toggleListen() {
        if (listening) { recognizer?.stopListening(); return }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            status.text = "Mic permission allow karo"; requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1); return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { status.text = "Google voice service nahi mili"; return }
        tts.stop()
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(p: Bundle?) { listening = true; status.text = "Sun raha hu…" }
                override fun onPartialResults(p: Bundle?) {
                    p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { status.text = it }
                }
                override fun onResults(r: Bundle?) {
                    listening = false; status.text = "Mic dabao aur bolo"
                    r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { handle(it) }
                }
                override fun onError(e: Int) {
                    listening = false
                    status.text = if (e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                        "Kuch suna nahi, dobara bolo" else "Voice error $e (offline pack check karo)"
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(t: Int, p: Bundle?) {}
            })
            startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            })
        }
    }

    // ---------- Helpers ----------
    private fun has(s: String, vararg w: String) = w.any { s.contains(it) }
    private fun after(s: String, vararg w: String): String {
        for (x in w) { val i = s.indexOf(x); if (i >= 0) return s.substring(i + x.length).trim() }
        return ""
    }
    private fun go(url: String) {
        ui.postDelayed({
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { say("Ye kholne mein dikkat aayi.") }
        }, 900)
    }
    private fun launch(i: Intent): Boolean = try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (e: Exception) { false }

    private fun openApp(name: String): Boolean {
        val pm = packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val n = name.lowercase().trim()
        val m = apps.firstOrNull { it.loadLabel(pm).toString().lowercase() == n }
            ?: apps.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(n) }
            ?: return false
        val i = pm.getLaunchIntentForPackage(m.activityInfo.packageName) ?: return false
        say(m.loadLabel(pm).toString() + " khol raha hu.")
        ui.postDelayed({ launch(i) }, 800)
        return true
    }

    private fun findNumber(name: String): String? {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?", arrayOf("%$name%"), null)?.use {
            if (it.moveToFirst()) return it.getString(0)
        }
        return null
    }

    private fun torch(on: Boolean) {
        try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            cm.setTorchMode(cm.cameraIdList[0], on); torchOn = on
            say(if (on) "Torch on kar di." else "Torch band kar di.")
        } catch (e: Exception) { say("Torch nahi chal payi.") }
    }

    // ---------- Commands ----------
    private fun handle(raw: String) {
        val s = raw.lowercase().trim()
        if (s.isEmpty()) return
        addMsg(raw, true)
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        if (has(s, "time", "samay", "waqt", "kitne baje")) {
            return say("Abhi " + SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date()) + " ho rahe hain.")
        }
        if (has(s, "date", "tarikh", "tareekh", "aaj kaun sa din")) {
            return say("Aaj " + SimpleDateFormat("EEEE, d MMMM yyyy", Locale("hi", "IN")).format(Date()) + " hai.")
        }
        if (has(s, "battery")) {
            val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            return say("Battery " + bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) + " percent hai.")
        }
        if (has(s, "kaun ho", "who are you", "tumhara naam")) return say("Main Jarvis hu, aapka voice assistant.")
        if (has(s, "kaise ho", "how are you")) return say("Main bilkul theek hu. Aap bataiye!")
        if (has(s, "hello", "namaste", "hey jarvis", "hi jarvis")) return say("Namaste! Bataiye, main kya kar sakta hu?")
        if (has(s, "thank", "shukriya", "dhanyavad")) return say("Koi baat nahi, hamesha haazir hu.")

        if (has(s, "torch", "flashlight", "tarch")) {
            return torch(!has(s, "band", "off", "bujha"))
        }
        if (has(s, "volume") || has(s, "awaaz", "awaz")) {
            when {
                has(s, "badha", "up", "zyada", "increase") -> { repeat(3) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI) }; return say("Volume badha diya.") }
                has(s, "kam", "down", "ghata", "decrease") -> { repeat(3) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI) }; return say("Volume kam kar diya.") }
                has(s, "mute", "band") -> { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI); return say("Mute kar diya.") }
                has(s, "full", "max") -> { am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), AudioManager.FLAG_SHOW_UI); return say("Volume full kar diya.") }
            }
        }

        val tm = Regex("(\\d+)\\s*(second|sec|minute|min|ghanta|hour|ghante)").find(s)
        if (has(s, "timer") && tm != null) {
            val n = tm.groupValues[1].toInt(); val u = tm.groupValues[2]
            val secs = when { u.startsWith("sec") -> n; u.startsWith("min") -> n * 60; else -> n * 3600 }
            launch(Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, secs).putExtra(AlarmClock.EXTRA_SKIP_UI, true))
            return say("$n ${tm.groupValues[2]} ka timer set kar diya.")
        }
        if (has(s, "alarm", "jagao", "uthao")) {
            val m = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|baje)?").find(s)
            if (m != null) {
                var h = m.groupValues[1].toInt(); val min = m.groupValues[2].ifEmpty { "0" }.toInt()
                if (m.groupValues[3] == "pm" && h < 12) h += 12
                launch(Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, min).putExtra(AlarmClock.EXTRA_SKIP_UI, true))
                return say("Alarm $h baj kar $min minute par set kar diya.")
            }
        }

        if (has(s, "call", "phone kar", "phone lagao", "dial")) {
            val name = after(s, "call karo", "call kar", "call", "phone karo", "phone lagao", "dial").replace(" ko", "").trim()
            if (name.isEmpty()) return say("Kise call karna hai?")
            val num = if (name.all { it.isDigit() || it == ' ' }) name.replace(" ", "") else findNumber(name)
            if (num == null) return say("$name naam ka contact nahi mila.")
            say("$name ko call laga raha hu.")
            ui.postDelayed({
                if (checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED)
                    launch(Intent(Intent.ACTION_CALL, Uri.parse("tel:$num")))
                else launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$num")))
            }, 900)
            return
        }

        if (has(s, "wifi", "wi-fi")) { say("Wi-Fi settings khol raha hu."); launch(Intent(Settings.ACTION_WIFI_SETTINGS)); return }
        if (has(s, "bluetooth")) { say("Bluetooth settings khol raha hu."); launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); return }
        if (has(s, "settings")) { say("Settings khol raha hu."); launch(Intent(Settings.ACTION_SETTINGS)); return }

        if (has(s, "camera", "photo kheench", "selfie")) { say("Camera khol raha hu."); launch(Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)); return }
        if (has(s, "calculator") && openApp("calculator")) return

        if (has(s, "gaana", "gana", "song", "play ", "chalao", "bajao")) {
            val q = after(s, "gaana chalao", "gana chalao", "play", "chalao", "bajao").ifEmpty { s }
            say("$q YouTube par dhoondh raha hu.")
            return go("https://www.youtube.com/results?search_query=" + Uri.encode(q))
        }
        if (has(s, "map", "raasta", "rasta", "navigate", "direction")) {
            val q = after(s, "navigate to", "directions to", "map par", "maps par", "raasta")
            say("Google Maps khol raha hu.")
            return go("geo:0,0?q=" + Uri.encode(q))
        }
        if (has(s, "weather", "mausam")) { say("Mausam dekh raha hu."); return go("https://www.google.com/search?q=" + Uri.encode("weather")) }
        if (has(s, "news", "khabar")) { say("Taaza khabrein khol raha hu."); return go("https://news.google.com") }

        if (has(s, "kholo", "open", "chalu karo", "start")) {
            val app = s.replace(Regex("\\b(kholo|open|chalu karo|start|karo|app|ko)\\b"), "").trim()
            if (app.isNotEmpty() && openApp(app)) return
        }

        val mm = Regex("(\\d+(?:\\.\\d+)?)\\s*(\\+|-|\\*|/|x|plus|minus|into|times|divided by|by|jod|ghata|guna)\\s*(\\d+(?:\\.\\d+)?)").find(s)
        if (mm != null) {
            val a = mm.groupValues[1].toDouble(); val b = mm.groupValues[3].toDouble()
            val r = when (mm.groupValues[2]) {
                "+", "plus", "jod" -> a + b
                "-", "minus", "ghata" -> a - b
                "*", "x", "into", "times", "guna" -> a * b
                else -> if (b == 0.0) null else a / b
            }
            return say(if (r == null) "Zero se divide nahi kar sakte." else "Jawab hai " + (if (r % 1.0 == 0.0) r.toLong().toString() else String.format("%.4f", r)))
        }

        val q = after(s, "search for", "search", "dhoondo", "khojo", "google").ifEmpty { raw }
        say("$q ke liye Google par search kar raha hu.")
        go("https://www.google.com/search?q=" + Uri.encode(q))
    }

    override fun onDestroy() { recognizer?.destroy(); tts.shutdown(); super.onDestroy() }
}
