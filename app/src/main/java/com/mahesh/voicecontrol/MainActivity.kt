package com.mahesh.voicecontrol

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private var speechRecognizer: SpeechRecognizer? = null
    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            val layout = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(50, 80, 50, 50)
            }

            statusText = TextView(this).apply {
                text = "వాయిస్ కంట్రోల్ సిద్ధంగా ఉంది...\nమాట్లాడటానికి 'Start Listening' నొక్కండి."
                textSize = 18f
            }

            val startBtn = Button(this).apply {
                text = "Start Listening (వాయిస్ ఆన్ చేయి)"
                setOnClickListener { checkPermissionsAndListen() }
            }

            val accessBtn = Button(this).apply {
                text = "Accessibility Settings ఓపెన్ చేయి"
                setOnClickListener {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }

            layout.addView(statusText)
            layout.addView(startBtn)
            layout.addView(accessBtn)
            setContentView(layout)

            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CALL_PHONE),
                101
            )
        } catch (e: Exception) {
            Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun checkPermissionsAndListen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "ముందుగా మైక్రోఫోన్ పర్మిషన్ Allow చేయండి", Toast.LENGTH_SHORT).show()
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 101)
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            statusText.text = "ఈ ఫోన్‌లో Google Speech Recognition అందుబాటులో లేదు."
            return
        }

        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            }

            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val command = matches?.get(0)?.lowercase() ?: ""
                    statusText.text = "మీరు చెప్పింది: $command"
                    executeCommand(command)
                    speechRecognizer?.startListening(intent)
                }

                override fun onError(error: Int) {
                    statusText.text = "వింటున్నాను... (మళ్ళీ మాట్లాడండి)"
                    speechRecognizer?.startListening(intent)
                }

                override fun onReadyForSpeech(params: Bundle?) {
                    statusText.text = "మాట్లాడండి, వింటున్నాను..."
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            statusText.text = "ఎర్రర్: ${e.message}"
        }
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
