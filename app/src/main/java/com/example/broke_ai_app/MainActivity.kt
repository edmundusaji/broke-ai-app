package com.example.broke_ai_app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.EditText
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

    private lateinit var repository: ExpenseRepository
    private var imageCapture: ImageCapture? = null
    private var selectedReceiptFile: File? = null

    private val requestCameraPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startCamera()
        } else {
            showStatus("Kamera ditolak. Tanpa foto, Broke.AI cuma bisa nebak-nebak.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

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
    }

    private fun bindViews() {
        previewView = findViewById(R.id.previewView)
        takePhotoButton = findViewById(R.id.btnTakePhoto)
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
    }

    private fun setupEdgeToEdge() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }

    private fun setupClicks() {
        takePhotoButton.setOnClickListener { captureReceipt() }
        sendReceiptButton.setOnClickListener { uploadSelectedReceipt() }
        sendNotificationButton.setOnClickListener { uploadManualNotification() }
        notificationSettingsButton.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        saveBaseUrlButton.setOnClickListener {
            ApiClient.saveBaseUrl(this, baseUrlInput.text.toString())
            ExpenseRepository.scheduleQueueWorker(this)
            showStatus("Backend disimpan. Kalau alamatnya typo, ya nanti duitnya muter di antrean dulu.")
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
            showStatus("Kamera belum siap. Sabar, bukan cuma saldo yang loading.")
            return
        }

        setLoading(true)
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
                        sendReceiptButton.isEnabled = true
                        setLoading(false)
                        showStatus("Struk siap dikirim. Ukuran: ${selectedReceiptFile?.length()?.div(1024)} KB")
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    setLoading(false)
                    showStatus("Foto gagal: ${exception.message ?: "camera error"}")
                }
            }
        )
    }

    private fun uploadSelectedReceipt() {
        val file = selectedReceiptFile ?: run {
            showStatus("Belum ada struk. Duitnya ada, buktinya belum.")
            return
        }

        setLoading(true)
        lifecycleScope.launch {
            val outcome = withContext(Dispatchers.IO) { repository.uploadReceipt(file) }
            setLoading(false)
            handleUploadOutcome(outcome)
            if (outcome is UploadOutcome.Uploaded) {
                selectedReceiptFile = null
                sendReceiptButton.isEnabled = false
                file.delete()
            }
            refreshQueueCount()
        }
    }

    private fun uploadManualNotification() {
        val text = notificationInput.text.toString()
        setLoading(true)
        lifecycleScope.launch {
            val outcome = withContext(Dispatchers.IO) { repository.uploadNotification(text) }
            setLoading(false)
            handleUploadOutcome(outcome)
            if (outcome is UploadOutcome.Uploaded) notificationInput.text?.clear()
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
            "Notification listener aktif"
        } else {
            "Notification listener belum aktif"
        }
    }

    private fun setLoading(loading: Boolean) {
        progressBar.visibility = if (loading) View.VISIBLE else View.GONE
        takePhotoButton.isEnabled = !loading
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

        val output = File(cacheDir, "receipt_${System.currentTimeMillis()}.jpg")
        FileOutputStream(output).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
        }
        bitmap.recycle()
        return output
    }

    private companion object {
        val currencyFormatter: NumberFormat = NumberFormat.getCurrencyInstance(Locale("id", "ID"))
    }
}
