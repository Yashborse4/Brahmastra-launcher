package com.example.brahmastra.services;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import androidx.core.app.NotificationCompat;

import com.example.brahmastra.R;

/**
 * OverlayService - Creates and manages a status bar blocking overlay for kiosk mode
 * This service creates a tiny transparent overlay that covers only the status bar area
 * to prevent users from pulling down the notification panel in kiosk mode.
 */
public class OverlayService extends Service {
    
    private static final String TAG = "OverlayService";
    private static final String CHANNEL_ID = "overlay_service_channel";
    private static final int NOTIFICATION_ID = 2001;
    
    private WindowManager windowManager;
    private View overlayView;
    private boolean isOverlayActive = false;
    
    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "OverlayService created");
        
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        createNotificationChannel();
    }
    
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.d(TAG, "OverlayService started");
        
        // Start as foreground service
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, createNotification(),
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIFICATION_ID, createNotification());
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to start OverlayService in foreground", e);
            stopSelf();
            return START_NOT_STICKY;
        }
        
        // Check if we have overlay permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!Settings.canDrawOverlays(this)) {
                Log.e(TAG, "No overlay permission - cannot create overlay");
                Toast.makeText(this, "Overlay permission required for kiosk mode", Toast.LENGTH_LONG).show();
                stopSelf();
                return START_NOT_STICKY;
            }
        }
        
        // Create the overlay if not already active
        if (!isOverlayActive) {
            createStatusBarOverlay();
        }
        
        return START_STICKY; // Restart if killed
    }
    
    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.d(TAG, "OverlayService destroyed");
        
        // Remove the overlay when service is destroyed
        removeOverlay();
    }
    
    @Override
    public IBinder onBind(Intent intent) {
        return null; // We don't provide binding
    }
    
    /**
     * Creates the status bar blocking overlay
     */
    private void createStatusBarOverlay() {
        try {
            if (windowManager == null) {
                Log.e(TAG, "WindowManager is null - cannot create overlay");
                return;
            }
            
            // Create a transparent view that will block the status bar
            overlayView = new View(this) {
                @Override
                public boolean onTouchEvent(MotionEvent event) {
                    // Consume all touch events to prevent status bar pull-down
                    Log.d(TAG, "Touch event blocked on status bar overlay");
                    return true;
                }
            };
            
            // Set up window layout parameters
            WindowManager.LayoutParams params = new WindowManager.LayoutParams();
            
            // Cover the entire width, but only the status bar height
            params.width = WindowManager.LayoutParams.MATCH_PARENT;
            params.height = getStatusBarHeight();
            
            // Use TYPE_APPLICATION_OVERLAY for Android 8.0+ (API 26+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                params.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
            } else {
                // For older versions, use TYPE_SYSTEM_OVERLAY (deprecated but necessary)
                params.type = WindowManager.LayoutParams.TYPE_SYSTEM_OVERLAY;
            }
            
            // Make it translucent and non-focusable
            params.format = PixelFormat.TRANSLUCENT;
            params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                         | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                         | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                         | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
            
            // Position at the top of the screen
            params.gravity = Gravity.TOP | Gravity.START;
            params.x = 0;
            params.y = 0;
            
            // Add the overlay to the window
            windowManager.addView(overlayView, params);
            isOverlayActive = true;
            
            Log.d(TAG, "Status bar overlay created successfully - Height: " + params.height + "px");
            
        } catch (Exception e) {
            Log.e(TAG, "Error creating status bar overlay", e);
            isOverlayActive = false;
        }
    }
    
    /**
     * Removes the overlay from the screen
     */
    private void removeOverlay() {
        try {
            if (overlayView != null && windowManager != null && isOverlayActive) {
                windowManager.removeView(overlayView);
                overlayView = null;
                isOverlayActive = false;
                Log.d(TAG, "Status bar overlay removed");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error removing overlay", e);
        }
    }
    
    /**
     * Gets the height of the status bar
     */
    private int getStatusBarHeight() {
        int statusBarHeight = 0;
        
        try {
            int resourceId = getResources().getIdentifier("status_bar_height", "dimen", "android");
            if (resourceId > 0) {
                statusBarHeight = getResources().getDimensionPixelSize(resourceId);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error getting status bar height", e);
        }
        
        // Fallback to a reasonable default if we can't get the actual height
        if (statusBarHeight <= 0) {
            // Use dp to px conversion for fallback
            final float scale = getResources().getDisplayMetrics().density;
            statusBarHeight = (int) (24 * scale + 0.5f); // 24dp as fallback
        }
        
        Log.d(TAG, "Status bar height: " + statusBarHeight + "px");
        return statusBarHeight;
    }
    
    /**
     * Creates the notification channel for the foreground service
     */
    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Kiosk Mode Overlay",
                NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Manages the status bar overlay for kiosk mode");
            channel.setShowBadge(false);
            
            NotificationManager notificationManager = getSystemService(NotificationManager.class);
            if (notificationManager != null) {
                notificationManager.createNotificationChannel(channel);
            }
        }
    }
    
    /**
     * Creates the notification for the foreground service
     */
    private Notification createNotification() {
        return new NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Kiosk Mode Active")
            .setContentText("Status bar overlay is running")
            .setSmallIcon(R.drawable.ic_notification)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setShowWhen(false)
            .build();
    }
    
    /**
     * Static method to start the overlay service
     */
    public static void startOverlayService(android.content.Context context) {
        try {
            Intent serviceIntent = new Intent(context, OverlayService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent);
            } else {
                context.startService(serviceIntent);
            }
            Log.d(TAG, "OverlayService start requested");
        } catch (Exception e) {
            Log.e(TAG, "Error starting OverlayService", e);
        }
    }
    
    /**
     * Static method to stop the overlay service
     */
    public static void stopOverlayService(android.content.Context context) {
        try {
            Intent serviceIntent = new Intent(context, OverlayService.class);
            context.stopService(serviceIntent);
            Log.d(TAG, "OverlayService stop requested");
        } catch (Exception e) {
            Log.e(TAG, "Error stopping OverlayService", e);
        }
    }
}
