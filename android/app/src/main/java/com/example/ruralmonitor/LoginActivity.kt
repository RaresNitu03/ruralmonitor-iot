package com.example.ruralmonitor

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // lets NetworkSetup read the saved token from SharedPreferences
        NetworkSetup.init(this)

        setContentView(R.layout.activity_login)

        val prefs = getSharedPreferences("IoTSettings", Context.MODE_PRIVATE)
        val token = prefs.getString("auth_token", null)

        if (token != null) {
            goToMainActivity()
            return
        }

        val editUser = findViewById<EditText>(R.id.editUsername)
        val editPass = findViewById<EditText>(R.id.editPassword)
        val btnLogin = findViewById<Button>(R.id.btnLogin)

        btnLogin.setOnClickListener {
            val user = editUser.text.toString().trim()
            val pass = editPass.text.toString().trim()

            if (user.isEmpty() || pass.isEmpty()) {
                Toast.makeText(this, "Completează toate câmpurile!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            performLogin(user, pass)
        }
    }

    private fun performLogin(user: String, pass: String) {
        val btnLogin = findViewById<Button>(R.id.btnLogin)
        btnLogin.isEnabled = false
        btnLogin.text = "Se verifică..."

        lifecycleScope.launch {
            try {
                val request = LoginRequest(user, pass)
                val response = NetworkSetup.api.login(request)

                val prefs = getSharedPreferences("IoTSettings", Context.MODE_PRIVATE)
                prefs.edit().putString("auth_token", response.token).apply()
                prefs.edit().putBoolean("is_logged_in", true).apply()

                Toast.makeText(this@LoginActivity, "Login Reușit!", Toast.LENGTH_SHORT).show()
                goToMainActivity()

            } catch (e: Exception) {
                Toast.makeText(this@LoginActivity, "Eroare: User sau parolă greșite!", Toast.LENGTH_LONG).show()
                btnLogin.isEnabled = true
                btnLogin.text = "Conectare"
            }
        }
    }

    private fun goToMainActivity() {
        val intent = Intent(this, MainActivity::class.java)
        startActivity(intent)
        finish()
    }
}
