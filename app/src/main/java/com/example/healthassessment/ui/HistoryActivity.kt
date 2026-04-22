package com.example.healthassessment.ui

import android.app.Dialog
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.healthassessment.R
import com.example.healthassessment.databinding.ActivityHistoryBinding
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.session.SessionManager
import com.google.android.material.button.MaterialButton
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

        binding.toolbarHistory.title = "My Assessment History"
        binding.toolbarHistory.setNavigationOnClickListener { finish() }

        // Handle the 3-dot Menu Clear History button
        binding.toolbarHistory.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_clear_history -> {
                    showCustomDialog(
                        title = "Clear All History",
                        message = "Are you sure you want to permanently delete your entire assessment history?",
                        isClearAll = true
                    )
                    true
                }
                else -> false
            }
        }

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
                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.getMyAssessments("Bearer $token")
                }

                if (response.isSuccessful && response.body() != null) {
                    val historyList = response.body()!!

                    if (historyList.isEmpty()) {
                        binding.tvNoHistory.visibility = View.VISIBLE
                        binding.rvHistory.visibility = View.GONE
                        // Hide the clear button if list is empty
                        binding.toolbarHistory.menu.findItem(R.id.action_clear_history)?.isVisible = false
                    } else {
                        binding.tvNoHistory.visibility = View.GONE
                        binding.rvHistory.visibility = View.VISIBLE
                        binding.toolbarHistory.menu.findItem(R.id.action_clear_history)?.isVisible = true

                        // ✅ Initialize adapter with both click and delete listeners
                        val historyAdapter = HistoryAdapter(
                            items = historyList,
                            onClick = { item ->
                                val intent = Intent(this@HistoryActivity, HistoryDetailsActivity::class.java)
                                intent.putExtra("ASSESSMENT_ID", item.id)
                                startActivity(intent)
                            },
                            onDeleteClick = { item ->
                                showCustomDialog(
                                    title = "Delete Assessment",
                                    message = "Are you sure you want to permanently delete this specific record?",
                                    isClearAll = false,
                                    itemId = item.id.toLong()
                                )
                            }
                        )
                        binding.rvHistory.adapter = historyAdapter

                        // Swipe to Delete Feature
                        val swipeHandler = object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {

                            private val background = ColorDrawable(Color.parseColor("#F44336"))
                            private val deleteIcon = ContextCompat.getDrawable(this@HistoryActivity, android.R.drawable.ic_menu_delete)

                            override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
                                return false
                            }

                            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                                val position = viewHolder.adapterPosition
                                val itemToDelete = historyAdapter.getItemAt(position)

                                // Call custom modal, and pass position so we can revert the swipe if they cancel
                                showCustomDialog(
                                    title = "Delete Assessment",
                                    message = "Are you sure you want to permanently delete this specific record?",
                                    isClearAll = false,
                                    itemId = itemToDelete.id.toLong(),
                                    swipedPosition = position
                                )
                            }

                            override fun onChildDraw(
                                c: Canvas,
                                recyclerView: RecyclerView,
                                viewHolder: RecyclerView.ViewHolder,
                                dX: Float,
                                dY: Float,
                                actionState: Int,
                                isCurrentlyActive: Boolean
                            ) {
                                val itemView = viewHolder.itemView
                                val layoutParams = itemView.layoutParams as? ViewGroup.MarginLayoutParams
                                val marginVertical = layoutParams?.topMargin ?: 0
                                val marginHorizontal = layoutParams?.leftMargin ?: 0

                                deleteIcon?.let { icon ->
                                    val iconMargin = (itemView.height - icon.intrinsicHeight) / 2
                                    val iconTop = itemView.top + iconMargin
                                    val iconBottom = iconTop + icon.intrinsicHeight
                                    val bgTop = itemView.top + marginVertical
                                    val bgBottom = itemView.bottom - marginVertical

                                    if (dX > 0) {
                                        val iconLeft = itemView.left + marginHorizontal + iconMargin
                                        val iconRight = iconLeft + icon.intrinsicWidth
                                        icon.setBounds(iconLeft, iconTop, iconRight, iconBottom)
                                        background.setBounds(itemView.left + marginHorizontal, bgTop, itemView.left + marginHorizontal + dX.toInt(), bgBottom)
                                    } else if (dX < 0) {
                                        val iconRight = itemView.right - marginHorizontal - iconMargin
                                        val iconLeft = iconRight - icon.intrinsicWidth
                                        icon.setBounds(iconLeft, iconTop, iconRight, iconBottom)
                                        background.setBounds(itemView.right - marginHorizontal + dX.toInt(), bgTop, itemView.right - marginHorizontal, bgBottom)
                                    } else {
                                        background.setBounds(0, 0, 0, 0)
                                    }

                                    c.save()
                                    val clipPath = android.graphics.Path()
                                    val rectF = android.graphics.RectF(background.bounds)
                                    clipPath.addRoundRect(rectF, 60f, 60f, android.graphics.Path.Direction.CW)
                                    c.clipPath(clipPath)
                                    background.draw(c)
                                    c.restore()
                                    icon.draw(c)
                                }

                                super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
                            }
                        }

                        val itemTouchHelper = ItemTouchHelper(swipeHandler)
                        itemTouchHelper.attachToRecyclerView(binding.rvHistory)
                    }
                } else {
                    Toast.makeText(this@HistoryActivity, "Failed to load history", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                // ✨ PROFESSIONAL OFFLINE CHECK
                if (e is java.net.UnknownHostException || e is java.net.ConnectException || e is java.net.SocketTimeoutException) {
                    Toast.makeText(this@HistoryActivity, "No Internet Connection. Please check your network and try again.", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this@HistoryActivity, "Something went wrong. Please try again later.", Toast.LENGTH_LONG).show()
                }
            } finally {
                binding.progressBarHistory.visibility = View.GONE
            }
        }
    }

    // ✅ NEW: Unified Custom Dialog Function
    private fun showCustomDialog(title: String, message: String, isClearAll: Boolean, itemId: Long? = null, swipedPosition: Int? = null) {
        val dialog = Dialog(this)
        dialog.setContentView(R.layout.dialog_delete_confirmation)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        dialog.findViewById<TextView>(R.id.tvDialogTitle).text = title
        dialog.findViewById<TextView>(R.id.tvDialogMessage).text = message

        // Handle Cancellation (Important for resetting the swipe animation)
        val handleCancel = {
            dialog.dismiss()
            if (swipedPosition != null) {
                binding.rvHistory.adapter?.notifyItemChanged(swipedPosition)
            }
        }

        dialog.findViewById<MaterialButton>(R.id.btnCancel).setOnClickListener { handleCancel() }
        dialog.setOnCancelListener { handleCancel() }

        // Handle Confirmation
        dialog.findViewById<MaterialButton>(R.id.btnConfirmDelete).setOnClickListener {
            dialog.dismiss()
            if (isClearAll) {
                clearHistory()
            } else if (itemId != null) {
                deleteSingleAssessment(itemId)
            }
        }

        dialog.show()
    }

    private fun clearHistory() {
        val token = session.getToken() ?: return
        binding.progressBarHistory.visibility = View.VISIBLE

        scope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.clearMyHistory("Bearer $token")
                }

                if (response.isSuccessful) {
                    Toast.makeText(this@HistoryActivity, "History cleared", Toast.LENGTH_SHORT).show()
                    fetchHistory()
                } else {
                    Toast.makeText(this@HistoryActivity, "Failed to clear history", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                // ✨ PROFESSIONAL OFFLINE CHECK
                if (e is java.net.UnknownHostException || e is java.net.ConnectException || e is java.net.SocketTimeoutException) {
                    Toast.makeText(this@HistoryActivity, "No Internet Connection. Please check your network and try again.", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this@HistoryActivity, "Something went wrong. Please try again later.", Toast.LENGTH_LONG).show()
                }
            } finally {
                binding.progressBarHistory.visibility = View.GONE
            }
        }
    }

    private fun deleteSingleAssessment(assessmentId: Long) {
        val token = session.getToken() ?: return
        binding.progressBarHistory.visibility = View.VISIBLE

        scope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.deleteSingleAssessment("Bearer $token", assessmentId)
                }

                if (response.isSuccessful) {
                    Toast.makeText(this@HistoryActivity, "Assessment deleted", Toast.LENGTH_SHORT).show()
                    fetchHistory()
                } else {
                    Toast.makeText(this@HistoryActivity, "Failed to delete assessment", Toast.LENGTH_SHORT).show()
                    fetchHistory()
                }
            } catch (e: Exception) {
                // ✨ PROFESSIONAL OFFLINE CHECK
                if (e is java.net.UnknownHostException || e is java.net.ConnectException || e is java.net.SocketTimeoutException) {
                    Toast.makeText(this@HistoryActivity, "No Internet Connection. Please check your network and try again.", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this@HistoryActivity, "Something went wrong. Please try again later.", Toast.LENGTH_LONG).show()
                }
                fetchHistory()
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