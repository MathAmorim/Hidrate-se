package com.mathamorim.hidratese

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.GravityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.snackbar.Snackbar
import com.mathamorim.hidratese.adapter.HistoryAdapter
import com.mathamorim.hidratese.data.AppDatabase
import com.mathamorim.hidratese.data.model.Achievement
import com.mathamorim.hidratese.data.model.WaterRecord
import com.mathamorim.hidratese.databinding.ActivityMainBinding
import com.mathamorim.hidratese.databinding.DialogCustomAmountBinding
import com.mathamorim.hidratese.util.MotivationManager
import com.mathamorim.hidratese.util.NotificationHelper
import com.mathamorim.hidratese.util.ThemeManager
import com.mathamorim.hidratese.util.WindowInsetsHelper
import com.mathamorim.hidratese.view.StreakFireView
import com.mathamorim.hidratese.viewmodel.MainUiState
import com.mathamorim.hidratese.viewmodel.MainViewModel
import com.mathamorim.hidratese.widget.WaterWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var db: AppDatabase
    private lateinit var viewModel: MainViewModel
    private lateinit var historyAdapter: HistoryAdapter
    private lateinit var notificationHelper: NotificationHelper

    private var appliedAccentPalette: ThemeManager.AccentPalette = ThemeManager.AccentPalette.OCEAN
    private var lastObservedIntake: Int = -1
    private var lastObservedPercentage: Int = -1
    private var lastObservedStreak: Int = -1

    private var intakeAnimator: ValueAnimator? = null
    private var percentageAnimator: ValueAnimator? = null
    private var bannerDismissJob: Job? = null
    private var waterSensorController: com.mathamorim.hidratese.util.WaterSensorController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        ThemeManager.applyAccentOverlay(this)
        appliedAccentPalette = ThemeManager.getAccentPalette(this)
        super.onCreate(savedInstanceState)

        db = AppDatabase.getDatabase(this)
        viewModel = ViewModelProvider(this)[MainViewModel::class.java]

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

        WindowInsetsHelper.enableEdgeToEdge(
            activity = this,
            topInsetView = binding.appBar,
            bottomInsetView = binding.scrollContent,
            lightSystemBars = ThemeManager.isLightMode(this)
        )

        waterSensorController = com.mathamorim.hidratese.util.WaterSensorController(
            context = this,
            onGravity = { gx, gy, gz -> binding.waterWave.onGravitySample(gx, gy, gz) },
            onLinearAcceleration = { ax, ay, az -> binding.waterWave.onLinearAccelerationSample(ax, ay, az) },
            onGyroscopeZ = { omegaZ -> binding.waterWave.onGyroscopeSample(omegaZ) }
        )

        applyAccentStyling()
        setupHistoryRecyclerView()

        notificationHelper = NotificationHelper(this)
        notificationHelper.createNotificationChannel()

        syncExternalSurfaces(rescheduleAlarms = true)

        checkNotificationPermissions()
        setupNavigation()
        setupButtons()
        observeUiState()
        syncWaterSensorPhysics(startIfEnabled = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    private fun syncWaterSensorPhysics(startIfEnabled: Boolean) {
        if (!::binding.isInitialized) return
        val enabled = com.mathamorim.hidratese.util.WaterPhysicsPrefs.isEnabled(this)
        binding.waterWave.setSensorPhysicsEnabled(enabled)
        if (enabled && startIfEnabled) {
            waterSensorController?.start()
        } else {
            waterSensorController?.stop()
        }
    }

    private fun syncExternalSurfaces(rescheduleAlarms: Boolean) {
        if (!::notificationHelper.isInitialized) {
            WaterWidgetProvider.requestWidgetUpdate(this)
            return
        }
        lifecycleScope.launch(Dispatchers.IO) {
            if (rescheduleAlarms) {
                notificationHelper.scheduleDailyNotificationsOptimized()
            }
            notificationHelper.showPermanentNotification()
            WaterWidgetProvider.requestWidgetUpdate(this@MainActivity)
            if (rescheduleAlarms) {
                withContext(Dispatchers.Main) {
                    if (::binding.isInitialized) {
                        updateNextNotificationUI()
                    }
                }
            }
        }
    }

    private fun applyAccentStyling() {
        val accent = appliedAccentPalette
        val isLight = ThemeManager.isLightMode(this)
        binding.btnAddCustom.strokeColor = ColorStateList.valueOf(accent.primaryColor)
        binding.btnAddCustom.setTextColor(accent.primaryColor)
        binding.btnAddCustom.backgroundTintList = ColorStateList.valueOf(
            (accent.primaryColor and 0x00FFFFFF) or 0x1A000000
        )
        binding.tvPercentage.setTextColor(accent.primaryColor)
        binding.progressWater.progressTintList = ColorStateList.valueOf(accent.primaryColor)
        binding.waterWave.setLightMode(isLight)

        val headerView = binding.navView.getHeaderView(0)
        val headerContainer = headerView?.findViewById<View>(R.id.nav_header_container)
        headerContainer?.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(accent.primaryDark, accent.primaryColor, 0xFF111827.toInt())
        )
    }

    override fun onResume() {
        super.onResume()
        if (ThemeManager.getAccentPalette(this) != appliedAccentPalette) {
            recreate()
            return
        }
        if (::binding.isInitialized) {
            applyQuickAddButtonConfig()
            val dayChanged = viewModel.refreshDayWindowIfNeeded()
            syncExternalSurfaces(rescheduleAlarms = dayChanged)
            updateNextNotificationUI()
            syncWaterSensorPhysics(startIfEnabled = true)
            com.mathamorim.hidratese.cloud.CloudSyncManager.scheduleThrottledSyncIfDue(this)
        }
    }

    override fun onPause() {
        waterSensorController?.stop()
        super.onPause()
    }

    override fun onDestroy() {
        waterSensorController?.stop()
        intakeAnimator?.cancel()
        percentageAnimator?.cancel()
        bannerDismissJob?.cancel()
        super.onDestroy()
    }

    private fun observeUiState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        updateUI(state)
                    }
                }
                launch {
                    viewModel.newlyUnlockedAchievements.collect { unlocked ->
                        showAchievementBanner(unlocked)
                    }
                }
            }
        }
    }

    private fun setupHistoryRecyclerView() {
        historyAdapter = HistoryAdapter(
            onDeleteClick = { record -> handleDeleteWaterRecord(record) }
        )
        binding.rvHistory.layoutManager = LinearLayoutManager(this)
        binding.rvHistory.adapter = historyAdapter
    }

    private fun handleDeleteWaterRecord(record: WaterRecord) {
        viewModel.deleteWaterRecord(record)
        Snackbar.make(
            binding.coordinatorRoot,
            getString(R.string.registro_removido_format, record.amount),
            Snackbar.LENGTH_LONG
        )
            .setAction(R.string.desfazer) {
                viewModel.restoreWaterRecord(record)
            }
            .setActionTextColor(ContextCompat.getColor(this, R.color.primary_light))
            .show()
    }

    private fun setupNavigation() {
        binding.navView.itemIconTintList = null
        binding.btnMenu.setOnClickListener {
            binding.drawerLayout.openDrawer(GravityCompat.START)
        }
        binding.cardNextNotification.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.cardAchievementBanner.setOnClickListener {
            dismissAchievementBanner()
            startActivity(Intent(this, AchievementsActivity::class.java))
        }

        binding.navView.setNavigationItemSelectedListener { menuItem ->
            when (menuItem.itemId) {
                R.id.nav_home -> Unit
                R.id.nav_achievements -> startActivity(Intent(this, AchievementsActivity::class.java))
                R.id.nav_friends -> startActivity(Intent(this, FriendsActivity::class.java))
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
        applyQuickAddButtonConfig()
        binding.btnAddCustom.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            showCustomAmountDialog()
        }

        animateEntry()
    }

    private fun applyQuickAddButtonConfig() {
        val config = com.mathamorim.hidratese.widget.WidgetPrefs.getConfig(this)
        binding.btnAdd200.text = getString(R.string.current_intake_format, config.slot1Ml)
        binding.btnAdd200.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            viewModel.addWater(config.slot1Ml)
        }

        binding.btnAdd300.text = getString(R.string.current_intake_format, config.slot2Ml)
        binding.btnAdd300.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            viewModel.addWater(config.slot2Ml)
        }

        binding.btnAdd500.visibility = if (config.buttonCount >= 3) View.VISIBLE else View.GONE
        binding.btnAdd500.text = getString(R.string.current_intake_format, config.slot3Ml)
        binding.btnAdd500.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            viewModel.addWater(config.slot3Ml)
        }
    }

    private fun showCustomAmountDialog() {
        val dialogBinding = DialogCustomAmountBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        dialogBinding.chip150.setOnClickListener { dialogBinding.etCustomAmount.setText("150") }
        dialogBinding.chip200.setOnClickListener { dialogBinding.etCustomAmount.setText("200") }
        dialogBinding.chip300.setOnClickListener { dialogBinding.etCustomAmount.setText("300") }
        dialogBinding.btnCancel.setOnClickListener { dialog.dismiss() }
        dialogBinding.btnConfirm.setOnClickListener {
            val amount = dialogBinding.etCustomAmount.text?.toString()?.trim()?.toIntOrNull()
            if (amount == null || amount !in 1..5000) {
                Toast.makeText(this, getString(R.string.valor_invalido_ml), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            viewModel.addWater(amount)
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun updateUI(state: MainUiState) {
        updateNextNotificationUI()

        val percentage = if (state.dailyGoal > 0) (state.currentIntake * 100 / state.dailyGoal) else 0
        val isInitialLoad = lastObservedIntake == -1

        binding.tvGoal.text = getString(R.string.goal_format, state.dailyGoal)
        if (isInitialLoad) {
            binding.tvCurrentIntake.text = getString(R.string.current_intake_format, state.currentIntake)
            binding.tvPercentage.text = getString(R.string.percentage_format, percentage)
        } else {
            animateIntakeText(lastObservedIntake, state.currentIntake)
            animatePercentageText(lastObservedPercentage, percentage)
        }

        val targetProgress = percentage.coerceIn(0, 100)
        ObjectAnimator.ofInt(binding.progressWater, "progress", binding.progressWater.progress, targetProgress).apply {
            duration = 800
            interpolator = DecelerateInterpolator()
            start()
        }

        binding.tvGreeting.text = getString(R.string.greeting_format, state.userName)
        val streakText = resources.getQuantityString(R.plurals.streak_days, state.streak, state.streak)
        binding.tvStreakDays.text = streakText
        binding.tvMotivation.text = MotivationManager.getPhrase(this, percentage)

        binding.navView.getHeaderView(0)?.let { header ->
            header.findViewById<TextView>(R.id.tv_nav_user_name)?.text = state.userName
            header.findViewById<TextView>(R.id.tv_nav_user_summary)?.text =
                getString(R.string.nav_resumo_format, state.dailyGoal, streakText)
        }

        val hasHistory = state.history.isNotEmpty()
        binding.cardEmptyHistory.visibility = if (hasHistory) View.GONE else View.VISIBLE
        binding.rvHistory.visibility = if (hasHistory) View.VISIBLE else View.GONE
        historyAdapter.updateData(state.history)
        binding.tvTotalEntries.text = resources.getQuantityString(R.plurals.total_entries, state.history.size, state.history.size)

        binding.waterWave.setProgress(percentage, animate = !isInitialLoad)
        if (!isInitialLoad && state.currentIntake > lastObservedIntake) {
            binding.waterWave.triggerRipple()
        }
        if (!isInitialLoad && lastObservedPercentage < 100 && percentage >= 100) {
            binding.goalCelebration.celebrate()
        }

        binding.ivStreakFire.setStreak(state.streak)
        updateStreakCardAppearance(state.streak)
        if (lastObservedStreak != -1 && state.streak > lastObservedStreak) {
            binding.ivStreakFire.triggerIgnite()
        }

        lastObservedIntake = state.currentIntake
        lastObservedPercentage = percentage
        lastObservedStreak = state.streak
    }

    private fun animateIntakeText(from: Int, to: Int) {
        if (from == to) {
            binding.tvCurrentIntake.text = getString(R.string.current_intake_format, to)
            return
        }
        intakeAnimator?.cancel()
        intakeAnimator = ValueAnimator.ofInt(from, to).apply {
            duration = 450L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                binding.tvCurrentIntake.text = getString(R.string.current_intake_format, anim.animatedValue as Int)
            }
            start()
        }
    }

    private fun animatePercentageText(from: Int, to: Int) {
        if (from == to) {
            binding.tvPercentage.text = getString(R.string.percentage_format, to)
            return
        }
        percentageAnimator?.cancel()
        percentageAnimator = ValueAnimator.ofInt(from, to).apply {
            duration = 450L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                binding.tvPercentage.text = getString(R.string.percentage_format, anim.animatedValue as Int)
            }
            start()
        }
    }

    private fun updateStreakCardAppearance(streak: Int) {
        val isLight = ThemeManager.isLightMode(this)
        val (bgColor, strokeColor) = when (StreakFireView.resolveTier(streak)) {
            StreakFireView.FireTier.DORMANT ->
                ContextCompat.getColor(this, R.color.background_secondary) to
                    ContextCompat.getColor(this, R.color.background_tertiary)
            StreakFireView.FireTier.SPARK ->
                (if (isLight) 0xFFFFF7ED.toInt() else 0xFF281D1A.toInt()) to 0xFFEA580C.toInt()
            StreakFireView.FireTier.LIVELY ->
                (if (isLight) 0xFFFFEDD5.toInt() else 0xFF2E1F18.toInt()) to 0xFFF97316.toInt()
            StreakFireView.FireTier.INTENSE ->
                (if (isLight) 0xFFFEFCE8.toInt() else 0xFF312416.toInt()) to 0xFFEAB308.toInt()
            StreakFireView.FireTier.LEGENDARY ->
                (if (isLight) 0xFFECFEFF.toInt() else 0xFF162A35.toInt()) to 0xFF06B6D4.toInt()
        }
        binding.cardStreak.setCardBackgroundColor(bgColor)
        binding.cardStreak.strokeColor = strokeColor
    }

    private fun showAchievementBanner(unlocked: List<Achievement>) {
        val first = unlocked.firstOrNull() ?: return
        binding.ivBannerIcon.setImageResource(first.iconResId)
        binding.cardAchievementBanner.strokeColor = first.accentColor
        binding.tvBannerTitle.text = if (unlocked.size > 1) {
            getString(R.string.conquistas_desbloqueadas_extra_format, first.title, unlocked.size - 1)
        } else {
            first.title
        }

        bannerDismissJob?.cancel()
        binding.cardAchievementBanner.apply {
            animate().cancel()
            visibility = View.VISIBLE
            alpha = 0f
            translationY = -120f
            animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(320L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }

        bannerDismissJob = lifecycleScope.launch {
            delay(4500L)
            dismissAchievementBanner()
        }
    }

    private fun dismissAchievementBanner() {
        bannerDismissJob?.cancel()
        if (binding.cardAchievementBanner.visibility != View.VISIBLE) return
        binding.cardAchievementBanner.animate()
            .alpha(0f)
            .translationY(-120f)
            .setDuration(240L)
            .withEndAction {
                binding.cardAchievementBanner.visibility = View.GONE
            }
            .start()
    }

    private fun animateEntry() {
        val buttons = listOf(binding.btnAdd200, binding.btnAdd300, binding.btnAdd500, binding.btnAddCustom)
        buttons.forEachIndexed { index, view ->
            view.alpha = 0f
            view.translationY = 80f
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(index * 70L + 300)
                .setDuration(420)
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
