package com.example.broke_ai_app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.NotificationManagerCompat
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.utils.ColorTemplate
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.broke_ai_app.data.ExpenseRepository
import com.example.broke_ai_app.data.UploadOutcome
import com.example.broke_ai_app.network.ApiClient
import com.example.broke_ai_app.network.TransactionResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.max

class MainActivity : AppCompatActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var takePhotoButton: Button
    private lateinit var btnGallery: Button
    private lateinit var sendReceiptButton: Button
    private lateinit var sendNotificationButton: Button
    private lateinit var notificationSettingsButton: Button
    private lateinit var saveBaseUrlButton: Button
    private lateinit var baseUrlInput: EditText
    private lateinit var notificationInput: EditText
    private lateinit var resultText: TextView
    private lateinit var queueCountText: TextView
    private lateinit var notificationStatusText: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var ivReceiptPreview: ImageView

    // Variabel baru untuk Chart dan Navigasi Waktu
    private lateinit var pieChart: PieChart
    private lateinit var tvTotalExpense: TextView
    private lateinit var tvSelectedMonth: TextView
    private lateinit var btnPrevMonth: Button
    private lateinit var btnNextMonth: Button

    // Menahan state bulan dan tahun yang sedang aktif di layar
    private var selectedMonth: Int = 1
    private var selectedYear: Int = 2026

    private lateinit var repository: ExpenseRepository
    private var imageCapture: ImageCapture? = null
    private var selectedReceiptFile: File? = null

    // Launcher untuk meminta izin Kamera
    private val requestCameraPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startCamera()
        } else {
            showStatus("Kamera ditolak. Tanpa foto, Broke.AI cuma bisa nebak-nebak.")
        }
    }

    // Launcher untuk membuka Galeri dan mengambil URI gambar
    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            processGalleryImage(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Inisialisasi awal ke waktu sistem HP saat ini
        val calendar = java.util.Calendar.getInstance()
        selectedMonth = calendar.get(java.util.Calendar.MONTH) + 1
        selectedYear = calendar.get(java.util.Calendar.YEAR)

        repository = ExpenseRepository(applicationContext)
        bindViews()
        setupEdgeToEdge()
        setupClicks()

        baseUrlInput.setText(ApiClient.getBaseUrl(this))
        ensureCamera()
        refreshQueueCount()
    }

    override fun onResume() {
        super.onResume()
        updateNotificationStatus()
        refreshQueueCount()
        loadChartData() // Load data terbaru setiap buka aplikasi
    }

    private fun bindViews() {
        previewView = findViewById(R.id.previewView)
        takePhotoButton = findViewById(R.id.btnTakePhoto)
        btnGallery = findViewById(R.id.btnGallery) // Bind tombol galeri baru
        sendReceiptButton = findViewById(R.id.btnSendReceipt)
        sendNotificationButton = findViewById(R.id.btnSendNotification)
        notificationSettingsButton = findViewById(R.id.btnOpenNotificationSettings)
        saveBaseUrlButton = findViewById(R.id.btnSaveBaseUrl)
        baseUrlInput = findViewById(R.id.etBaseUrl)
        notificationInput = findViewById(R.id.etNotificationText)
        resultText = findViewById(R.id.tvResult)
        queueCountText = findViewById(R.id.tvQueueCount)
        notificationStatusText = findViewById(R.id.tvNotificationStatus)
        progressBar = findViewById(R.id.progressBar)
        ivReceiptPreview = findViewById(R.id.ivReceiptPreview)

        // Bind UI Chart & Navigasi
        pieChart = findViewById(R.id.pieChart)
        tvTotalExpense = findViewById(R.id.tvTotalExpense)
        tvSelectedMonth = findViewById(R.id.tvSelectedMonth)
        btnPrevMonth = findViewById(R.id.btnPrevMonth)
        btnNextMonth = findViewById(R.id.btnNextMonth)

        setupPieChart() // Konfigurasi visual awal
        updateMonthLabel() // Render tulisan nama bulan awal
    }

    // --- SETUP VISUAL GRAFIK ---
    private fun setupPieChart() {
        pieChart.description.isEnabled = false
        pieChart.isDrawHoleEnabled = true
        pieChart.setHoleColor(android.graphics.Color.WHITE)
        pieChart.setEntryLabelColor(android.graphics.Color.BLACK)
        pieChart.legend.isEnabled = true
    }

    private fun updateMonthLabel() {
        // Tips Pro: Taruh array ini di luar fungsi kalau mau lebih optimal,
        // tapi untuk sekarang ini sudah oke!
        val monthNames = arrayOf(
            "Januari", "Februari", "Maret", "April", "Mei", "Juni",
            "Juli", "Agustus", "September", "Oktober", "November", "Desember"
        )
        tvSelectedMonth.text = "${monthNames[selectedMonth - 1]} $selectedYear"
    }

    // 💡 FUNGSI BARU: Memaksa kembali ke bulan ini
    private fun resetToCurrentMonth() {
        val calendar = java.util.Calendar.getInstance()
        selectedMonth = calendar.get(java.util.Calendar.MONTH) + 1
        selectedYear = calendar.get(java.util.Calendar.YEAR)
        updateMonthLabel()
    }

    // --- TARIK DATA DARI BACKEND LALU GAMBAR ---
    private fun loadChartData() {
        setLoading(true)
        lifecycleScope.launch {
            // Gunakan state dynamic selectedMonth dan selectedYear!
            val summary = withContext(Dispatchers.IO) {
                repository.fetchSummary(selectedMonth, selectedYear)
            }

            if (summary != null) {
                if (summary.categoryBreakdown.isEmpty()) {
                    pieChart.clear()
                    tvTotalExpense.text = "Total: Rp 0 (Bulan ini masih aman!)"
                } else {
                    tvTotalExpense.text = "Total Pengeluaran:\n${currencyFormatter.format(summary.totalExpense)}"

                    // Konversi data Backend (DTO) menjadi data PieChart
                    val entries = summary.categoryBreakdown.map {
                        PieEntry(it.totalAmount.toFloat(), it.kategori)
                    }

                    val dataSet = PieDataSet(entries, "")
                    dataSet.colors = ColorTemplate.MATERIAL_COLORS.toList() // Warna-warni
                    dataSet.valueTextSize = 14f
                    dataSet.valueTextColor = android.graphics.Color.BLACK

                    pieChart.data = PieData(dataSet)
                    pieChart.invalidate() // Wajib agar grafik me-refresh/menggambar ulang
                }
            } else {
                pieChart.clear()
                tvTotalExpense.text = "Gagal terhubung ke Backend."
            }
            setLoading(false)
        }
    }

    private fun setupEdgeToEdge() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }

    private fun setupClicks() {
        // Logika Tombol Kamera (Jepret vs Batal)
        takePhotoButton.setOnClickListener {
            if (selectedReceiptFile == null) {
                captureReceipt()
            } else {
                resetCameraUI()
                showStatus("Foto dibatalkan. Kamera siap ambil struk yang lebih niat.")
            }
        }

        // Logika Tombol Mundur Bulan
        btnPrevMonth.setOnClickListener {
            selectedMonth--
            if (selectedMonth < 1) {
                selectedMonth = 12
                selectedYear--
            }
            updateMonthLabel()
            loadChartData()
        }

        // Logika Tombol Maju Bulan
        btnNextMonth.setOnClickListener {
            selectedMonth++
            if (selectedMonth > 12) {
                selectedMonth = 1
                selectedYear++
            }
            updateMonthLabel()
            loadChartData()
        }

        // Logika Tombol Galeri
        btnGallery.setOnClickListener {
            // "image/*" artinya kita hanya ingin memilih file berupa gambar dari galeri
            pickImageLauncher.launch("image/*")
        }

        sendReceiptButton.setOnClickListener { uploadSelectedReceipt() }
        sendNotificationButton.setOnClickListener { uploadManualNotification() }
        notificationSettingsButton.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        saveBaseUrlButton.setOnClickListener {
            ApiClient.saveBaseUrl(this, baseUrlInput.text.toString())
            ExpenseRepository.scheduleQueueWorker(this)
            showStatus("Backend disimpan. Kalau URL salah, duitnya muter di antrean dulu.")
        }
    }

    private fun ensureCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            requestCameraPermission.launch(Manifest.permission.CAMERA)
        }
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
                cameraProvider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture
                )
            } catch (exception: Exception) {
                showStatus("Kamera gagal nyala: ${exception.message ?: "unknown error"}")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun captureReceipt() {
        val capture = imageCapture ?: run {
            showStatus("Kamera belum siap. Sabar...")
            return
        }

        setLoading(true)
        previewView.display?.rotation?.let { rotation ->
            capture.targetRotation = rotation
        }
        val rawFile = File(cacheDir, "receipt_raw_${System.currentTimeMillis()}.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(rawFile).build()

        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    lifecycleScope.launch {
                        selectedReceiptFile = withContext(Dispatchers.IO) { compressReceiptImage(rawFile) }
                        rawFile.delete() // Hapus file mentah yang besar

                        showReceiptPreview(selectedReceiptFile!!)
                        setLoading(false)
                        showStatus("Struk dari kamera siap dikirim. Ukuran: ${selectedReceiptFile?.length()?.div(1024)} KB")
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    setLoading(false)
                    showStatus("Foto gagal: ${exception.message ?: "camera error"}")
                }
            }
        )
    }

    /**
     * Mengubah URI dari Galeri menjadi File nyata agar bisa dikompres dan dikirim.
     */
    private fun processGalleryImage(uri: Uri) {
        setLoading(true)
        lifecycleScope.launch {
            try {
                val tempFile = withContext(Dispatchers.IO) { copyUriToFile(uri) }
                // Gunakan logika kompresi yang sama persis dengan kamera
                selectedReceiptFile = withContext(Dispatchers.IO) { compressReceiptImage(tempFile) }
                tempFile.delete() // Bersihkan temp file

                showReceiptPreview(selectedReceiptFile!!)
                setLoading(false)
                showStatus("Struk dari galeri siap dikirim. Ukuran: ${selectedReceiptFile?.length()?.div(1024)} KB")
            } catch (e: Exception) {
                setLoading(false)
                showStatus("Gagal memproses gambar galeri: ${e.message}")
            }
        }
    }

    /**
     * Membaca stream dari URI Galeri dan menyalinnya ke file sementara di cache.
     */
    private fun copyUriToFile(uri: Uri): File {
        val inputStream = contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Tidak bisa membuka gambar dari Galeri")
        val tempFile = File(cacheDir, "gallery_raw_${System.currentTimeMillis()}.jpg")

        FileOutputStream(tempFile).use { outputStream ->
            inputStream.use { it.copyTo(outputStream) }
        }
        return tempFile
    }

    private fun uploadSelectedReceipt() {
        val file = selectedReceiptFile ?: run {
            showStatus("Belum ada struk. Foto atau pilih dari galeri dulu!")
            return
        }

        setLoading(true)
        lifecycleScope.launch {
            val outcome = withContext(Dispatchers.IO) { repository.uploadReceipt(file) }
            setLoading(false)
            handleUploadOutcome(outcome)

            if (outcome is UploadOutcome.Uploaded) {
                file.delete()
                resetCameraUI()

                // 💡 REVISI: Kembali ke masa kini sebelum refresh chart!
                resetToCurrentMonth()
                loadChartData()
            } else if (outcome is UploadOutcome.Queued) {
                resetCameraUI()
            }
            refreshQueueCount()
        }
    }

    // UX: Tampilkan foto yang sudah di-freeze
    private fun showReceiptPreview(file: File) {
        ivReceiptPreview.setImageURI(Uri.fromFile(file))
        previewView.visibility = View.GONE
        ivReceiptPreview.visibility = View.VISIBLE

        takePhotoButton.text = "❌ Batal"
        btnGallery.visibility = View.GONE // Sembunyikan tombol galeri saat preview
        sendReceiptButton.isEnabled = true
    }

    // UX: Kembalikan layar ke mode kamera hidup
    private fun resetCameraUI() {
        selectedReceiptFile = null
        ivReceiptPreview.setImageDrawable(null)
        ivReceiptPreview.visibility = View.GONE
        previewView.visibility = View.VISIBLE

        takePhotoButton.text = "📸 Kamera"
        btnGallery.visibility = View.VISIBLE // Tampilkan tombol galeri lagi
        sendReceiptButton.isEnabled = false
    }

    private fun uploadManualNotification() {
        val text = notificationInput.text.toString()
        setLoading(true)
        lifecycleScope.launch {
            val outcome = withContext(Dispatchers.IO) { repository.uploadNotification(text) }
            setLoading(false)
            handleUploadOutcome(outcome)
            if (outcome is UploadOutcome.Uploaded) {
                notificationInput.text?.clear()

                // 💡 REVISI: Kembali ke masa kini sebelum refresh chart!
                resetToCurrentMonth()
                loadChartData()
            }
            refreshQueueCount()
        }
    }

    private fun handleUploadOutcome(outcome: UploadOutcome) {
        when (outcome) {
            is UploadOutcome.Uploaded -> showTransaction(outcome.transaction)
            is UploadOutcome.Queued -> showStatus("Masuk antrean offline. ${outcome.reason}")
            is UploadOutcome.Failed -> showStatus(outcome.message)
        }
    }

    private fun showTransaction(transaction: TransactionResponse) {
        val amount = transaction.jumlah?.let { currencyFormatter.format(it) } ?: "Nominal misterius"
        val merchant = transaction.merchant ?: "Merchant ga jelas"
        val category = transaction.kategori ?: "Tanpa kategori"
        val status = transaction.statusValidasi ?: "PENDING"
        val inputType = transaction.tipeInput ?: "UNKNOWN"
        resultText.text = "Tercatat: $amount\n$merchant - $category\n$inputType / $status"
    }

    private fun showStatus(message: String) {
        resultText.text = message
    }

    private fun refreshQueueCount() {
        lifecycleScope.launch {
            val count = withContext(Dispatchers.IO) { repository.queuedCount() }
            queueCountText.text = "Antrean offline: $count"
        }
    }

    private fun updateNotificationStatus() {
        val enabled = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        notificationStatusText.text = if (enabled) {
            "Notification listener aktif ✅"
        } else {
            "Notification listener belum aktif ❌"
        }
    }

    private fun setLoading(loading: Boolean) {
        progressBar.visibility = if (loading) View.VISIBLE else View.GONE
        takePhotoButton.isEnabled = !loading
        btnGallery.isEnabled = !loading
        sendNotificationButton.isEnabled = !loading
        saveBaseUrlButton.isEnabled = !loading
        sendReceiptButton.isEnabled = !loading && selectedReceiptFile != null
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
        if (uprightBitmap !== bitmap) {
            bitmap.recycle()
        }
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

        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private companion object {
        val currencyFormatter: NumberFormat = NumberFormat.getCurrencyInstance(Locale("id", "ID"))
    }
}