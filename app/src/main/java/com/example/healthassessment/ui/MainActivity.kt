package com.example.healthassessment.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.GravityCompat
import com.example.healthassessment.R
import com.example.healthassessment.databinding.ActivityMainBinding
import com.example.healthassessment.data.DatabaseHelper
import com.google.android.material.floatingactionbutton.FloatingActionButton

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var toggle: ActionBarDrawerToggle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)

        toggle = ActionBarDrawerToggle(
            this,
            binding.drawerLayout,
            binding.toolbar,
            R.string.nav_open,
            R.string.nav_close
        )
        binding.drawerLayout.addDrawerListener(toggle)
        toggle.syncState()

        // -------------------------
        // HEADER USERNAME
        // -------------------------
        val headerView = binding.navView.getHeaderView(0)
        val headerSubtitleTextView =
            headerView.findViewById<TextView>(R.id.tvHeaderSubtitle)

        val prefs = getSharedPreferences("health_prefs", Context.MODE_PRIVATE)
        val userId = prefs.getLong("user_id", -1L)

        if (userId != -1L) {
            val dbHelper = DatabaseHelper(this)
            val username = dbHelper.getUsername(userId)
            headerSubtitleTextView.text = username ?: "User #$userId"
        } else {
            headerSubtitleTextView.text = "Guest"
        }

        // -------------------------
        // BUTTONS
        // -------------------------
        binding.btnGetStarted.setOnClickListener {
            startActivity(Intent(this, AssessmentActivity::class.java))
        }

        val fabChat: FloatingActionButton = findViewById(R.id.fabChat)
        fabChat.setOnClickListener {
            startActivity(Intent(this, ChatActivity::class.java))
        }

        binding.navView.setNavigationItemSelectedListener { menuItem ->
            onNavigationItemSelected(menuItem)
            true
        }
    }

    private fun onNavigationItemSelected(item: MenuItem) {
        when (item.itemId) {
            R.id.nav_assessment -> {
                startActivity(Intent(this, AssessmentActivity::class.java))
            }
            R.id.nav_chat -> {
                startActivity(Intent(this, ChatActivity::class.java))
            }
            R.id.nav_guidance -> {
                startActivity(Intent(this, GuidanceActivity::class.java))
            }
            R.id.nav_logout -> {
                val prefs = getSharedPreferences("health_prefs", Context.MODE_PRIVATE)
                prefs.edit().clear().apply()

                val intent = Intent(this, LoginActivity::class.java)
                intent.flags =
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
                finish()
            }
        }
        binding.drawerLayout.closeDrawer(GravityCompat.START)
    }

    override fun onBackPressed() {
        if (binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
            binding.drawerLayout.closeDrawer(GravityCompat.START)
        } else {
            super.onBackPressed()
        }
    }
}
