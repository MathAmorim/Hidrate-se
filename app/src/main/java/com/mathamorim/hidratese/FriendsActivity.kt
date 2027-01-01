package com.mathamorim.hidratese

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mathamorim.hidratese.cloud.AuthManager
import com.mathamorim.hidratese.cloud.CloudAccountPrefs
import com.mathamorim.hidratese.cloud.FriendRepository
import com.mathamorim.hidratese.cloud.FriendStatusFormatter
import com.mathamorim.hidratese.databinding.ActivityFriendsBinding
import com.mathamorim.hidratese.databinding.ItemFriendBinding
import com.mathamorim.hidratese.databinding.ItemFriendRequestBinding
import com.mathamorim.hidratese.util.ThemeManager
import com.mathamorim.hidratese.util.WindowInsetsHelper
import kotlinx.coroutines.launch

class FriendsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityFriendsBinding
    private var currentFriendCode: String = ""
    private var suppressSwitchCallbacks = false

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyAccentOverlay(this)
        super.onCreate(savedInstanceState)
        binding = ActivityFriendsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsHelper.enableEdgeToEdge(
            activity = this,
            topInsetView = binding.toolbar,
            bottomInsetView = binding.scrollContent,
            lightSystemBars = ThemeManager.isLightMode(this)
        )

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        applyAccentStyling()
        setupListeners()
    }

    override fun onResume() {
        super.onResume()
        refreshScreen()
    }

    private fun applyAccentStyling() {
        val accent = ThemeManager.getAccentPalette(this)
        val tint = ColorStateList.valueOf(accent.primaryColor)
        binding.tvMyFriendCode.setTextColor(accent.primaryColor)
        binding.btnGoToSettings.backgroundTintList = tint
        binding.btnShareCode.backgroundTintList = tint
        binding.btnSendRequest.backgroundTintList = tint
        binding.btnRefreshFriends.setTextColor(accent.primaryColor)
    }

    private fun setupListeners() {
        binding.btnGoToSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.btnCopyCode.setOnClickListener {
            if (currentFriendCode.isBlank()) return@setOnClickListener
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Hidrate-se Friend Code", currentFriendCode))
            Toast.makeText(this, getString(R.string.codigo_copiado), Toast.LENGTH_SHORT).show()
        }

        binding.btnShareCode.setOnClickListener {
            if (currentFriendCode.isBlank()) return@setOnClickListener
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, getString(R.string.compartilhar_codigo_texto, currentFriendCode))
            }
            startActivity(Intent.createChooser(shareIntent, getString(R.string.compartilhar_codigo)))
        }

        binding.switchShareProgress.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchCallbacks) return@setOnCheckedChangeListener
            CloudAccountPrefs.setSharingEnabled(this, isChecked)
            lifecycleScope.launch {
                FriendRepository.publishDailyStatusIfSignedIn(this@FriendsActivity)
            }
        }

        binding.switchShareBirthday.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchCallbacks) return@setOnCheckedChangeListener
            CloudAccountPrefs.setShareBirthdayEnabled(this, isChecked)
            lifecycleScope.launch {
                FriendRepository.publishDailyStatusIfSignedIn(this@FriendsActivity)
            }
        }

        binding.btnSendRequest.setOnClickListener {
            val code = binding.etFriendCode.text?.toString().orEmpty()
            setLoading(true)
            lifecycleScope.launch {
                when (val result = FriendRepository.sendFriendRequestByCode(this@FriendsActivity, code)) {
                    is FriendRepository.ActionResult.Success -> {
                        binding.etFriendCode.setText("")
                        Toast.makeText(this@FriendsActivity, getString(R.string.convite_enviado), Toast.LENGTH_SHORT).show()
                        loadSignedInData()
                    }
                    is FriendRepository.ActionResult.Error -> {
                        val msg = when (result.reason) {
                            FriendRepository.ErrorReason.INVALID_CODE -> getString(R.string.erro_codigo_invalido)
                            FriendRepository.ErrorReason.CODE_NOT_FOUND -> getString(R.string.erro_codigo_nao_encontrado)
                            FriendRepository.ErrorReason.CANNOT_ADD_SELF -> getString(R.string.erro_adicionar_si_mesmo)
                            FriendRepository.ErrorReason.ALREADY_FRIENDS -> getString(R.string.erro_ja_sao_amigos)
                            FriendRepository.ErrorReason.NOT_SIGNED_IN -> getString(R.string.amigos_login_titulo)
                            FriendRepository.ErrorReason.GENERIC -> getString(R.string.erro_amigos_generico, result.detail)
                        }
                        Toast.makeText(this@FriendsActivity, msg, Toast.LENGTH_LONG).show()
                        setLoading(false)
                    }
                }
            }
        }

        binding.btnRefreshFriends.setOnClickListener {
            refreshScreen()
        }
    }

    private fun refreshScreen() {
        if (!AuthManager.isSignedIn()) {
            binding.cardSignedOut.visibility = View.VISIBLE
            binding.layoutSignedIn.visibility = View.GONE
            binding.progressFriends.visibility = View.GONE
            return
        }
        binding.cardSignedOut.visibility = View.GONE
        binding.layoutSignedIn.visibility = View.VISIBLE
        loadSignedInData()
    }

    private fun loadSignedInData() {
        setLoading(true)
        lifecycleScope.launch {
            runCatching {
                FriendRepository.loadFriendsScreenData(this@FriendsActivity)
            }.onSuccess { data ->
                renderData(data)
            }.onFailure { err ->
                Toast.makeText(
                    this@FriendsActivity,
                    getString(R.string.erro_amigos_generico, err.localizedMessage ?: ""),
                    Toast.LENGTH_LONG
                ).show()
            }
            setLoading(false)
        }
    }

    private fun renderData(data: FriendRepository.FriendsScreenData) {
        currentFriendCode = data.myFriendCode
        binding.tvMyFriendCode.text = data.myFriendCode

        suppressSwitchCallbacks = true
        binding.switchShareProgress.isChecked = data.sharingEnabled
        binding.switchShareBirthday.isChecked = data.shareBirthday
        suppressSwitchCallbacks = false

        // Incoming requests
        binding.containerRequests.removeAllViews()
        if (data.incomingRequests.isEmpty()) {
            binding.tvRequestsHeader.visibility = View.GONE
            binding.containerRequests.visibility = View.GONE
        } else {
            binding.tvRequestsHeader.visibility = View.VISIBLE
            binding.containerRequests.visibility = View.VISIBLE
            val accentColor = ThemeManager.getAccentPalette(this).primaryColor
            for (req in data.incomingRequests) {
                val item = ItemFriendRequestBinding.inflate(layoutInflater, binding.containerRequests, false)
                item.tvRequestName.text = req.fromName
                item.btnAcceptRequest.backgroundTintList = ColorStateList.valueOf(accentColor)
                item.btnAcceptRequest.setOnClickListener {
                    setLoading(true)
                    lifecycleScope.launch {
                        val res = FriendRepository.acceptFriendRequest(this@FriendsActivity, req)
                        if (res is FriendRepository.ActionResult.Success) {
                            Toast.makeText(this@FriendsActivity, getString(R.string.convite_aceito), Toast.LENGTH_SHORT).show()
                        }
                        loadSignedInData()
                    }
                }
                item.btnRejectRequest.setOnClickListener {
                    setLoading(true)
                    lifecycleScope.launch {
                        FriendRepository.rejectFriendRequest(this@FriendsActivity, req)
                        loadSignedInData()
                    }
                }
                binding.containerRequests.addView(item.root)
            }
        }

        // Friends list
        binding.containerFriends.removeAllViews()
        if (data.friends.isEmpty()) {
            binding.tvFriendsEmpty.visibility = View.VISIBLE
        } else {
            binding.tvFriendsEmpty.visibility = View.GONE
            val accentColor = ThemeManager.getAccentPalette(this).primaryColor
            for (friend in data.friends) {
                addFriendCard(friend, accentColor)
            }
        }
    }

    private fun addFriendCard(friend: FriendStatusFormatter.DisplayStatus, accentColor: Int) {
        val item = ItemFriendBinding.inflate(layoutInflater, binding.containerFriends, false)
        item.tvFriendInitials.text = friend.initials
        item.tvFriendInitials.setTextColor(accentColor)
        item.tvFriendName.text = friend.displayName
        item.tvFriendBirthdayBadge.visibility = if (friend.isBirthdayToday) View.VISIBLE else View.GONE

        if (!friend.isSharingEnabled) {
            item.tvFriendStatusLine.text = getString(R.string.amigo_progresso_pausado)
            item.tvFriendPercent.text = "—"
            item.tvFriendPercent.setTextColor(getColor(R.color.text_tertiary))
            item.progressFriendToday.progress = 0
            item.progressFriendToday.visibility = View.GONE
        } else {
            val activeColor = if (friend.effectiveGoalMet) COLOR_GOAL_MET else accentColor
            val streakLabel = getString(R.string.amigo_streak_dias, friend.currentStreak)
            item.tvFriendStatusLine.text = if (friend.effectiveGoalMet) {
                "${getString(R.string.amigo_meta_batida)} • $streakLabel"
            } else {
                streakLabel
            }
            item.tvFriendPercent.text = "${friend.effectivePercent}%"
            item.tvFriendPercent.setTextColor(activeColor)
            item.progressFriendToday.visibility = View.VISIBLE
            item.progressFriendToday.progress = friend.effectivePercent.coerceIn(0, 100)
            item.progressFriendToday.progressTintList = ColorStateList.valueOf(activeColor)
        }

        item.btnRemoveFriend.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.remover_amigo_titulo)
                .setMessage(getString(R.string.remover_amigo_msg, friend.displayName))
                .setNegativeButton(R.string.cancelar, null)
                .setPositiveButton(R.string.remover) { _, _ ->
                    setLoading(true)
                    lifecycleScope.launch {
                        FriendRepository.removeFriend(this@FriendsActivity, friend.publicUuid)
                        loadSignedInData()
                    }
                }
                .show()
        }

        binding.containerFriends.addView(item.root)
    }

    private fun setLoading(loading: Boolean) {
        binding.progressFriends.visibility = if (loading) View.VISIBLE else View.GONE
        binding.btnSendRequest.isEnabled = !loading
        binding.btnRefreshFriends.isEnabled = !loading
    }

    companion object {
        private const val COLOR_GOAL_MET = 0xFF10B981.toInt()
    }
}
