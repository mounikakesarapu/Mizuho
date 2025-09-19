package com.example.mizuho

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.Image
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.databinding.DataBindingUtil
import com.example.mizuho.ApiClient.apiService
import com.example.mizuho.databinding.ActivityBinIdentificationBinding
import com.google.mlkit.vision.barcode.BarcodeScanning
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
import android.util.Base64
import java.io.FileInputStream


class BinIdentification : AppCompatActivity() {
    @SuppressLint("SetTextI18n")
    private lateinit var cameraExecutor: ExecutorService
    private val cameraPermissionCode = 1001
    private lateinit var binding: ActivityBinIdentificationBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = DataBindingUtil.setContentView(this,R.layout.activity_bin_identification)
        val toolbar = findViewById<Toolbar>(R.id.custom_toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayShowTitleEnabled(false)
        binding.customToolbar.toolbarTitle.text="Bin Identification"
        binding.rescanBtn.isEnabled=false
        binding.continueBtn.isEnabled=false
        cameraExecutor = Executors.newSingleThreadExecutor()

        binding.rescanBtn.setOnClickListener {
            binding.binId.text.clear()
            binding.scannedImageView.visibility = View.GONE
            binding.previewView.visibility = View.VISIBLE
            startCamera()
        }

        binding.continueBtn.setOnClickListener {
            val binIdText = binding.binId.text.toString().trim()
            if (binIdText.isNotEmpty()) {
                val intent = Intent(this, ProductsCapturing::class.java)
                intent.putExtra("BIN_ID", binIdText)
                startActivity(intent)
            } else {
                Toast.makeText(this, "Bin ID is empty!", Toast.LENGTH_SHORT).show()
            }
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

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(binding.previewView.surfaceProvider)
            }

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            val imageAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            val scanner = BarcodeScanning.getClient()

            imageAnalysis.setAnalyzer(cameraExecutor, { imageProxy ->
                val mediaImage = imageProxy.image
                if (mediaImage != null) {
                    val image = InputImage.fromMediaImage(
                        mediaImage,
                        imageProxy.imageInfo.rotationDegrees
                    )

                    scanner.process(image)
                        .addOnSuccessListener { barcodes ->
                            if(binding.binId.text.isNotEmpty()) {
                                return@addOnSuccessListener
                            }
                            for (barcode in barcodes) {
                                val value = barcode.rawValue
                                if (value != null) {
                                    runOnUiThread {
                                        binding.binId.setText(value)
                                        binding.rescanBtn.isEnabled=true
                                        binding.continueBtn.isEnabled=true
                                        binding.previewView.visibility = View.GONE
                                        val rawBitmap = toBitmap(mediaImage)
                                        val rotatedBitmap = rotateBitmap(rawBitmap, imageProxy.imageInfo.rotationDegrees)
                                        val uri = saveImage(rotatedBitmap)
                                        sendBinIdApiRequest(rotatedBitmap,value)
                                        if (uri != null) {
                                            binding.scannedImageView.setImageURI(uri)
                                            binding.scannedImageView.visibility = View.VISIBLE
                                        }
                                    }
                                    break
                                }
                            }
                        }
                        .addOnFailureListener {
                            // Handle error
                        }
                        .addOnCompleteListener {
                            imageProxy.close()
                        }
                } else {
                    imageProxy.close()
                }
            })

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageAnalysis)
            } catch (e: Exception) {
                e.printStackTrace()
            }

        }, ContextCompat.getMainExecutor(this))
    }
    private fun toBitmap(image: Image): Bitmap {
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
        return BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
    }
    private fun saveImage(bitmap: Bitmap): Uri? {
        return try {
            val file = File(filesDir, "scanned_${System.currentTimeMillis()}.jpg")
            val out = FileOutputStream(file)
            bitmap.compress(Bitmap.CompressFormat.JPEG, 100, out)
            out.flush()
            out.close()
            FileProvider.getUriForFile(this, "$packageName.provider", file)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    private fun rotateBitmap(bitmap: Bitmap, rotationDegrees: Int): Bitmap {
        if (rotationDegrees == 0) return bitmap // No rotation needed
        val matrix = android.graphics.Matrix()
        matrix.postRotate(rotationDegrees.toFloat())
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    fun sendBinIdApiRequest(bitmap: Bitmap, value: String) {
        val base64Image = encodeImageToBase64(bitmap)

        val request = BinIdRequest(
            binId = value,
            image = base64Image
        )
        val token = getAccessToken()
        if (token == null) {
            Log.e("AUTH_ERROR", "Access token not found")
            return
        }
        val authHeader = "Bearer $token"
        Log.d("Authorization", authHeader)

        val call = apiService.extractBinId(authHeader,request)
        call.enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                if (response.isSuccessful) {
                    val responseString = response.body()?.string()
                    Log.d("API_SUCCESS", responseString ?: "No response body")
                } else {
                    Log.e("API_ERROR", "Error Code: ${response.code()}, ${response.errorBody()?.string()}")
                }
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                Log.e("API_FAILURE", "Failed to call API: ${t.message}")
            }
        })
    }
    fun imageBase64(filepath: String): String {
        FileInputStream(filepath).use {
            val bytes = it.readBytes()
            return Base64.encodeToString(bytes, Base64.DEFAULT)
        }
    }
    fun encodeImageToBase64(bitmap: Bitmap): String {
        val outputStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 100, outputStream)
        val imageBytes = outputStream.toByteArray()
        val base64String = Base64.encodeToString(imageBytes, Base64.DEFAULT)
        Log.e("Base64", "Image Base64: $base64String")
        return base64String
    }

    private fun getAccessToken(): String? {
        val sharedPref = getSharedPreferences("my_app_prefs", MODE_PRIVATE)
        return sharedPref.getString("ACCESS_TOKEN", null)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == cameraPermissionCode &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        } else {
            Toast.makeText(this, "Camera permission denied", Toast.LENGTH_SHORT).show()
        }
    }
    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}