package com.mathamorim.hidratese

import android.app.AlarmManager
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.mathamorim.hidratese.data.AppDatabase
import com.mathamorim.hidratese.data.BackupManager
import com.mathamorim.hidratese.data.model.User
import com.mathamorim.hidratese.databinding.ActivitySettingsBinding
import android.content.res.ColorStateList
import com.mathamorim.hidratese.util.NotificationHelper
import com.mathamorim.hidratese.util.ThemeManager
import com.mathamorim.hidratese.util.WindowInsetsHelper
import com.mathamorim.hidratese.widget.WaterWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var db: AppDatabase
    private lateinit var notificationHelper: NotificationHelper
    private lateinit var backupManager: BackupManager

    // State
    private var selectedBirthDate: Long = 0L
    private var selectedStartTime: String = "08:00"
    private var selectedEndTime: String = "22:00"
    private var isFirstTimeOnboarding = false

    private val restoreLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            performRestore(uri)
        }
    }

    private val alarmPermissionLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        checkAndRequestBattery()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyAccentOverlay(this)
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsHelper.enableEdgeToEdge(
            activity = this,
            topInsetView = binding.toolbar,
            bottomInsetView = binding.scrollContent,
            lightSystemBars = ThemeManager.isLightMode(this)
        )

        db = AppDatabase.getDatabase(this)
        notificationHelper = NotificationHelper(this)
        backupManager = BackupManager(this)

        setupViews()
        setupAppearanceControls()
        setupWidgetButtonControls()
        setupCloudAccountControls()
        loadUserData()
        checkIfIsFirstRun()
    }

    private fun setupCloudAccountControls() {
        refreshCloudAccountUi()

        binding.btnGoogleSignIn.setOnClickListener {
            setCloudAuthLoading(true)
            lifecycleScope.launch {
                when (val result = com.mathamorim.hidratese.cloud.AuthManager.signInWithGoogle(this@SettingsActivity)) {
                    is com.mathamorim.hidratese.cloud.AuthManager.AuthResult.Success -> {
                        val label = result.user.displayName ?: result.user.email ?: result.user.publicUuid
                        Toast.makeText(
                            this@SettingsActivity,
                            getString(R.string.conta_conectada_sucesso, label),
                            Toast.LENGTH_SHORT
                        ).show()
                        withContext(Dispatchers.IO) {
                            db.waterRecordDao().markAllPendingSync()
                        }
                        when (val syncResult = com.mathamorim.hidratese.cloud.CloudSyncManager.syncNow(
                            this@SettingsActivity,
                            forceFullPull = true
                        )) {
                            is com.mathamorim.hidratese.cloud.CloudSyncManager.SyncResult.Success -> {
                                loadUserData()
                                Toast.makeText(
                                    this@SettingsActivity,
                                    getString(R.string.sincronizacao_sucesso, syncResult.pushedRecords, syncResult.pulledRecords),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            is com.mathamorim.hidratese.cloud.CloudSyncManager.SyncResult.Error -> {
                                Toast.makeText(
                                    this@SettingsActivity,
                                    getString(R.string.sincronizacao_erro, syncResult.message),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                            is com.mathamorim.hidratese.cloud.CloudSyncManager.SyncResult.NotSignedIn -> Unit
                        }
                    }
                    is com.mathamorim.hidratese.cloud.AuthManager.AuthResult.Cancelled -> Unit
                    is com.mathamorim.hidratese.cloud.AuthManager.AuthResult.Error -> {
                        Toast.makeText(
                            this@SettingsActivity,
                            getString(R.string.conta_erro_autenticacao, result.message),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
                setCloudAuthLoading(false)
                refreshCloudAccountUi()
            }
        }

        binding.btnCloudSyncNow.setOnClickListener {
            setCloudAuthLoading(true)
            lifecycleScope.launch {
                when (val syncResult = com.mathamorim.hidratese.cloud.CloudSyncManager.syncNow(
                    this@SettingsActivity,
                    forceFullPull = true
                )) {
                    is com.mathamorim.hidratese.cloud.CloudSyncManager.SyncResult.Success -> {
                        loadUserData()
                        Toast.makeText(
                            this@SettingsActivity,
                            getString(R.string.sincronizacao_sucesso, syncResult.pushedRecords, syncResult.pulledRecords),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    is com.mathamorim.hidratese.cloud.CloudSyncManager.SyncResult.Error -> {
                        Toast.makeText(
                            this@SettingsActivity,
                            getString(R.string.sincronizacao_erro, syncResult.message),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    is com.mathamorim.hidratese.cloud.CloudSyncManager.SyncResult.NotSignedIn -> Unit
                }
                setCloudAuthLoading(false)
                refreshCloudAccountUi()
            }
        }

        binding.btnCloudSignOut.setOnClickListener {
            setCloudAuthLoading(true)
            lifecycleScope.launch {
                com.mathamorim.hidratese.cloud.AuthManager.signOut(this@SettingsActivity)
                Toast.makeText(
                    this@SettingsActivity,
                    getString(R.string.conta_desconectada_sucesso),
                    Toast.LENGTH_SHORT
                ).show()
                setCloudAuthLoading(false)
                refreshCloudAccountUi()
            }
        }

        binding.btnCloudDeleteAccount.setOnClickListener {
            com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.excluir_conta_dialog_titulo)
                .setMessage(R.string.excluir_conta_dialog_msg)
                .setNegativeButton(R.string.cancelar, null)
                .setPositiveButton(R.string.excluir_conta_confirmar) { _, _ ->
                    setCloudAuthLoading(true)
                    lifecycleScope.launch {
                        when (val result = com.mathamorim.hidratese.cloud.AuthManager.deleteCloudAccountAndData(this@SettingsActivity)) {
                            is com.mathamorim.hidratese.cloud.AuthManager.AuthResult.Success -> {
                                Toast.makeText(
                                    this@SettingsActivity,
                                    getString(R.string.excluir_conta_sucesso),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                            is com.mathamorim.hidratese.cloud.AuthManager.AuthResult.Error -> {
                                val msg = if (result.requiresRecentLogin) {
                                    getString(R.string.excluir_conta_relogin)
                                } else {
                                    getString(R.string.excluir_conta_erro, result.message)
                                }
                                Toast.makeText(this@SettingsActivity, msg, Toast.LENGTH_LONG).show()
                            }
                            is com.mathamorim.hidratese.cloud.AuthManager.AuthResult.Cancelled -> Unit
                        }
                        setCloudAuthLoading(false)
                        refreshCloudAccountUi()
                    }
                }
                .show()
        }
    }

    private fun setCloudAuthLoading(loading: Boolean) {
        binding.progressCloudAuth.visibility = if (loading) android.view.View.VISIBLE else android.view.View.GONE
        binding.btnGoogleSignIn.isEnabled = !loading
        binding.btnCloudSyncNow.isEnabled = !loading
        binding.btnCloudSignOut.isEnabled = !loading
        binding.btnCloudDeleteAccount.isEnabled = !loading
    }

    private fun refreshCloudAccountUi() {
        val fbUser = com.mathamorim.hidratese.cloud.AuthManager.currentFirebaseUser()
        if (fbUser != null) {
            val displayName = fbUser.displayName
                ?: com.mathamorim.hidratese.cloud.CloudAccountPrefs.getDisplayName(this)
                ?: getString(R.string.conta_conectada_status)
            val email = fbUser.email
                ?: com.mathamorim.hidratese.cloud.CloudAccountPrefs.getEmail(this)
                ?: ""
            val publicUuid = com.mathamorim.hidratese.cloud.CloudAccountPrefs.getPublicUuid(this)
            val lastSyncAt = com.mathamorim.hidratese.cloud.CloudAccountPrefs.getLastSyncAt(this)

            binding.tvCloudAccountTitle.text = displayName
            binding.tvCloudAccountSubtitle.text = email
            binding.cardCloudStatus.visibility = android.view.View.VISIBLE
            if (!publicUuid.isNullOrBlank()) {
                binding.tvCloudPublicUuid.text = getString(R.string.conta_id_publico, publicUuid.take(8).uppercase())
                binding.tvCloudPublicUuid.visibility = android.view.View.VISIBLE
            } else {
                binding.tvCloudPublicUuid.visibility = android.view.View.GONE
            }
            binding.tvCloudLastSync.text = if (lastSyncAt > 0L) {
                val formatted = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(java.util.Date(lastSyncAt))
                getString(R.string.ultima_sincronizacao, formatted)
            } else {
                getString(R.string.sincronizacao_pendente)
            }
            binding.tvCloudLastSync.visibility = android.view.View.VISIBLE
            binding.btnGoogleSignIn.visibility = android.view.View.GONE
            binding.layoutCloudSignedInActions.visibility = android.view.View.VISIBLE
        } else {
            binding.tvCloudAccountTitle.text = getString(R.string.conta_modo_local_titulo)
            binding.tvCloudAccountSubtitle.text = getString(R.string.conta_modo_local_desc)
            binding.cardCloudStatus.visibility = android.view.View.GONE
            binding.tvCloudPublicUuid.visibility = android.view.View.GONE
            binding.tvCloudLastSync.visibility = android.view.View.GONE
            binding.btnGoogleSignIn.visibility = android.view.View.VISIBLE
            binding.layoutCloudSignedInActions.visibility = android.view.View.GONE
        }
    }

    private fun setupWidgetButtonControls() {
        val config = com.mathamorim.hidratese.widget.WidgetPrefs.getConfig(this)
        if (config.buttonCount == 2) {
            binding.chipWidget2Buttons.isChecked = true
            binding.tilWidgetSlot3.visibility = android.view.View.GONE
        } else {
            binding.chipWidget3Buttons.isChecked = true
            binding.tilWidgetSlot3.visibility = android.view.View.VISIBLE
        }
        binding.etWidgetSlot1.setText(config.slot1Ml.toString())
        binding.etWidgetSlot2.setText(config.slot2Ml.toString())
        binding.etWidgetSlot3.setText(config.slot3Ml.toString())

        binding.chipGroupWidgetButtons.setOnCheckedStateChangeListener { _, checkedIds ->
            val isTwo = checkedIds.firstOrNull() == R.id.chip_widget_2_buttons
            binding.tilWidgetSlot3.visibility = if (isTwo) android.view.View.GONE else android.view.View.VISIBLE
        }
    }

    private fun saveWidgetButtonConfig() {
        val count = if (binding.chipWidget2Buttons.isChecked) 2 else 3
        val s1 = com.mathamorim.hidratese.widget.WidgetPrefs.sanitizeAmount(
            binding.etWidgetSlot1.text?.toString()?.trim()?.toIntOrNull(),
            com.mathamorim.hidratese.widget.WidgetPrefs.DEFAULT_SLOT_1_ML
        )
        val s2 = com.mathamorim.hidratese.widget.WidgetPrefs.sanitizeAmount(
            binding.etWidgetSlot2.text?.toString()?.trim()?.toIntOrNull(),
            com.mathamorim.hidratese.widget.WidgetPrefs.DEFAULT_SLOT_2_ML
        )
        val s3 = com.mathamorim.hidratese.widget.WidgetPrefs.sanitizeAmount(
            binding.etWidgetSlot3.text?.toString()?.trim()?.toIntOrNull(),
            com.mathamorim.hidratese.widget.WidgetPrefs.DEFAULT_SLOT_3_ML
        )
        com.mathamorim.hidratese.widget.WidgetPrefs.saveConfig(
            this,
            com.mathamorim.hidratese.widget.WidgetPrefs.Config(
                buttonCount = count,
                slot1Ml = s1,
                slot2Ml = s2,
                slot3Ml = s3
            )
        )
    }

    private fun setupAppearanceControls() {
        val accent = ThemeManager.getAccentPalette(this)
        binding.btnSave.backgroundTintList = ColorStateList.valueOf(accent.primaryColor)

        when (ThemeManager.getThemeMode(this)) {
            ThemeManager.ThemeMode.DARK -> binding.chipThemeDark.isChecked = true
            ThemeManager.ThemeMode.LIGHT -> binding.chipThemeLight.isChecked = true
            ThemeManager.ThemeMode.SYSTEM -> binding.chipThemeSystem.isChecked = true
        }

        when (accent) {
            ThemeManager.AccentPalette.OCEAN -> binding.chipAccentOcean.isChecked = true
            ThemeManager.AccentPalette.EMERALD -> binding.chipAccentEmerald.isChecked = true
            ThemeManager.AccentPalette.VIOLET -> binding.chipAccentViolet.isChecked = true
        }

        binding.chipGroupTheme.setOnCheckedStateChangeListener { _, checkedIds ->
            val mode = when (checkedIds.firstOrNull()) {
                R.id.chip_theme_light -> ThemeManager.ThemeMode.LIGHT
                R.id.chip_theme_system -> ThemeManager.ThemeMode.SYSTEM
                else -> ThemeManager.ThemeMode.DARK
            }
            if (mode != ThemeManager.getThemeMode(this)) {
                ThemeManager.setThemeMode(this, mode)
                WaterWidgetProvider.requestWidgetUpdate(this)
                lifecycleScope.launch(Dispatchers.IO) { notificationHelper.showPermanentNotification() }
            }
        }

        binding.chipGroupAccent.setOnCheckedStateChangeListener { _, checkedIds ->
            val palette = when (checkedIds.firstOrNull()) {
                R.id.chip_accent_emerald -> ThemeManager.AccentPalette.EMERALD
                R.id.chip_accent_violet -> ThemeManager.AccentPalette.VIOLET
                else -> ThemeManager.AccentPalette.OCEAN
            }
            if (palette != ThemeManager.getAccentPalette(this)) {
                ThemeManager.setAccentPalette(this, palette)
                WaterWidgetProvider.requestWidgetUpdate(this)
                lifecycleScope.launch(Dispatchers.IO) { notificationHelper.showPermanentNotification() }
                recreate()
            }
        }

        val currentLanguage = com.mathamorim.hidratese.util.LanguageManager.getCurrentLanguage()
        when (currentLanguage) {
            com.mathamorim.hidratese.util.LanguageManager.AppLanguage.PORTUGUESE -> binding.chipLangPt.isChecked = true
            com.mathamorim.hidratese.util.LanguageManager.AppLanguage.ENGLISH -> binding.chipLangEn.isChecked = true
            com.mathamorim.hidratese.util.LanguageManager.AppLanguage.SPANISH -> binding.chipLangEs.isChecked = true
            com.mathamorim.hidratese.util.LanguageManager.AppLanguage.SYSTEM -> binding.chipLangSystem.isChecked = true
        }

        binding.chipGroupLanguage.setOnCheckedStateChangeListener { _, checkedIds ->
            val selected = when (checkedIds.firstOrNull()) {
                R.id.chip_lang_pt -> com.mathamorim.hidratese.util.LanguageManager.AppLanguage.PORTUGUESE
                R.id.chip_lang_en -> com.mathamorim.hidratese.util.LanguageManager.AppLanguage.ENGLISH
                R.id.chip_lang_es -> com.mathamorim.hidratese.util.LanguageManager.AppLanguage.SPANISH
                else -> com.mathamorim.hidratese.util.LanguageManager.AppLanguage.SYSTEM
            }
            if (selected != com.mathamorim.hidratese.util.LanguageManager.getCurrentLanguage()) {
                com.mathamorim.hidratese.util.LanguageManager.applyLanguage(selected)
                WaterWidgetProvider.requestWidgetUpdate(this)
                lifecycleScope.launch(Dispatchers.IO) {
                    notificationHelper.createNotificationChannel()
                    notificationHelper.showPermanentNotification()
                }
            }
        }

        binding.switchWaterSensorPhysics.isChecked =
            com.mathamorim.hidratese.util.WaterPhysicsPrefs.isEnabled(this)
        binding.switchWaterSensorPhysics.setOnCheckedChangeListener { _, isChecked ->
            com.mathamorim.hidratese.util.WaterPhysicsPrefs.setEnabled(this, isChecked)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionBadges()
    }

    private fun refreshPermissionBadges() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        val isBatteryOk = powerManager.isIgnoringBatteryOptimizations(packageName)
        applyStatusBadge(binding.cardBatteryStatus, binding.tvBatteryStatus, isBatteryOk)

        val alarmManager = getSystemService(AlarmManager::class.java)
        val isAlarmsOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        applyStatusBadge(binding.cardAlarmsStatus, binding.tvAlarmsStatus, isAlarmsOk)
    }

    private fun applyStatusBadge(
        card: com.google.android.material.card.MaterialCardView,
        label: android.widget.TextView,
        isActive: Boolean
    ) {
        if (isActive) {
            label.setText(R.string.status_ativo)
            label.setTextColor(0xFF34D399.toInt())
            card.setCardBackgroundColor(0x2610B981)
            card.strokeColor = 0xFF10B981.toInt()
        } else {
            label.setText(R.string.status_pendente)
            label.setTextColor(0xFFFBBF24.toInt())
            card.setCardBackgroundColor(0x26F59E0B)
            card.strokeColor = 0xFFF59E0B.toInt()
        }
    }

    private fun checkIfIsFirstRun() {
        lifecycleScope.launch(Dispatchers.IO) {
            val user = db.userDao().getUser()
            if (user == null || !user.onboardingCompleted) {
                isFirstTimeOnboarding = true
                withContext(Dispatchers.Main) {
                    supportActionBar?.title = getString(R.string.onboarding_title)
                    supportActionBar?.setDisplayHomeAsUpEnabled(false)
                    binding.btnSave.text = getString(R.string.onboarding_btn_finish)
                }
            }
        }
    }

    private fun setupViews() {
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        binding.etBirthDate.setOnClickListener { showDatePicker() }
        binding.btnStartTime.setOnClickListener { showTimePicker(true) }
        binding.btnEndTime.setOnClickListener { showTimePicker(false) }
        binding.btnSave.setOnClickListener { saveSettings() }
        binding.btnBackup.setOnClickListener { performBackup() }
        binding.btnRestore.setOnClickListener { restoreLauncher.launch(arrayOf("*/*")) }
        binding.btnAddWidgetBar.setOnClickListener { pinSelectedWidget(WaterWidgetProvider::class.java) }
        binding.btnAddWidgetBarExpanded.setOnClickListener {
            pinSelectedWidget(com.mathamorim.hidratese.widget.WaterExpandedWidgetProvider::class.java)
        }
        binding.btnAddWidgetCircular.setOnClickListener {
            pinSelectedWidget(com.mathamorim.hidratese.widget.WaterCompactWidgetProvider::class.java)
        }

        binding.btnBatteryOptimization.setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (e: Exception) {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            }
        }

        binding.btnAutoStart.setOnClickListener {
            try {
                val intent = Intent().apply {
                    component = ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
                }
                startActivity(intent)
            } catch (e: Exception) {
                try {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                } catch (ex: Exception) {
                    ex.printStackTrace()
                }
            }
        }

        binding.btnExactAlarms.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            } else {
                Toast.makeText(this, getString(R.string.toast_alarms_not_blocked), Toast.LENGTH_LONG).show()
            }
        }

        binding.etWeight.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                updateGoalDisplay()
            }
        })
    }

    private fun requestPinWidget() {
        val options = arrayOf(
            getString(R.string.widget_nome_principal),
            getString(R.string.widget_nome_compacto)
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.widget_escolher_tipo_titulo)
            .setItems(options) { _, which ->
                val providerClass = if (which == 0) {
                    WaterWidgetProvider::class.java
                } else {
                    com.mathamorim.hidratese.widget.WaterCompactWidgetProvider::class.java
                }
                pinSelectedWidget(providerClass)
            }
            .setNegativeButton(R.string.cancelar, null)
            .show()
    }

    private fun pinSelectedWidget(providerClass: Class<*>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appWidgetManager = AppWidgetManager.getInstance(this)
            val myProvider = ComponentName(this, providerClass)

            if (appWidgetManager.isRequestPinAppWidgetSupported) {
                Toast.makeText(this, getString(R.string.toast_widget_requested), Toast.LENGTH_SHORT).show()
                appWidgetManager.requestPinAppWidget(myProvider, null, null)
            } else {
                Toast.makeText(this, getString(R.string.toast_widget_unsupported), Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, getString(R.string.toast_widget_unsupported), Toast.LENGTH_SHORT).show()
        }
    }

    private fun performBackup() {
        lifecycleScope.launch {
            Toast.makeText(this@SettingsActivity, getString(R.string.toast_backup_start), Toast.LENGTH_SHORT).show()
            val result = backupManager.performBackup()
            result.onSuccess { message ->
                Toast.makeText(this@SettingsActivity, message, Toast.LENGTH_LONG).show()
            }.onFailure { e ->
                Toast.makeText(this@SettingsActivity, getString(R.string.dialog_error_backup, e.message ?: ""), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun performRestore(uri: Uri) {
        lifecycleScope.launch {
            Toast.makeText(this@SettingsActivity, getString(R.string.toast_restore_start), Toast.LENGTH_SHORT).show()
            val result = backupManager.performRestore(uri)
            result.onSuccess { message ->
                Toast.makeText(this@SettingsActivity, message, Toast.LENGTH_LONG).show()
                loadUserData()
            }.onFailure { e ->
                Toast.makeText(this@SettingsActivity, getString(R.string.dialog_error_restore, e.message ?: ""), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun loadUserData() {
        lifecycleScope.launch(Dispatchers.IO) {
            val user = db.userDao().getUser()
            withContext(Dispatchers.Main) {
                if (user != null) {
                    binding.etUserName.setText(user.name)
                    binding.etWeight.setText(user.weight.toString())

                    selectedBirthDate = user.birthDate
                    if (selectedBirthDate != 0L) {
                        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                        binding.etBirthDate.setText(sdf.format(selectedBirthDate))
                    }

                    selectedStartTime = user.wakeUpTime
                    selectedEndTime = user.sleepTime
                    binding.btnStartTime.text = selectedStartTime
                    binding.btnEndTime.text = selectedEndTime

                    binding.switchPermanentNotification.isChecked = user.isPermanentNotificationEnabled

                    updateGoalDisplay()
                }
            }
        }
    }

    private fun showDatePicker() {
        val calendar = Calendar.getInstance()
        if (selectedBirthDate != 0L) {
            calendar.timeInMillis = selectedBirthDate
        }

        DatePickerDialog(
            this,
            { _, year, month, dayOfMonth ->
                val selectedCal = Calendar.getInstance()
                selectedCal.set(year, month, dayOfMonth)
                selectedBirthDate = selectedCal.timeInMillis

                val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                binding.etBirthDate.setText(sdf.format(selectedCal.time))

                updateGoalDisplay()
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun showTimePicker(isStart: Boolean) {
        val currentTime = if (isStart) selectedStartTime else selectedEndTime
        val parts = currentTime.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: 8
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0

        TimePickerDialog(
            this,
            { _, selectedHour, selectedMinute ->
                val timeString = String.format("%02d:%02d", selectedHour, selectedMinute)
                if (isStart) {
                    selectedStartTime = timeString
                    binding.btnStartTime.text = timeString
                } else {
                    selectedEndTime = timeString
                    binding.btnEndTime.text = timeString
                }
            },
            hour,
            minute,
            true
        ).show()
    }

    private fun updateGoalDisplay() {
        val weight = parseWeightInput(binding.etWeight.text.toString()) ?: 0f

        if (weight > 0 && selectedBirthDate != 0L) {
            val age = com.mathamorim.hidratese.util.GoalCalculator.calculateAge(selectedBirthDate)
            val multiplier = com.mathamorim.hidratese.util.GoalCalculator.getMultiplier(age)
            val goal = com.mathamorim.hidratese.util.GoalCalculator.calculateDailyGoal(weight, age)

            binding.tvCalculatedGoal.text = getString(R.string.current_intake_format, goal)
            binding.tvGoalExplanation.text = getString(R.string.goal_explanation_format, multiplier.toString())
        } else {
            binding.tvCalculatedGoal.text = "---"
            binding.tvGoalExplanation.text = getString(R.string.goal_explanation_empty)
        }
    }

    private fun calculateAge(birthDate: Long): Int =
        com.mathamorim.hidratese.util.GoalCalculator.calculateAge(birthDate)

    private fun calculateGoal(weight: Float, age: Int): Int =
        com.mathamorim.hidratese.util.GoalCalculator.calculateDailyGoal(weight, age)

    companion object {
        internal fun parseWeightInput(raw: String?): Float? =
            raw?.trim()?.replace(",", ".")?.toFloatOrNull()

        internal fun calculateMultiplier(age: Int): Int =
            com.mathamorim.hidratese.util.GoalCalculator.getMultiplier(age)

        internal fun calculateDailyGoal(weight: Float, age: Int): Int =
            com.mathamorim.hidratese.util.GoalCalculator.calculateDailyGoal(weight, age)
    }

    private fun saveSettings() {
        val name = binding.etUserName.text.toString().trim()
        val weightStr = binding.etWeight.text.toString()

        if (name.isBlank() || weightStr.isBlank() || selectedBirthDate == 0L) {
            Toast.makeText(this, getString(R.string.toast_fill_all_fields), Toast.LENGTH_SHORT).show()
            return
        }

        val weight = parseWeightInput(weightStr)
        if (weight == null || weight <= 0) {
            Toast.makeText(this, getString(R.string.toast_invalid_weight), Toast.LENGTH_SHORT).show()
            return
        }

        saveWidgetButtonConfig()

        val age = calculateAge(selectedBirthDate)
        val goal = calculateGoal(weight, age)

        lifecycleScope.launch(Dispatchers.IO) {
            val newUser = User(
                id = db.userDao().getUser()?.id ?: 0,
                name = name,
                weight = weight,
                dailyGoal = goal,
                birthDate = selectedBirthDate,
                wakeUpTime = selectedStartTime,
                sleepTime = selectedEndTime,
                onboardingCompleted = true,
                isPermanentNotificationEnabled = binding.switchPermanentNotification.isChecked,
                updatedAt = System.currentTimeMillis()
            )

            db.userDao().insertUser(newUser)
            com.mathamorim.hidratese.cloud.CloudSyncManager.scheduleBackgroundSync(this@SettingsActivity)

            notificationHelper.createNotificationChannel()
            if (!isFirstTimeOnboarding) {
                notificationHelper.scheduleDailyNotificationsOptimized()
            }

            if (newUser.isPermanentNotificationEnabled) {
                notificationHelper.showPermanentNotification()
            } else {
                notificationHelper.hidePermanentNotification()
            }

            WaterWidgetProvider.requestWidgetUpdate(this@SettingsActivity)

            withContext(Dispatchers.Main) {
                if (isFirstTimeOnboarding) {
                    requestPermissionsFlow()
                } else {
                    Toast.makeText(this@SettingsActivity, getString(R.string.toast_settings_saved), Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        }
    }

    private fun requestPermissionsFlow() {
        AlertDialog.Builder(this)
            .setTitle(R.string.dialog_permissions_title)
            .setMessage(R.string.dialog_permissions_msg)
            .setPositiveButton(R.string.dialog_permissions_btn) { _, _ ->
                checkAndRequestNotifications()
            }
            .setCancelable(false)
            .show()
    }

    private fun checkAndRequestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
                return
            }
        }
        checkAndRequestAlarms()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101) {
            checkAndRequestAlarms()
        }
    }

    private fun checkAndRequestAlarms() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = getSystemService(AlarmManager::class.java)
            if (!alarmManager.canScheduleExactAlarms()) {
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:$packageName")
                }
                try {
                    alarmPermissionLauncher.launch(intent)
                } catch (e: Exception) {
                    e.printStackTrace()
                    checkAndRequestBattery()
                }
                return
            }
        }
        checkAndRequestBattery()
    }

    private fun checkAndRequestBattery() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!powerManager.isIgnoringBatteryOptimizations(packageName)) {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                try {
                    startActivity(intent)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        finalizeOnboarding()
    }

    private fun finalizeOnboarding() {
        lifecycleScope.launch(Dispatchers.IO) {
            notificationHelper.scheduleDailyNotificationsOptimized()

            withContext(Dispatchers.Main) {
                Toast.makeText(this@SettingsActivity, getString(R.string.toast_onboarding_done), Toast.LENGTH_LONG).show()
                val mainIntent = Intent(this@SettingsActivity, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                startActivity(mainIntent)
                finish()
            }
        }
    }
}
