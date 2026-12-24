package com.mathamorim.hidratese

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.mathamorim.hidratese.adapter.AchievementAdapter
import com.mathamorim.hidratese.data.AchievementRepository
import com.mathamorim.hidratese.data.AppDatabase
import com.mathamorim.hidratese.databinding.ActivityAchievementsBinding
import kotlinx.coroutines.launch

class AchievementsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAchievementsBinding
    private lateinit var adapter: AchievementAdapter
    private lateinit var repository: AchievementRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAchievementsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        adapter = AchievementAdapter()
        binding.rvAchievements.layoutManager = LinearLayoutManager(this)
        binding.rvAchievements.adapter = adapter

        val db = AppDatabase.getDatabase(this)
        repository = AchievementRepository(db.waterRecordDao(), db.userDao())

        loadAchievements()
    }

    private fun loadAchievements() {
        lifecycleScope.launch {
            val achievements = repository.getAchievements()
            adapter.submitList(achievements)
        }
    }
}
