package com.example.findmyphone

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private var isServiceRunning = false
    private val PERMISSION_REQUEST_CODE = 100

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val btnToggle = findViewById<Button>(R.id.btnToggleService)
        val seekSensitivity = findViewById<SeekBar>(R.id.seekSensitivity)
        val tvSensitivityValue = findViewById<TextView>(R.id.tvSensitivityValue)

        val prefs = getSharedPreferences("FindPhonePrefs", Context.MODE_PRIVATE)
        val savedThreshold = prefs.getInt("threshold", 20000)

        // تحويل القيمة (5000 - 30000) إلى موضع شريط (0 - 25)
        seekSensitivity.max = 25
        seekSensitivity.progress = (savedThreshold - 5000) / 1000
        tvSensitivityValue.text = "حساسية الصوت (الحد): $savedThreshold"

        seekSensitivity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val threshold = 5000 + (progress * 1000)
                tvSensitivityValue.text = "حساسية الصوت (الحد): $threshold"
                prefs.edit().putInt("threshold", threshold).apply()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        btnToggle.setOnClickListener {
            if (checkPermissions()) {
                val serviceIntent = Intent(this, SoundListenerService::class.java)
                if (!isServiceRunning) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(serviceIntent)
                    } else {
                        startService(serviceIntent)
                    }
                    btnToggle.text = "إيقاف الاستماع"
                    btnToggle.setBackgroundColor(ContextCompat.getColor(this, android.R.color.holo_red_dark))
                    isServiceRunning = true
                } else {
                    stopService(serviceIntent)
                    btnToggle.text = "تفعيل المناداة"
                    btnToggle.setBackgroundColor(ContextCompat.getColor(this, android.R.color.holo_green_dark))
                    isServiceRunning = false
                }
            } else {
                requestPermissions()
            }
        }
    }

    private fun checkPermissions(): Boolean {
        val audio = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camera = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
        return audio && camera && notifications
    }

    private fun requestPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        ActivityCompat.requestPermissions(this, permissions.toTypedArray(), PERMISSION_REQUEST_CODE)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST_CODE && grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
            Toast.makeText(this, "تم منح الأذونات، اضغط مرة أخرى للتفعيل", Toast.LENGTH_SHORT).show()
        }
    }
}
