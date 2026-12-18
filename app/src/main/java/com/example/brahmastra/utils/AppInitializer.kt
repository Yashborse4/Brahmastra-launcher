package com.example.brahmastra.utils

import android.Manifest
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver
import java.io.File

/**
 * Utility class to handle app initialization tasks
 */
class AppInitializer(private val activity: Activity) {
    
    companion object {
        private const val TAG = "AppInitializer"
        private const val REQUEST_CODE_MANAGE_STORAGE = 123
        private const val REQUEST_CODE_DEVICE_ADMIN = 456
        private const val REQUEST_CODE_STORAGE_PERMISSION = 789
    }
    
    private val devicePolicyManager = activity.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private val componentName = ComponentName(activity, BrahmastraDeviceAdminReceiver::class.java)
    
    /**
     * Initialize app - check permissions and start the permission request chain
     */
    fun initialize() {
        Log.d(TAG, "Initializing app")
        startPermissionRequests()
    }
    
    /**
     * Start the permission request chain
     * First check device admin, then storage permissions
     */
    fun startPermissionRequests() {
        // First request device admin
        if (!devicePolicyManager.isAdminActive(componentName)) {
            requestDeviceAdminPermission()
            return
        }

        // Then check storage permissions
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                requestManageExternalStoragePermission()
                return
            }
        } else {
            // For Android < 11, check legacy permissions
            if (!checkLegacyStoragePermissions()) {
                return
            }
        }

        // Initialize database if all permissions are granted
        initializeDatabase()
    }
    
    /**
     * Request device admin permission
     */
    private fun requestDeviceAdminPermission() {
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, componentName)
            putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, 
                "Admin permission is required for app functionality")
        }
        activity.startActivityForResult(intent, REQUEST_CODE_DEVICE_ADMIN)
    }
    
    /**
     * Check legacy storage permissions for Android < 11
     */
    private fun checkLegacyStoragePermissions(): Boolean {
        val permissions = arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        )

        if (!permissions.all { 
            ContextCompat.checkSelfPermission(activity, it) == PackageManager.PERMISSION_GRANTED 
        }) {
            ActivityCompat.requestPermissions(activity, permissions, REQUEST_CODE_STORAGE_PERMISSION)
            return false
        }
        return true
    }
    
    /**
     * Request manage external storage permission for Android 11+
     */
    private fun requestManageExternalStoragePermission() {
        try {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:${activity.packageName}")
            }
            activity.startActivityForResult(intent, REQUEST_CODE_MANAGE_STORAGE)
        } catch (e: Exception) {
            Toast.makeText(activity, "Error requesting permission: ${e.message}", Toast.LENGTH_LONG).show()
            e.printStackTrace()
        }
    }
    
    /**
     * Initialize the database once all permissions are granted
     */
    private fun initializeDatabase() {
        try {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val dbFile = File(downloadsDir, "App/AeroPara.db")
          
            if (!dbFile.exists()) {
                Log.e(TAG, "Database file not found in Downloads/App")
                return
            }

            val db = SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE
            )

            val cursor = db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name IN ('aeroChecksHeader', 'aerocheckss', 'AeroChecksTrans')",
                null
            )

            try {
                val tableCount = cursor.count
                if (tableCount == 3) {
                    Log.d(TAG, "Database initialized successfully")
                } else {
                    throw Exception("Required tables not found. Found $tableCount of 3 required tables")
                }
            } finally {
                cursor.close()
                db.close()
            }

        } catch (e: Exception) {
            Log.e(TAG, "Database initialization error", e)
        }
    }
    
    /**
     * Handle activity result from permission requests
     */
    fun handleActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        when (requestCode) {
            REQUEST_CODE_DEVICE_ADMIN -> {
                if (devicePolicyManager.isAdminActive(componentName)) {
                    startPermissionRequests()
                } else {
                    Toast.makeText(activity, "Device admin permission required", Toast.LENGTH_LONG).show()
                }
            }
            REQUEST_CODE_MANAGE_STORAGE -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    if (Environment.isExternalStorageManager()) {
                        initializeDatabase()
                    } else {
                        Toast.makeText(activity, "Storage permission required", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }
    
    /**
     * Handle permission request results
     */
    fun handlePermissionResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        when (requestCode) {
            REQUEST_CODE_STORAGE_PERMISSION -> {
                if (grantResults.isNotEmpty() && 
                    grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
                    initializeDatabase()
                } else {
                    Toast.makeText(activity, "Storage permission required", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
} 