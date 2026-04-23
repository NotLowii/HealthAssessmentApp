package com.example.healthassessment.ui

import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import com.example.healthassessment.R

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        val logoImage = findViewById<ImageView>(R.id.imgSplashLogo)
        val outerRing = findViewById<ImageView>(R.id.imgRingOuter)
        val middleRing = findViewById<ImageView>(R.id.imgRingMiddle)
        val innerRing = findViewById<ImageView>(R.id.imgRingInner)

        // --- 1. OUTER RING (Sped up: 2 seconds per spin) ---
        val outerAnim = ObjectAnimator.ofFloat(outerRing, "rotation", 0f, 360f)
        outerAnim.duration = 2000
        outerAnim.interpolator = LinearInterpolator()
        outerAnim.repeatCount = ObjectAnimator.INFINITE
        outerAnim.start()

        // --- 2. MIDDLE RING (Sped up: 1.5 seconds per spin) ---
        val middleAnim = ObjectAnimator.ofFloat(middleRing, "rotation", 90f, -270f)
        middleAnim.duration = 1500
        middleAnim.interpolator = LinearInterpolator()
        middleAnim.repeatCount = ObjectAnimator.INFINITE
        middleAnim.start()

        // --- 3. INNER RING (Sped up: 1 second per spin) ---
        val innerAnim = ObjectAnimator.ofFloat(innerRing, "rotation", 180f, 540f)
        innerAnim.duration = 1000
        innerAnim.interpolator = LinearInterpolator()
        innerAnim.repeatCount = ObjectAnimator.INFINITE
        innerAnim.start()

        // --- 4. LOGO ENTRANCE (Faster Pro Bounce: 0.9 seconds) ---
        logoImage.alpha = 0f
        logoImage.scaleX = 0.4f
        logoImage.scaleY = 0.4f

        logoImage.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(900) // Snappier entrance
            .setInterpolator(OvershootInterpolator(1.5f))
            .start()

        // --- 5. TRANSITION TO MAIN APP (Reduced to 1.8 seconds) ---
        Handler(Looper.getMainLooper()).postDelayed({
            val intent = Intent(this@SplashActivity, MainActivity::class.java)
            startActivity(intent)
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
            finish()
        }, 1800) // 1800 milliseconds = 1.8 seconds
    }
}