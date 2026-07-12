package com.example.broke_ai_app

import android.Manifest
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.example.broke_ai_app.data.ApiException
import com.example.broke_ai_app.data.ExpenseRepository
import com.example.broke_ai_app.data.UploadOutcome
import com.example.broke_ai_app.network.CategorySummaryDTO
import com.example.broke_ai_app.network.ExpenseSummaryResponse
import com.example.broke_ai_app.network.SessionManager
import com.example.broke_ai_app.network.TransactionResponse
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale
import kotlin.math.max

class MainActivity : AppCompatActivity() {
    private lateinit var repository: ExpenseRepository
    private lateinit var sessionManager: SessionManager

    private lateinit var authScroll: View
    private lateinit var loginReceipt: View
    private lateinit var registerReceipt: View
    private lateinit var homeScreen: View
    private lateinit var profileScreen: View
    private lateinit var cameraScreen: View
    private lateinit var bottomNav: View
    private lateinit var manualOverlay: View
    private lateinit var lockOverlay: View

    private lateinit var etLoginUsername: EditText
    private lateinit var etLoginPassword: EditText
    private lateinit var btnToggleLoginPassword: TextView
    private lateinit var btnLogin: Button
    private lateinit var btnShowRegister: TextView
    private lateinit var tvLoginStamp: TextView
    private lateinit var tvLoginError: TextView

    private lateinit var etRegisterName: EditText
    private lateinit var etRegisterUsername: EditText
    private lateinit var etRegisterEmail: EditText
    private lateinit var etRegisterPassword: EditText
    private lateinit var etRegisterConfirm: EditText
    private lateinit var btnRegister: Button
    private lateinit var btnShowLogin: TextView
    private lateinit var tvRegisterStamp: TextView
    private lateinit var tvRegisterError: TextView

    private lateinit var pieChart: PieChart
    private lateinit var tvTotalExpense: TextView
    private lateinit var emptyChartState: View
    private lateinit var tvEmptyChart: TextView
    private lateinit var btnEmptyScan: Button
    private lateinit var tvSelectedMonth: TextView
    private lateinit var tvHistorySubtitle: TextView
    private lateinit var tvTokenBadge: TextView
    private lateinit var legendContainer: LinearLayout
    private lateinit var historyContainer: LinearLayout
    private lateinit var btnPrevMonth: Button
    private lateinit var btnNextMonth: Button
    private lateinit var btnOpenManual: Button
    private lateinit var etNotificationText: EditText
    private lateinit var btnSendManualInput: Button

    private lateinit var tvAvatar: TextView
    private lateinit var tvProfileName: TextView
    private lateinit var tvProfileEmail: TextView
    private lateinit var btnLogout: Button
    private lateinit var btnRelogin: Button

    private lateinit var navHome: ImageButton
    private lateinit var navCamera: ImageButton
    private lateinit var navProfile: ImageButton

    private lateinit var previewView: PreviewView
    private lateinit var ivReceiptPreview: ImageView
    private lateinit var btnTakePhoto: ImageButton
    private lateinit var btnGallery: ImageButton
    private lateinit var btnFlash: ImageButton
    private lateinit var btnCloseCamera: ImageButton
    private lateinit var btnSendReceipt: Button

    private var selectedMonth: Int = 1
    private var selectedYear: Int = 2026
    private var imageCapture: ImageCapture? = null
    private var camera: Camera? = null
    private var selectedReceiptFile: File? = null
    private var flashEnabled = false
    private var activeScreen = Screen.LOGIN

    private val requestCameraPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startCamera()
        } else {
            showLockMessage("Kamera ditolak. Tanpa foto, Broke.AI cuma bisa nebak-nebak.")
        }
    }

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) processGalleryImage(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        hideStatusBar()

        repository = ExpenseRepository(applicationContext)
        sessionManager = SessionManager.get(applicationContext)
        sessionManager.onUnauthorized = { runOnUiThread { showSessionExpired() } }

        val calendar = Calendar.getInstance()
        selectedMonth = calendar.get(Calendar.MONTH) + 1
        selectedYear = calendar.get(Calendar.YEAR)

        bindViews()
        applyButtonPalette()
        setupEdgeToEdge()
        setupCharts()
        setupClicks()
        setupBackNavigation()
        updateMonthLabel()

        if (sessionManager.isLoggedIn()) {
            showHome()
        } else {
            showLogin()
        }
    }

    override fun onDestroy() {
        if (::sessionManager.isInitialized) sessionManager.onUnauthorized = null
        super.onDestroy()
    }

    private fun bindViews() {
        authScroll = findViewById(R.id.authScroll)
        loginReceipt = findViewById(R.id.loginReceipt)
        registerReceipt = findViewById(R.id.registerReceipt)
        homeScreen = findViewById(R.id.homeScreen)
        profileScreen = findViewById(R.id.profileScreen)
        cameraScreen = findViewById(R.id.cameraScreen)
        bottomNav = findViewById(R.id.bottomNav)
        manualOverlay = findViewById(R.id.manualOverlay)
        lockOverlay = findViewById(R.id.lockOverlay)

        etLoginUsername = findViewById(R.id.etLoginUsername)
        etLoginPassword = findViewById(R.id.etLoginPassword)
        btnToggleLoginPassword = findViewById(R.id.btnToggleLoginPassword)
        btnLogin = findViewById(R.id.btnLogin)
        btnShowRegister = findViewById(R.id.btnShowRegister)
        tvLoginStamp = findViewById(R.id.tvLoginStamp)
        tvLoginError = findViewById(R.id.tvLoginError)

        etRegisterName = findViewById(R.id.etRegisterName)
        etRegisterUsername = findViewById(R.id.etRegisterUsername)
        etRegisterEmail = findViewById(R.id.etRegisterEmail)
        etRegisterPassword = findViewById(R.id.etRegisterPassword)
        etRegisterConfirm = findViewById(R.id.etRegisterConfirm)
        btnRegister = findViewById(R.id.btnRegister)
        btnShowLogin = findViewById(R.id.btnShowLogin)
        tvRegisterStamp = findViewById(R.id.tvRegisterStamp)
        tvRegisterError = findViewById(R.id.tvRegisterError)

        pieChart = findViewById(R.id.pieChart)
        tvTotalExpense = findViewById(R.id.tvTotalExpense)
        emptyChartState = findViewById(R.id.emptyChartState)
        tvEmptyChart = findViewById(R.id.tvEmptyChart)
        btnEmptyScan = findViewById(R.id.btnEmptyScan)
        tvSelectedMonth = findViewById(R.id.tvSelectedMonth)
        tvHistorySubtitle = findViewById(R.id.tvHistorySubtitle)
        tvTokenBadge = findViewById(R.id.tvTokenBadge)
        legendContainer = findViewById(R.id.legendContainer)
        historyContainer = findViewById(R.id.historyContainer)
        btnPrevMonth = findViewById(R.id.btnPrevMonth)
        btnNextMonth = findViewById(R.id.btnNextMonth)
        btnOpenManual = findViewById(R.id.btnOpenManual)
        etNotificationText = findViewById(R.id.etNotificationText)
        btnSendManualInput = findViewById(R.id.btnSendManualInput)

        tvAvatar = findViewById(R.id.tvAvatar)
        tvProfileName = findViewById(R.id.tvProfileName)
        tvProfileEmail = findViewById(R.id.tvProfileEmail)
        btnLogout = findViewById(R.id.btnLogout)
        btnRelogin = findViewById(R.id.btnRelogin)

        navHome = findViewById(R.id.navHome)
        navCamera = findViewById(R.id.navCamera)
        navProfile = findViewById(R.id.navProfile)

        previewView = findViewById(R.id.previewView)
        ivReceiptPreview = findViewById(R.id.ivReceiptPreview)
        btnTakePhoto = findViewById(R.id.btnTakePhoto)
        btnGallery = findViewById(R.id.btnGallery)
        btnFlash = findViewById(R.id.btnFlash)
        btnCloseCamera = findViewById(R.id.btnCloseCamera)
        btnSendReceipt = findViewById(R.id.btnSendReceipt)
    }

    private fun setupEdgeToEdge() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }

    private fun hideStatusBar() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.statusBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun setupCharts() {
        pieChart.description.isEnabled = false
        pieChart.legend.isEnabled = false
        pieChart.setDrawEntryLabels(false)
        pieChart.setNoDataText("")
        pieChart.setNoDataTextColor(Color.TRANSPARENT)
        pieChart.setUsePercentValues(false)
        pieChart.isRotationEnabled = false
        pieChart.isHighlightPerTapEnabled = false
        pieChart.holeRadius = 58f
        pieChart.transparentCircleRadius = 0f
        pieChart.setHoleColor(ContextCompat.getColor(this, R.color.panel_dark))
    }

    private fun setupClicks() {
        btnToggleLoginPassword.setOnClickListener { togglePasswordVisibility(etLoginPassword, btnToggleLoginPassword) }
        btnShowRegister.setOnClickListener { showRegister() }
        btnShowLogin.setOnClickListener { showLogin() }
        btnLogin.setOnClickListener { login() }
        btnRegister.setOnClickListener { register() }

        btnPrevMonth.setOnClickListener {
            selectedMonth--
            if (selectedMonth < 1) {
                selectedMonth = 12
                selectedYear--
            }
            updateMonthLabel()
            loadDashboard()
        }
        btnNextMonth.setOnClickListener {
            selectedMonth++
            if (selectedMonth > 12) {
                selectedMonth = 1
                selectedYear++
            }
            updateMonthLabel()
            loadDashboard()
        }
        btnOpenManual.setOnClickListener { manualOverlay.visibility = View.VISIBLE }
        btnEmptyScan.setOnClickListener { showCamera() }
        manualOverlay.setOnClickListener {
            if (it === manualOverlay) manualOverlay.visibility = View.GONE
        }
        btnSendManualInput.setOnClickListener { uploadManualInput() }

        navHome.setOnClickListener { showHome() }
        navCamera.setOnClickListener { showCamera() }
        navProfile.setOnClickListener { showProfile() }
        btnLogout.setOnClickListener { logout() }
        btnRelogin.setOnClickListener {
            lockOverlay.visibility = View.GONE
            logout()
        }

        btnCloseCamera.setOnClickListener { showHome() }
        btnTakePhoto.setOnClickListener {
            if (selectedReceiptFile == null) captureReceipt() else resetCameraUI()
        }
        btnGallery.setOnClickListener { pickImageLauncher.launch("image/*") }
        btnFlash.setOnClickListener { toggleFlash() }
        btnSendReceipt.setOnClickListener { uploadSelectedReceipt() }
    }

    private fun applyButtonPalette() {
        listOf(
            btnLogin,
            btnRegister,
            btnPrevMonth,
            btnNextMonth,
            btnOpenManual,
            btnEmptyScan,
            btnSendManualInput,
            btnLogout,
            btnRelogin,
            navHome,
            navCamera,
            navProfile,
            btnCloseCamera,
            btnGallery,
            btnTakePhoto,
            btnFlash,
            btnSendReceipt
        ).forEach { button ->
            button.backgroundTintList = null
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when (activeScreen) {
                    Screen.CAMERA,
                    Screen.PROFILE -> showHome()
                    else -> finish()
                }
            }
        })
    }

    private fun showLogin() {
        activeScreen = Screen.LOGIN
        authScroll.visibility = View.VISIBLE
        loginReceipt.visibility = View.VISIBLE
        registerReceipt.visibility = View.GONE
        homeScreen.visibility = View.GONE
        profileScreen.visibility = View.GONE
        cameraScreen.visibility = View.GONE
        bottomNav.visibility = View.GONE
        lockOverlay.visibility = View.GONE
        resetAuthVisuals()
    }

    private fun showRegister() {
        activeScreen = Screen.REGISTER
        authScroll.visibility = View.VISIBLE
        loginReceipt.visibility = View.GONE
        registerReceipt.visibility = View.VISIBLE
        homeScreen.visibility = View.GONE
        profileScreen.visibility = View.GONE
        cameraScreen.visibility = View.GONE
        bottomNav.visibility = View.GONE
        lockOverlay.visibility = View.GONE
        resetAuthVisuals()
    }

    private fun showHome() {
        activeScreen = Screen.HOME
        authScroll.visibility = View.GONE
        homeScreen.visibility = View.VISIBLE
        profileScreen.visibility = View.GONE
        cameraScreen.visibility = View.GONE
        bottomNav.visibility = View.VISIBLE
        manualOverlay.visibility = View.GONE
        lockOverlay.visibility = View.GONE
        resetCameraUI()
        updateNav()
        loadDashboard()
    }

    private fun showProfile() {
        activeScreen = Screen.PROFILE
        authScroll.visibility = View.GONE
        homeScreen.visibility = View.GONE
        profileScreen.visibility = View.VISIBLE
        cameraScreen.visibility = View.GONE
        bottomNav.visibility = View.VISIBLE
        lockOverlay.visibility = View.GONE
        resetCameraUI()
        bindProfile()
        updateNav()
    }

    private fun showCamera() {
        activeScreen = Screen.CAMERA
        authScroll.visibility = View.GONE
        homeScreen.visibility = View.GONE
        profileScreen.visibility = View.GONE
        cameraScreen.visibility = View.VISIBLE
        bottomNav.visibility = View.GONE
        lockOverlay.visibility = View.GONE
        resetCameraUI()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            requestCameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    private fun updateNav() {
        val homeColor = ContextCompat.getColor(this, if (activeScreen == Screen.HOME) R.color.accent_gold else R.color.nav_inactive)
        val profileColor = ContextCompat.getColor(this, if (activeScreen == Screen.PROFILE) R.color.accent_gold else R.color.nav_inactive)
        navHome.imageTintList = ColorStateList.valueOf(homeColor)
        navProfile.imageTintList = ColorStateList.valueOf(profileColor)
    }

    private fun resetAuthVisuals() {
        tvLoginStamp.visibility = View.GONE
        tvRegisterStamp.visibility = View.GONE
        tvLoginError.visibility = View.GONE
        tvRegisterError.visibility = View.GONE
        btnLogin.text = "MASUK"
        btnRegister.text = "DAFTAR"
        btnLogin.isEnabled = true
        btnRegister.isEnabled = true
        btnLogin.setOnClickListener { login() }
        btnRegister.setOnClickListener { register() }
    }

    private fun login() {
        val username = etLoginUsername.text.toString().trim()
        val password = etLoginPassword.text.toString()
        if (username.isBlank() || password.isBlank()) {
            showLoginError("Username dan kata sandi wajib diisi")
            return
        }

        btnLogin.isEnabled = false
        btnLogin.text = "MEMVERIFIKASI..."
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { repository.login(username, password) }
            result.onSuccess { response ->
                sessionManager.saveSession(response, username)
                tvLoginStamp.text = "TOKEN TERBIT"
                tvLoginStamp.setTextColor(ContextCompat.getColor(this@MainActivity, R.color.stamp_green))
                animateStamp(tvLoginStamp)
                btnLogin.text = "MENYIAPKAN HOME..."
                delay(2000)
                if (sessionManager.token() == response.token && activeScreen == Screen.LOGIN) {
                    showHome()
                }
            }.onFailure { error ->
                val message = if ((error as? ApiException)?.statusCode == 401) {
                    "ERROR 401 - Username atau kata sandi salah"
                } else {
                    error.message ?: "Login gagal"
                }
                showLoginError(message)
                btnLogin.isEnabled = true
                btnLogin.text = "MASUK"
                btnLogin.setOnClickListener { login() }
            }
        }
    }

    private fun register() {
        val name = etRegisterName.text.toString()
        val username = etRegisterUsername.text.toString()
        val email = etRegisterEmail.text.toString()
        val password = etRegisterPassword.text.toString()
        val confirm = etRegisterConfirm.text.toString()
        if (name.isBlank() || username.isBlank() || email.isBlank() || password.isBlank()) {
            showRegisterError("Semua field wajib diisi")
            return
        }
        if (password != confirm) {
            showRegisterError("Konfirmasi kata sandi tidak cocok")
            return
        }

        btnRegister.isEnabled = false
        btnRegister.text = "MEMPROSES..."
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { repository.register(name, username, email, password) }
            result.onSuccess {
                animateStamp(tvRegisterStamp)
                btnRegister.text = "MASUK SEKARANG ->"
                btnRegister.isEnabled = true
                btnRegister.setOnClickListener {
                    etLoginUsername.setText(username.trim())
                    showLogin()
                }
            }.onFailure { error ->
                showRegisterError(error.message ?: "Registrasi gagal")
                btnRegister.text = "DAFTAR"
                btnRegister.isEnabled = true
                btnRegister.setOnClickListener { register() }
            }
        }
    }

    private fun showLoginError(message: String) {
        tvLoginError.text = message
        tvLoginError.visibility = View.VISIBLE
        tvLoginStamp.text = "DITOLAK"
        tvLoginStamp.setTextColor(ContextCompat.getColor(this, R.color.stamp_red))
        animateStamp(tvLoginStamp)
        shake(loginReceipt)
    }

    private fun showRegisterError(message: String) {
        tvRegisterError.text = message
        tvRegisterError.visibility = View.VISIBLE
    }

    private fun animateStamp(stamp: TextView) {
        stamp.visibility = View.VISIBLE
        stamp.alpha = 0f
        stamp.scaleX = 1.6f
        stamp.scaleY = 1.6f
        AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(stamp, View.ALPHA, 0f, 0.9f),
                ObjectAnimator.ofFloat(stamp, View.SCALE_X, 1.6f, 1f),
                ObjectAnimator.ofFloat(stamp, View.SCALE_Y, 1.6f, 1f)
            )
            duration = 180
            start()
        }
    }

    private fun shake(view: View) {
        ObjectAnimator.ofFloat(view, View.TRANSLATION_X, 0f, -10f, 8f, -6f, 4f, 0f).apply {
            duration = 380
            start()
        }
    }

    private fun togglePasswordVisibility(field: EditText, toggle: TextView) {
        val hidden = field.inputType and InputType.TYPE_TEXT_VARIATION_PASSWORD == InputType.TYPE_TEXT_VARIATION_PASSWORD
        if (hidden) {
            field.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            toggle.text = "SEMBUNYIKAN"
        } else {
            field.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            toggle.text = "LIHAT"
        }
        field.setSelection(field.text?.length ?: 0)
    }

    private fun loadDashboard() {
        val tokenAtStart = sessionManager.token()
        tvTokenBadge.text = "OK ${sessionManager.bearerPreview()}"
        tvHistorySubtitle.text = "${monthLabel()} - diurutkan terbaru"
        lifecycleScope.launch {
            val summary = withContext(Dispatchers.IO) { repository.fetchSummary(selectedMonth, selectedYear) }
            val history = withContext(Dispatchers.IO) { repository.fetchHistory(selectedMonth, selectedYear) }
            if (tokenAtStart != sessionManager.token() || activeScreen != Screen.HOME) return@launch
            renderSummary(summary)
            renderHistory(history)
        }
    }

    private fun renderSummary(summary: ExpenseSummaryResponse?) {
        val categories = summary?.categoryBreakdown.orEmpty()
        val total = summary?.totalExpense ?: 0.0
        tvTotalExpense.text = "${formatCompactRupiah(total)}\nTOTAL"
        if (categories.isEmpty()) {
            pieChart.clear()
            pieChart.invalidate()
            tvTotalExpense.visibility = View.GONE
            emptyChartState.visibility = View.VISIBLE
            tvEmptyChart.visibility = View.VISIBLE
            btnEmptyScan.visibility = View.VISIBLE
            legendContainer.removeAllViews()
            return
        }
        tvTotalExpense.visibility = View.VISIBLE
        emptyChartState.visibility = View.GONE
        tvEmptyChart.visibility = View.GONE
        btnEmptyScan.visibility = View.GONE

        val dataSet = PieDataSet(
            categories.map { PieEntry(it.totalAmount.toFloat(), it.kategori) },
            ""
        ).apply {
            colors = categories.map { categoryColor(it.kategori) }
            setDrawValues(false)
            sliceSpace = 0f
        }
        pieChart.data = PieData(dataSet)
        pieChart.invalidate()

        legendContainer.removeAllViews()
        val totalAmount = categories.sumOf { it.totalAmount }.takeIf { it > 0.0 } ?: 1.0
        categories.chunked(2).forEach { rowItems ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            rowItems.forEach {
                row.addView(
                    legendItem(
                        "${it.kategori} - ${(it.totalAmount / totalAmount * 100).toInt()}%",
                        categoryColor(it.kategori)
                    )
                )
            }
            legendContainer.addView(row)
        }
    }

    private fun renderHistory(history: List<TransactionResponse>?) {
        historyContainer.removeAllViews()
        val rows = history.orEmpty()
        if (rows.isEmpty()) {
            val empty = TextView(this).apply {
                text = "Belum ada transaksi. Dompet sedang akting kalem."
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.nav_inactive))
                textSize = 11f
                setPadding(0, dp(16), 0, dp(8))
            }
            historyContainer.addView(empty)
            return
        }
        rows.forEach { historyContainer.addView(historyItem(it)) }
    }

    private fun legendItem(label: String, color: Int): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        row.addView(View(this).apply {
            setBackgroundColor(color)
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8))
        })
        row.addView(TextView(this).apply {
            text = label
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.receipt_paper))
            textSize = 11f
            setPadding(dp(6), 0, 0, 0)
        })
        return row
    }

    private fun historyItem(transaction: TransactionResponse): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, dp(12))
        }
        val date = parseDate(transaction.tanggal)
        row.addView(TextView(this).apply {
            text = date.first
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.receipt_paper))
            textSize = 14f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.WRAP_CONTENT)
        })
        row.addView(View(this).apply {
            setBackgroundColor(categoryColor(transaction.kategori))
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(12) }
        })
        row.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(this@MainActivity).apply {
                text = transaction.kategori ?: "Lainnya"
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.receipt_paper))
                textSize = 12f
                setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            })
            addView(TextView(this@MainActivity).apply {
                text = transaction.merchant ?: transaction.tipeInput ?: date.second
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.nav_inactive))
                textSize = 10f
            })
        })
        row.addView(TextView(this).apply {
            text = "-${formatRupiah(transaction.jumlah ?: 0.0)}"
            setTextColor(categoryColor(transaction.kategori))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.END
        })
        return row
    }

    private fun updateMonthLabel() {
        tvSelectedMonth.text = monthLabel()
    }

    private fun resetToCurrentMonth() {
        val calendar = Calendar.getInstance()
        selectedMonth = calendar.get(Calendar.MONTH) + 1
        selectedYear = calendar.get(Calendar.YEAR)
        updateMonthLabel()
    }

    private fun monthLabel(): String = "${MONTH_NAMES[selectedMonth - 1]} $selectedYear"

    private fun bindProfile() {
        tvAvatar.text = sessionManager.initials()
        tvProfileName.text = sessionManager.profileName()
        tvProfileEmail.text = sessionManager.profileEmail()
    }

    private fun showSessionExpired() {
        sessionManager.clear()
        lockOverlay.findViewById<TextView?>(R.id.tvLockDescription)?.text = "Session Expired. Silakan Login kembali."
        lockOverlay.visibility = View.VISIBLE
    }

    private fun showLockMessage(message: String) {
        lockOverlay.visibility = View.VISIBLE
        lockOverlay.findViewById<TextView?>(R.id.tvLockDescription)?.text = message
    }

    private fun logout() {
        sessionManager.onUnauthorized = null
        sessionManager.clear()
        resetCameraUI()
        val restart = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(restart)
        finish()
        overridePendingTransition(0, 0)
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()

            try {
                cameraProvider.unbindAll()
                camera = cameraProvider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture
                )
            } catch (exception: Exception) {
                showSessionMessage("Kamera gagal nyala: ${exception.message ?: "unknown error"}")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun toggleFlash() {
        flashEnabled = !flashEnabled
        camera?.cameraControl?.enableTorch(flashEnabled)
        btnFlash.imageTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, if (flashEnabled) R.color.accent_gold else R.color.receipt_paper)
        )
    }

    private fun captureReceipt() {
        val capture = imageCapture ?: run {
            showSessionMessage("Kamera belum siap. Sabar...")
            return
        }
        setCameraLoading(true)
        previewView.display?.rotation?.let { capture.targetRotation = it }
        val rawFile = File(cacheDir, "receipt_raw_${System.currentTimeMillis()}.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(rawFile).build()
        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    lifecycleScope.launch {
                        selectedReceiptFile = withContext(Dispatchers.IO) { compressReceiptImage(rawFile) }
                        rawFile.delete()
                        showReceiptPreview(selectedReceiptFile!!)
                        setCameraLoading(false)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    setCameraLoading(false)
                    showSessionMessage("Foto gagal: ${exception.message ?: "camera error"}")
                }
            }
        )
    }

    private fun processGalleryImage(uri: Uri) {
        setCameraLoading(true)
        lifecycleScope.launch {
            try {
                val tempFile = withContext(Dispatchers.IO) { copyUriToFile(uri) }
                selectedReceiptFile = withContext(Dispatchers.IO) { compressReceiptImage(tempFile) }
                tempFile.delete()
                showReceiptPreview(selectedReceiptFile!!)
            } catch (e: Exception) {
                showSessionMessage("Gagal memproses gambar galeri: ${e.message}")
            }
            setCameraLoading(false)
        }
    }

    private fun copyUriToFile(uri: Uri): File {
        val inputStream = contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Tidak bisa membuka gambar dari Galeri")
        val tempFile = File(cacheDir, "gallery_raw_${System.currentTimeMillis()}.jpg")
        FileOutputStream(tempFile).use { outputStream ->
            inputStream.use { it.copyTo(outputStream) }
        }
        return tempFile
    }

    private fun showReceiptPreview(file: File) {
        ivReceiptPreview.setImageURI(Uri.fromFile(file))
        previewView.visibility = View.GONE
        ivReceiptPreview.visibility = View.VISIBLE
        btnTakePhoto.contentDescription = "Batal foto"
        btnGallery.visibility = View.GONE
        btnFlash.visibility = View.GONE
        btnSendReceipt.visibility = View.VISIBLE
        btnSendReceipt.isEnabled = true
    }

    private fun resetCameraUI() {
        selectedReceiptFile = null
        ivReceiptPreview.setImageDrawable(null)
        ivReceiptPreview.visibility = View.GONE
        previewView.visibility = View.VISIBLE
        btnTakePhoto.contentDescription = "Ambil foto"
        btnGallery.visibility = View.VISIBLE
        btnFlash.visibility = View.VISIBLE
        btnSendReceipt.visibility = View.GONE
        btnSendReceipt.isEnabled = false
    }

    private fun uploadSelectedReceipt() {
        val file = selectedReceiptFile ?: return
        setCameraLoading(true)
        lifecycleScope.launch {
            val outcome = withContext(Dispatchers.IO) { repository.uploadReceipt(file) }
            setCameraLoading(false)
            handleUploadOutcome(outcome)
            if (outcome is UploadOutcome.Uploaded || outcome is UploadOutcome.Queued) {
                file.delete()
                resetCameraUI()
                resetToCurrentMonth()
                showHome()
            }
        }
    }

    private fun uploadManualInput() {
        val text = etNotificationText.text.toString()
        btnSendManualInput.isEnabled = false
        btnSendManualInput.text = "Memproses..."
        lifecycleScope.launch {
            val outcome = withContext(Dispatchers.IO) { repository.uploadNotification(text) }
            btnSendManualInput.isEnabled = true
            btnSendManualInput.text = "Input"
            handleUploadOutcome(outcome)
            if (outcome is UploadOutcome.Uploaded) {
                etNotificationText.text?.clear()
                manualOverlay.visibility = View.GONE
                resetToCurrentMonth()
                loadDashboard()
            }
        }
    }

    private fun handleUploadOutcome(outcome: UploadOutcome) {
        when (outcome) {
            is UploadOutcome.Uploaded -> showSessionMessage("Tercatat: ${formatRupiah(outcome.transaction.jumlah ?: 0.0)}")
            is UploadOutcome.Queued -> showSessionMessage("Masuk antrean offline. ${outcome.reason}")
            is UploadOutcome.Failed -> showSessionMessage(outcome.message)
        }
    }

    private fun setCameraLoading(loading: Boolean) {
        btnTakePhoto.isEnabled = !loading
        btnGallery.isEnabled = !loading
        btnFlash.isEnabled = !loading
        btnSendReceipt.isEnabled = !loading && selectedReceiptFile != null
    }

    private fun showSessionMessage(message: String) {
        tvTokenBadge.text = message
    }

    private fun compressReceiptImage(source: File): File {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)

        val longestSide = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sampleSize = 1
        while (longestSide / sampleSize > 1600) sampleSize *= 2

        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = BitmapFactory.decodeFile(source.absolutePath, options)
            ?: throw IllegalStateException("Foto tidak bisa dibaca.")
        val uprightBitmap = rotateBitmapFromExif(source, bitmap)

        val output = File(cacheDir, "receipt_${System.currentTimeMillis()}.jpg")
        FileOutputStream(output).use { stream ->
            uprightBitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
        }
        if (uprightBitmap !== bitmap) bitmap.recycle()
        uprightBitmap.recycle()
        return output
    }

    private fun rotateBitmapFromExif(source: File, bitmap: Bitmap): Bitmap {
        val orientation = ExifInterface(source.absolutePath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        return Bitmap.createBitmap(
            bitmap,
            0,
            0,
            bitmap.width,
            bitmap.height,
            Matrix().apply { postRotate(degrees) },
            true
        )
    }

    private fun categoryColor(category: String?): Int {
        val normalized = category.orEmpty().lowercase(Locale.US)
        val colorRes = when {
            "makan" in normalized || "food" in normalized -> R.color.category_food
            "transport" in normalized || "gojek" in normalized || "grab" in normalized -> R.color.category_transport
            "belanja" in normalized || "shop" in normalized -> R.color.category_shopping
            else -> R.color.category_other
        }
        return ContextCompat.getColor(this, colorRes)
    }

    private fun parseDate(value: String?): Pair<String, String> {
        return try {
            val parsed = LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
            parsed.dayOfMonth.toString().padStart(2, '0') to MONTH_SHORT[parsed.monthValue - 1]
        } catch (_: Exception) {
            "--" to "---"
        }
    }

    private fun formatRupiah(amount: Double): String = currencyFormatter.format(amount)

    private fun formatCompactRupiah(amount: Double): String {
        return if (amount >= 1_000_000) {
            "Rp ${String.format(Locale("id", "ID"), "%.1f", amount / 1_000_000)}jt"
        } else {
            formatRupiah(amount)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private enum class Screen {
        LOGIN,
        REGISTER,
        HOME,
        CAMERA,
        PROFILE
    }

    private companion object {
        val currencyFormatter: NumberFormat = NumberFormat.getCurrencyInstance(Locale("id", "ID")).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 0
        }
        val MONTH_NAMES = arrayOf(
            "Januari", "Februari", "Maret", "April", "Mei", "Juni",
            "Juli", "Agustus", "September", "Oktober", "November", "Desember"
        )
        val MONTH_SHORT = arrayOf(
            "JAN", "FEB", "MAR", "APR", "MEI", "JUN",
            "JUL", "AGS", "SEP", "OKT", "NOV", "DES"
        )
    }
}
