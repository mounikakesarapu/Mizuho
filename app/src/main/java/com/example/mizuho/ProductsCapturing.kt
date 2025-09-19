package com.example.mizuho

import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.Image
import android.provider.MediaStore
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.databinding.DataBindingUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.mizuho.databinding.ActivityProductsCapturingBinding
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class ProductsCapturing : AppCompatActivity() {
    private lateinit var binding: ActivityProductsCapturingBinding
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var capturedAdapter: CapturedItemsAdapter
    private val cameraPermissionCode = 1001
    private val capturedItems = mutableListOf<CapturedItem>()
    private lateinit var cameraProvider: ProcessCameraProvider
    private lateinit var preview: Preview
    private lateinit var cameraSelector: CameraSelector
    private lateinit var imageAnalysis: ImageAnalysis
    private var isCaptureRequested = false
    private var totalCaptured = 0
    private var failedCount = 0
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = DataBindingUtil.setContentView(this,R.layout.activity_products_capturing)
        val toolbar = findViewById<Toolbar>(R.id.custom_toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayShowTitleEnabled(false)
        binding.customToolbar.toolbarTitle.text = "Products Capturing"
        val binId = intent.getStringExtra("BIN_ID")
        if (binId != null) {
            binding.binNumber.text = "Bin No:$binId"
        } else {
            binding.binNumber.text = "Bin No not found"
        }

        cameraExecutor = Executors.newSingleThreadExecutor()

        setupRecyclerView()
        binding.btnCapture.setOnClickListener {
            isCaptureRequested = true
        }
        binding.btnComplete.setOnClickListener {
            val intent = Intent(this, BinIdentification::class.java)
            startActivity(intent)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.CAMERA),
                cameraPermissionCode
            )
        }
    }

    private fun setupRecyclerView() {
        binding.rvCapturedItems.layoutManager = GridLayoutManager(this, 4, RecyclerView.HORIZONTAL, false)
        capturedAdapter = CapturedItemsAdapter(capturedItems)
        binding.rvCapturedItems.adapter = capturedAdapter
        capturedAdapter.notifyDataSetChanged()
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            cameraProvider = providerFuture.get()
            preview = Preview.Builder()
                .build()
                .also {
                    it.setSurfaceProvider(binding.previewView.surfaceProvider)
                }
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            imageAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also {
                    it.setAnalyzer(cameraExecutor, FrameAnalyzer { bitmap, barcodeString ->
                        runOnUiThread {
                            // Reset the flag
                            isCaptureRequested = false
                            // Add to RecyclerView
                            val uri = saveBitmapAndGetUri(bitmap)
                            val success = !barcodeString.isNullOrEmpty()
                            Toast.makeText(this, "barcode vale $barcodeString", Toast.LENGTH_SHORT).show()
                            totalCaptured += 1
                            if (!success) {
                                failedCount += 1
                            }
                            capturedItems.add(CapturedItem(uri, success))
                            capturedAdapter.notifyItemInserted(capturedItems.size - 1)
                            updateFailureSummary()

                        }
                    })
                }

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this,
                    cameraSelector,
                    preview,
                    imageAnalysis
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private inner class FrameAnalyzer(
        private val onFrameCaptured: (Bitmap, String?) -> Unit
    ) : ImageAnalysis.Analyzer {
        private val scanner = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                //.setBarcodeFormats(...) optionally specify formats
                .build()
        )

        override fun analyze(imageProxy: ImageProxy) {
            if (!isCaptureRequested) {
                imageProxy.close()
                return
            }
            val mediaImage = imageProxy.image
            if (mediaImage != null) {
                val rotation = imageProxy.imageInfo.rotationDegrees
                val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
                scanner.process(inputImage)
                    .addOnSuccessListener { barcodes ->
                        Log.d("MLKitDebug", "Barcodes detected count = ${barcodes.size}")
                        if (barcodes.isNotEmpty()) {
                            val raw = barcodes[0].rawValue
                            val displayVal = barcodes[0].displayValue
                            Log.d("MLKitDebug", "rawValue = $raw, displayValue = $displayVal")
                            // if raw is null, maybe displayVal helps
                        } else {
                            Log.d("MLKitDebug", "No barcodes found in this frame.")
                        }
                        val bmp = imageProxyToBitmap(mediaImage, rotation)
                        val barcodeValue = if (barcodes.isNotEmpty()) barcodes[0].rawValue else "NA"
                        onFrameCaptured(bmp, barcodeValue)
                        val binId = intent.getStringExtra("BIN_ID")
                        if (!barcodeValue.isNullOrEmpty()) {
                            sendExtractItemIdRequest(barcodeValue, bmp, binId.toString())
                        }


                    }
                    .addOnFailureListener {
                        Log.e("MLKitDebug", "Barcode detection failed", it)
                    }
                    .addOnCompleteListener {
                        imageProxy.close()
                    }
            } else {
                imageProxy.close()
            }
        }
    }
    private fun sendExtractItemIdRequest(barcode: String, bitmap: Bitmap, binId: String) {
        val base64Image = "b'" + encodeImageToBase64(bitmap) + "'"

        val request = BinItemRequest(
            barcode = barcode,
            binId = binId,
            image = base64Image
        )
        val token = getAccessToken()
        if (token == null) {
            Log.e("AUTH_ERROR", "Access token not found")
            return
        }
        Log.e("token","token$token")
        val authHeader = "Bearer $token"

        ApiClient.apiService.extractItemid(authHeader,request).enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                if (response.isSuccessful) {
                    val body = response.body()?.string()
                    Log.d("API_SUCCESS", "Item Extracted: $body")
                } else {
                    Log.e("API_ERROR", "Error Code: ${response.code()}, ${response.errorBody()?.string()}")
                }
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                Log.e("API_FAILURE", "Failed to call API: ${t.message}")
            }
        })
    }
    private fun getAccessToken(): String? {
        val sharedPref = getSharedPreferences("my_app_prefs", MODE_PRIVATE)
        return sharedPref.getString("ACCESS_TOKEN", null)
    }
    private fun encodeImageToBase64(bitmap: Bitmap): String {
        val outputStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 100, outputStream)
        val imageBytes = outputStream.toByteArray()
        return android.util.Base64.encodeToString(imageBytes, android.util.Base64.NO_WRAP)
    }

    private fun imageProxyToBitmap(image: Image, rotationDegrees: Int): Bitmap {
        val yBuffer = image.planes[0].buffer
        val uBuffer = image.planes[1].buffer
        val vBuffer = image.planes[2].buffer

        val ySize = yBuffer.remaining()
        val uSize = uBuffer.remaining()
        val vSize = vBuffer.remaining()

        val nv21 = ByteArray(ySize + uSize + vSize)

        yBuffer.get(nv21, 0, ySize)
        vBuffer.get(nv21, ySize, vSize)
        uBuffer.get(nv21, ySize + vSize, uSize)

        val yuvImage = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
        val out = ByteArrayOutputStream()
        yuvImage.compressToJpeg(Rect(0, 0, image.width, image.height), 100, out)
        val imageBytes = out.toByteArray()
        var bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
        if (rotationDegrees != 0) {
            val matrix = Matrix()
            matrix.postRotate(rotationDegrees.toFloat())
            bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }
        return bitmap
    }
    private fun saveBitmapAndGetUri(bitmap: Bitmap): Uri {
        val file = File(filesDir, "frame_${System.currentTimeMillis()}.jpg")
        val out = FileOutputStream(file)
        bitmap.compress(Bitmap.CompressFormat.JPEG, 100, out)
        out.flush()
        out.close()
        return FileProvider.getUriForFile(this, "$packageName.provider", file)
    }




    private fun updateFailureSummary() {
        if (failedCount > 0) {
            binding.failureSummary.visibility = View.VISIBLE
            binding.failureSummary.text = "❌ $failedCount out of $totalCaptured failed"
        } else {
            binding.failureSummary.visibility = View.GONE
        }
    }


    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }


}
