package com.mathamorim.hidratese

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.mathamorim.hidratese.databinding.ActivityLegalDocumentBinding
import com.mathamorim.hidratese.databinding.ItemLegalSectionBinding
import com.mathamorim.hidratese.util.LegalDocuments
import com.mathamorim.hidratese.util.ThemeManager
import com.mathamorim.hidratese.util.WindowInsetsHelper

class LegalDocumentActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLegalDocumentBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyAccentOverlay(this)
        super.onCreate(savedInstanceState)
        binding = ActivityLegalDocumentBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsHelper.enableEdgeToEdge(
            activity = this,
            topInsetView = binding.toolbar,
            bottomInsetView = binding.scrollContent,
            lightSystemBars = ThemeManager.isLightMode(this)
        )

        val docType = LegalDocuments.parseType(intent.getStringExtra(EXTRA_DOC_TYPE))
        val document = LegalDocuments.getDocument(this, docType)

        binding.toolbar.title = document.title
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        binding.tvDocSubtitle.text = document.subtitle

        document.sections.forEach { section ->
            val sectionBinding = ItemLegalSectionBinding.inflate(
                layoutInflater,
                binding.containerSections,
                false
            )
            sectionBinding.tvSectionTitle.text = section.title
            sectionBinding.tvSectionBody.text = section.body
            binding.containerSections.addView(sectionBinding.root)
        }
    }

    companion object {
        private const val EXTRA_DOC_TYPE = "extra_doc_type"

        fun createIntent(context: Context, docType: LegalDocuments.DocType): Intent {
            return Intent(context, LegalDocumentActivity::class.java).apply {
                putExtra(EXTRA_DOC_TYPE, docType.key)
            }
        }
    }
}
