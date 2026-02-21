package com.example.healthassessment.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.healthassessment.databinding.ActivityHistoryBinding
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.session.SessionManager
import kotlinx.coroutines.*

class HistoryActivity : BaseActivity() {

    private lateinit var binding: ActivityHistoryBinding
    private lateinit var session: SessionManager
    private val scope = CoroutineScope(Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHistoryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        session = SessionManager(this)

        // Setup Toolbar
        setSupportActionBar(binding.toolbarHistory)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "My Assessment History"
        binding.toolbarHistory.setNavigationOnClickListener { finish() }

        // Setup RecyclerView
        binding.rvHistory.layoutManager = LinearLayoutManager(this)

        fetchHistory()
    }

    private fun fetchHistory() {
        val token = session.getToken()
        if (token.isNullOrEmpty()) {
            Toast.makeText(this, "Session expired", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        binding.progressBarHistory.visibility = View.VISIBLE

        scope.launch {
            try {
                // Call API
                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.getMyAssessments("Bearer $token")
                }

                if (response.isSuccessful && response.body() != null) {
                    val historyList = response.body()!!

                    if (historyList.isEmpty()) {
                        binding.tvNoHistory.visibility = View.VISIBLE
                        binding.rvHistory.visibility = View.GONE
                    } else {
                        binding.tvNoHistory.visibility = View.GONE
                        binding.rvHistory.visibility = View.VISIBLE

                        // Set Adapter
                        binding.rvHistory.adapter = HistoryAdapter(historyList) { item ->
                            val intent = Intent(this@HistoryActivity, HistoryDetailsActivity::class.java)
                            intent.putExtra("ASSESSMENT_ID", item.id)
                            startActivity(intent)
                        }
                    }
                } else {
                    Toast.makeText(this@HistoryActivity, "Failed to load history", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@HistoryActivity, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                binding.progressBarHistory.visibility = View.GONE
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}