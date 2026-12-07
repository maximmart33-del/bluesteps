package com.bluesteps.pedometer

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlin.math.sqrt

class StepCounterService : Service(), SensorEventListener {

    companion object {
        const val CHANNEL_ID = "bluesteps_live_channel"
        const val NOTIF_ID = 1001
        const val ACTION_STEPS_UPDATED = "com.bluesteps.pedometer.STEPS_UPDATED"
        const val ACTION_REFRESH_NOTIF = "com.bluesteps.pedometer.REFRESH_NOTIF"

        fun start(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACTIVITY_RECOGNITION
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }
            val intent = Intent(context, StepCounterService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun refreshNotification(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACTIVITY_RECOGNITION
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }
            val intent = Intent(context, StepCounterService::class.java).apply {
                action = ACTION_REFRESH_NOTIF
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private lateinit var sensorManager: SensorManager
    private lateinit var prefs: PrefsManager
    private lateinit var db: StepDatabaseHelper

    private var stepCounterSensor: Sensor? = null
    private var accelSensor: Sensor? = null

    // Fallback accelerometer peak detection variables
    private var lastAccelMag = 9.81f
    private var lastStepTimeMs = 0L

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        prefs = PrefsManager(this)
        db = StepDatabaseHelper(this)

        createNotificationChannel()
        registerSensors()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACTIVITY_RECOGNITION
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val today = StepUtils.todayKey()
        val steps = db.getRecord(today, prefs.dailyGoal).steps
        val notification = buildNotification(steps)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    NOTIF_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
                )
            } else {
                startForeground(NOTIF_ID, notification)
            }
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }

        StepWidgetProvider.updateAllWidgets(this)
        return START_STICKY
    }

    private fun registerSensors() {
        stepCounterSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (stepCounterSensor != null) {
            sensorManager.registerListener(this, stepCounterSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            accelSensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        val today = StepUtils.todayKey()

        if (event.sensor.type == Sensor.TYPE_STEP_COUNTER) {
            val totalSinceBoot = event.values[0]
            val lastTotal = prefs.lastSensorTotal
            val lastDate = prefs.lastSensorDate

            if (lastTotal < 0f || totalSinceBoot < lastTotal) {
                // First run or phone rebooted
                prefs.lastSensorTotal = totalSinceBoot
                prefs.lastSensorDate = today
                return
            }

            val delta = (totalSinceBoot - lastTotal).toInt()
            if (delta > 0) {
                prefs.lastSensorTotal = totalSinceBoot
                prefs.lastSensorDate = today
                val newSteps = db.addSteps(today, delta, prefs.dailyGoal)
                onStepsChanged(newSteps)
            } else if (lastDate != today) {
                prefs.lastSensorDate = today
                val currentSteps = db.getRecord(today, prefs.dailyGoal).steps
                onStepsChanged(currentSteps)
            }
        } else if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]
            val mag = sqrt((x * x + y * y + z * z).toDouble()).toFloat()
            val deltaMag = mag - lastAccelMag
            lastAccelMag = mag

            val now = System.currentTimeMillis()
            if (deltaMag > 3.2f && (now - lastStepTimeMs) > 350L) {
                lastStepTimeMs = now
                val newSteps = db.addSteps(today, 1, prefs.dailyGoal)
                onStepsChanged(newSteps)
            }
        }
    }

    private fun onStepsChanged(newSteps: Int) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification(newSteps))

        val broadcast = Intent(ACTION_STEPS_UPDATED).apply {
            setPackage(packageName)
            putExtra("steps", newSteps)
        }
        sendBroadcast(broadcast)
        StepWidgetProvider.updateAllWidgets(this)
    }

    private fun buildNotification(steps: Int): Notification {
        val goal = prefs.dailyGoal
        val kcal = StepUtils.calcKcal(steps, prefs.weightKg)
        val dist = StepUtils.formatDistance(steps, prefs.stepLengthCm)
        val mins = StepUtils.calcMinutes(steps)
        val progress = ((steps.toFloat() / goal.toFloat()) * 100f).toInt().coerceIn(0, 100)
        val reached = steps >= goal

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (reached) {
            "🔥 ${StepUtils.formatNumber(steps)} шагов • Цель выполнена!"
        } else {
            "${StepUtils.formatNumber(steps)} шагов"
        }

        val subtitle = "$kcal ккал · $dist · $mins мин  •  Цель: ${StepUtils.formatNumber(goal)}"

        val visibility = if (prefs.lockscreenEnabled) {
            NotificationCompat.VISIBILITY_PUBLIC
        } else {
            NotificationCompat.VISIBILITY_SECRET
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_steps_notif)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setSubText("BlueSteps")
            .setColor(0xFF00D2FF.toInt())
            .setProgress(100, progress, false)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setVisibility(visibility)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Шагомер на экране блокировки",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Показывает количество шагов, калории и дистанцию на экране блокировки"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onDestroy() {
        sensorManager.unregisterListener(this)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
