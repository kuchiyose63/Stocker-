package com.mastiwul.stocker.auth

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.mastiwul.stocker.MainActivity
import com.mastiwul.stocker.data.StockerRepository
import com.mastiwul.stocker.databinding.ActivityPinLoginBinding

class PinLoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPinLoginBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPinLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val repo = StockerRepository(this)
        val savedPin = repo.getAdminPin()
        binding.tvPinSubtitle.text = "Masukkan PIN lokal admin (default: $savedPin)"

        binding.btnUnlock.setOnClickListener {
            val entered = binding.etPin.text.toString().trim()
            if (entered == savedPin) {
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            } else {
                Toast.makeText(this, "PIN salah", Toast.LENGTH_SHORT).show()
                binding.etPin.setText("")
            }
        }
    }
}
