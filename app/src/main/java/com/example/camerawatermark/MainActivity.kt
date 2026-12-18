package com.example.camerawatermark

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.camerawatermark.databinding.ActivityMainBinding
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var cameraController: Camera2Controller
    private lateinit var locationHelper: LocationHelper

    private var currentLocationLabel = ""
    private var currentPlusCode = ""
    private var config = WatermarkConfig()

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.CAMERA] == true) {
            startCamera()
            fetchLocation()
        } else {
            Toast.makeText(this, "ต้องอนุญาตสิทธิ์กล้อง", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        cameraController = Camera2Controller(this, binding.textureView) { err -> runOnUiThread { Toast.makeText(this, err, Toast.LENGTH_LONG).show() } }
        locationHelper = LocationHelper(this)
        permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.WRITE_EXTERNAL_STORAGE))
        setupUi()
    }

    private fun startCamera() {
        cameraController.start()
        binding.tvSensorInfo.text = cameraController.getSensorDescription()
        refreshPreview()
    }

    private fun fetchLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        lifecycleScope.launch {
            val loc = locationHelper.getCurrentLocation()
            currentLocationLabel = locationHelper.getShortLocationLabel(loc)
            currentPlusCode = locationHelper.plusCode(loc)
            refreshPreview()
        }
    }

    private fun setupUi() {
        binding.shutterButton.setOnClickListener { onShutter() }
        binding.btnSwitchCamera.setOnClickListener { cameraController.switchCamera(); binding.tvSensorInfo.text = cameraController.getSensorDescription() }
        binding.chipGroupPosition.setOnCheckedStateChangeListener { _, ids ->
            if (ids.isEmpty()) return@setOnCheckedStateChangeListener
            config = config.copy(position = when (ids.first()) {
                R.id.chipTopLeft -> WatermarkPosition.TOP_LEFT
                R.id.chipTopCenter -> WatermarkPosition.TOP_CENTER
                R.id.chipTopRight -> WatermarkPosition.TOP_RIGHT
                R.id.chipBottomLeft -> WatermarkPosition.BOTTOM_LEFT
                R.id.chipBottomCenter -> WatermarkPosition.BOTTOM_CENTER
                else -> WatermarkPosition.BOTTOM_RIGHT
            })
            refreshPreview()
        }
        binding.chipGroupColor.setOnCheckedStateChangeListener { _, ids ->
            if (ids.isEmpty()) return@setOnCheckedStateChangeListener
            config = config.copy(textColor = when (ids.first()) {
                R.id.chipWhite -> Color.WHITE
                R.id.chipYellow -> Color.parseColor("#FFD54F")
                R.id.chipOrange -> Color.parseColor("#FF7043")
                R.id.chipCyan -> Color.parseColor("#4DD0E1")
                R.id.chipRed -> Color.parseColor("#EF5350")
                else -> Color.WHITE
            })
            refreshPreview()
        }
        binding.switchWatermark.setOnCheckedChangeListener { _, c -> config = config.copy(enabled = c); refreshPreview() }
        binding.switchDateTime.setOnCheckedChangeListener { _, c -> config = config.copy(showDateTime = c); refreshPreview() }
        binding.switchLocation.setOnCheckedChangeListener { _, c -> config = config.copy(showLocation = c); refreshPreview() }
        binding.switchPlusCode.setOnCheckedChangeListener { _, c -> config = config.copy(showPlusCode = c); refreshPreview() }
        binding.switchDeviceName.setOnCheckedChangeListener { _, c -> config = config.copy(showDeviceName = c); refreshPreview() }
        binding.chipBottomRight.isChecked = true
        binding.chipWhite.isChecked = true
        binding.switchWatermark.isChecked = true
        binding.switchDateTime.isChecked = true
        binding.switchLocation.isChecked = true
        binding.switchPlusCode.isChecked = true
    }

    private fun onShutter() {
        binding.shutterButton.isEnabled = false
        cameraController.capturePhoto(
            onCaptured = { bytes ->
                val dir = File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "CameraWatermark").apply { mkdirs() }
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val file = File(dir, "IMG_$stamp.jpg")
                FileOutputStream(file).use { it.write(bytes) }
                WatermarkRenderer.applyWatermarkToFile(file, config, currentLocationLabel, currentPlusCode, "${Build.MANUFACTURER} ${Build.MODEL}")
                runOnUiThread {
                    binding.shutterButton.isEnabled = true
                    Toast.makeText(this@MainActivity, "บันทึกแล้ว: ${file.name}", Toast.LENGTH_SHORT).show()
                }
            },
            onError = { err ->
                runOnUiThread {
                    binding.shutterButton.isEnabled = true
                    Toast.makeText(this@MainActivity, err, Toast.LENGTH_LONG).show()
                }
            }
        )
    }

    private fun refreshPreview() {
        val lines = ArrayList<String>()
        if (config.showPlusCode && currentPlusCode.isNotBlank()) lines.add(currentPlusCode)
        if (config.showLocation && currentLocationLabel.isNotBlank()) lines.add(currentLocationLabel)
        if (config.showDateTime) lines.add(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date()))
        if (config.showDeviceName) lines.add("${Build.MANUFACTURER} ${Build.MODEL}")
        binding.watermarkPreview.post { binding.watermarkPreview.updateLines(lines, config) }
    }

    override fun onResume() {
        super.onResume()
        binding.watermarkPreview.postDelayed({ refreshPreview() }, 400)
    }

    override fun onDestroy() {
        cameraController.stop()
        super.onDestroy()
    }
}
