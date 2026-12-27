package com.mathamorim.hidratese.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mathamorim.hidratese.data.AppDatabase
import com.mathamorim.hidratese.data.HydrationRepository
import com.mathamorim.hidratese.data.model.Achievement
import com.mathamorim.hidratese.data.model.WaterRecord
import com.mathamorim.hidratese.util.DateUtils
import com.mathamorim.hidratese.util.StreakManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(
    val currentIntake: Int = 0,
    val dailyGoal: Int = 2000,
    val userName: String = "Usuário",
    val streak: Int = 0,
    val history: List<WaterRecord> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val repository = HydrationRepository(application)

    private val currentDayBounds = MutableStateFlow(DateUtils.getStartOfDay() to DateUtils.getEndOfDay())

    private val _newlyUnlockedAchievements = MutableSharedFlow<List<Achievement>>(extraBufferCapacity = 4)
    val newlyUnlockedAchievements: SharedFlow<List<Achievement>> = _newlyUnlockedAchievements.asSharedFlow()

    val uiState: StateFlow<MainUiState> = currentDayBounds
        .flatMapLatest { (todayStart, todayEnd) ->
            combine(
                db.userDao().observeUser(),
                db.waterRecordDao().observeTotalForDay(todayStart, todayEnd),
                db.waterRecordDao().observeRecordsForDay(todayStart, todayEnd),
                db.waterRecordDao().observeDailyTotals()
            ) { user, total, history, dailyTotals ->
                val goal = user?.dailyGoal ?: 2000
                val userName = user?.name ?: application.getString(com.mathamorim.hidratese.R.string.usuario)
                val streak = StreakManager.calculateStreakFromDailyTotals(dailyTotals, goal)
                MainUiState(
                    currentIntake = total ?: 0,
                    dailyGoal = goal,
                    userName = userName,
                    streak = streak,
                    history = history
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = MainUiState()
        )

    fun refreshDayWindowIfNeeded(): Boolean {
        val updated = DateUtils.getStartOfDay() to DateUtils.getEndOfDay()
        return if (currentDayBounds.value != updated) {
            currentDayBounds.value = updated
            true
        } else {
            false
        }
    }

    fun addWater(amountMl: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val newlyUnlocked = repository.recordWaterIntake(amountMl, HydrationRepository.SOURCE_APP)
            if (newlyUnlocked.isNotEmpty()) {
                _newlyUnlockedAchievements.tryEmit(newlyUnlocked)
            }
        }
    }

    fun deleteWaterRecord(record: WaterRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteWaterRecord(record)
        }
    }

    fun restoreWaterRecord(record: WaterRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.restoreWaterRecord(record)
        }
    }
}
