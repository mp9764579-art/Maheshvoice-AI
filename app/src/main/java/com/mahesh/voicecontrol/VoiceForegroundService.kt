package com.mahesh.voicecontrol

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.ContactsContract
import android.provider.MediaStore
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.net.URLEncoder

class VoiceForegroundService : Service() {

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastActionTime = 0L
    private var lastCommandText = ""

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

        val notification = buildNotification("క్విక్ వాయిస్ ఆన్ — 'Next reel' లేదా యాప్ పేరు చెప్పండి")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(1, notification)
        }

        isRunning = true
        if (!isListening) {
            startFastVoiceRecognition()
        }
        return START_STICKY
    }

    private fun startFastVoiceRecognition() {
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
                val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 700L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 500L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 200L)
                }

                speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        isListening = true
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
                        if (list.isEmpty()) return
                        val spoken = list[0].lowercase().trim()
                        if (spoken.isEmpty()) return

                        // Instant reaction while speaking!
                        handleInstantTrigger(spoken, isFinal = false)
                    }

                    override fun onResults(results: Bundle?) {
                        isListening = false
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!matches.isNullOrEmpty()) {
                            val bestCommand = matches[0].lowercase().trim()
                            updateNotification("విన్నది: $bestCommand")
                            handleInstantTrigger(bestCommand, isFinal = true)
                        }
                        restartImmediately(50)
                    }

                    override fun onError(error: Int) {
                        isListening = false
                        // Restart immediately without delay on timeout/no-match
                        val delay = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 250L else 60L
                        restartImmediately(delay)
                    }

                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        isListening = false
                    }
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                speechRecognizer?.startListening(recognizerIntent)
            } catch (e: Exception) {
                isListening = false
                restartImmediately(300)
            }
        }
    }

    private fun restartImmediately(delayMs: Long) {
        if (!isRunning) return
        mainHandler.postDelayed({
            if (isRunning && !isListening) {
                startFastVoiceRecognition()
            }
        }, delayMs)
    }

    private fun handleInstantTrigger(cmd: String, isFinal: Boolean) {
        val now = System.currentTimeMillis()

        // 1. Instant Reel / Screen Scroll (works on both partial & final)
        if (cmd.contains("next reel") || cmd.contains("next video") || cmd.contains("scroll up") ||
            cmd == "next" || cmd == "scroll" || cmd == "up" || cmd.contains("swipe")) {
            if (now - lastActionTime > 1100) {
                lastActionTime = now
                lastCommandText = cmd
                updateNotification("⚡ స్క్రోల్: $cmd")
                VoiceAccessibilityService.instance?.scrollUpReel()
            }
            return
        }

        if (cmd.contains("previous") || cmd.contains("scroll down") || cmd == "down") {
            if (now - lastActionTime > 1100) {
                lastActionTime = now
                updateNotification("⚡ కిందికి: $cmd")
                VoiceAccessibilityService.instance?.scrollDownReel()
            }
            return
        }

        // 2. Instant Camera / Back / Home
        if (cmd == "camera" || cmd == "open camera") {
            if (now - lastActionTime > 1500) {
                lastActionTime = now
                openCameraApp()
            }
            return
        }

        if (cmd == "back" || cmd == "go back") {
            if (now - lastActionTime > 1000) {
                lastActionTime = now
                VoiceAccessibilityService.instance?.performBack()
            }
            return
        }

        if (cmd == "home" || cmd == "go home") {
            if (now - lastActionTime > 1000) {
                lastActionTime = now
                VoiceAccessibilityService.instance?.performHome()
            }
            return
        }

        // 3. Instant App Open even without saying "open" for popular apps, or with "open <anything>"
        if (cmd.startsWith("open ") || isDirectAppName(cmd)) {
            if (now - lastActionTime > 1400) {
                val targetApp = cmd.removePrefix("open ").trim()
                if (openAnyAppByName(targetApp)) {
                    lastActionTime = now
                    return
                }
            }
        }

        // For complex commands (WhatsApp message / Call / Click), wait for final speech result
        if (!isFinal) return

        when {
            cmd.startsWith("message ") || cmd.startsWith("send message to ") || cmd.startsWith("whatsapp ") -> {
                handleWhatsAppMessageCommand(cmd)
            }
            cmd.startsWith("call ") -> {
                val contactName = cmd.removePrefix("call ").trim()
                callContactByName(contactName)
            }
            cmd.startsWith("click ") -> {
                val target = cmd.removePrefix("click ").trim()
                VoiceAccessibilityService.instance?.clickButtonByText(target)
            }
        }
    }

    private fun isDirectAppName(cmd: String): Boolean {
        val clean = cmd.replace(" ", "")
        val quickApps = listOf(
            "whatsapp", "instagram", "youtube", "facebook", "fb", "phonepe",
            "gpay", "googlepay", "paytm", "chrome", "google", "settings",
            "gallery", "photos", "maps", "spotify", "meesho", "flipkart",
            "amazon", "gmail", "messages", "contacts", "calculator", "clock"
        )
        return quickApps.contains(clean)
    }

    private fun openCameraApp() {
        try {
            val camIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(camIntent)
            updateNotification("⚡ Camera ఓపెన్ అయింది")
        } catch (e: Exception) {
            openAnyAppByName("camera")
        }
    }

    private fun openAnyAppByName(spokenAppName: String): Boolean {
        val normalizedSpoken = spokenAppName.lowercase().replace(" ", "").trim()
        if (normalizedSpoken.isEmpty()) return false

        // Handle common short names
        val searchName = when (normalizedSpoken) {
            "fb" -> "facebook"
            "insta" -> "instagram"
            "yt" -> "youtube"
            "gpay" -> "googlepay"
            "wa" -> "whatsapp"
            else -> normalizedSpoken
        }

        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = pm.queryIntentActivities(mainIntent, 0)

        var exactPackage: String? = null
        var partialPackage: String? = null

        for (resolveInfo in apps) {
            val labelNormalized = resolveInfo.loadLabel(pm).toString().lowercase().replace(" ", "")
            if (labelNormalized == searchName) {
                exactPackage = resolveInfo.activityInfo.packageName
                break
            }
            if (labelNormalized.contains(searchName) || searchName.contains(labelNormalized)) {
                partialPackage = resolveInfo.activityInfo.packageName
            }
        }

        val targetPackage = exactPackage ?: partialPackage
        if (targetPackage != null) {
            val launchIntent = pm.getLaunchIntentForPackage(targetPackage)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launchIntent != null) {
                updateNotification("⚡ ఓపెన్: $spokenAppName")
                startActivity(launchIntent)
                return true
            }
        }
        return false
    }

    private fun handleWhatsAppMessageCommand(cmd: String) {
        val clean = cmd
            .removePrefix("send message to ")
            .removePrefix("message ")
            .removePrefix("whatsapp ")
            .trim()

        val parts = clean.split(" ")
        if (parts.isEmpty()) return

        var phoneNumber: String? = null
        var messageBody = ""

        if (parts.size >= 2) {
            val twoWordName = "${parts[0]} ${parts[1]}"
            phoneNumber = findPhoneNumberByName(twoWordName)
            if (phoneNumber != null) {
                messageBody = parts.drop(2).joinToString(" ")
            }
        }
        if (phoneNumber == null) {
            phoneNumber = findPhoneNumberByName(parts[0])
            messageBody = parts.drop(1).joinToString(" ")
        }

        if (phoneNumber != null) {
            val cleanNumber = phoneNumber.replace("[^0-9+]".toRegex(), "")
            val formattedNumber = if (cleanNumber.startsWith("+")) cleanNumber.substring(1)
            else if (cleanNumber.length == 10) "91$cleanNumber"
            else cleanNumber

            val textToSend = if (messageBody.isBlank()) "Hi" else messageBody
            val url = "https://api.whatsapp.com/send?phone=$formattedNumber&text=${URLEncoder.encode(textToSend, "UTF-8")}"
            val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                setPackage("com.whatsapp")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                startActivity(waIntent)
                VoiceAccessibilityService.instance?.clickWhatsAppSendAfterDelay()
                updateNotification("⚡ WhatsApp మెసేజ్ పంపుతున్నాను...")
            } catch (e: Exception) {
                updateNotification("WhatsApp ఓపెన్ కాలేదు")
            }
        } else {
            updateNotification("కాంటాక్ట్ దొరకలేదు: ${parts[0]}")
        }
    }

    private fun callContactByName(name: String) {
        val phoneNumber = findPhoneNumberByName(name)
        if (phoneNumber != null) {
            val callIntent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$phoneNumber")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (checkSelfPermission(android.Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                startActivity(callIntent)
            }
        } else {
            updateNotification("కాంటాక్ట్ దొరకలేదు: $name")
        }
    }

    private fun findPhoneNumberByName(nameQuery: String): String? {
        if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        val cursor = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$nameQuery%"),
            null
        )
        cursor?.use {
            if (it.moveToFirst()) {
                return it.getString(1)
            }
        }
        return null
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
