package com.mahesh.voicecontrol

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 80, 50, 50)
        }

        statusText = TextView(this).apply {
            text = "బ్యాక్‌గ్రౌండ్ వాయిస్ కంట్రోల్ సిద్ధంగా ఉంది.\n'Start Background Voice' నొక్కి ఇన్‌స్టాగ్రామ్ ఓపెన్ చేయండి."
            textSize = 18f
        }

        val startBtn = Button(this).apply {
            text = "Start Background Voice (ఆన్ చేయి)"
            setOnClickListener { startBackgroundService() }
        }

        val stopBtn = Button(this).apply {
            text = "Stop Background Voice (ఆపు)"
            setOnClickListener {
                stopService(Intent(this@MainActivity, VoiceForegroundService::class.java))
                statusText.text = "వాయిస్ సర్వీస్ ఆగిపోయింది."
            }
        }

        val accessBtn = Button(this).apply {
            text = "Accessibility Settings ఓపెన్ చేయి"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        layout.addView(statusText)
        layout.addView(startBtn)
        layout.addView(stopBtn)
        layout.addView(accessBtn)
        setContentView(layout)

        requestNeededPermissions()
    }

    private fun requestNeededPermissions() {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        requestPermissions(perms.toTypedArray(), 101)
    }

    private fun startBackgroundService() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "ముందుగా మైక్రోఫోన్ పర్మిషన్ Allow చేయండి", Toast.LENGTH_SHORT).show()
            requestNeededPermissions()
            return
        }

        val serviceIntent = Intent(this, VoiceForegroundService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
        statusText.text = "బ్యాక్‌గ్రౌండ్ వాయిస్ ఆన్ అయింది! ఇప్పుడు ఇన్‌స్టాగ్రామ్ ఓపెన్ చేసి 'Next reel' అనండి."
    }
}
