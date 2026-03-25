package com.example.healthassessment.ui

import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.*
import androidx.core.content.ContextCompat
import com.example.healthassessment.R
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.network.dto.AssessmentSubmitRequest
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.*

class AssessmentActivity : BaseActivity() {

    private lateinit var tvAssessmentType: TextView
    private lateinit var tvQuestion: TextView
    private lateinit var tvExplanation: TextView
    private lateinit var spinnerExplanationLang: Spinner
    private lateinit var rgOptions: RadioGroup
    private lateinit var btnPrevious: Button
    private lateinit var btnNext: Button
    private lateinit var btnSubmit: Button
    private lateinit var progressBar: com.google.android.material.progressindicator.LinearProgressIndicator
    private lateinit var tvQuestionNumber: TextView

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var currentQuestionIndex = 0
    private var selectedLangIndex = 0
    private val answers = mutableMapOf<Int, Int>()

    // --- FIX: Flag to prevent saving when the assessment is done ---
    private var isSubmitted = false

    // Constants for Saving Progress
    private val PREFS_NAME = "AssessmentPrefs"
    private val KEY_INDEX = "current_index"
    private val KEY_ANSWERS = "saved_answers"

    private val questions = listOf(
        "Little interest or pleasure in doing things.",
        "Feeling down, depressed, or hopeless.",
        "Trouble falling or staying asleep, or sleeping too much.",
        "Feeling tired or having little energy.",
        "Poor appetite or overeating.",
        "Feeling bad about yourself — or that you are a failure or have let yourself or your family down.",
        "Trouble concentrating on things, such as reading the newspaper or watching television.",
        "Moving or speaking so slowly that other people could have noticed? Or the opposite — being so fidgety or restless that you have been moving around a lot more than usual.",
        "Thoughts that you would be better off dead, or of hurting yourself in some way.",
        "Feeling nervous, anxious, or on edge.",
        "Not being able to stop or control worrying.",
        "Worrying too much about different things.",
        "Trouble relaxing.",
        "Being so restless that it is hard to sit still.",
        "Becoming easily annoyed or irritable.",
        "Feeling afraid as if something awful might happen."
    )

    private val options = listOf("Not at all", "Several days", "More than half the days", "Nearly every day")

    private val explanations = listOf(
        // 0: English
        listOf(
            "Think about the things you normally love doing. Do they still feel fun, or more like a chore?",
            "This means feeling 'down in the dumps,' hopeless, empty, or crying more than usual.",
            "Are you tossing and turning, waking up much too early, or wanting to sleep all day?",
            "Feeling completely drained, heavy, or exhausted, even if you haven't done much today.",
            "Having zero appetite, or finding yourself eating much more than you normally would.",
            "Being overly harsh on yourself, feeling like a failure, or feeling like you've let your loved ones down.",
            "Struggling to focus on simple things like watching a show, reading, or following a conversation.",
            "Moving so slowly that others notice, or feeling so restless and fidgety that you can't sit still.",
            "Having thoughts of hurting yourself, or wishing you could just go to sleep and not wake up.",
            "Feeling 'keyed up,' panicky, or completely overwhelmed by daily life.",
            "When your worries feel like they are stuck on a loop and you just cant turn them off.",
            "Stressing over everything—from major life events down to tiny, everyday details.",
            "Feeling physically tense, having tight muscles, or finding it impossible to just unwind and relax.",
            "Feeling so jittery, wired, or full of nervous energy that you have to keep moving.",
            "Having a noticeably shorter fuse, snapping at people, or getting easily frustrated by little things.",
            "That heavy gut feeling of dread, as if something terrible is just about to happen."
        ),
        // 1: Tagalog
        listOf(
            "Isipin ang mga bagay na hilig mong gawin. Masaya pa ba itong gawin, o parang pabigat na?",
            "Ito ay ang pakiramdam na sobrang lungkot, walang pag-asa, walang gana, o mas madalas na pag-iyak kaysa sa normal.",
            "Nahihirapan ka bang makatulog, masyadong maagang nagigising, o gusto mo na lang matulog buong araw?",
            "Pakiramdam na sobrang pagod, walang lakas, o latang-lata kahit wala ka namang masyadong ginawa.",
            "Walang ganang kumain, o kaya naman ay napaparami ang kain kaysa sa nakasanayan.",
            "Masyadong sinisisi ang sarili, pakiramdam na ikaw ay bigo, o pakiramdam na binigo mo ang iyong mga mahal sa buhay.",
            "Nahihirapang mag-focus sa mga simpleng bagay tulad ng panonood, pagbabasa, o pakikipag-usap.",
            "Masyadong mabagal kumilos na napapansin ng iba, o kaya naman ay sobrang likot at hindi mapakali sa isang lugar.",
            "Pagkakaroon ng isiping saktan ang sarili, o hilingin na sana matulog ka na lang at hindi na magising.",
            "Pakiramdam na palaging kinakabahan, nagpa-panic, o sobrang nabibigatan sa araw-araw na buhay.",
            "Kapag pakiramdam mo ay paulit-ulit ang iyong mga pag-aalala at hindi mo ito mapigilan.",
            "Pagka-stress sa lahat ng bagay—mula sa malalaking problema hanggang sa mga maliliit na detalye araw-araw.",
            "Nakakaramdam ng paninigas ng katawan o kalamnan, o nahihirapang mag-relax at magpahinga.",
            "Pakiramdam na sobrang balisa o punong-puno ng kaba kaya kailangan mong palaging gumalaw.",
            "Madaling magalit, mabilis mainis sa ibang tao, o mairita sa maliliit na bagay.",
            "Ang mabigat na pakiramdam ng takot, na tila may masamang mangyayari."
        ),
        // 2: Waray
        listOf(
            "Huna-hunaa an mga butang nga imo naruruyagan buhaton. Nalilipay ka pa ba pagbuhat hini, o sugad na hin pirit na la?",
            "Ini in pag-abat hin kaguol, waray pag-laum, waray gana, o mas agsob mag-tangis kaysa ha normal.",
            "Nagkukuri ka ba pagkaturog, nagmamata hin sayo ura-ura, o naruruyag na la pirmi kumaturog bug-os nga adlaw?",
            "Pag-abat hin duro nga kakapoy o waray kusog bisan waray ka man damo nga ginbuhat yana.",
            "Waray gana kumaon, o di man ngani sobra nga pangaon kaysa ha imo naandan.",
            "Duro an imo pagbasol ha imo kalugaringon, pag-abat nga palpak ka, o pag-abat nga ginpakaraot mo an imo pamilya.",
            "Nagkukuri pag-focus ha mga simple nga butang sugad hin pagkita hin TV, pagbasa, o pag-istorya.",
            "Pagkiwa hin mahinay nga napapansin han iba, o sugad hin diri mapakali ngan sige la it kiwa.",
            "May huna-huna nga pasipad-an an imo kalugaringon, o naruruyag nga kumaturog na la ngan di na magmata.",
            "Pag-abat hin kulba, pag-panic, o duro nga kabido ha panginabuhi.",
            "Kun an imo mga kabaraka kay paurha-utro ngan diri mo napupugngan.",
            "Duro nga kabaraka ha ngatanan—tikang ha dagko nga problema ngada ha gudti nga butang.",
            "Nangangaratol an lawas, nanganghugot an mga unod, o nagkukuri pag-relax.",
            "Pag-abat hin duro nga kabaraka nga kailangan mo sige pagkiwa.",
            "Dali masina, nag-iisinap ha iba, o dali la mairita ha magutiay nga butang.",
            "Mabug-at nga pag-abat hin kahadlok, nga sugad hin mayda maraot nga mahitatabo."
        ),
        // 3: Bisaya (Cebuano)
        listOf(
            "Huna-hunaa ang mga butang nga kasagaran nimong ganahan buhaton. Lingaw pa ba gihapon buhaton, o murag napugos na lang ka?",
            "Kini nagpasabot sa pagbati og kaguol, nawad-an og paglaum, haw-ang, o mas kanunay nga paghilak kaysa sa naandan.",
            "Naglisud ka ba og katulog, sayo ra kaayo momata, o gusto na lang matulog tibuok adlaw?",
            "Mibati og tumang kakapoy o walay kusog, bisan pa og wala kaayo kay gibuhat karon.",
            "Walay ganang mokaon, o kaha nagpasobra og kaon kaysa sa imong naandan.",
            "Sobra nga pagbasol sa imong kaugalingon, mibati nga pakyas, o mibati nga gipakyas nimo ang imong pamilya.",
            "Naglisud og focus sa mga simpleng butang sama sa pagtan-aw og TV, pagbasa, o pagsunod sa estorya.",
            "Lihok nga hinay kaayo nga mamatikdan sa uban, o kaha grabe nga pagka-dili mapahimutang nga dili ka makalingkod og tarong.",
            "Adunay mga huna-huna nga pasipad-an ang kaugalingon, o nanghinaot nga matulog na lang ug dili na momata.",
            "Mibati og kakulba, panic, o grabe nga kabug-at sa adlaw-adlaw nga kinabuhi.",
            "Kung ang imong mga kabalaka daw nagbalik-balik ug dili nimo mapugngan.",
            "Naguol sa tanang butang—gikan sa dagkong panghitabo hangtod sa mga gagmay nga detalye adlaw-adlaw.",
            "Mibati og pagpanikig sa kalawasan, hugot nga unod, o dili gayud makarelaks.",
            "Mibati og tumang pagka-balisa nga kinahanglan gyud ka nga maglihok-lihok.",
            "Dali ra masuko, dali ra mangaway sa uban, o dali ra mairita sa mga gagmayng butang.",
            "Kanang bug-at nga pagbati sa kahadlok, nga daw adunay daotang mahitabo."
        )
    )

    @SuppressLint("MissingInflatedId")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_assessment)

        val toolbar = findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbarAssessment)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener {
            saveAnswer()
            saveCurrentProgress()
            onBackPressedDispatcher.onBackPressed()
        }

        tvAssessmentType = findViewById(R.id.tvAssessmentType)
        tvQuestion = findViewById(R.id.tvQuestion)
        tvExplanation = findViewById(R.id.tvExplanation)
        spinnerExplanationLang = findViewById(R.id.spinnerExplanationLang)
        rgOptions = findViewById(R.id.rgOptions)
        btnPrevious = findViewById(R.id.btnPrevious)
        btnNext = findViewById(R.id.btnNext)
        btnSubmit = findViewById(R.id.btnSubmitAssessment)
        progressBar = findViewById(R.id.progressBar)
        tvQuestionNumber = findViewById(R.id.tvQuestionNumber)

        loadSavedProgress()
        setupExplanationSpinner()
        showQuestion()

        btnPrevious.setOnClickListener {
            if (currentQuestionIndex > 0) {
                saveAnswer()
                currentQuestionIndex--
                saveCurrentProgress()
                showQuestion()
            }
        }

        btnNext.setOnClickListener {
            saveAnswer()
            if (currentQuestionIndex < questions.size - 1) {
                currentQuestionIndex++
                saveCurrentProgress()
                showQuestion()
            }
        }

        btnSubmit.setOnClickListener {
            saveAnswer()
            calculateAndSubmit()
        }
    }

    private fun saveCurrentProgress() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()

        editor.putInt(KEY_INDEX, currentQuestionIndex)

        val jsonAnswers = Gson().toJson(answers)
        editor.putString(KEY_ANSWERS, jsonAnswers)

        editor.apply()
    }

    private fun loadSavedProgress() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        currentQuestionIndex = prefs.getInt(KEY_INDEX, 0)

        val jsonAnswers = prefs.getString(KEY_ANSWERS, null)
        if (jsonAnswers != null) {
            val type = object : TypeToken<MutableMap<Int, Int>>() {}.type
            val savedAnswers: MutableMap<Int, Int>? = Gson().fromJson(jsonAnswers, type)
            if (savedAnswers != null) {
                answers.clear()
                answers.putAll(savedAnswers)
            }
        }
    }

    private fun clearSavedProgress() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
    }

    private fun setupExplanationSpinner() {
        val languages = arrayOf("English", "Tagalog", "Waray", "Bisaya")

        val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, languages) {

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent) as TextView
                view.textSize = 13f
                view.typeface = Typeface.DEFAULT_BOLD
                view.setTextColor(ContextCompat.getColor(context, R.color.purple_700))
                view.gravity = Gravity.CENTER_VERTICAL
                return view
            }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getDropDownView(position, convertView, parent) as TextView

                view.textSize = 15f
                if (position == spinnerExplanationLang.selectedItemPosition) {
                    view.setTextColor(ContextCompat.getColor(context, R.color.purple_700))
                    view.setBackgroundColor(Color.parseColor("#F3E5F5"))
                    view.typeface = Typeface.DEFAULT_BOLD
                } else {
                    view.setTextColor(Color.parseColor("#424242"))
                    view.setBackgroundColor(Color.WHITE)
                    view.typeface = Typeface.DEFAULT
                }
                return view
            }
        }

        spinnerExplanationLang.adapter = adapter

        spinnerExplanationLang.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                selectedLangIndex = position
                updateExplanationText()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun updateExplanationText() {
        tvExplanation.text = explanations[selectedLangIndex][currentQuestionIndex]
    }

    private fun showQuestion() {
        val progress = ((currentQuestionIndex + 1) * 100) / questions.size
        ObjectAnimator.ofInt(progressBar, "progress", progressBar.progress, progress)
            .setDuration(400)
            .apply { interpolator = DecelerateInterpolator() }
            .start()

        val assessmentType = if (currentQuestionIndex < 9) "Assessment Type: PHQ-9" else "Assessment Type: GAD-7"

        tvAssessmentType.text = assessmentType
        tvQuestionNumber.text = "QUESTION ${currentQuestionIndex + 1} OF ${questions.size}"
        tvQuestion.text = "Q${currentQuestionIndex + 1}: ${questions[currentQuestionIndex]}"

        updateExplanationText()

        rgOptions.setOnCheckedChangeListener(null)
        rgOptions.removeAllViews()
        rgOptions.clearCheck()

        val purpleColor = ContextCompat.getColor(this, R.color.purple_700)
        val lightPurple = Color.parseColor("#F3E5F5")
        val defaultBorder = Color.parseColor("#E0E0E0")
        val darkText = Color.parseColor("#424242")

        options.forEach { option ->
            val radioButton = RadioButton(this).apply {
                text = option
                textSize = 15f
                gravity = Gravity.CENTER

                buttonDrawable = null
                setPadding(32, 48, 32, 48)

                val colorStateList = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf(-android.R.attr.state_checked)),
                    intArrayOf(purpleColor, darkText)
                )
                setTextColor(colorStateList)

                val unselectedShape = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 24f
                    setColor(Color.WHITE)
                    setStroke(2, defaultBorder)
                }

                val selectedShape = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 24f
                    setColor(lightPurple)
                    setStroke(4, purpleColor)
                }

                background = StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_checked), selectedShape)
                    addState(intArrayOf(-android.R.attr.state_checked), unselectedShape)
                }

                layoutParams = RadioGroup.LayoutParams(
                    RadioGroup.LayoutParams.MATCH_PARENT,
                    RadioGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 24
                }
            }
            rgOptions.addView(radioButton)
        }

        var isAnswered = false
        answers[currentQuestionIndex]?.let { savedIndex ->
            (rgOptions.getChildAt(savedIndex) as? RadioButton)?.isChecked = true
            isAnswered = true
        }

        rgOptions.alpha = 0f
        rgOptions.translationY = 40f
        rgOptions.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(400)
            .setInterpolator(DecelerateInterpolator())
            .start()

        btnPrevious.isEnabled = currentQuestionIndex > 0
        val isLastQuestion = currentQuestionIndex == questions.size - 1

        if (isLastQuestion) {
            btnNext.visibility = View.GONE
            btnSubmit.visibility = View.VISIBLE
            btnSubmit.isEnabled = isAnswered
        } else {
            btnNext.visibility = View.VISIBLE
            btnSubmit.visibility = View.GONE
            btnNext.isEnabled = isAnswered
        }

        rgOptions.setOnCheckedChangeListener { _, checkedId ->
            val hasSelection = checkedId != -1
            if (isLastQuestion) btnSubmit.isEnabled = hasSelection else btnNext.isEnabled = hasSelection
        }
    }

    private fun saveAnswer() {
        val selectedId = rgOptions.checkedRadioButtonId
        if (selectedId != -1) {
            val selectedView = rgOptions.findViewById<View>(selectedId)
            val selectedIndex = rgOptions.indexOfChild(selectedView)
            answers[currentQuestionIndex] = selectedIndex
        }
    }

    private fun calculateAndSubmit() {
        val totalScore = answers.values.sum()
        val phq9Score = answers.filterKeys { it < 9 }.values.sum()
        val gad7Score = answers.filterKeys { it >= 9 }.values.sum()
        val severity = computeSeverity(phq9Score, gad7Score)

        submitToServer(totalScore, phq9Score, gad7Score, severity)
    }

    private fun computeSeverity(phq9: Int, gad7: Int): String {
        val scoreToCheck = maxOf(phq9, gad7)
        return when {
            scoreToCheck <= 4 -> "Minimal"
            scoreToCheck <= 9 -> "Mild"
            scoreToCheck <= 14 -> "Moderate"
            scoreToCheck <= 19 -> "Moderately Severe"
            else -> "Severe"
        }
    }

    private fun submitToServer(totalScore: Int, phq9Score: Int, gad7Score: Int, severity: String) {
        val token = sessionManager.getToken()
        if (token.isNullOrEmpty()) {
            Toast.makeText(this, "Please login again.", Toast.LENGTH_SHORT).show()
            val intent = Intent(this, AuthActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            startActivity(intent)
            finish()
            return
        }

        btnSubmit.isEnabled = false
        btnSubmit.text = "Submitting..."

        scope.launch {
            try {
                val req = AssessmentSubmitRequest(
                    assessment_type = "PHQ-9 + GAD-7",
                    score_total = totalScore,
                    phq9_score = phq9Score,
                    gad7_score = gad7Score,
                    severity = severity,
                    answers_json = answers
                )

                val res = withContext(Dispatchers.IO) {
                    RetrofitClient.api.submitAssessment("Bearer $token", req)
                }

                if (handleAuthError(res.code())) {
                    btnSubmit.isEnabled = true
                    btnSubmit.text = "Submit Assessment"
                    return@launch
                }

                if (res.isSuccessful) {
                    // --- FIX APPLIED HERE ---
                    isSubmitted = true
                    clearSavedProgress()

                    val intent = Intent(this@AssessmentActivity, ResultActivity::class.java).apply {
                        putExtra("TOTAL_SCORE", totalScore)
                        putExtra("PHQ9_SCORE", phq9Score)
                        putExtra("GAD7_SCORE", gad7Score)
                        putExtra("SEVERITY", severity)
                    }
                    startActivity(intent)
                    finish()
                } else {
                    val errorStr = res.errorBody()?.string() ?: "Unknown Server Error"
                    Toast.makeText(this@AssessmentActivity, "Laravel Error: $errorStr", Toast.LENGTH_LONG).show()

                    btnSubmit.isEnabled = true
                    btnSubmit.text = "Submit Assessment"
                }
            } catch (e: Exception) {
                Toast.makeText(this@AssessmentActivity, "App Error: ${e.message}", Toast.LENGTH_LONG).show()
                btnSubmit.isEnabled = true
                btnSubmit.text = "Submit Assessment"
            }
        }
    }

    override fun onPause() {
        super.onPause()
        // --- FIX APPLIED HERE: Only save if NOT successfully submitted ---
        if (!isSubmitted) {
            saveAnswer()
            saveCurrentProgress()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}