package com.mathamorim.hidratese

import android.graphics.Color
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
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
import com.mathamorim.hidratese.util.DateUtils
import com.mathamorim.hidratese.util.StreakManager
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
        super.onCreate(savedInstanceState)
        binding = ActivityStatisticsBinding.inflate(layoutInflater)
        setContentView(binding.root)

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
        binding.chartWeekly.apply {
            description.isEnabled = false
            legend.isEnabled = false
            setDrawGridBackground(false)
            axisRight.isEnabled = false
            axisLeft.textColor = Color.WHITE
            xAxis.position = XAxis.XAxisPosition.BOTTOM
            xAxis.textColor = Color.WHITE
            xAxis.setDrawGridLines(false)
            setTouchEnabled(false)
            animateY(1000)
        }

        binding.chartMonthly.apply {
            description.isEnabled = false
            legend.isEnabled = false
            setDrawGridBackground(false)
            axisRight.isEnabled = false
            axisLeft.textColor = Color.WHITE
            xAxis.position = XAxis.XAxisPosition.BOTTOM
            xAxis.textColor = Color.WHITE
            xAxis.setDrawGridLines(false)
            setTouchEnabled(true)
            animateX(1000)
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

            val weeklyData = getDailyTotals(7)
            val weeklyAvg = if (weeklyData.isNotEmpty()) weeklyData.values.sum() / 7 else 0

            val monthlyData = getDailyTotals(30)

            val yearlyData = getDailyTotals(365)
            val bestDayEntry = yearlyData.maxByOrNull { it.value }

            withContext(Dispatchers.Main) {
                updateUI(todayTotal, totalVolume, streak, weeklyAvg, weeklyData, monthlyData, bestDayEntry)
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
        weeklyData: Map<Long, Int>,
        monthlyData: Map<Long, Int>,
        bestDayEntry: Map.Entry<Long, Int>?
    ) {
        binding.tvTodayTotal.text = "${todayTotal}ml"
        binding.tvTotalVolume.text = String.format("%.1fL", totalVolume / 1000f)
        binding.tvCurrentStreak.text = "$streak dias"
        binding.tvWeeklyAvg.text = "${weeklyAvg}ml"

        if (bestDayEntry != null) {
            binding.tvBestDay.text = DateUtils.formatDate(bestDayEntry.key)
            binding.tvBestDayAmount.text = "${bestDayEntry.value}ml"
        } else {
            binding.tvBestDay.text = "--"
            binding.tvBestDayAmount.text = "0ml"
        }

        setupWeeklyChart(weeklyData)
        setupMonthlyChart(monthlyData)
    }

    private fun setupWeeklyChart(data: Map<Long, Int>) {
        val entries = ArrayList<BarEntry>()
        val labels = ArrayList<String>()

        var index = 0f
        data.forEach { (timestamp, amount) ->
            entries.add(BarEntry(index, amount.toFloat()))
            labels.add(DateUtils.getDayOfWeek(timestamp))
            index++
        }

        val dataSet = BarDataSet(entries, "Consumo Diário").apply {
            color = Color.parseColor("#3b82f6")
            valueTextColor = Color.WHITE
            valueTextSize = 10f
        }

        binding.chartWeekly.data = BarData(dataSet)
        binding.chartWeekly.xAxis.valueFormatter = IndexAxisValueFormatter(labels)
        binding.chartWeekly.invalidate()
    }

    private fun setupMonthlyChart(data: Map<Long, Int>) {
        val entries = ArrayList<Entry>()
        val labels = ArrayList<String>()

        var index = 0f
        data.forEach { (timestamp, amount) ->
            entries.add(Entry(index, amount.toFloat()))
            labels.add(DateUtils.getDayOfMonth(timestamp))
            index++
        }

        val dataSet = LineDataSet(entries, "Consumo Mensal").apply {
            color = Color.parseColor("#10b981")
            valueTextColor = Color.WHITE
            valueTextSize = 9f
            lineWidth = 2f
            setCircleColor(Color.WHITE)
            circleRadius = 3f
            setDrawFilled(true)
            fillColor = Color.parseColor("#10b981")
            fillAlpha = 50
        }

        binding.chartMonthly.data = LineData(dataSet)
        binding.chartMonthly.xAxis.valueFormatter = IndexAxisValueFormatter(labels)
        binding.chartMonthly.xAxis.labelCount = 6
        binding.chartMonthly.invalidate()
    }
}
