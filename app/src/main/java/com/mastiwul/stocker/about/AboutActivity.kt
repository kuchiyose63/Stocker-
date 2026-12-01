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
        binding.tvChangelog.text = """
            • Struktur file terpisah + workflow build.yml ringkas
            • Model data generik (barang apa saja, satuan fleksibel, Sales & Non-Sales) + hitung balance & retur potong piutang
            • Icon vektor Stocker + login PIN lokal admin + halaman Info (Owner: MasTiwul)
        """.trimIndent()
    }
}
