package com.mahesh.voicecontrol

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

class MainActivity : AppCompatActivity() {

    private lateinit var speechRecognizer: SpeechRecognizer
    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        statusText = TextView(this).apply {
            text = "వాయిస్ కంట్రోల్ సిద్ధంగా ఉంది..."
            textSize = 18f
            setPadding(40, 100, 40, 40)
        }
        setContentView(statusText)

        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CALL_PHONE),
            101
        )

        if (VoiceAccessibilityService.instance == null) {
            Toast.makeText(this, "దయచేసి Mahesh AI Voice Control Accessibility ఆన్ చేయండి", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        setupVoiceListener()
    }

    private fun setupVoiceListener() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
        }

        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val command = matches?.get(0)?.lowercase() ?: ""
                statusText.text = "మీరు చెప్పింది: $command"
                executeCommand(command)
                speechRecognizer.startListening(intent)
            }

            override fun onError(error: Int) {
                speechRecognizer.startListening(intent)
            }

            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        speechRecognizer.startListening(intent)
    }

    private fun executeCommand(cmd: String) {
        when {
            cmd.contains("scroll") || cmd.contains("next reel") || cmd.contains("పైకి") -> {
                VoiceAccessibilityService.instance?.scrollUpReel()
            }
            cmd.contains("open instagram") -> {
                val launchIntent = packageManager.getLaunchIntentForPackage("com.instagram.android")
                if (launchIntent != null) startActivity(launchIntent)
            }
            cmd.contains("open gmail") || cmd.contains("mail") -> {
                val mailIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
                startActivity(mailIntent)
            }
            cmd.startsWith("click ") -> {
                val target = cmd.removePrefix("click ").trim()
                VoiceAccessibilityService.instance?.clickButtonByText(target)
            }
        }
    }
}
