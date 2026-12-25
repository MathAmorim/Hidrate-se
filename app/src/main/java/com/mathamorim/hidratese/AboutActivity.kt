package com.mathamorim.hidratese

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.mathamorim.hidratese.databinding.ActivityAboutBinding
import com.mathamorim.hidratese.util.LegalDocuments
import com.mathamorim.hidratese.util.ThemeManager
import com.mathamorim.hidratese.util.WindowInsetsHelper

class AboutActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAboutBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyAccentOverlay(this)
        super.onCreate(savedInstanceState)
        binding = ActivityAboutBinding.inflate(layoutInflater)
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

        val accent = ThemeManager.getAccentPalette(this)
        binding.btnCopyAppInfo.setTextColor(accent.primaryColor)

        binding.tvVersion.text = getString(R.string.versao_format, BuildConfig.VERSION_NAME)
        binding.cardPreviewBadge.visibility = if (BuildConfig.FLAVOR == "preview") View.VISIBLE else View.GONE

        binding.btnTermsOfUse.setOnClickListener {
            startActivity(LegalDocumentActivity.createIntent(this, LegalDocuments.DocType.TERMS_OF_USE))
        }
        binding.btnPrivacyPolicy.setOnClickListener {
            startActivity(LegalDocumentActivity.createIntent(this, LegalDocuments.DocType.PRIVACY_POLICY))
        }
        binding.btnOpenSourceLicenses.setOnClickListener {
            startActivity(LegalDocumentActivity.createIntent(this, LegalDocuments.DocType.OPEN_SOURCE_LICENSES))
        }
        binding.btnCopyAppInfo.setOnClickListener {
            copyDiagnosticsToClipboard()
        }
    }

    private fun copyDiagnosticsToClipboard() {
        val info = buildString {
            append("Hidrate-se v${BuildConfig.VERSION_NAME} (${BuildConfig.FLAVOR})\n")
            append("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) • ${Build.MANUFACTURER} ${Build.MODEL}")
        }
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Hidrate-se Info", info))
        Toast.makeText(this, getString(R.string.info_app_copiada), Toast.LENGTH_SHORT).show()
    }
}
