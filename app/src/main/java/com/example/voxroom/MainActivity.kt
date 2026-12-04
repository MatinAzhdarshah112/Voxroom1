package com.example.voxroom

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import io.livekit.android.LiveKit
import io.livekit.android.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Minimal proof-of-concept: one shared room, one active speaker at a time (app-level floor). */
class MainActivity : Activity() {
    private val scope = CoroutineScope(Dispatchers.Main)
    private var room: Room? = null
    private var connected = false
    private var speaking = false
    private lateinit var status: TextView
    private lateinit var serverField: EditText
    private lateinit var roomField: EditText
    private lateinit var nameField: EditText
    private lateinit var joinButton: Button
    private lateinit var talkButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 41)
        }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 36, 32, 24); gravity = Gravity.CENTER_HORIZONTAL }
        fun field(hint: String, value: String) = EditText(this).apply { this.hint = hint; setText(value) }
        serverField = field("Token server URL", "http://10.0.2.2:3000")
        roomField = field("Room", "group-1")
        nameField = field("Your nickname", "Guest")
        status = TextView(this).apply { text = "Disconnected"; textSize = 18f; setPadding(0, 20, 0, 20) }
        joinButton = Button(this).apply { text = "Connect"; setOnClickListener { if (connected) disconnect() else connect() } }
        talkButton = Button(this).apply { text = "HOLD TO TALK"; isEnabled = false; textSize = 20f }
        talkButton.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { setTalking(true); true }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { setTalking(false); true }
                else -> true
            }
        }
        root.addView(TextView(this).apply { text = "VOXROOM • Internet Walkie-Talkie"; textSize = 22f })
        root.addView(serverField); root.addView(roomField); root.addView(nameField)
        root.addView(status); root.addView(joinButton); root.addView(talkButton)
        setContentView(root)
    }

    private fun connect() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            status.text = "Microphone permission is required"; return
        }
        status.text = "Getting access token…"
        val base = serverField.text.toString().trim().trimEnd('/')
        val roomName = roomField.text.toString().trim()
        val identity = nameField.text.toString().trim().ifBlank { "Guest" }
        scope.launch {
            try {
                val pair = kotlinx.coroutines.withContext(Dispatchers.IO) { fetchToken(base, roomName, identity) }
                val lk = LiveKit.create(applicationContext)
                room = lk
                lk.connect(pair.first, pair.second)
                connected = true
                joinButton.text = "Disconnect"
                talkButton.isEnabled = true
                status.text = "Connected to $roomName • Mic muted"
                lk.localParticipant.setMicrophoneEnabled(false)
            } catch (e: Exception) {
                status.text = "Connection failed: ${e.message ?: "check server and network"}"
                room = null
            }
        }
    }

    private fun fetchToken(base: String, roomName: String, identity: String): Pair<String, String> {
        val conn = (URL("$base/token?room=${java.net.URLEncoder.encode(roomName, "UTF-8")}&identity=${java.net.URLEncoder.encode(identity, "UTF-8")}").openConnection() as HttpURLConnection)
        conn.connectTimeout = 8000; conn.readTimeout = 8000; conn.requestMethod = "GET"
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        val json = JSONObject(body)
        return json.getString("url") to json.getString("token")
    }

    private fun setTalking(on: Boolean) {
        if (!connected || speaking == on) return
        speaking = on
        scope.launch {
            try { room?.localParticipant?.setMicrophoneEnabled(on) } catch (_: Exception) {}
            status.text = if (on) "LIVE • speaking" else "Connected • Mic muted"
        }
    }

    private fun disconnect() {
        setTalking(false)
        scope.launch {
            try { room?.disconnect() } catch (_: Exception) {}
            room = null; connected = false; speaking = false
            joinButton.text = "Connect"; talkButton.isEnabled = false; status.text = "Disconnected"
        }
    }

    override fun onDestroy() { try { room?.disconnect() } catch (_: Exception) {}; super.onDestroy() }
}
