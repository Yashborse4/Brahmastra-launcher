package com.example.brahmastra.managers;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

/**
 * Manages OEM-specific overlay permission requirements
 * Handles deep-links to manufacturer-specific overlay settings
 */
public class OEMOverlayManager {
    
    private static final String TAG = "OEMOverlayManager";
    
    // OEM identifiers
    private static final String XIAOMI = "Xiaomi";
    private static final String OPPO = "OPPO";
    private static final String REALME = "realme";
    private static final String VIVO = "vivo";
    private static final String ONEPLUS = "OnePlus";
    private static final String HUAWEI = "HUAWEI";
    private static final String HONOR = "HONOR";
    
    private final Context context;
    private final String manufacturer;
    private final String model;
    
    public OEMOverlayManager(Context context) {
        this.context = context.getApplicationContext();
        this.manufacturer = Build.MANUFACTURER;
        this.model = Build.MODEL;
        
        Log.d(TAG, "Detected device: " + manufacturer + " " + model);
    }
    
    /**
     * Check if this OEM requires special overlay permission handling
     */
    public boolean requiresOEMOverlayPermission() {
        switch (manufacturer.toLowerCase()) {
            case "xiaomi":
            case "oppo":
            case "realme":
            case "vivo":
            case "oneplus":
            case "huawei":
            case "honor":
                return true;
            default:
                return false;
        }
    }
    
    /**
     * Get OEM-specific overlay permission description
     */
    public String getOEMOverlayDescription() {
        switch (manufacturer.toLowerCase()) {
            case "xiaomi":
                return "Xiaomi MIUI requires manual whitelisting:\n" +
                       "Settings → Apps → Manage apps → [App] → Other permissions → " +
                       "Display pop-up windows while running in background";
                
            case "oppo":
                return "OPPO ColorOS requires manual whitelisting:\n" +
                       "Settings → Apps & notifications → Special access → " +
                       "Display over other apps → [App] → Allow";
                
            case "realme":
                return "Realme UI requires manual whitelisting:\n" +
                       "Settings → Apps & notifications → Special access → " +
                       "Display over other apps → [App] → Enable";
                
            case "vivo":
                return "Vivo FuntouchOS requires manual whitelisting:\n" +
                       "Settings → More settings → Permission management → " +
                       "Float windows → [App] → Allow";
                
            case "oneplus":
                return "OnePlus OxygenOS requires manual whitelisting:\n" +
                       "Settings → Apps & notifications → Special app access → " +
                       "Display over other apps → [App] → Allow";
                
            case "huawei":
                return "Huawei EMUI requires manual whitelisting:\n" +
                       "Settings → Apps → Special access → " +
                       "Display over other apps → [App] → Allow";
                
            case "honor":
                return "Honor MagicUI requires manual whitelisting:\n" +
                       "Settings → Apps → Special access → " +
                       "Display over other apps → [App] → Allow";
                
            default:
                return "This device may require overlay permission whitelisting";
        }
    }
    
    /**
     * Open standard overlay permission settings
     */
    public boolean openStandardOverlaySettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
            intent.setData(Uri.parse("package:" + context.getPackageName()));
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            
            Log.d(TAG, "Opened standard overlay permission settings");
            return true;
        } catch (Exception e) {
            Log.w(TAG, "Could not open standard overlay settings", e);
            return false;
        }
    }
    
    /**
     * Try OEM-specific overlay permission settings
     */
    public boolean openOEMOverlaySettings() {
        switch (manufacturer.toLowerCase()) {
            case "xiaomi":
                return openXiaomiOverlaySettings();
            case "oppo":
                return openOppoOverlaySettings();
            case "realme":
                return openRealmeOverlaySettings();
            case "vivo":
                return openVivoOverlaySettings();
            case "oneplus":
                return openOnePlusOverlaySettings();
            case "huawei":
            case "honor":
                return openHuaweiOverlaySettings();
            default:
                return openStandardOverlaySettings();
        }
    }
    
    private boolean openXiaomiOverlaySettings() {
        // Try multiple Xiaomi-specific intents
        String[] xiaomiIntents = {
            "miui.intent.action.APP_PERM_EDITOR",
            "miui.intent.action.MANAGE_PERMISSIONS",
            "android.settings.MANAGE_APP_OVERLAY_PERMISSION"
        };
        
        for (String intentAction : xiaomiIntents) {
            try {
                Intent intent = new Intent(intentAction);
                intent.setData(Uri.parse("package:" + context.getPackageName()));
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
                
                Log.d(TAG, "Opened Xiaomi overlay settings with: " + intentAction);
                return true;
            } catch (Exception e) {
                Log.d(TAG, "Xiaomi intent failed: " + intentAction);
            }
        }
        
        return openStandardOverlaySettings();
    }
    
    private boolean openOppoOverlaySettings() {
        try {
            // Try OPPO-specific intent first
            Intent intent = new Intent("android.settings.MANAGE_APP_OVERLAY_PERMISSION");
            intent.setData(Uri.parse("package:" + context.getPackageName()));
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            
            Log.d(TAG, "Opened OPPO overlay settings");
            return true;
        } catch (Exception e) {
            Log.w(TAG, "OPPO specific intent failed", e);
            return openStandardOverlaySettings();
        }
    }
    
    private boolean openRealmeOverlaySettings() {
        // Realme is based on OPPO ColorOS
        return openOppoOverlaySettings();
    }
    
    private boolean openVivoOverlaySettings() {
        try {
            // Try Vivo-specific permission manager
            Intent intent = new Intent();
            intent.setClassName("com.vivo.permissionmanager",
                    "com.vivo.permissionmanager.activity.SoftPermissionDetailActivity");
            intent.putExtra("packagename", context.getPackageName());
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            
            Log.d(TAG, "Opened Vivo permission manager");
            return true;
        } catch (Exception e) {
            Log.w(TAG, "Vivo specific intent failed", e);
            return openStandardOverlaySettings();
        }
    }
    
    private boolean openOnePlusOverlaySettings() {
        // OnePlus uses standard Android settings typically
        return openStandardOverlaySettings();
    }
    
    private boolean openHuaweiOverlaySettings() {
        try {
            // Try Huawei-specific permission manager
            Intent intent = new Intent();
            intent.setClassName("com.huawei.systemmanager",
                    "com.huawei.permissionmanager.ui.MainActivity");
            intent.putExtra("packageName", context.getPackageName());
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            
            Log.d(TAG, "Opened Huawei permission manager");
            return true;
        } catch (Exception e) {
            Log.w(TAG, "Huawei specific intent failed", e);
            return openStandardOverlaySettings();
        }
    }
    
    /**
     * Show IT admin guidance for overlay permission
     */
    public void showITAdminGuidance() {
        String guidance = getITAdminGuidance();
        Toast.makeText(context, guidance, Toast.LENGTH_LONG).show();
        Log.i(TAG, "IT Admin Guidance: " + guidance);
    }
    
    /**
     * Get IT admin guidance text
     */
    public String getITAdminGuidance() {
        String baseGuidance = "🔧 IT Admin Setup Required:\n\n";
        
        if (requiresOEMOverlayPermission()) {
            return baseGuidance + 
                   "⚠️ " + manufacturer + " Device Detected\n\n" +
                   getOEMOverlayDescription() + "\n\n" +
                   "📱 This MUST be done manually by IT admin.\n" +
                   "🔒 Kiosk mode requires overlay permissions to function.";
        } else {
            return baseGuidance + 
                   "Standard Android overlay permission required.\n" +
                   "Enable in Settings → Special app access → Display over other apps";
        }
    }
    
    /**
     * Check if overlay permission is granted
     */
    public boolean isOverlayPermissionGranted() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return Settings.canDrawOverlays(context);
        }
        return true; // Pre-M devices don't need this permission
    }
    
    /**
     * Get overlay permission status with OEM context
     */
    public String getOverlayPermissionStatus() {
        if (isOverlayPermissionGranted()) {
            return "✅ Overlay permission granted";
        } else if (requiresOEMOverlayPermission()) {
            return "❌ " + manufacturer + " overlay permission required";
        } else {
            return "❌ Standard overlay permission required";
        }
    }
    
    /**
     * Open appropriate settings based on OEM
     */
    public void openOverlaySettings() {
        if (requiresOEMOverlayPermission()) {
            boolean success = openOEMOverlaySettings();
            if (!success) {
                showITAdminGuidance();
            }
        } else {
            openStandardOverlaySettings();
        }
    }
    
    /**
     * Static helper to create OEM overlay manager
     */
    public static OEMOverlayManager getInstance(Context context) {
        return new OEMOverlayManager(context);
    }
    
    /**
     * Quick check if current device is a known problematic OEM
     */
    public static boolean isProblematicOEM() {
        String manufacturer = Build.MANUFACTURER.toLowerCase();
        return manufacturer.contains("xiaomi") || 
               manufacturer.contains("oppo") || 
               manufacturer.contains("realme") ||
               manufacturer.contains("vivo") ||
               manufacturer.contains("huawei") ||
               manufacturer.contains("honor");
    }
}