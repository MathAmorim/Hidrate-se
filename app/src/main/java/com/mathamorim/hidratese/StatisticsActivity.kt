package com.mathamorim.hidratese

import android.graphics.Color
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.github.mikephil.charting.components.LimitLine
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.mathamorim.hidratese.data.AppDatabase
import com.mathamorim.hidratese.databinding.ActivityStatisticsBinding
import androidx.core.content.ContextCompat
import com.mathamorim.hidratese.util.ChartStyleHelper
import com.mathamorim.hidratese.util.DateUtils
import com.mathamorim.hidratese.util.StreakManager
import com.mathamorim.hidratese.util.ThemeManager
import com.mathamorim.hidratese.util.WindowInsetsHelper
import com.mathamorim.hidratese.view.ChartMarkerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class StatisticsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityStatisticsBinding
    private lateinit var db: AppDatabase

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyAccentOverlay(this)
        super.onCreate(savedInstanceState)
        binding = ActivityStatisticsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsHelper.enableEdgeToEdge(
            activity = this,
            topInsetView = binding.toolbar,
            bottomInsetView = binding.scrollContent,
            lightSystemBars = ThemeManager.isLightMode(this)
        )

        db = AppDatabase.getDatabase(this)

        setupToolbar()
        setupCharts()
        loadStatistics()
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            finish()
        }
    }

    private fun setupCharts() {
        val axisTextColor = ContextCompat.getColor(this, R.color.text_tertiary)
        val xAxisTextColor = ContextCompat.getColor(this, R.color.text_secondary)
        val gridColor = ContextCompat.getColor(this, R.color.background_tertiary)

        binding.chartWeekly.apply {
            description.isEnabled = false
            legend.isEnabled = false
            setDrawGridBackground(false)
            axisRight.isEnabled = false
            axisLeft.textColor = axisTextColor
            axisLeft.gridColor = gridColor
            axisLeft.axisMinimum = 0f
            xAxis.position = XAxis.XAxisPosition.BOTTOM
            xAxis.textColor = xAxisTextColor
            xAxis.setDrawGridLines(false)
            setTouchEnabled(true)
            setScaleEnabled(false)
            isHighlightPerTapEnabled = true
            animateY(900)
        }

        binding.chartMonthly.apply {
            description.isEnabled = false
            legend.isEnabled = false
            setDrawGridBackground(false)
            axisRight.isEnabled = false
            axisLeft.textColor = axisTextColor
            axisLeft.gridColor = gridColor
            axisLeft.axisMinimum = 0f
            xAxis.position = XAxis.XAxisPosition.BOTTOM
            xAxis.textColor = xAxisTextColor
            xAxis.setDrawGridLines(false)
            setTouchEnabled(true)
            setScaleEnabled(false)
            isHighlightPerTapEnabled = true
            animateX(900)
        }
    }

    private fun loadStatistics() {
        lifecycleScope.launch(Dispatchers.IO) {
            val todayStart = DateUtils.getStartOfDay()
            val todayEnd = DateUtils.getEndOfDay()

            val todayTotal = db.waterRecordDao().getTotalForDay(todayStart, todayEnd) ?: 0
            val totalVolume = db.waterRecordDao().getTotalVolume() ?: 0L

            val user = db.userDao().getUser()
            val goal = user?.dailyGoal ?: 2000
            val dailyTotals = db.waterRecordDao().getDailyTotals()
            val streak = StreakManager.calculateStreakFromDailyTotals(dailyTotals, goal)

            val monthlyData = getDailyTotals(30)
            val weeklyData = monthlyData.entries.toList().takeLast(7).associate { it.key to it.value }.toSortedMap()
            val weeklyAvg = if (weeklyData.isNotEmpty()) weeklyData.values.sum() / 7 else 0

            val bestDayRecord = dailyTotals.maxByOrNull { it.totalAmount }
            val bestDayDateText = bestDayRecord?.date
            val bestDayAmount = bestDayRecord?.totalAmount ?: 0

            withContext(Dispatchers.Main) {
                updateUI(todayTotal, totalVolume, streak, weeklyAvg, goal, weeklyData, monthlyData, bestDayDateText, bestDayAmount)
            }
        }
    }

    private suspend fun getDailyTotals(daysBack: Int): Map<Long, Int> {
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val startDate = today.minusDays((daysBack - 1).toLong())
        val start = startDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = DateUtils.getEndOfDay()

        val records = db.waterRecordDao().getRecordsBetween(start, end)
        val dailyTotals = mutableMapOf<Long, Int>()

        for (i in 0 until daysBack) {
            val dayStart = startDate.plusDays(i.toLong()).atStartOfDay(zoneId).toInstant().toEpochMilli()
            dailyTotals[dayStart] = 0
        }

        records.forEach { record ->
            val recordDate = Instant.ofEpochMilli(record.timestamp).atZone(zoneId).toLocalDate()
            val dayStart = recordDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val current = dailyTotals[dayStart] ?: 0
            dailyTotals[dayStart] = current + record.amount
        }

        return dailyTotals.toSortedMap()
    }

    private fun updateUI(
        todayTotal: Int,
        totalVolume: Long,
        streak: Int,
        weeklyAvg: Int,
        dailyGoal: Int,
        weeklyData: Map<Long, Int>,
        monthlyData: Map<Long, Int>,
        bestDayDateText: String?,
        bestDayAmount: Int
    ) {
        binding.tvTodayTotal.text = "${todayTotal}ml"
        binding.tvTotalVolume.text = String.format("%.1fL", totalVolume / 1000f)
        binding.tvCurrentStreak.text = resources.getQuantityString(R.plurals.streak_days, streak, streak)
        binding.tvWeeklyAvg.text = "${weeklyAvg}ml"

        if (!bestDayDateText.isNullOrBlank() && bestDayAmount > 0) {
            binding.tvBestDay.text = bestDayDateText
            binding.tvBestDayAmount.text = "${bestDayAmount}ml"
        } else {
            binding.tvBestDay.text = "--"
            binding.tvBestDayAmount.text = "0ml"
        }

        setupWeeklyChart(weeklyData, dailyGoal)
        setupMonthlyChart(monthlyData, dailyGoal)
    }

    private fun createGoalLimitLine(dailyGoal: Int): LimitLine {
        return LimitLine(dailyGoal.toFloat(), "${getString(R.string.meta_label_grafico)} ${dailyGoal}ml").apply {
            lineWidth = 1.5f
            enableDashedLine(12f, 8f, 0f)
            lineColor = Color.parseColor("#22d3ee")
            labelPosition = LimitLine.LimitLabelPosition.RIGHT_TOP
            textSize = 10f
            textColor = Color.parseColor("#67e8f9")
        }
    }

    private fun setupWeeklyChart(data: Map<Long, Int>, dailyGoal: Int) {
        val entries = ArrayList<BarEntry>()
        val labels = ArrayList<String>()
        val tooltipLabels = ArrayList<String>()
        val amounts = ArrayList<Int>()

        var index = 0f
        data.forEach { (timestamp, amount) ->
            entries.add(BarEntry(index, amount.toFloat()))
            labels.add(DateUtils.getDayOfWeek(timestamp))
            tooltipLabels.add("${DateUtils.getDayOfWeek(timestamp)} (${DateUtils.getDayOfMonth(timestamp)})")
            amounts.add(amount)
            index++
        }

        val dataSet = BarDataSet(entries, getString(R.string.consumo_diario)).apply {
            colors = ChartStyleHelper.resolveBarColors(amounts, dailyGoal)
            setDrawValues(false)
            highLightAlpha = 60
        }

        binding.chartWeekly.apply {
            axisLeft.removeAllLimitLines()
            if (dailyGoal > 0) {
                axisLeft.addLimitLine(createGoalLimitLine(dailyGoal))
            }
            axisLeft.axisMaximum = ChartStyleHelper.computeAxisMaximum(amounts, dailyGoal)
            this.data = BarData(dataSet).apply { barWidth = 0.58f }
            xAxis.valueFormatter = IndexAxisValueFormatter(labels)
            xAxis.granularity = 1f
            marker = ChartMarkerView(this@StatisticsActivity, tooltipLabels)
            invalidate()
        }
    }

    private fun setupMonthlyChart(data: Map<Long, Int>, dailyGoal: Int) {
        val entries = ArrayList<Entry>()
        val labels = ArrayList<String>()
        val tooltipLabels = ArrayList<String>()
        val amounts = ArrayList<Int>()

        var index = 0f
        data.forEach { (timestamp, amount) ->
            entries.add(Entry(index, amount.toFloat()))
            labels.add(DateUtils.getDayOfMonth(timestamp))
            tooltipLabels.add(DateUtils.formatDate(timestamp))
            amounts.add(amount)
            index++
        }

        val dataSet = LineDataSet(entries, getString(R.string.consumo_mensal)).apply {
            color = Color.parseColor("#10b981")
            setDrawValues(false)
            lineWidth = 2.2f
            mode = LineDataSet.Mode.HORIZONTAL_BEZIER
            setCircleColor(Color.parseColor("#34d399"))
            circleRadius = 2.5f
            setDrawCircleHole(false)
            setDrawFilled(true)
            fillColor = Color.parseColor("#10b981")
            fillAlpha = 45
            highLightColor = Color.parseColor("#22d3ee")
        }

        binding.chartMonthly.apply {
            axisLeft.removeAllLimitLines()
            if (dailyGoal > 0) {
                axisLeft.addLimitLine(createGoalLimitLine(dailyGoal))
            }
            axisLeft.axisMaximum = ChartStyleHelper.computeAxisMaximum(amounts, dailyGoal)
            this.data = LineData(dataSet)
            xAxis.valueFormatter = IndexAxisValueFormatter(labels)
            xAxis.labelCount = 6
            marker = ChartMarkerView(this@StatisticsActivity, tooltipLabels)
            invalidate()
        }
    }
}
