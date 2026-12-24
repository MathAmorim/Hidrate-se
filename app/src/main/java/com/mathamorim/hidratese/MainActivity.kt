package com.mathamorim.hidratese

import android.os.Bundle
import android.widget.Button
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.lifecycle.lifecycleScope
import com.mathamorim.hidratese.data.AppDatabase
import com.mathamorim.hidratese.data.model.WaterRecord
import com.mathamorim.hidratese.util.NotificationHelper
import com.mathamorim.hidratese.util.MotivationManager
import com.mathamorim.hidratese.adapter.HistoryAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.navigation.NavigationView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

class MainActivity : AppCompatActivity() {

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var navigationView: NavigationView
    private lateinit var btnMenu: ImageButton

    // Database and Views
    private lateinit var db: AppDatabase
    private lateinit var tvCurrentIntake: TextView
    private lateinit var tvGoal: TextView
    private lateinit var tvPercentage: TextView
    private lateinit var progressWater: ProgressBar
    private lateinit var tvGreeting: TextView
    private lateinit var tvStreakDays: TextView
    private lateinit var waterWave: android.view.View
    private lateinit var tvNextNotification: TextView
    private lateinit var tvMotivation: TextView
    private lateinit var rvHistory: RecyclerView
    private lateinit var tvTotalEntries: TextView
    private lateinit var historyAdapter: HistoryAdapter
    
    private lateinit var notificationHelper: NotificationHelper
    private var waveAnimator: android.animation.ObjectAnimator? = null
    private var fireAnimatorSet: android.animation.AnimatorSet? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        
        // Init Database
        db = AppDatabase.getDatabase(this)

        lifecycleScope.launch(Dispatchers.Main) {
            val user = withContext(Dispatchers.IO) { db.userDao().getUser() }
            if (user == null || !user.onboardingCompleted) {
                startActivity(android.content.Intent(this@MainActivity, SettingsActivity::class.java))
                finish()
                return@launch
            }
            
            setupMainActivityContent()
        }
    }

    private fun setupMainActivityContent() {
        setContentView(R.layout.activity_main)

        drawerLayout = findViewById(R.id.drawer_layout)
        navigationView = findViewById(R.id.nav_view)
        btnMenu = findViewById(R.id.btn_menu)

        // Init Views
        tvCurrentIntake = findViewById(R.id.tv_current_intake)
        tvGoal = findViewById(R.id.tv_goal)
        tvPercentage = findViewById(R.id.tv_percentage)
        progressWater = findViewById(R.id.progress_water)
        tvGreeting = findViewById(R.id.tv_greeting)
        tvStreakDays = findViewById(R.id.tv_streak_days)
        waterWave = findViewById(R.id.water_wave)
        tvNextNotification = findViewById(R.id.tv_next_notification)
        tvMotivation = findViewById(R.id.tv_motivation)
        tvTotalEntries = findViewById(R.id.tv_total_entries)
        rvHistory = findViewById(R.id.rv_history)

        setupHistoryRecyclerView()
        
        notificationHelper = NotificationHelper(this)
        notificationHelper.createNotificationChannel()
            
        // Redesenhar janela de espelho (Notificação Fixa) mas NÃO re-agendar alarmes do zero por abrir o app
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
        if (::tvCurrentIntake.isInitialized) {
            loadWaterData()
        }
    }

    private fun setupHistoryRecyclerView() {
        historyAdapter = HistoryAdapter()
        rvHistory.layoutManager = LinearLayoutManager(this)
        rvHistory.adapter = historyAdapter
    }

    private fun setupNavigation() {
        // Open drawer on menu button click
        btnMenu.setOnClickListener {
            drawerLayout.openDrawer(GravityCompat.START)
        }

        // Handle navigation item clicks
        navigationView.setNavigationItemSelectedListener { menuItem ->
            when (menuItem.itemId) {
                R.id.nav_home -> {
                    // Already on home
                }
                R.id.nav_achievements -> {
                    startActivity(android.content.Intent(this, AchievementsActivity::class.java))
                }
                R.id.nav_statistics -> {
                    startActivity(android.content.Intent(this, StatisticsActivity::class.java))
                }
                R.id.nav_settings -> {
                    startActivity(android.content.Intent(this, SettingsActivity::class.java))
                }
                R.id.nav_about -> {
                    startActivity(android.content.Intent(this, AboutActivity::class.java))
                }
            }
            drawerLayout.closeDrawer(GravityCompat.START)
            true
        }

        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    drawerLayout.closeDrawer(GravityCompat.START)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun setupButtons() {
        val buttons = mapOf(
            R.id.btn_add_200 to 200,
            R.id.btn_add_300 to 300,
            R.id.btn_add_500 to 500
        )

        buttons.forEach { (id, amount) ->
            findViewById<Button>(id).setOnClickListener {
                addWater(amount)
            }
        }
        
        animateEntry()
    }

    private fun addWater(amount: Int) {
        lifecycleScope.launch(Dispatchers.IO) {
            val record = WaterRecord(
                amount = amount, 
                date = com.mathamorim.hidratese.util.DateUtils.getCurrentDate(),
                timestamp = System.currentTimeMillis(),
                source = "APP"
            )
            db.waterRecordDao().insert(record)
            
            // 1. Check for goal
            notificationHelper.showGoalReachedNotification()

            // 2. Re-agendar a notificação dinâmicamente porque foi introduzida água ANTES de carregar e desenhar os dados UI
            notificationHelper.scheduleDailyNotificationsOptimized()
                        
            // 3. Somente agora puxamos os dados e redesenhamos a interface
            loadWaterData()
            
            // Update Widget
            val intent = android.content.Intent(this@MainActivity, com.mathamorim.hidratese.widget.WaterWidgetProvider::class.java)
            intent.action = com.mathamorim.hidratese.widget.WaterWidgetProvider.ACTION_UPDATE_WIDGET
            sendBroadcast(intent)
        }
    }

    private fun loadWaterData() {
        lifecycleScope.launch(Dispatchers.IO) {
            val todayStart = getStartOfDay()
            val todayEnd = getEndOfDay()
            val total = db.waterRecordDao().getTotalForDay(todayStart, todayEnd) ?: 0
            
            // Get Goal (default 2000 if no user yet)
            val user = db.userDao().getUser()
            val goal = user?.dailyGoal ?: 2000
            val userName = user?.name ?: "Usuário"

            // Calculate Streak
            val allRecords = db.waterRecordDao().getAllRecords()
            val streak = com.mathamorim.hidratese.util.StreakManager.calculateStreak(allRecords, goal)

            // Get History
            val history = db.waterRecordDao().getRecordsForDay(todayStart, todayEnd)

            withContext(Dispatchers.Main) {
                updateUI(total, goal, userName, streak, history)
            }
        }
    }

    private fun updateUI(current: Int, goal: Int, userName: String, streak: Int, history: List<WaterRecord>) {
        updateNextNotificationUI()
        
        tvCurrentIntake.text = getString(R.string.current_intake_format, current)
        tvGoal.text = getString(R.string.goal_format, goal)
        val percentage = if (goal > 0) (current * 100 / goal) else 0
        tvPercentage.text = getString(R.string.percentage_format, percentage)
        
        // Smooth progress animation
        val targetProgress = percentage.coerceIn(0, 100)
        android.animation.ObjectAnimator.ofInt(progressWater, "progress", progressWater.progress, targetProgress).apply {
            duration = 1000 // 1 second animation
            interpolator = android.view.animation.DecelerateInterpolator()
            start()
        }
        
        tvGreeting.text = getString(R.string.greeting_format, userName)
        tvStreakDays.text = resources.getQuantityString(R.plurals.streak_days, streak, streak)
        
        // Update Motivation
        tvMotivation.text = MotivationManager.getPhrase(percentage)
        
        // Update History
        historyAdapter.updateData(history)
        tvTotalEntries.text = resources.getQuantityString(R.plurals.total_entries, history.size, history.size)

        animateWave()
        animateFire()
    }
    
    private fun animateWave() {
        // User requested to remove the rising animation and keep it in initial state.
        // We only start the horizontal flow if not already running.
        waterWave.post {
            if (waveAnimator == null) {
                waveAnimator = android.animation.ObjectAnimator.ofFloat(waterWave, "translationX", -100f, 100f).apply {
                    duration = 3000
                    repeatCount = android.animation.ValueAnimator.INFINITE
                    repeatMode = android.animation.ValueAnimator.REVERSE
                    interpolator = android.view.animation.LinearInterpolator()
                    start()
                }
            }
        }
    }

    private fun animateFire() {
        if (fireAnimatorSet != null) return

        val fireIcon = findViewById<android.widget.ImageView>(R.id.iv_streak_fire)
        val scaleX = android.animation.ObjectAnimator.ofFloat(fireIcon, "scaleX", 1f, 1.3f, 0.9f, 1f).apply {
            duration = 1200
            repeatCount = android.animation.ValueAnimator.INFINITE
        }
        val scaleY = android.animation.ObjectAnimator.ofFloat(fireIcon, "scaleY", 1f, 1.3f, 0.9f, 1f).apply {
            duration = 1200
            repeatCount = android.animation.ValueAnimator.INFINITE
        }

        fireAnimatorSet = android.animation.AnimatorSet().apply {
            playTogether(scaleX, scaleY)
            interpolator = android.view.animation.BounceInterpolator()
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
        val buttons = listOf(
            findViewById<android.view.View>(R.id.btn_add_200),
            findViewById<android.view.View>(R.id.btn_add_300),
            findViewById<android.view.View>(R.id.btn_add_500)
        )
        
        buttons.forEachIndexed { index, view ->
            view.alpha = 0f
            view.translationY = 100f
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(index * 100L + 500)
                .setDuration(500)
                .setInterpolator(android.view.animation.DecelerateInterpolator())
                .start()
        }
    }



    private fun getStartOfDay(): Long {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    private fun getEndOfDay(): Long {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 23)
        calendar.set(Calendar.MINUTE, 59)
        calendar.set(Calendar.SECOND, 59)
        calendar.set(Calendar.MILLISECOND, 999)
        return calendar.timeInMillis
    }

    private fun checkNotificationPermissions() {
        if (!notificationHelper.checkPermissions()) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
    }

    private fun updateNextNotificationUI() {
        // Recuperar a hora do próximo alarme salvo pelo Helper
        val prefs = getSharedPreferences("hidrate_prefs", android.content.Context.MODE_PRIVATE)
        val nextTimeStr = prefs.getString("next_alarm_time_str", "---")
        
        tvNextNotification.text = getString(R.string.next_notification_format, nextTimeStr)
    }
}
