package com.mahesh.voicecontrol

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class VoiceForegroundService : Service() {

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private val mainHandler = Handler(Looper.getMainLooper())

    companion object {
        const val CHANNEL_ID = "MaheshVoiceChannel"
        const val ACTION_STOP = "STOP_SERVICE"
        var isRunning = false
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification("వాయిస్ కంట్రోల్ యాక్టివ్ — 'Next reel' అని చెప్పండి")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(1, notification)
        }

        isRunning = true
        if (!isListening) {
            startVoiceRecognition()
        }
        return START_STICKY
    }

    private fun startVoiceRecognition() {
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
                val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                }

                speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        isListening = true
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val command = matches?.get(0)?.lowercase() ?: ""
                        if (command.isNotEmpty()) {
                            updateNotification("విన్నది: $command")
                            executeCommand(command)
                        }
                        restartListeningWithDelay(200)
                    }

                    override fun onError(error: Int) {
                        isListening = false
                        restartListeningWithDelay(400)
                    }

                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        isListening = false
                    }
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                speechRecognizer?.startListening(recognizerIntent)
            } catch (e: Exception) {
                restartListeningWithDelay(1000)
            }
        }
    }

    private fun restartListeningWithDelay(delayMs: Long) {
        if (!isRunning) return
        mainHandler.postDelayed({
            if (isRunning) startVoiceRecognition()
        }, delayMs)
    }

    private fun executeCommand(cmd: String) {
        when {
            cmd.contains("scroll") || cmd.contains("next") || cmd.contains("reel") || cmd.contains("up") -> {
                VoiceAccessibilityService.instance?.scrollUpReel()
            }
            cmd.contains("open instagram") || cmd.contains("instagram") -> {
                val launchIntent = packageManager.getLaunchIntentForPackage("com.instagram.android")?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (launchIntent != null) startActivity(launchIntent)
            }
            cmd.contains("open youtube") || cmd.contains("youtube") -> {
                val ytIntent = packageManager.getLaunchIntentForPackage("com.google.android.youtube")?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (ytIntent != null) startActivity(ytIntent)
            }
            cmd.contains("open gmail") || cmd.contains("mail") -> {
                val mailIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(mailIntent)
            }
            cmd.startsWith("click ") -> {
                val target = cmd.removePrefix("click ").trim()
                VoiceAccessibilityService.instance?.clickButtonByText(target)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Mahesh Voice Control Background",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val stopIntent = Intent(this, VoiceForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 0, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        return builder
            .setContentTitle("Mahesh AI Voice Control")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .addAction(android.R.drawable.ic_media_pause, "Stop (ఆపు)", stopPendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(1, buildNotification(text))
    }

    override fun onDestroy() {
        isRunning = false
        isListening = false
        mainHandler.removeCallbacksAndMessages(null)
        speechRecognizer?.destroy()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
