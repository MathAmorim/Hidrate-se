package com.mathamorim.hidratese

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.mathamorim.hidratese.databinding.ActivityAboutBinding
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

        binding.tvVersion.text = getString(R.string.versao_format, BuildConfig.VERSION_NAME)
        binding.cardPreviewBadge.visibility = if (BuildConfig.FLAVOR == "preview") View.VISIBLE else View.GONE
    }
}
