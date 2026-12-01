package com.mastiwul.stocker.about

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.mastiwul.stocker.BuildConfig
import com.mastiwul.stocker.databinding.ActivityAboutBinding

class AboutActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAboutBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnBack.setOnClickListener { finish() }
        binding.tvAppName.text = "Stocker"
        binding.tvOwner.text = "Developer / Owner: MasTiwul"
        binding.tvVersion.text = "Versi: ${BuildConfig.VERSION_NAME} (Build #${BuildConfig.VERSION_CODE})"
        binding.tvChangelog.text = loadLatestThreeLogs()
    }

    private fun loadLatestThreeLogs(): String {
        return try {
            val raw = assets.open("CHANGELOG.md").bufferedReader().use { it.readText() }.trim()
            if (raw.isBlank()) return "Belum ada catatan pembaruan."
            val sections = raw.split(Regex("(?=^##\\s+)", RegexOption.MULTILINE))
                .map { it.trim() }
                .filter { it.startsWith("## ") }
            if (sections.isEmpty()) raw else sections.take(3).joinToString("\n\n")
        } catch (_: Exception) {
            "File CHANGELOG.md belum tersedia."
        }
    }
}
