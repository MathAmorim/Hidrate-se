package com.mathamorim.hidratese

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.mathamorim.hidratese.adapter.AchievementAdapter
import com.mathamorim.hidratese.data.AchievementRepository
import com.mathamorim.hidratese.data.AppDatabase
import com.mathamorim.hidratese.data.model.Achievement
import com.mathamorim.hidratese.databinding.ActivityAchievementsBinding
import com.mathamorim.hidratese.util.ThemeManager
import com.mathamorim.hidratese.util.WindowInsetsHelper
import kotlinx.coroutines.launch

class AchievementsActivity : AppCompatActivity() {

    private enum class Filter { ALL, UNLOCKED, IN_PROGRESS }

    private lateinit var binding: ActivityAchievementsBinding
    private lateinit var adapter: AchievementAdapter
    private lateinit var repository: AchievementRepository

    private var allAchievements: List<Achievement> = emptyList()
    private var currentFilter: Filter = Filter.ALL

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyAccentOverlay(this)
        super.onCreate(savedInstanceState)
        binding = ActivityAchievementsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsHelper.enableEdgeToEdge(
            activity = this,
            topInsetView = binding.toolbar,
            bottomInsetView = binding.rvAchievements,
            lightSystemBars = ThemeManager.isLightMode(this)
        )

        val accent = ThemeManager.getAccentPalette(this)
        binding.tvSummaryPercent.setTextColor(accent.primaryColor)
        binding.progressSummary.setIndicatorColor(accent.primaryColor)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        adapter = AchievementAdapter()
        binding.rvAchievements.layoutManager = LinearLayoutManager(this)
        binding.rvAchievements.adapter = adapter

        val db = AppDatabase.getDatabase(this)
        repository = AchievementRepository(db.waterRecordDao(), db.userDao(), applicationContext)

        setupFilters()
        loadAchievements()
    }

    private fun setupFilters() {
        binding.chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            currentFilter = when (checkedIds.firstOrNull()) {
                R.id.chipUnlocked -> Filter.UNLOCKED
                R.id.chipLocked -> Filter.IN_PROGRESS
                else -> Filter.ALL
            }
            applyFilter()
        }
    }

    private fun loadAchievements() {
        lifecycleScope.launch {
            allAchievements = repository.getAchievements()
            updateSummary(allAchievements)
            applyFilter()
        }
    }

    private fun updateSummary(achievements: List<Achievement>) {
        val total = achievements.size
        val unlocked = achievements.count { it.isUnlocked }
        val percent = if (total > 0) (unlocked * 100) / total else 0

        binding.tvSummaryCount.text = "$unlocked de $total conquistas"
        binding.tvSummarySubtitle.text = if (unlocked == total && total > 0) {
            "Todas as conquistas desbloqueadas!"
        } else {
            "Faltam ${total - unlocked} para completar"
        }
        binding.tvSummaryPercent.text = "$percent%"
        binding.progressSummary.max = 100
        binding.progressSummary.setProgressCompat(percent, true)
    }

    private fun applyFilter() {
        val visible = AchievementRepository.filterVisibleForDisplay(allAchievements)
        val filtered = when (currentFilter) {
            Filter.ALL -> visible.sortedByDescending { it.isUnlocked }
            Filter.UNLOCKED -> visible.filter { it.isUnlocked }
            Filter.IN_PROGRESS -> visible.filter { !it.isUnlocked }
        }

        adapter.submitList(filtered)
        binding.tvEmptyFilter.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }
}
