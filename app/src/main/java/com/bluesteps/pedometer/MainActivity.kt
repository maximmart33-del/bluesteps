package com.bluesteps.pedometer

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private enum class MainTab { HOME, HISTORY, SETTINGS }
    private enum class Period { DAY, WEEK, MONTH }

    private lateinit var prefs: PrefsManager
    private lateinit var db: StepDatabaseHelper

    private lateinit var contentContainer: LinearLayout
    private lateinit var periodSwitcher: LinearLayout
    private lateinit var tabDay: TextView
    private lateinit var tabWeek: TextView
    private lateinit var tabMonth: TextView
    private lateinit var btnQuickGoal: TextView

    private lateinit var navHome: LinearLayout
    private lateinit var navHistory: LinearLayout
    private lateinit var navSettings: LinearLayout
    private lateinit var navHomeLabel: TextView
    private lateinit var navHistoryLabel: TextView
    private lateinit var navSettingsLabel: TextView

    private var currentTab = MainTab.HOME
    private var currentPeriod = Period.DAY

    private var selectedDate: LocalDate = LocalDate.now()
    private var selectedWeekMonday: LocalDate = StepUtils.mondayOf(LocalDate.now())
    private var selectedYearMonth: YearMonth = YearMonth.now()
    private var historyFilterYear: Int? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        startStepServiceIfPermitted()
        render()
    }

    private val stepsReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (currentTab == MainTab.HOME || currentTab == MainTab.HISTORY) {
                render()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = PrefsManager(this)
        db = StepDatabaseHelper(this)

        bindViews()
        setupListeners()
        requestNeededPermissions()
        render()
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter(StepCounterService.ACTION_STEPS_UPDATED)
        ContextCompat.registerReceiver(
            this,
            stepsReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        startStepServiceIfPermitted()
        render()
    }

    override fun onPause() {
        super.onPause()
        runCatching { unregisterReceiver(stepsReceiver) }
    }

    private fun bindViews() {
        contentContainer = findViewById(R.id.contentContainer)
        periodSwitcher = findViewById(R.id.periodSwitcher)
        tabDay = findViewById(R.id.tabDay)
        tabWeek = findViewById(R.id.tabWeek)
        tabMonth = findViewById(R.id.tabMonth)
        btnQuickGoal = findViewById(R.id.btnQuickGoal)

        navHome = findViewById(R.id.navHome)
        navHistory = findViewById(R.id.navHistory)
        navSettings = findViewById(R.id.navSettings)
        navHomeLabel = findViewById(R.id.navHomeLabel)
        navHistoryLabel = findViewById(R.id.navHistoryLabel)
        navSettingsLabel = findViewById(R.id.navSettingsLabel)
    }

    private fun setupListeners() {
        tabDay.setOnClickListener {
            currentPeriod = Period.DAY
            updatePeriodPills()
            render()
        }
        tabWeek.setOnClickListener {
            currentPeriod = Period.WEEK
            updatePeriodPills()
            render()
        }
        tabMonth.setOnClickListener {
            currentPeriod = Period.MONTH
            updatePeriodPills()
            render()
        }

        btnQuickGoal.setOnClickListener { showGoalDialog() }

        navHome.setOnClickListener {
            currentTab = MainTab.HOME
            updateNavUI()
            render()
        }
        navHistory.setOnClickListener {
            currentTab = MainTab.HISTORY
            updateNavUI()
            render()
        }
        navSettings.setOnClickListener {
            currentTab = MainTab.SETTINGS
            updateNavUI()
            render()
        }
    }

    private fun requestNeededPermissions() {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION)
                != PackageManager.PERMISSION_GRANTED
            ) {
                perms.add(Manifest.permission.ACTIVITY_RECOGNITION)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                perms.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (perms.isNotEmpty()) {
            permissionLauncher.launch(perms.toTypedArray())
        } else {
            startStepServiceIfPermitted()
        }
    }

    private fun hasActivityPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) ==
                PackageManager.PERMISSION_GRANTED
        } else true
    }

    private fun hasNotifPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else true
    }

    private fun startStepServiceIfPermitted() {
        if (hasActivityPermission()) {
            StepCounterService.start(this)
        }
    }

    private fun updatePeriodPills() {
        val selectedBg = R.drawable.bg_pill_selected
        val primary = ContextCompat.getColor(this, R.color.text_primary)
        val secondary = ContextCompat.getColor(this, R.color.text_secondary)

        tabDay.background = if (currentPeriod == Period.DAY) ContextCompat.getDrawable(this, selectedBg) else null
        tabWeek.background = if (currentPeriod == Period.WEEK) ContextCompat.getDrawable(this, selectedBg) else null
        tabMonth.background = if (currentPeriod == Period.MONTH) ContextCompat.getDrawable(this, selectedBg) else null

        tabDay.setTextColor(if (currentPeriod == Period.DAY) primary else secondary)
        tabWeek.setTextColor(if (currentPeriod == Period.WEEK) primary else secondary)
        tabMonth.setTextColor(if (currentPeriod == Period.MONTH) primary else secondary)
    }

    private fun updateNavUI() {
        val activeColor = ContextCompat.getColor(this, R.color.cyan_primary)
        val inactiveColor = ContextCompat.getColor(this, R.color.text_secondary)

        navHomeLabel.setTextColor(if (currentTab == MainTab.HOME) activeColor else inactiveColor)
        navHistoryLabel.setTextColor(if (currentTab == MainTab.HISTORY) activeColor else inactiveColor)
        navSettingsLabel.setTextColor(if (currentTab == MainTab.SETTINGS) activeColor else inactiveColor)

        navHomeLabel.setTypeface(null, if (currentTab == MainTab.HOME) Typeface.BOLD else Typeface.NORMAL)
        navHistoryLabel.setTypeface(null, if (currentTab == MainTab.HISTORY) Typeface.BOLD else Typeface.NORMAL)
        navSettingsLabel.setTypeface(null, if (currentTab == MainTab.SETTINGS) Typeface.BOLD else Typeface.NORMAL)

        periodSwitcher.visibility = if (currentTab == MainTab.HOME) View.VISIBLE else View.GONE
    }

    private fun render() {
        updateNavUI()
        updatePeriodPills()
        contentContainer.removeAllViews()

        if (!hasActivityPermission()) {
            addPermissionBanner()
        }

        when (currentTab) {
            MainTab.HOME -> when (currentPeriod) {
                Period.DAY -> renderDayView()
                Period.WEEK -> renderWeekView()
                Period.MONTH -> renderMonthView()
            }
            MainTab.HISTORY -> renderHistoryView()
            MainTab.SETTINGS -> renderSettingsView()
        }
    }

    private fun addPermissionBanner() {
        val card = makeCard(highlight = true)
        val title = makeText("Нужно разрешение на шагомер", 15f, R.color.cyan_bright, bold = true)
        val desc = makeText(
            "Разрешите доступ к физической активности и уведомлениям, чтобы шаги считались в фоне и отображались на экране блокировки.",
            13f,
            R.color.text_secondary
        ).apply { setPadding(0, dp(4), 0, dp(10)) }
        val btn = makeCyanButton("Выдать разрешения") { requestNeededPermissions() }
        card.addView(title)
        card.addView(desc)
        card.addView(btn)
        contentContainer.addView(card)
    }

    // =========================================================================
    // DAY VIEW
    // =========================================================================
    private fun renderDayView() {
        val dateKey = StepUtils.dateToKey(selectedDate)
        val record = db.getRecord(dateKey, prefs.dailyGoal)
        val steps = record.steps
        val goal = if (selectedDate == LocalDate.now()) prefs.dailyGoal else record.goal
        val allStats = db.getAllTimeStats(prefs.dailyGoal)

        // Date Navigation Row
        val navRow = makeNavRow(
            label = StepUtils.formatDateHuman(selectedDate),
            canGoNext = selectedDate.isBefore(LocalDate.now()),
            onPrev = {
                selectedDate = selectedDate.minusDays(1)
                render()
            },
            onNext = {
                if (selectedDate.isBefore(LocalDate.now())) {
                    selectedDate = selectedDate.plusDays(1)
                    render()
                }
            }
        )
        contentContainer.addView(navRow)

        // Circular Ring Card
        val ringFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(248), dp(248)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(6)
                bottomMargin = dp(14)
            }
        }

        val ringView = CircularProgressView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setProgress(steps, goal)
        }
        ringFrame.addView(ringView)

        val centerBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val pct = ((steps.toFloat() / goal.coerceAtLeast(1).toFloat()) * 100f).roundToInt()
        val topBadgeText = if (steps >= goal) "🔥 Цель выполнена!" else "$pct% от цели"
        val topBadgeColor = if (steps >= goal) R.color.flame_orange else R.color.cyan_bright

        centerBox.addView(makeText(topBadgeText, 13f, topBadgeColor, bold = true).apply {
            gravity = Gravity.CENTER
        })
        centerBox.addView(makeText(StepUtils.formatNumber(steps), 42f, R.color.text_primary, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(2))
        })
        centerBox.addView(makeText("из ${StepUtils.formatNumber(goal)} шагов", 14f, R.color.text_secondary).apply {
            gravity = Gravity.CENTER
        })
        ringFrame.addView(centerBox)
        ringFrame.setOnClickListener { showGoalDialog() }
        contentContainer.addView(ringFrame)

        // 4 Metric Cards Row
        val metricsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

        val kcal = StepUtils.calcKcal(steps, prefs.weightKg)
        val dist = StepUtils.formatDistance(steps, prefs.stepLengthCm)
        val mins = StepUtils.calcMinutes(steps)

        metricsRow.addView(makeMetricTile("🔥 ${allStats.currentStreak}", "Огоньки (${allStats.totalFlames})", R.color.flame_orange))
        metricsRow.addView(makeSpacerH(8))
        metricsRow.addView(makeMetricTile("$kcal", "ккал", R.color.cyan_bright))
        metricsRow.addView(makeSpacerH(8))
        metricsRow.addView(makeMetricTile(dist, "дистанция", R.color.text_primary))
        metricsRow.addView(makeSpacerH(8))
        metricsRow.addView(makeMetricTile("$mins", "мин", R.color.text_primary))
        contentContainer.addView(metricsRow)

        // 7-Day Strip (Mon - Sun of selectedDate's week)
        val weekMon = StepUtils.mondayOf(selectedDate)
        val weekSun = weekMon.plusDays(6)
        val weekMap = db.getRecordsBetween(StepUtils.dateToKey(weekMon), StepUtils.dateToKey(weekSun))

        val stripCard = makeCard()
        stripCard.addView(makeText("Эта неделя (Пн – Вс)", 13f, R.color.text_secondary, bold = true).apply {
            setPadding(0, 0, 0, dp(10))
        })

        val daysRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val dowLabels = arrayOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
        for (i in 0 until 7) {
            val d = weekMon.plusDays(i.toLong())
            val rec = weekMap[StepUtils.dateToKey(d)]
            val dSteps = rec?.steps ?: 0
            val dGoal = rec?.goal ?: prefs.dailyGoal
            val reached = dSteps >= dGoal && dGoal > 0
            val isSelected = d == selectedDate

            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setPadding(dp(2), dp(6), dp(2), dp(6))
                if (isSelected) {
                    background = makeRoundedBg("#1A00D2FF", "#00D2FF", 12)
                }
                setOnClickListener {
                    if (!d.isAfter(LocalDate.now())) {
                        selectedDate = d
                        render()
                    }
                }
            }

            col.addView(makeText(dowLabels[i], 11f, if (isSelected) R.color.cyan_bright else R.color.text_secondary, bold = isSelected).apply {
                gravity = Gravity.CENTER
            })
            val iconTxt = when {
                reached -> "🔥"
                dSteps > 0 -> "●"
                else -> "○"
            }
            val iconColor = when {
                reached -> R.color.flame_orange
                dSteps > 0 -> R.color.cyan_primary
                else -> R.color.text_muted
            }
            col.addView(makeText(iconTxt, 15f, iconColor).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, dp(2))
            })
            col.addView(makeText(if (dSteps > 0) StepUtils.formatCompact(dSteps) else "0", 10f, R.color.text_secondary).apply {
                gravity = Gravity.CENTER
            })
            daysRow.addView(col)
        }
        stripCard.addView(daysRow)
        contentContainer.addView(stripCard)

        // Weekly Comparison + All-Time Max/Min Card
        val thisWeekTotal = (0 until 7).sumOf { weekMap[StepUtils.dateToKey(weekMon.plusDays(it.toLong()))]?.steps ?: 0 }
        val prevMon = weekMon.minusWeeks(1)
        val prevMap = db.getRecordsBetween(StepUtils.dateToKey(prevMon), StepUtils.dateToKey(prevMon.plusDays(6)))
        val prevWeekTotal = (0 until 7).sumOf { prevMap[StepUtils.dateToKey(prevMon.plusDays(it.toLong()))]?.steps ?: 0 }

        val compCard = makeCard(highlight = true)
        compCard.addView(makeText("Сравнение с прошлой неделей", 13f, R.color.text_secondary, bold = true))
        compCard.addView(makeComparisonView(thisWeekTotal, prevWeekTotal, "прошлой недели"))

        val divider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
                topMargin = dp(12)
                bottomMargin = dp(12)
            }
            setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.stroke_subtle))
        }
        compCard.addView(divider)

        val maxMinRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val maxVal = allStats.maxDay?.let { "${StepUtils.formatNumber(it.steps)} ш." } ?: "0 ш."
        val maxSub = allStats.maxDay?.let { StepUtils.formatDateHuman(StepUtils.keyToDate(it.date)) } ?: "нет данных"
        val minVal = allStats.minActiveDay?.let { "${StepUtils.formatNumber(it.steps)} ш." } ?: "0 ш."
        val minSub = allStats.minActiveDay?.let { StepUtils.formatDateHuman(StepUtils.keyToDate(it.date)) } ?: "нет данных"

        maxMinRow.addView(makeStatColumn("🏆 Максимум за день", maxVal, maxSub, R.color.cyan_bright))
        maxMinRow.addView(makeStatColumn("📉 Минимум за день", minVal, minSub, R.color.text_primary))
        compCard.addView(maxMinRow)
        contentContainer.addView(compCard)
    }

    // =========================================================================
    // WEEK VIEW
    // =========================================================================
    private fun renderWeekView() {
        val currentMonday = StepUtils.mondayOf(LocalDate.now())
        val navRow = makeNavRow(
            label = StepUtils.formatWeekRange(selectedWeekMonday),
            canGoNext = selectedWeekMonday.isBefore(currentMonday),
            onPrev = {
                selectedWeekMonday = selectedWeekMonday.minusWeeks(1)
                render()
            },
            onNext = {
                if (selectedWeekMonday.isBefore(currentMonday)) {
                    selectedWeekMonday = selectedWeekMonday.plusWeeks(1)
                    render()
                }
            }
        )
        contentContainer.addView(navRow)

        val sunday = selectedWeekMonday.plusDays(6)
        val map = db.getRecordsBetween(StepUtils.dateToKey(selectedWeekMonday), StepUtils.dateToKey(sunday))

        val dayValues = mutableListOf<Int>()
        var totalSteps = 0
        var flamesCount = 0
        var maxRec: DayRecord? = null
        var minActiveRec: DayRecord? = null

        for (i in 0 until 7) {
            val d = selectedWeekMonday.plusDays(i.toLong())
            val key = StepUtils.dateToKey(d)
            val rec = map[key] ?: DayRecord(key, 0, prefs.dailyGoal)
            dayValues.add(rec.steps)
            totalSteps += rec.steps
            if (rec.isGoalReached) flamesCount++
            if (rec.steps > 0) {
                if (maxRec == null || rec.steps > maxRec.steps) maxRec = rec
                if (minActiveRec == null || rec.steps < minActiveRec.steps) minActiveRec = rec
            }
        }

        // Previous week for comparison
        val prevMon = selectedWeekMonday.minusWeeks(1)
        val prevMap = db.getRecordsBetween(StepUtils.dateToKey(prevMon), StepUtils.dateToKey(prevMon.plusDays(6)))
        val prevTotal = (0 until 7).sumOf { prevMap[StepUtils.dateToKey(prevMon.plusDays(it.toLong()))]?.steps ?: 0 }

        // Summary Card
        val sumCard = makeCard(highlight = true)
        sumCard.addView(makeText("Всего за неделю", 13f, R.color.text_secondary))
        sumCard.addView(makeText("${StepUtils.formatNumber(totalSteps)} шагов", 30f, R.color.text_primary, bold = true).apply {
            setPadding(0, dp(2), 0, dp(4))
        })
        val avg = totalSteps / 7
        sumCard.addView(makeText("В среднем: ${StepUtils.formatNumber(avg)} / день   •   🔥 $flamesCount из 7", 13f, R.color.cyan_bright))
        sumCard.addView(makeComparisonView(totalSteps, prevTotal, "прошлой недели").apply {
            setPadding(0, dp(8), 0, 0)
        })
        contentContainer.addView(sumCard)

        // Bar Chart Card
        val chartCard = makeCard()
        chartCard.addView(makeText("График по дням (пунктир — цель ${StepUtils.formatNumber(prefs.dailyGoal)})", 12f, R.color.text_secondary).apply {
            setPadding(0, 0, 0, dp(8))
        })
        val chart = StepsBarChartView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(210))
            setData(listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"), dayValues, prefs.dailyGoal)
        }
        chartCard.addView(chart)
        contentContainer.addView(chartCard)

        // Max / Min of Week Card
        val mmCard = makeCard()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        row.addView(
            makeStatColumn(
                "🏆 Максимум недели",
                maxRec?.let { "${StepUtils.formatNumber(it.steps)} ш." } ?: "0 ш.",
                maxRec?.let { StepUtils.formatDateHuman(StepUtils.keyToDate(it.date)) } ?: "—",
                R.color.cyan_bright
            )
        )
        row.addView(
            makeStatColumn(
                "📉 Минимум недели",
                minActiveRec?.let { "${StepUtils.formatNumber(it.steps)} ш." } ?: "0 ш.",
                minActiveRec?.let { StepUtils.formatDateHuman(StepUtils.keyToDate(it.date)) } ?: "—",
                R.color.text_primary
            )
        )
        mmCard.addView(row)
        contentContainer.addView(mmCard)
    }

    // =========================================================================
    // MONTH VIEW
    // =========================================================================
    private fun renderMonthView() {
        val nowYm = YearMonth.now()
        val navRow = makeNavRow(
            label = StepUtils.formatMonthYear(selectedYearMonth.year, selectedYearMonth.monthValue),
            canGoNext = selectedYearMonth.isBefore(nowYm),
            onPrev = {
                selectedYearMonth = selectedYearMonth.minusMonths(1)
                render()
            },
            onNext = {
                if (selectedYearMonth.isBefore(nowYm)) {
                    selectedYearMonth = selectedYearMonth.plusMonths(1)
                    render()
                }
            }
        )
        contentContainer.addView(navRow)

        val firstDay = selectedYearMonth.atDay(1)
        val lastDay = selectedYearMonth.atEndOfMonth()
        val map = db.getRecordsBetween(StepUtils.dateToKey(firstDay), StepUtils.dateToKey(lastDay))

        var totalSteps = 0
        var activeDays = 0
        var flamesCount = 0
        var maxRec: DayRecord? = null
        var minActiveRec: DayRecord? = null

        for (day in 1..selectedYearMonth.lengthOfMonth()) {
            val d = selectedYearMonth.atDay(day)
            val rec = map[StepUtils.dateToKey(d)]
            if (rec != null) {
                totalSteps += rec.steps
                if (rec.isGoalReached) flamesCount++
                if (rec.steps > 0) {
                    activeDays++
                    if (maxRec == null || rec.steps > maxRec.steps) maxRec = rec
                    if (minActiveRec == null || rec.steps < minActiveRec.steps) minActiveRec = rec
                }
            }
        }

        // Previous month comparison
        val prevYm = selectedYearMonth.minusMonths(1)
        val prevMap = db.getRecordsBetween(StepUtils.dateToKey(prevYm.atDay(1)), StepUtils.dateToKey(prevYm.atEndOfMonth()))
        val prevTotal = prevMap.values.sumOf { it.steps }

        val sumCard = makeCard(highlight = true)
        sumCard.addView(makeText("Всего за месяц", 13f, R.color.text_secondary))
        sumCard.addView(makeText("${StepUtils.formatNumber(totalSteps)} шагов", 30f, R.color.text_primary, bold = true).apply {
            setPadding(0, dp(2), 0, dp(4))
        })
        val avg = if (activeDays > 0) totalSteps / activeDays else 0
        sumCard.addView(makeText("Среднее: ${StepUtils.formatNumber(avg)} / активный день   •   🔥 $flamesCount", 13f, R.color.cyan_bright))
        sumCard.addView(makeComparisonView(totalSteps, prevTotal, "прошлого месяца").apply {
            setPadding(0, dp(8), 0, 0)
        })
        contentContainer.addView(sumCard)

        // Calendar Grid Card
        val calCard = makeCard()
        calCard.addView(makeText("Календарь шагов (нажмите на день для деталей)", 12f, R.color.text_secondary).apply {
            setPadding(0, 0, 0, dp(10))
        })

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
        }
        arrayOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach { dow ->
            headerRow.addView(makeText(dow, 11f, R.color.text_muted, bold = true).apply {
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
        }
        calCard.addView(headerRow)

        val grid = GridLayout(this).apply {
            columnCount = 7
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val startOffset = firstDay.dayOfWeek.value - 1 // Monday = 0
        for (i in 0 until startOffset) {
            val empty = View(this).apply {
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = dp(48)
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                }
            }
            grid.addView(empty)
        }

        for (day in 1..selectedYearMonth.lengthOfMonth()) {
            val d = selectedYearMonth.atDay(day)
            val rec = map[StepUtils.dateToKey(d)]
            val dSteps = rec?.steps ?: 0
            val reached = rec?.isGoalReached == true
            val isToday = d == LocalDate.now()

            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = dp(52)
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(dp(2), dp(2), dp(2), dp(2))
                }
                background = when {
                    reached -> makeRoundedBg("#24FF7A00", "#FF7A00", 10)
                    isToday -> makeRoundedBg("#2200D2FF", "#00D2FF", 10)
                    dSteps > 0 -> makeRoundedBg("#14243D", "#1E324D", 10)
                    else -> makeRoundedBg("#0A1220", "#111F33", 10)
                }
                setOnClickListener {
                    if (!d.isAfter(LocalDate.now())) {
                        selectedDate = d
                        currentPeriod = Period.DAY
                        render()
                    }
                }
            }

            val dayTxt = if (reached) "$day🔥" else "$day"
            cell.addView(makeText(dayTxt, 11f, if (reached || isToday) R.color.text_primary else R.color.text_secondary, bold = isToday || reached).apply {
                gravity = Gravity.CENTER
            })
            if (dSteps > 0) {
                cell.addView(makeText(StepUtils.formatCompact(dSteps), 9.5f, R.color.cyan_bright).apply {
                    gravity = Gravity.CENTER
                })
            }
            grid.addView(cell)
        }
        calCard.addView(grid)
        contentContainer.addView(calCard)

        // Month Max/Min
        val mmCard = makeCard()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        row.addView(
            makeStatColumn(
                "🏆 Максимум месяца",
                maxRec?.let { "${StepUtils.formatNumber(it.steps)} ш." } ?: "0 ш.",
                maxRec?.let { StepUtils.formatDateHuman(StepUtils.keyToDate(it.date)) } ?: "—",
                R.color.cyan_bright
            )
        )
        row.addView(
            makeStatColumn(
                "📉 Минимум месяца",
                minActiveRec?.let { "${StepUtils.formatNumber(it.steps)} ш." } ?: "0 ш.",
                minActiveRec?.let { StepUtils.formatDateHuman(StepUtils.keyToDate(it.date)) } ?: "—",
                R.color.text_primary
            )
        )
        mmCard.addView(row)
        contentContainer.addView(mmCard)
    }

    // =========================================================================
    // HISTORY TAB
    // =========================================================================
    private fun renderHistoryView() {
        val stats = db.getAllTimeStats(prefs.dailyGoal)
        val allRecords = db.getAllRecordsDesc()

        // All-Time Overview Card
        val heroCard = makeCard(highlight = true)
        heroCard.addView(makeText("Статистика за всё время", 15f, R.color.cyan_bright, bold = true).apply {
            setPadding(0, 0, 0, dp(10))
        })

        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        row1.addView(makeStatColumn("Всего шагов", StepUtils.formatLong(stats.totalSteps), "за всю историю", R.color.text_primary))
        row1.addView(makeStatColumn("🔥 Всего огоньков", "${stats.totalFlames}", "Лучшая серия: ${stats.bestStreak}", R.color.flame_orange))
        heroCard.addView(row1)

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        row2.addView(
            makeStatColumn(
                "🏆 Рекорд (Макс)",
                stats.maxDay?.let { "${StepUtils.formatNumber(it.steps)}" } ?: "0",
                stats.maxDay?.let { StepUtils.formatDateHuman(StepUtils.keyToDate(it.date)) } ?: "—",
                R.color.cyan_bright
            )
        )
        row2.addView(
            makeStatColumn(
                "📉 Минимум (>0)",
                stats.minActiveDay?.let { "${StepUtils.formatNumber(it.steps)}" } ?: "0",
                stats.minActiveDay?.let { StepUtils.formatDateHuman(StepUtils.keyToDate(it.date)) } ?: "—",
                R.color.text_secondary
            )
        )
        heroCard.addView(row2)
        contentContainer.addView(heroCard)

        // Year Filter Chips
        val years = allRecords.mapNotNull { runCatching { StepUtils.keyToDate(it.date).year }.getOrNull() }.distinct().sortedDescending()
        if (years.isNotEmpty()) {
            val chipsRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10)
                }
            }
            chipsRow.addView(makeFilterChip("Все годы", historyFilterYear == null) {
                historyFilterYear = null
                render()
            })
            years.forEach { y ->
                chipsRow.addView(makeSpacerH(6))
                chipsRow.addView(makeFilterChip("$y", historyFilterYear == y) {
                    historyFilterYear = y
                    render()
                })
            }
            contentContainer.addView(chipsRow)
        }

        // Daily List
        val filtered = allRecords.filter { rec ->
            historyFilterYear == null || runCatching { StepUtils.keyToDate(rec.date).year == historyFilterYear }.getOrDefault(true)
        }

        if (filtered.isEmpty()) {
            val emptyCard = makeCard()
            emptyCard.addView(makeText("История пока пуста", 15f, R.color.text_primary, bold = true))
            emptyCard.addView(makeText("Пройдите первые шаги с телефоном — каждый день автоматически сохранится здесь навсегда.", 13f, R.color.text_secondary).apply {
                setPadding(0, dp(4), 0, 0)
            })
            contentContainer.addView(emptyCard)
        } else {
            for (rec in filtered) {
                val date = runCatching { StepUtils.keyToDate(rec.date) }.getOrNull() ?: continue
                val itemCard = makeCard()
                val top = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                }
                val dateLabel = makeText(StepUtils.formatDateHuman(date), 14f, R.color.text_primary, bold = true).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                val stepsLabel = makeText(
                    "${StepUtils.formatNumber(rec.steps)} / ${StepUtils.formatNumber(rec.goal)} ${if (rec.isGoalReached) "🔥" else ""}",
                    14f,
                    if (rec.isGoalReached) R.color.flame_orange else R.color.cyan_bright,
                    bold = true
                )
                top.addView(dateLabel)
                top.addView(stepsLabel)
                itemCard.addView(top)

                val pct = ((rec.steps.toFloat() / rec.goal.coerceAtLeast(1).toFloat()) * 100f).toInt().coerceIn(0, 100)
                val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6)).apply {
                        topMargin = dp(8)
                        bottomMargin = dp(4)
                    }
                    max = 100
                    progress = pct
                    progressDrawable = ContextCompat.getDrawable(this@MainActivity, R.drawable.widget_progress_drawable)
                }
                itemCard.addView(bar)

                val kcal = StepUtils.calcKcal(rec.steps, prefs.weightKg)
                val dist = StepUtils.formatDistance(rec.steps, prefs.stepLengthCm)
                itemCard.addView(makeText("$kcal ккал · $dist · $pct%", 11.5f, R.color.text_secondary))

                itemCard.setOnClickListener {
                    selectedDate = date
                    currentTab = MainTab.HOME
                    currentPeriod = Period.DAY
                    render()
                }
                contentContainer.addView(itemCard)
            }
        }
    }

    // =========================================================================
    // SETTINGS TAB
    // =========================================================================
    @SuppressLint("UseSwitchCompatOrMaterialCode")
    private fun renderSettingsView() {
        // Daily Goal Card
        val goalCard = makeCard(highlight = true)
        goalCard.addView(makeText("Ежедневная цель шагов", 16f, R.color.text_primary, bold = true))
        goalCard.addView(makeText("Текущая цель: ${StepUtils.formatNumber(prefs.dailyGoal)} шагов в день", 13f, R.color.cyan_bright).apply {
            setPadding(0, dp(4), 0, dp(10))
        })

        val presetsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        listOf(5000, 10000, 15000, 20000).forEachIndexed { idx, value ->
            if (idx > 0) presetsRow.addView(makeSpacerH(6))
            val chip = makeFilterChip(StepUtils.formatCompact(value), prefs.dailyGoal == value) {
                applyNewGoal(value)
            }
            chip.layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f)
            presetsRow.addView(chip)
        }
        goalCard.addView(presetsRow)
        goalCard.addView(makeCyanButton("Ввести свою цель") { showGoalDialog() })
        contentContainer.addView(goalCard)

        // Lockscreen & Widget Card
        val lockCard = makeCard()
        lockCard.addView(makeText("Экран блокировки и виджет", 16f, R.color.text_primary, bold = true))

        val switchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(10)
            }
        }
        val switchLabel = makeText("Показывать шаги на экране блокировки", 13.5f, R.color.text_secondary).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val lockSwitch = Switch(this).apply {
            isChecked = prefs.lockscreenEnabled
            setOnCheckedChangeListener { _, checked ->
                prefs.lockscreenEnabled = checked
                StepCounterService.refreshNotification(this@MainActivity)
            }
        }
        switchRow.addView(switchLabel)
        switchRow.addView(lockSwitch)
        lockCard.addView(switchRow)

        lockCard.addView(makeText(
            "💡 Совет для рабочего стола: удерживайте палец на пустом месте рабочего стола → «Виджеты» → найдите «BlueSteps Шагомер».",
            12f,
            R.color.text_muted
        ).apply { setPadding(0, dp(10), 0, 0) })
        contentContainer.addView(lockCard)

        // Personal Body Parameters Card
        val bodyCard = makeCard()
        bodyCard.addView(makeText("Параметры расчёта (ккал и дистанция)", 15f, R.color.text_primary, bold = true))
        bodyCard.addView(makeText("Длина шага: ${prefs.stepLengthCm} см  •  Вес: ${prefs.weightKg} кг", 13f, R.color.cyan_bright).apply {
            setPadding(0, dp(4), 0, dp(10))
        })
        bodyCard.addView(makeOutlineButton("Изменить длину шага и вес") { showBodyParamsDialog() })
        contentContainer.addView(bodyCard)

        // Background Work / Battery Settings Card
        val bgCard = makeCard()
        bgCard.addView(makeText("Стабильная работа в фоне", 15f, R.color.text_primary, bold = true))
        bgCard.addView(makeText(
            "Чтобы Android не останавливал подсчёт шагов, откройте настройки приложения → «Контроль активности» → выберите «Нет ограничений» и включите «Автозапуск».",
            12.5f,
            R.color.text_secondary
        ).apply { setPadding(0, dp(6), 0, dp(10)) })

        val permStatus = "Датчик шагов: ${if (hasActivityPermission()) "✅" else "❌"}   •   Уведомления: ${if (hasNotifPermission()) "✅" else "❌"}"
        bgCard.addView(makeText(permStatus, 12.5f, R.color.cyan_bright).apply {
            setPadding(0, 0, 0, dp(10))
        })

        bgCard.addView(makeOutlineButton("Открыть настройки приложения") {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            startActivity(intent)
        })
        contentContainer.addView(bgCard)
    }

    // =========================================================================
    // DIALOGS
    // =========================================================================
    private fun showGoalDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(8))
        }
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Например: 10000"
            setText(prefs.dailyGoal.toString())
            setSelection(text.length)
        }
        container.addView(input)

        AlertDialog.Builder(this)
            .setTitle("Ежедневная цель шагов")
            .setMessage("Цель сохранится для всех будущих дней.")
            .setView(container)
            .setPositiveButton("Сохранить") { _, _ ->
                val value = input.text.toString().trim().toIntOrNull()
                if (value != null && value >= 100) {
                    applyNewGoal(value)
                } else {
                    Toast.makeText(this, "Введите число от 100", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun applyNewGoal(newGoal: Int) {
        prefs.dailyGoal = newGoal
        db.updateTodayGoal(StepUtils.todayKey(), newGoal)
        StepCounterService.refreshNotification(this)
        StepWidgetProvider.updateAllWidgets(this)
        Toast.makeText(this, "Цель обновлена: ${StepUtils.formatNumber(newGoal)} шагов", Toast.LENGTH_SHORT).show()
        render()
    }

    private fun showBodyParamsDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(8))
        }
        val stepInput = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Длина шага (см), например 76"
            setText(prefs.stepLengthCm.toString())
        }
        val weightInput = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Вес (кг), например 70"
            setText(prefs.weightKg.toString())
        }
        container.addView(makeText("Длина шага (см):", 12f, R.color.text_secondary))
        container.addView(stepInput)
        container.addView(makeText("Вес (кг):", 12f, R.color.text_secondary).apply { setPadding(0, dp(8), 0, 0) })
        container.addView(weightInput)

        AlertDialog.Builder(this)
            .setTitle("Параметры расчёта")
            .setView(container)
            .setPositiveButton("Сохранить") { _, _ ->
                stepInput.text.toString().toIntOrNull()?.let { prefs.stepLengthCm = it }
                weightInput.text.toString().toIntOrNull()?.let { prefs.weightKg = it }
                StepCounterService.refreshNotification(this)
                StepWidgetProvider.updateAllWidgets(this)
                render()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    // =========================================================================
    // UI BUILDER HELPERS
    // =========================================================================
    private fun makeCard(highlight: Boolean = false): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(
                this@MainActivity,
                if (highlight) R.drawable.bg_card_highlight else R.drawable.bg_card_dark
            )
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
    }

    private fun makeNavRow(
        label: String,
        canGoNext: Boolean,
        onPrev: () -> Unit,
        onNext: () -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(42)
            ).apply { bottomMargin = dp(6) }
        }

        val btnPrev = makeText("‹", 24f, R.color.cyan_bright, bold = true).apply {
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(44), ViewGroup.LayoutParams.MATCH_PARENT)
            setOnClickListener { onPrev() }
        }
        val tvCenter = makeText(label, 16f, R.color.text_primary, bold = true).apply {
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnNext = makeText("›", 24f, if (canGoNext) R.color.cyan_bright else R.color.text_muted, bold = true).apply {
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(44), ViewGroup.LayoutParams.MATCH_PARENT)
            isEnabled = canGoNext
            setOnClickListener { onNext() }
        }
        row.addView(btnPrev)
        row.addView(tvCenter)
        row.addView(btnNext)
        return row
    }

    private fun makeMetricTile(value: String, label: String, valueColorRes: Int): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_card_dark)
            setPadding(dp(6), dp(12), dp(6), dp(12))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            addView(makeText(value, 15f, valueColorRes, bold = true).apply { gravity = Gravity.CENTER })
            addView(makeText(label, 10.5f, R.color.text_secondary).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(2), 0, 0)
            })
        }
    }

    private fun makeStatColumn(title: String, value: String, subtitle: String, valueColorRes: Int): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            addView(makeText(title, 11.5f, R.color.text_secondary))
            addView(makeText(value, 17f, valueColorRes, bold = true).apply { setPadding(0, dp(2), 0, dp(1)) })
            addView(makeText(subtitle, 11f, R.color.text_muted))
        }
    }

    private fun makeComparisonView(currentTotal: Int, prevTotal: Int, periodName: String): TextView {
        val diff = currentTotal - prevTotal
        val text: String
        val colorRes: Int

        if (prevTotal == 0 && currentTotal == 0) {
            text = "Пока нет данных для сравнения"
            colorRes = R.color.text_muted
        } else if (prevTotal == 0) {
            text = "▲ +${StepUtils.formatNumber(currentTotal)} шагов к показателю $periodName"
            colorRes = R.color.green_positive
        } else {
            val pct = ((diff.toFloat() / prevTotal.toFloat()) * 100f).roundToInt()
            if (diff >= 0) {
                text = "▲ +${StepUtils.formatNumber(diff)} шагов (+$pct%) больше $periodName"
                colorRes = R.color.green_positive
            } else {
                text = "▼ -${StepUtils.formatNumber(abs(diff))} шагов ($pct%) меньше $periodName"
                colorRes = R.color.red_negative
            }
        }
        return makeText(text, 13f, colorRes, bold = true).apply {
            setPadding(0, dp(4), 0, 0)
        }
    }

    private fun makeCyanButton(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.bg_primary))
            gravity = Gravity.CENTER
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_button_cyan)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44))
            setOnClickListener { onClick() }
        }
    }

    private fun makeOutlineButton(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.cyan_bright))
            gravity = Gravity.CENTER
            background = makeRoundedBg("#1000D2FF", "#00D2FF", 14)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42))
            setOnClickListener { onClick() }
        }
    }

    private fun makeFilterChip(label: String, selected: Boolean, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setTextColor(
                ContextCompat.getColor(
                    this@MainActivity,
                    if (selected) R.color.bg_primary else R.color.text_secondary
                )
            )
            background = if (selected) {
                ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_pill_selected)
            } else {
                ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_preset_chip)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun makeText(text: String, sizeSp: Float, colorRes: Int, bold: Boolean = false): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = sizeSp
            setTextColor(ContextCompat.getColor(this@MainActivity, colorRes))
            if (bold) setTypeface(null, Typeface.BOLD)
        }
    }

    private fun makeRoundedBg(fillHex: String, strokeHex: String, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(Color.parseColor(fillHex))
            setStroke(dp(1), Color.parseColor(strokeHex))
        }
    }

    private fun makeSpacerH(widthDp: Int): View {
        return View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(widthDp), 1)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()
}
