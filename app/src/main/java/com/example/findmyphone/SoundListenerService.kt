package com.example.findmyphone

import android.app.*
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.RingtoneManager
import android.os.*
import androidx.core.app.NotificationCompat
import java.io.File

class SoundListenerService : Service() {

    private var mediaRecorder: MediaRecorder? = null
    private var mediaPlayer: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var isListening = false
    private var isAlarmPlaying = false

    // يتم قراءتها من الإعدادات المحفوظة (كلما زاد الرقم احتاج صوتاً أعلى)
    private var soundThreshold = 20000

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = getSharedPreferences("FindPhonePrefs", Context.MODE_PRIVATE)
        soundThreshold = prefs.getInt("threshold", 20000)

        startForegroundServiceNotification()
        if (!isListening) {
            startListening()
        }
        return START_STICKY
    }

    private fun startForegroundServiceNotification() {
        val channelId = "FindPhoneChannel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "خدمة العثور على الهاتف",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("رادار المناداة يعمل")
            .setContentText("الهاتف يستمع لندائك الآن...")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()

        startForeground(1, notification)
    }

    private fun startListening() {
        isListening = true
        val outputFile = File(cacheDir, "temp_audio.3gp").absolutePath

        mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(this)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP)
            setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)
            setOutputFile(outputFile)
            prepare()
            start()
        }

        handler.post(checkAudioRunnable)
    }

    private val checkAudioRunnable = object : Runnable {
        override fun run() {
            if (!isListening || isAlarmPlaying) return

            try {
                val maxAmplitude = mediaRecorder?.maxAmplitude ?: 0
                if (maxAmplitude > soundThreshold) {
                    triggerResponse()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            handler.postDelayed(this, 300)
        }
    }

    private fun triggerResponse() {
        isAlarmPlaying = true

        // 1. تجاوز الوضع الصامت ورفع صوت المنبه لأقصى درجة
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVolume, 0)

        // 2. تشغيل نغمة المنبه (أو استبدلها بـ R.raw.im_here بعد وضع الملف في res/raw)
        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        mediaPlayer = MediaPlayer().apply {
            setDataSource(this@SoundListenerService, alarmUri)
            setAudioStreamType(AudioManager.STREAM_ALARM)
            isLooping = true
            prepare()
            start()
        }

        // 3. تشغيل الاهتزاز
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 300, 500), 0))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(longArrayOf(0, 500, 300, 500), 0)
        }

        // 4. تشغيل الفلاش
        toggleFlashlight(true)

        // إيقاف التنبيه تلقائياً بعد 10 ثوانٍ والعودة للاستماع
        handler.postDelayed({
            stopResponse()
        }, 10000)
    }

    private fun stopResponse() {
        mediaPlayer?.stop()
        mediaPlayer?.release()
        mediaPlayer = null

        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        vibrator.cancel()

        toggleFlashlight(false)
        isAlarmPlaying = false
        handler.post(checkAudioRunnable)
    }

    private fun toggleFlashlight(state: Boolean) {
        try {
            val cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList[0]
            cameraManager.setTorchMode(cameraId, state)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isListening = false
        handler.removeCallbacksAndMessages(null)
        try {
            mediaRecorder?.stop()
            mediaRecorder?.release()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        mediaRecorder = null
        stopResponse()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
