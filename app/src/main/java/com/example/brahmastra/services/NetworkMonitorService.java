package com.example.brahmastra.services;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.ModernLauncherActivity;
import com.example.brahmastra.R;
import com.example.brahmastra.managers.SystemControlManager;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Event-driven foreground service that enforces Wi-Fi and Bluetooth kiosk policies.
 * Uses BroadcastReceiver + ConnectivityManager.NetworkCallback + OnSharedPreferenceChangeListener
 * with bounded exponential backoff retries ONLY when actual radio state disagrees with policy.
 * Zero idle polling when radio state matches policy.
 */
public class NetworkMonitorService extends Service {

    public static final String ACTION_REQUEST_WIFI_DISABLE = "com.example.brahmastra.REQUEST_WIFI_DISABLE";
    public static final String ACTION_REQUEST_BLUETOOTH_DISABLE = "com.example.brahmastra.REQUEST_BLUETOOTH_DISABLE";

    private static final String TAG = "NetworkMonitorService";
    private static final String CHANNEL_ID = "NetworkMonitorChannel";
    private static final int NOTIFICATION_ID = 1001;

    private ScheduledExecutorService executor;
    private ScheduledFuture<?> wifiRetryFuture;
    private ScheduledFuture<?> btRetryFuture;
    private int wifiRetryAttempt = 0;
    private int btRetryAttempt = 0;

    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback wifiNetworkCallback;
    private SharedPreferences appPrefs;
    private final AtomicBoolean isServiceRunning = new AtomicBoolean(false);
    private final AtomicBoolean isDestroying = new AtomicBoolean(false);

    private final SharedPreferences.OnSharedPreferenceChangeListener prefChangeListener =
            (prefs, key) -> {
                if (AppConfig.KEY_ALLOW_USER_WIFI.equals(key)) {
                    resetWifiRetry();
                    triggerEnforcementAsync();
                } else if (AppConfig.KEY_ALLOW_USER_BLUETOOTH.equals(key)) {
                    resetBluetoothRetry();
                    triggerEnforcementAsync();
                }
            };

    private final BroadcastReceiver stateChangeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            String action = intent.getAction();

            if (WifiManager.WIFI_STATE_CHANGED_ACTION.equals(action)) {
                int wifiState = intent.getIntExtra(WifiManager.EXTRA_WIFI_STATE, WifiManager.WIFI_STATE_UNKNOWN);
                boolean wifiAllowed = SystemControlManager.isWifiAllowed(NetworkMonitorService.this);
                boolean unexpectedOn = !wifiAllowed && (wifiState == WifiManager.WIFI_STATE_ENABLING
                        || wifiState == WifiManager.WIFI_STATE_ENABLED);
                boolean unexpectedOff = wifiAllowed && (wifiState == WifiManager.WIFI_STATE_DISABLING
                        || wifiState == WifiManager.WIFI_STATE_DISABLED);
                if (unexpectedOn || unexpectedOff) {
                    Log.d(TAG, "Wi-Fi state event (" + wifiState + ") disagrees with allow=" + wifiAllowed);
                    resetWifiRetry();
                    triggerEnforcementAsync();
                }
            } else if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(action)) {
                int btState = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR);
                boolean btAllowed = SystemControlManager.isBluetoothAllowed(NetworkMonitorService.this);
                boolean unexpectedOn = !btAllowed && (btState == BluetoothAdapter.STATE_TURNING_ON
                        || btState == BluetoothAdapter.STATE_ON);
                boolean unexpectedOff = btAllowed && (btState == BluetoothAdapter.STATE_TURNING_OFF
                        || btState == BluetoothAdapter.STATE_OFF);
                if (unexpectedOn || unexpectedOff) {
                    Log.d(TAG, "Bluetooth state event (" + btState + ") disagrees with allow=" + btAllowed);
                    resetBluetoothRetry();
                    triggerEnforcementAsync();
                }
            } else if (Intent.ACTION_SCREEN_ON.equals(action)) {
                triggerEnforcementAsync();
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "NetworkMonitorService onCreate");

        try {
            createNotificationChannel();
            executor = Executors.newSingleThreadScheduledExecutor();

            appPrefs = getApplicationContext().getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
            appPrefs.registerOnSharedPreferenceChangeListener(prefChangeListener);

            registerNetworkStateReceivers();
            registerWifiNetworkCallback();

            isServiceRunning.set(true);
            isDestroying.set(false);
        } catch (Exception e) {
            Log.e(TAG, "Error in onCreate", e);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.d(TAG, "NetworkMonitorService onStartCommand");

        try {
            createNotificationChannel();
            startForegroundInternal();

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                Log.w(TAG, "POST_NOTIFICATIONS missing; foreground service running without visible alert");
            }

            triggerEnforcementAsync();
            return START_STICKY;
        } catch (SecurityException e) {
            Log.e(TAG, "SecurityException starting NetworkMonitorService in foreground", e);
            stopSelf();
            return START_NOT_STICKY;
        } catch (Exception e) {
            Log.e(TAG, "Error in onStartCommand", e);
            stopSelf();
            return START_NOT_STICKY;
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        Log.d(TAG, "NetworkMonitorService onDestroy");
        isDestroying.set(true);
        isServiceRunning.set(false);

        cancelRetryFutures();

        if (appPrefs != null) {
            try {
                appPrefs.unregisterOnSharedPreferenceChangeListener(prefChangeListener);
            } catch (Exception e) {
                Log.w(TAG, "Error unregistering pref listener", e);
            }
        }

        try {
            unregisterReceiver(stateChangeReceiver);
        } catch (Exception e) {
            Log.w(TAG, "Error unregistering stateChangeReceiver", e);
        }

        if (connectivityManager != null && wifiNetworkCallback != null) {
            try {
                connectivityManager.unregisterNetworkCallback(wifiNetworkCallback);
            } catch (Exception e) {
                Log.w(TAG, "Error unregistering NetworkCallback", e);
            }
        }

        if (executor != null && !executor.isShutdown()) {
            executor.shutdownNow();
        }

        super.onDestroy();
    }

    private void registerNetworkStateReceivers() {
        try {
            IntentFilter filter = new IntentFilter();
            filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
            filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
            filter.addAction(Intent.ACTION_SCREEN_ON);

            ContextCompat.registerReceiver(this, stateChangeReceiver, filter, ContextCompat.RECEIVER_EXPORTED);
            Log.d(TAG, "Network state receivers registered (RECEIVER_EXPORTED)");
        } catch (Exception e) {
            Log.e(TAG, "Error registering network state receivers", e);
        }
    }

    private void registerWifiNetworkCallback() {
        try {
            connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (connectivityManager == null) return;

            NetworkRequest request = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .build();

            wifiNetworkCallback = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(@NonNull Network network) {
                    if (!SystemControlManager.isWifiAllowed(NetworkMonitorService.this)) {
                        Log.w(TAG, "Wi-Fi network became available while blocked - enforcing disable");
                        resetWifiRetry();
                        triggerEnforcementAsync();
                    }
                }
            };
            connectivityManager.registerNetworkCallback(request, wifiNetworkCallback);
        } catch (Exception e) {
            Log.w(TAG, "Could not register Wi-Fi NetworkCallback", e);
        }
    }

    private void startForegroundInternal() {
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void triggerEnforcementAsync() {
        if (isDestroying.get() || executor == null || executor.isShutdown()) {
            return;
        }
        executor.execute(this::enforceAndScheduleRetries);
    }

    private synchronized void enforceAndScheduleRetries() {
        if (isDestroying.get() || !isServiceRunning.get()) {
            return;
        }

        SystemControlManager.enforceCurrentPolicies(this);

        boolean wifiAllowed = SystemControlManager.isWifiAllowed(this);
        boolean wifiEnabled = SystemControlManager.isWifiEnabled(this);
        if (SystemControlManager.shouldScheduleRetry(wifiAllowed, wifiEnabled, wifiRetryAttempt)) {
            scheduleWifiRetry();
        } else {
            wifiRetryAttempt = 0;
        }

        boolean btAllowed = SystemControlManager.isBluetoothAllowed(this);
        boolean btEnabled = SystemControlManager.isBluetoothEnabled(this);
        if (SystemControlManager.hasBluetoothConnectPermission(this)
                && SystemControlManager.shouldScheduleRetry(btAllowed, btEnabled, btRetryAttempt)) {
            scheduleBluetoothRetry();
        } else {
            btRetryAttempt = 0;
        }
    }

    private synchronized void scheduleWifiRetry() {
        if (isDestroying.get() || executor == null || executor.isShutdown()) return;
        if (wifiRetryFuture != null && !wifiRetryFuture.isDone()) return;

        long delayMs = SystemControlManager.computeRetryDelayMs(wifiRetryAttempt);
        wifiRetryAttempt++;
        Log.d(TAG, "Scheduling bounded Wi-Fi enforcement retry #" + wifiRetryAttempt + " in " + delayMs + "ms");
        wifiRetryFuture = executor.schedule(() -> {
            wifiRetryFuture = null;
            enforceAndScheduleRetries();
        }, delayMs, TimeUnit.MILLISECONDS);
    }

    private synchronized void scheduleBluetoothRetry() {
        if (isDestroying.get() || executor == null || executor.isShutdown()) return;
        if (btRetryFuture != null && !btRetryFuture.isDone()) return;

        long delayMs = SystemControlManager.computeRetryDelayMs(btRetryAttempt);
        btRetryAttempt++;
        Log.d(TAG, "Scheduling bounded Bluetooth enforcement retry #" + btRetryAttempt + " in " + delayMs + "ms");
        btRetryFuture = executor.schedule(() -> {
            btRetryFuture = null;
            enforceAndScheduleRetries();
        }, delayMs, TimeUnit.MILLISECONDS);
    }

    private synchronized void resetWifiRetry() {
        wifiRetryAttempt = 0;
        if (wifiRetryFuture != null) {
            wifiRetryFuture.cancel(false);
            wifiRetryFuture = null;
        }
    }

    private synchronized void resetBluetoothRetry() {
        btRetryAttempt = 0;
        if (btRetryFuture != null) {
            btRetryFuture.cancel(false);
            btRetryFuture = null;
        }
    }

    private synchronized void cancelRetryFutures() {
        if (wifiRetryFuture != null) {
            wifiRetryFuture.cancel(false);
            wifiRetryFuture = null;
        }
        if (btRetryFuture != null) {
            btRetryFuture.cancel(false);
            btRetryFuture = null;
        }
    }

    private void createNotificationChannel() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID,
                        "Network Monitor Service",
                        NotificationManager.IMPORTANCE_LOW);
                channel.setDescription("Monitors and controls network connectivity");
                channel.setShowBadge(false);

                NotificationManager notificationManager = getSystemService(NotificationManager.class);
                if (notificationManager != null) {
                    notificationManager.createNotificationChannel(channel);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error creating notification channel", e);
        }
    }

    private Notification buildNotification() {
        createNotificationChannel();
        try {
            Intent notificationIntent = new Intent(this, ModernLauncherActivity.class);
            notificationIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pendingIntent = PendingIntent.getActivity(
                    this, 0, notificationIntent, PendingIntent.FLAG_IMMUTABLE);

            int notificationIcon;
            try {
                notificationIcon = R.drawable.ic_notification;
                ResourcesCompat.getDrawable(getResources(), notificationIcon, getTheme());
            } catch (Exception e) {
                notificationIcon = android.R.drawable.ic_lock_idle_alarm;
            }

            return new NotificationCompat.Builder(this, CHANNEL_ID)
                    .setContentTitle(getString(R.string.network_monitor_service))
                    .setContentText(getString(R.string.network_monitor_notification))
                    .setSmallIcon(notificationIcon)
                    .setContentIntent(pendingIntent)
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setCategory(NotificationCompat.CATEGORY_SERVICE)
                    .setOngoing(true)
                    .build();
        } catch (Exception e) {
            return new NotificationCompat.Builder(this, CHANNEL_ID)
                    .setContentTitle("Brahmastra Service")
                    .setContentText("Network policy active")
                    .setSmallIcon(android.R.drawable.ic_menu_manage)
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setCategory(NotificationCompat.CATEGORY_SERVICE)
                    .setOngoing(true)
                    .build();
        }
    }
}
