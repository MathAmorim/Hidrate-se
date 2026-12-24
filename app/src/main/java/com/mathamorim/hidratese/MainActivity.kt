package com.mathamorim.hidratese

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.animation.BounceInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.GravityCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.mathamorim.hidratese.adapter.HistoryAdapter
import com.mathamorim.hidratese.data.AppDatabase
import com.mathamorim.hidratese.data.model.WaterRecord
import com.mathamorim.hidratese.databinding.ActivityMainBinding
import com.mathamorim.hidratese.util.DateUtils
import com.mathamorim.hidratese.util.MotivationManager
import com.mathamorim.hidratese.util.NotificationHelper
import com.mathamorim.hidratese.util.StreakManager
import com.mathamorim.hidratese.widget.WaterWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var db: AppDatabase
    private lateinit var historyAdapter: HistoryAdapter
    private lateinit var notificationHelper: NotificationHelper

    private var waveAnimator: ObjectAnimator? = null
    private var fireAnimatorSet: AnimatorSet? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        db = AppDatabase.getDatabase(this)

        lifecycleScope.launch(Dispatchers.Main) {
            val user = withContext(Dispatchers.IO) { db.userDao().getUser() }
            if (user == null || !user.onboardingCompleted) {
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
                finish()
                return@launch
            }

            setupMainActivityContent()
        }
    }

    private fun setupMainActivityContent() {
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupHistoryRecyclerView()

        notificationHelper = NotificationHelper(this)
        notificationHelper.createNotificationChannel()

        lifecycleScope.launch {
            notificationHelper.showPermanentNotification()
        }

        checkNotificationPermissions()
        setupNavigation()
        setupButtons()
        loadWaterData()
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) {
            loadWaterData()
        }
    }

    private fun setupHistoryRecyclerView() {
        historyAdapter = HistoryAdapter()
        binding.rvHistory.layoutManager = LinearLayoutManager(this)
        binding.rvHistory.adapter = historyAdapter
    }

    private fun setupNavigation() {
        binding.btnMenu.setOnClickListener {
            binding.drawerLayout.openDrawer(GravityCompat.START)
        }

        binding.navView.setNavigationItemSelectedListener { menuItem ->
            when (menuItem.itemId) {
                R.id.nav_home -> Unit
                R.id.nav_achievements -> startActivity(Intent(this, AchievementsActivity::class.java))
                R.id.nav_statistics -> startActivity(Intent(this, StatisticsActivity::class.java))
                R.id.nav_settings -> startActivity(Intent(this, SettingsActivity::class.java))
                R.id.nav_about -> startActivity(Intent(this, AboutActivity::class.java))
            }
            binding.drawerLayout.closeDrawer(GravityCompat.START)
            true
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    binding.drawerLayout.closeDrawer(GravityCompat.START)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun setupButtons() {
        binding.btnAdd200.setOnClickListener { addWater(200) }
        binding.btnAdd300.setOnClickListener { addWater(300) }
        binding.btnAdd500.setOnClickListener { addWater(500) }

        animateEntry()
    }

    private fun addWater(amount: Int) {
        lifecycleScope.launch(Dispatchers.IO) {
            val record = WaterRecord(
                amount = amount,
                date = DateUtils.getCurrentDate(),
                timestamp = System.currentTimeMillis(),
                source = "APP"
            )
            db.waterRecordDao().insert(record)

            notificationHelper.showGoalReachedNotification()
            notificationHelper.scheduleDailyNotificationsOptimized()

            loadWaterData()

            val intent = Intent(this@MainActivity, WaterWidgetProvider::class.java).apply {
                action = WaterWidgetProvider.ACTION_UPDATE_WIDGET
            }
            sendBroadcast(intent)
        }
    }

    private fun loadWaterData() {
        lifecycleScope.launch(Dispatchers.IO) {
            val todayStart = DateUtils.getStartOfDay()
            val todayEnd = DateUtils.getEndOfDay()
            val total = db.waterRecordDao().getTotalForDay(todayStart, todayEnd) ?: 0

            val user = db.userDao().getUser()
            val goal = user?.dailyGoal ?: 2000
            val userName = user?.name ?: "Usuário"

            val allRecords = db.waterRecordDao().getAllRecords()
            val streak = StreakManager.calculateStreak(allRecords, goal)
            val history = db.waterRecordDao().getRecordsForDay(todayStart, todayEnd)

            withContext(Dispatchers.Main) {
                updateUI(total, goal, userName, streak, history)
            }
        }
    }

    private fun updateUI(current: Int, goal: Int, userName: String, streak: Int, history: List<WaterRecord>) {
        updateNextNotificationUI()

        binding.tvCurrentIntake.text = getString(R.string.current_intake_format, current)
        binding.tvGoal.text = getString(R.string.goal_format, goal)
        val percentage = if (goal > 0) (current * 100 / goal) else 0
        binding.tvPercentage.text = getString(R.string.percentage_format, percentage)

        val targetProgress = percentage.coerceIn(0, 100)
        ObjectAnimator.ofInt(binding.progressWater, "progress", binding.progressWater.progress, targetProgress).apply {
            duration = 1000
            interpolator = DecelerateInterpolator()
            start()
        }

        binding.tvGreeting.text = getString(R.string.greeting_format, userName)
        binding.tvStreakDays.text = resources.getQuantityString(R.plurals.streak_days, streak, streak)
        binding.tvMotivation.text = MotivationManager.getPhrase(percentage)

        historyAdapter.updateData(history)
        binding.tvTotalEntries.text = resources.getQuantityString(R.plurals.total_entries, history.size, history.size)

        animateWave()
        animateFire()
    }

    private fun animateWave() {
        binding.waterWave.post {
            if (waveAnimator == null) {
                waveAnimator = ObjectAnimator.ofFloat(binding.waterWave, "translationX", -100f, 100f).apply {
                    duration = 3000
                    repeatCount = ValueAnimator.INFINITE
                    repeatMode = ValueAnimator.REVERSE
                    interpolator = LinearInterpolator()
                    start()
                }
            }
        }
    }

    private fun animateFire() {
        if (fireAnimatorSet != null) return

        val scaleX = ObjectAnimator.ofFloat(binding.ivStreakFire, "scaleX", 1f, 1.3f, 0.9f, 1f).apply {
            duration = 1200
            repeatCount = ValueAnimator.INFINITE
        }
        val scaleY = ObjectAnimator.ofFloat(binding.ivStreakFire, "scaleY", 1f, 1.3f, 0.9f, 1f).apply {
            duration = 1200
            repeatCount = ValueAnimator.INFINITE
        }

        fireAnimatorSet = AnimatorSet().apply {
            playTogether(scaleX, scaleY)
            interpolator = BounceInterpolator()
            start()
        }
    }

    override fun onDestroy() {
        waveAnimator?.cancel()
        waveAnimator = null
        fireAnimatorSet?.cancel()
        fireAnimatorSet = null
        super.onDestroy()
    }

    private fun animateEntry() {
        val buttons = listOf(binding.btnAdd200, binding.btnAdd300, binding.btnAdd500)
        buttons.forEachIndexed { index, view ->
            view.alpha = 0f
            view.translationY = 100f
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(index * 100L + 500)
                .setDuration(500)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    private fun checkNotificationPermissions() {
        if (!notificationHelper.checkPermissions()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
    }

    private fun updateNextNotificationUI() {
        val prefs = getSharedPreferences("hidrate_prefs", Context.MODE_PRIVATE)
        val nextTimeStr = prefs.getString("next_alarm_time_str", "---")
        binding.tvNextNotification.text = getString(R.string.next_notification_format, nextTimeStr)
    }
}
