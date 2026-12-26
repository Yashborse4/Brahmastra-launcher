package com.example.brahmastra;

import android.annotation.SuppressLint;
import android.app.ActivityOptions;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteCantOpenDatabaseException;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import android.database.sqlite.SQLiteDatabase;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.brahmastra.repositories.AuthRepository;
import com.example.brahmastra.services.NetworkMonitorService;
import com.example.brahmastra.utils.PermissionUtils;
import com.example.brahmastra.utils.SecureCredentialManager;
import com.example.brahmastra.utils.SecurityAuditLogger;
import com.example.brahmastra.utils.UiPolishUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.example.brahmastra.utils.StatusBarController;
import com.example.brahmastra.utils.SessionManager;

import android.view.animation.Animation;
import android.view.animation.AnimationUtils;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import android.Manifest;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.List;
import java.util.ArrayList;
import java.lang.StringBuilder;

import android.annotation.SuppressLint;

public class LoginActivity extends BaseKioskActivity {

    private static final String TAG = "LoginActivity";
    private static final String PREF_NAME = "BrahmastraPrefs";
    private static final String KEY_IS_LOGGED_IN = "isLoggedIn";
    private static final String KEY_IS_ADMIN = "isAdmin"; // Fix: Changed from "isUser" to match all other files
    private static final int ANIMATION_DURATION = 100;

    // UI Components
    private TextInputLayout usernameLayout;
    private TextInputLayout passwordLayout;
    private TextInputEditText editTextUsername;
    private TextInputEditText editTextPassword;
    private TextView textViewError;
    private MaterialButton buttonLogin;
    private ProgressBar progressBar;
    private ImageView logoImageView;
    private View loginContainer;

    // Database constants - configured to match actual database files
    // Add new database file names here - the app will check these in order
    private static final String[] POSSIBLE_DB_NAMES = {
        "Su.db",                    // Main Su database
        "AeroPara.db",              // AeroPara database
        "wireharness.db",           // Wire harness database
        "manufacturing.db",         // Manufacturing database
        "PoDocumentview.db"    ,     // PO Document view database
        "Petrol.db"
        // Add new database names here as needed
    };
    private static String DB_NAME = null; // Will be determined dynamically
    private static final String DB_DIR = "App";
    private static final String DB_SUBDIR = "AeroPara";
    // Table name constants - will be determined dynamically
    private static final String[] POSSIBLE_TABLE_NAMES = {
        "looms_user", "irs_employees","login_user"
    };
    private static String TABLE_EMPLOYEES = null; // Will be determined dynamically
    private static final String COL_ID = "PBNumber";
    private static final String COL_PASSWORD = "Password";
    private static final String COL_ROLE = "Role";
    private static final String COL_EMP_NAME = "EmpName";

    // Role types
    private static final String ROLE_ADMIN = "admin";
    private static final String ROLE_USER = "user";

    // Handler for UI operations
    private Handler handler;
    private SharedPreferences prefs;
    
    // Session manager for handling login sessions and timeouts
    private SessionManager sessionManager;
    

    // Flag to prevent multiple login attempts simultaneously
    private boolean isLoggingIn = false;
    // Flag to track if the activity is being destroyed
    private boolean isBeingDestroyed = false;

    // Permission request codes
    private static final int REQUEST_STORAGE_PERMISSION = 1;
    private static final int REQUEST_MANAGE_EXTERNAL_STORAGE = 2;

    // Flags to track login state
    private boolean isAdminLogin = false;
    private Button btnLogin;
    private EditText inputUsername, inputPassword;
    private TextView tvForgotPassword, tvMsg, tvAdminToggle;
    private TextView btnRegister;
    // For checking database health
    private boolean isExternalDatabaseAvailable = false;

    // Login attempt counter for throttling
    private static final String KEY_LOGIN_ATTEMPTS = "login_failed_attempts";
    private static final String KEY_LOGIN_LOCKOUT_UNTIL = "login_lockout_until";
    private static final int MAX_LOGIN_ATTEMPTS = 5;
    private static final long LOGIN_TIMEOUT_MS = 30 * 1000L; // 30 seconds
    private boolean pendingAdminAfterLauncherPrompt = false;

    // Executor for background tasks
    private final ExecutorService executorService = Executors.newSingleThreadExecutor();
    private final Handler mainThreadHandler = new Handler(Looper.getMainLooper()); // Handler for UI updates

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        try {
            UiPolishUtils.enableEdgeToEdge(this);
            setContentView(R.layout.activity_login);

            View loginRoot = findViewById(R.id.loginRoot);
            View loginScroll = findViewById(R.id.loginScrollView);
            if (loginRoot != null && loginScroll != null) {
                ViewCompat.setOnApplyWindowInsetsListener(loginRoot, (v, insets) -> {
                    Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
                    loginScroll.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                    return insets;
                });
            }

            // Now hide status bar - DecorView exists
            StatusBarController.hideWhenReady(this);

            // Initialize handler on the main thread
            handler = new Handler(Looper.getMainLooper());

            // Initialize shared preferences
            prefs = getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            
            // Initialize session manager
            sessionManager = SessionManager.getInstance(this);

            defaultLauncherPromptLauncher = registerForActivityResult(
                    new ActivityResultContracts.StartActivityForResult(),
                    result -> completePostLoginNavigation(pendingAdminAfterLauncherPrompt)
            );

            // Disable back and home buttons
            if (getSupportActionBar() != null) {
                getSupportActionBar().hide();
            }

            // Initialize UI elements
            initializeViews();

            // Setup UI animations
            setupAnimations();

            // Setup login button listeners
            setupButtonListeners();

            // Start network monitoring service & kiosk protections
            startNetworkMonitorService();
            ensureKioskServicesRunning();
            enterLockTaskIfPermitted();

            // Check if the activity was launched with logout flag
            boolean shouldLogout = getIntent().getBooleanExtra("should_logout", false);
            boolean sessionExpired = getIntent().getBooleanExtra("session_expired", false);
            
            if (shouldLogout) {
                Log.d(TAG, "LoginActivity started with logout flag, clearing login state");
                sessionManager.clearSession();
                
                if (sessionExpired) {
                    showError("Your session has expired after 30 minutes of inactivity. Please login again.");
                }
            } else {
                Log.d(TAG, "LoginActivity started normally, checking session validity");
                
                // Check if already logged in with valid session - if so, redirect
                if (sessionManager.isLoggedIn()) {
                    Log.d(TAG, "User has valid session, redirecting");
                    
                    // Check if admin and navigate to appropriate screen
                    boolean isAdmin = sessionManager.isAdmin();
                    if (isAdmin) {
                        navigateToAdminDashboard();
                    } else {
                        navigateToAppDrawer();
                    }
                    return; // Exit onCreate early
                } else {
                    Log.d(TAG, "No valid session found, user needs to login");
                }
            }

            // Apply animations
            applyAnimations();
        } catch (Exception e) {
            Log.e(TAG, "Error in onCreate", e);
            Toast.makeText(this, R.string.error_initialization, Toast.LENGTH_LONG).show();
            authorizeKioskExit();
            finish();
        }
    }

    @Override
    protected boolean isKioskRootActivity() {
        return true;
    }

    private void checkAndRequestStoragePermissions() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (!Environment.isExternalStorageManager()) {
                    new MaterialAlertDialogBuilder(this)
                            .setTitle("Storage Access Required")
                            .setMessage("All Files Access is needed to read employee login databases. Grant it in Settings?")
                            .setPositiveButton("Grant", (dialog, which) -> {
                                try {
                                    Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                                    intent.setData(Uri.parse("package:" + getPackageName()));
                                    startActivityForResult(intent, REQUEST_MANAGE_EXTERNAL_STORAGE);
                                } catch (Exception e) {
                                    Log.e(TAG, "Error requesting all files access", e);
                                    requestStandardStoragePermission();
                                }
                            })
                            .setNegativeButton("Later", null)
                            .show();
                } else {
                    Log.d(TAG, "MANAGE_EXTERNAL_STORAGE permission already granted");
                }
            } else {
                requestStandardStoragePermission();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in checkAndRequestStoragePermissions", e);
        }
    }

    private ActivityResultLauncher<Intent> defaultLauncherPromptLauncher;

    private void requestStandardStoragePermission() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES)
                        != PackageManager.PERMISSION_GRANTED) {
                    ActivityCompat.requestPermissions(this,
                            new String[]{Manifest.permission.READ_MEDIA_IMAGES},
                            REQUEST_STORAGE_PERMISSION);
                }
                return;
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "Requesting READ_EXTERNAL_STORAGE permission");
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},
                        REQUEST_STORAGE_PERMISSION);
            } else {
                Log.d(TAG, "READ_EXTERNAL_STORAGE permission already granted");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error requesting standard storage permission", e);
            // Show user-friendly message
            showError("Unable to request storage permission. Please grant it manually in Settings.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_MANAGE_EXTERNAL_STORAGE) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (Environment.isExternalStorageManager()) {
                    // Permission granted, proceed with login if credentials are entered
                    if (editTextUsername != null && editTextPassword != null) {
                        String username = editTextUsername.getText().toString().trim();
                        String password = editTextPassword.getText().toString().trim();
                        if (!username.isEmpty() && !password.isEmpty()) {
                            attemptLogin(false);
                        }
                    }
                } else {
                    // Permission denied, show error
                    showError("Storage permission required to access the database");
                }
            }
        }
    }

    /**
     * Checks if all required permissions are granted
     * @return true if all permissions are granted, false otherwise
     */
    private boolean areAllPermissionsGranted() {
        // Check basic permissions
        String[] REQUIRED_PERMISSIONS = {
            android.Manifest.permission.ACCESS_NETWORK_STATE,
            android.Manifest.permission.CHANGE_WIFI_STATE,
            android.Manifest.permission.CHANGE_NETWORK_STATE,
            android.Manifest.permission.BLUETOOTH_ADMIN,
            android.Manifest.permission.BLUETOOTH,
            android.Manifest.permission.RECEIVE_BOOT_COMPLETED

        };

        for (String permission : REQUIRED_PERMISSIONS) {
            if (checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }

        // Check Android 12+ Bluetooth permissions
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            String[] BLUETOOTH_PERMISSIONS_31 = {
                android.Manifest.permission.BLUETOOTH_CONNECT,
                android.Manifest.permission.BLUETOOTH_SCAN
            };

            for (String permission : BLUETOOTH_PERMISSIONS_31) {
                if (checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    return false;
                }
            }
        }

        // Check Android 13+ Notification permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != 
                    android.content.pm.PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }

        return true;
    }

    /**
     * Start the NetworkMonitorService as a foreground service
     */
    private void startNetworkMonitorService() {
        try {
            Intent serviceIntent = new Intent(this, com.example.brahmastra.services.NetworkMonitorService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Log.d(TAG, "Starting NetworkMonitorService as foreground service from LoginActivity");
                startForegroundService(serviceIntent);
            } else {
                Log.d(TAG, "Starting NetworkMonitorService from LoginActivity");
                startService(serviceIntent);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error starting NetworkMonitorService from LoginActivity", e);
        }
    }

    @Override
    protected void onResumeKiosk() {
        try {
            ensureKioskServicesRunning();
            enterLockTaskIfPermitted();

            // Clear error states
            if (usernameLayout != null) usernameLayout.setError(null);
            if (passwordLayout != null) passwordLayout.setError(null);
            if (textViewError != null) textViewError.setVisibility(View.GONE);

            // Reset login button state
            if (buttonLogin != null) buttonLogin.setEnabled(true);
        } catch (Exception e) {
            Log.e(TAG, "Error in onResumeKiosk", e);
        }
    }

    // setupFullScreenMode() method removed - replaced with StatusBarController.hideWhenReady()

    /**
     * Initialize all UI elements
     */
    private void initializeViews() {
        try {
            usernameLayout = findViewById(R.id.usernameLayout);
            passwordLayout = findViewById(R.id.passwordLayout);
            editTextUsername = findViewById(R.id.editTextUsername);
            editTextPassword = findViewById(R.id.editTextPassword);
            textViewError = findViewById(R.id.textViewError);
            buttonLogin = findViewById(R.id.buttonLogin);
            progressBar = findViewById(R.id.progressBar);
            logoImageView = findViewById(R.id.imageViewLogo);

            // Set input type to number for username field (PB Number)
            if (editTextUsername != null) {
                editTextUsername.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
                editTextUsername.setHint(R.string.hint_pb_number);
            }

            // Make the card view for a better animation reference
            MaterialCardView cardView = findViewById(R.id.cardView);
            loginContainer = cardView;

            // Hide progress bar initially
            if (progressBar != null) {
                progressBar.setVisibility(View.GONE);
            }

            // Ensure EditTexts don't keep focus when tapping elsewhere
            setupTouchInterceptor();
        } catch (Exception e) {
            Log.e(TAG, "Error initializing views", e);
        }
    }

    /**
     * Setup animations for login elements
     */
    private void setupAnimations() {
        try {
            // Check if views are not null
            if (logoImageView == null || loginContainer == null) {
                Log.e(TAG, "Animation views are null");
                return;
            }

            // Start with alpha 0 for fade in animation
            logoImageView.setAlpha(0f);
            loginContainer.setAlpha(0f);

            // Animate logo
            logoImageView.animate()
                .alpha(1f)
                .setDuration(ANIMATION_DURATION)
                .setListener(null);

            // Animate login container with delay
            loginContainer.animate()
                .alpha(1f)
                .setStartDelay(ANIMATION_DURATION / 2)
                .setDuration(ANIMATION_DURATION)
                .setListener(null);
        } catch (Exception e) {
            Log.e(TAG, "Error setting up animations", e);
            // Make elements visible if animation fails
            if (logoImageView != null) logoImageView.setAlpha(1f);
            if (loginContainer != null) loginContainer.setAlpha(1f);
        }
    }

    /**
     * Setup button listeners for login and import DB actions
     */
    private void setupButtonListeners() {
        if (buttonLogin == null) {
            Log.e(TAG, "Login button is null");
            return;
        }

        buttonLogin.setOnClickListener(v -> attemptLogin(false));
    }

    /**
     * Setup touch listener to clear focus from EditTexts when tapping elsewhere
     */
    private void setupTouchInterceptor() {
        try {
            View rootView = findViewById(android.R.id.content);
            if (rootView != null) {
                rootView.setOnTouchListener((v, event) -> {
                    if (event != null && event.getAction() == MotionEvent.ACTION_DOWN) {
                        hideSoftKeyboard();
                        return true;
                    }
                    return false;
                });
            }
        } catch (Exception e) {
            Log.e(TAG, "Error setting up touch interceptor", e);
        }
    }

    /**
     * Hide the soft keyboard
     */
    private void hideSoftKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && getCurrentFocus() != null) {
                imm.hideSoftInputFromWindow(getCurrentFocus().getWindowToken(), 0);
                getCurrentFocus().clearFocus();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error hiding soft keyboard", e);
        }
    }

    /**
     * Attempt to log in with the provided credentials
     * @param isAdminLogin True if attempting admin login, false for normal login
     */
    private void attemptLogin(boolean isAdminLogin) {
        // Check if the activity is being destroyed
        if (isBeingDestroyed || isFinishing()) {
            Log.d(TAG, "Activity is finishing, ignoring login attempt");
            return;
        }

        if (isLoginLockedOut()) {
            long remainingSec = getRemainingLockoutSeconds();
            showError("Too many failed login attempts. Try again in " + remainingSec + " seconds.");
            return;
        }

        // Prevent multiple simultaneous login attempts
        if (isLoggingIn) {
            Log.d(TAG, "Login already in progress");
            return;
        }

        isLoggingIn = true;

        try {
            if (editTextUsername == null || editTextPassword == null ||
                progressBar == null || buttonLogin == null) {
                Log.e(TAG, "UI elements are null");
                isLoggingIn = false;
                return;
            }

            // Hide keyboard
            hideSoftKeyboard();

            // Clear previous errors
            if (usernameLayout != null) usernameLayout.setError(null);
            if (passwordLayout != null) passwordLayout.setError(null);
            if (textViewError != null) textViewError.setVisibility(View.GONE);

            // Get username and password with proper trimming to remove any spaces
            String username = editTextUsername.getText().toString().trim();
            String password = editTextPassword.getText().toString().trim();

            // Validate inputs
            if (username.isEmpty()) {
                if (usernameLayout != null) usernameLayout.setError(getString(R.string.error_username_required));
                isLoggingIn = false;
                return;
            }

            if (AppConfig.ADMIN_USERNAME.equals(username)
                    && !SecureCredentialManager.hasAdminPasswordConfigured(this)) {
                isLoggingIn = false;
                showFirstTimeAdminPasswordSetupDialog(username);
                return;
            }

            if (password.isEmpty()) {
                if (passwordLayout != null) passwordLayout.setError(getString(R.string.error_password_required));
                isLoggingIn = false;
                return;
            }

            // Show progress
            progressBar.setVisibility(View.VISIBLE);
            buttonLogin.setEnabled(false);

            executorService.execute(() -> {
                LoginResult result = authenticateLocalCredentials(username, password);
                mainThreadHandler.post(() -> {
                    if (isBeingDestroyed || isFinishing()) {
                        isLoggingIn = false;
                        return;
                    }
                    try {
                        if (progressBar != null) progressBar.setVisibility(View.GONE);
                        if (buttonLogin != null) buttonLogin.setEnabled(true);
                        isLoggingIn = false;

                        if (result.isValid()) {
                            resetLoginFailures();
                            SecurityAuditLogger.log(this, "LOGIN_SUCCESS",
                                    "User=" + username + ", isAdmin=" + result.isAdmin());
                            saveLoginState(result.isAdmin(), result.getEmployeeName());
                            if (!PermissionUtils.isDefaultLauncher(this)) {
                                promptDefaultLauncherAfterLogin(result.isAdmin());
                            } else {
                                completePostLoginNavigation(result.isAdmin());
                            }
                        } else {
                            String lockoutMsg = recordLoginFailure(username);
                            String err = lockoutMsg != null ? lockoutMsg :
                                    (result.getErrorMessage() != null && !result.getErrorMessage().isEmpty()
                                            ? result.getErrorMessage()
                                            : "Invalid credentials - Please check your ID and password");
                            showError(err);
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "Error during login result handling", e);
                        isLoggingIn = false;
                        if (progressBar != null) progressBar.setVisibility(View.GONE);
                        if (buttonLogin != null) buttonLogin.setEnabled(true);
                        showError(getString(R.string.login_error_generic));
                    }
                });
            });
        } catch (Exception e) {
            Log.e(TAG, "Error in attemptLogin", e);
            isLoggingIn = false;
            if (!isBeingDestroyed && !isFinishing()) {
                if (progressBar != null) progressBar.setVisibility(View.GONE);
                if (buttonLogin != null) buttonLogin.setEnabled(true);
            }
        }
    }

    private boolean isLoginLockedOut() {
        long lockoutUntil = prefs != null ? prefs.getLong(KEY_LOGIN_LOCKOUT_UNTIL, 0L) : 0L;
        return System.currentTimeMillis() < lockoutUntil;
    }

    private long getRemainingLockoutSeconds() {
        long lockoutUntil = prefs != null ? prefs.getLong(KEY_LOGIN_LOCKOUT_UNTIL, 0L) : 0L;
        long remaining = lockoutUntil - System.currentTimeMillis();
        return Math.max(1L, (remaining + 999L) / 1000L);
    }

    private void resetLoginFailures() {
        if (prefs != null) {
            prefs.edit()
                    .putInt(KEY_LOGIN_ATTEMPTS, 0)
                    .putLong(KEY_LOGIN_LOCKOUT_UNTIL, 0L)
                    .apply();
        }
    }

    private String recordLoginFailure(String username) {
        if (prefs == null) {
            return null;
        }
        int attempts = prefs.getInt(KEY_LOGIN_ATTEMPTS, 0) + 1;
        SharedPreferences.Editor editor = prefs.edit().putInt(KEY_LOGIN_ATTEMPTS, attempts);
        if (attempts >= MAX_LOGIN_ATTEMPTS) {
            editor.putLong(KEY_LOGIN_LOCKOUT_UNTIL, System.currentTimeMillis() + LOGIN_TIMEOUT_MS);
            editor.putInt(KEY_LOGIN_ATTEMPTS, 0);
            editor.apply();
            SecurityAuditLogger.log(this, "LOGIN_LOCKOUT", "Locked out after failed attempts for user=" + username);
            return "Too many failed login attempts. Locked out for 30 seconds.";
        }
        editor.apply();
        SecurityAuditLogger.log(this, "LOGIN_FAILED", "Failed attempt " + attempts + " for user=" + username);
        return null;
    }

    private void completePostLoginNavigation(boolean isAdmin) {
        if (isAdmin && sessionManager != null && sessionManager.isAdmin()) {
            navigateToAdminDashboard();
        } else {
            navigateToAppDrawer();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                         @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        
        try {
            if (requestCode == REQUEST_STORAGE_PERMISSION) {
                if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    Log.d(TAG, "Storage permission granted");
                    // Permission granted, retry login if credentials are present
                    try {
                        if (editTextUsername != null && editTextPassword != null) {
                            String username = editTextUsername.getText().toString().trim();
                            String password = editTextPassword.getText().toString().trim();
                            if (!username.isEmpty() && !password.isEmpty()) {
                                attemptLogin(false);
                            }
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "Error retrying login after permission grant", e);
                        showError("Error processing login. Please try again.");
                    }
                } else {
                    // Permission denied
                    Log.w(TAG, "Storage permission denied by user");
                    showError("Storage permission required to access the database");
                    
                    // Check if we should show rationale
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        if (shouldShowRequestPermissionRationale(Manifest.permission.READ_EXTERNAL_STORAGE)) {
                            Log.d(TAG, "Should show permission rationale");
                        } else {
                            Log.d(TAG, "User selected 'Don't ask again' or permission is permanently denied");
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in onRequestPermissionsResult", e);
        }
    }

    private void showFirstTimeAdminPasswordSetupDialog(String username) {
        android.widget.LinearLayout container = new android.widget.LinearLayout(this);
        container.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);

        EditText newPwdInput = new EditText(this);
        newPwdInput.setHint("New Admin Password (min 6 chars)");
        newPwdInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        container.addView(newPwdInput);

        EditText confirmPwdInput = new EditText(this);
        confirmPwdInput.setHint("Confirm Admin Password");
        confirmPwdInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        container.addView(confirmPwdInput);

        new MaterialAlertDialogBuilder(this)
                .setTitle("Set Admin Password")
                .setMessage("No admin password is configured on this device yet. Create a password to secure kiosk settings and exit.")
                .setView(container)
                .setCancelable(false)
                .setPositiveButton("Save & Sign In", (dialog, which) -> {
                    String newPwd = newPwdInput.getText().toString().trim();
                    String confirmPwd = confirmPwdInput.getText().toString().trim();
                    if (newPwd.length() < 6) {
                        showError("Admin password must be at least 6 characters");
                        return;
                    }
                    if (!newPwd.equals(confirmPwd)) {
                        showError("Passwords do not match");
                        return;
                    }
                    SecureCredentialManager.setAdminPassword(this, newPwd);
                    SecurityAuditLogger.log(this, "ADMIN_PASSWORD_INITIALIZED",
                            "First-time admin password configured for User=" + username);
                    resetLoginFailures();
                    saveLoginState(true, "Administrator");
                    if (!PermissionUtils.isDefaultLauncher(this)) {
                        promptDefaultLauncherAfterLogin(true);
                    } else {
                        completePostLoginNavigation(true);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private LoginResult authenticateLocalCredentials(String username, String password) {
        if (AppConfig.ADMIN_USERNAME.equals(username)) {
            if (SecureCredentialManager.verifyAdminPassword(this, password)) {
                return new LoginResult(true, true, "Administrator", ROLE_ADMIN);
            }
            return new LoginResult(false, false, "", "Invalid credentials", true);
        }
        return AuthRepository.checkDatabaseCredentials(this, username, password);
    }

    private void promptDefaultLauncherAfterLogin(boolean isAdmin) {
        pendingAdminAfterLauncherPrompt = isAdmin;
        try {
            new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.admin_default_launcher_title)
                .setMessage(R.string.admin_default_launcher_message)
                .setPositiveButton(R.string.btn_yes, (dialog, which) -> openDefaultLauncherSettings())
                .setNegativeButton(R.string.btn_no, (dialog, which) -> completePostLoginNavigation(pendingAdminAfterLauncherPrompt))
                .setCancelable(false)
                .show();
        } catch (Exception e) {
            Log.e(TAG, "Error showing default launcher prompt", e);
            completePostLoginNavigation(pendingAdminAfterLauncherPrompt);
        }
    }

    private void openDefaultLauncherSettings() {
        try {
            Intent intent = PermissionUtils.createDefaultLauncherIntent(this);
            if (intent != null) {
                defaultLauncherPromptLauncher.launch(intent);
                return;
            }
            Toast.makeText(this, R.string.unable_to_open_settings, Toast.LENGTH_SHORT).show();
            completePostLoginNavigation(pendingAdminAfterLauncherPrompt);
        } catch (Exception e) {
            Log.e(TAG, "Error opening default launcher settings", e);
            completePostLoginNavigation(pendingAdminAfterLauncherPrompt);
        }
    }

    /**
     * Show error message
     */
    private void showError(String message) {
        try {
            if (!isBeingDestroyed && !isFinishing()) {
                if (textViewError != null) {
                    textViewError.setText(message);
                    textViewError.setVisibility(View.VISIBLE);
                } else {
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error showing error message", e);
        }
    }

    /**
     * Save login state using SessionManager
     */
    private void saveLoginState(boolean isAdmin, String employeeName) {
        try {
            if (sessionManager != null) {
                sessionManager.createSession(isAdmin, employeeName);
                Log.d(TAG, "Login session created: isAdmin = " + isAdmin + ", name = " + employeeName);
                Log.d(TAG, "Session will expire in " + SessionManager.getSessionTimeoutHours() + " hours");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error creating login session", e);
        }
    }

    /**
     * Clear login state using SessionManager
     */
    private void clearLoginState() {
        try {
            if (sessionManager != null) {
                sessionManager.clearSession();
                Log.d(TAG, "Login session cleared");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error clearing login session", e);
        }
    }

    /**
     * Navigate to modern launcher for regular users
     */
    private void navigateToAppDrawer() {
        try {
            // Fail closed to LoginActivity if no valid session exists
            if (sessionManager == null || !sessionManager.isLoggedIn()) {
                Log.w(TAG, "Cannot navigate to launcher without an active session");
                return;
            }
            
            // Create intent with proper flags to avoid task stack issues
            Intent intent = new Intent(this, ModernLauncherActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK);
            
            // Add debug info to track navigation
            Log.d(TAG, "Navigating to modern launcher");
            
            // Start the activity with a short delay using lifecycle-managed handler
            mainThreadHandler.postDelayed(() -> {
                if (isBeingDestroyed || isFinishing()) {
                    return;
                }
                try {
                    // FIX: Wrap with comprehensive exception handling
                    authorizeKioskExit();
                    startActivity(intent);
                    finish(); // Finish this activity after navigation
                } catch (android.content.ActivityNotFoundException e) {
                    Log.e(TAG, "ModernLauncherActivity not found", e);
                    Toast.makeText(this, "Launcher activity not found", Toast.LENGTH_SHORT).show();
                } catch (SecurityException e) {
                    Log.e(TAG, "Security exception starting ModernLauncherActivity", e);
                    Toast.makeText(this, "Security error launching app", Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Log.e(TAG, "Error starting ModernLauncherActivity", e);
                    Toast.makeText(this, R.string.error_launching_app, Toast.LENGTH_SHORT).show();
                }
            }, 100);
        } catch (Exception e) {
            Log.e(TAG, "Error preparing navigation to modern launcher", e);
            
            // Show error to user
            Toast.makeText(this, R.string.error_launching_app, Toast.LENGTH_SHORT).show();
            
            // Don't clear login state as we might want to retry navigation
        }
    }

    /**
     * Navigate to admin dashboard for admin users
     */
    private void navigateToAdminDashboard() {
        try {
            if (sessionManager == null || !sessionManager.isAdmin()) {
                Log.w(TAG, "Blocked non-admin navigation to AdminDashboardActivity");
                navigateToAppDrawer();
                return;
            }
            Intent intent = new Intent(this, AdminDashboardActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            // FIX: Wrap with comprehensive exception handling
            authorizeKioskExit();
            startActivity(intent);
            finish();
        } catch (android.content.ActivityNotFoundException e) {
            Log.e(TAG, "AdminDashboardActivity not found", e);
            clearLoginState();
            if (!isBeingDestroyed && !isFinishing()) {
                Toast.makeText(this, "Admin dashboard not found", Toast.LENGTH_SHORT).show();
            }
        } catch (SecurityException e) {
            Log.e(TAG, "Security exception navigating to admin dashboard", e);
            clearLoginState();
            if (!isBeingDestroyed && !isFinishing()) {
                Toast.makeText(this, "Security error launching admin dashboard", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error navigating to admin dashboard", e);
            clearLoginState();
            if (!isBeingDestroyed && !isFinishing()) {
                Toast.makeText(this, R.string.error_launching_app, Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onDestroyKiosk() {
        try {
            isBeingDestroyed = true;
            Log.d(TAG, "onDestroyKiosk called - cleaning up resources");
            if (mainThreadHandler != null) {
                mainThreadHandler.removeCallbacksAndMessages(null);
            }
            if (handler != null) {
                handler.removeCallbacksAndMessages(null);
            }
            if (executorService != null && !executorService.isShutdown()) {
                executorService.shutdownNow();
            }
            editTextUsername = null;
            editTextPassword = null;
            buttonLogin = null;
            progressBar = null;
            textViewError = null;
            usernameLayout = null;
            passwordLayout = null;
            logoImageView = null;
            loginContainer = null;
        } catch (Exception e) {
            Log.e(TAG, "Critical error in onDestroyKiosk", e);
        }
    }

    private void applyAnimations() {
        try {
            // Check if activity is still valid
            if (isBeingDestroyed || isFinishing()) {
                Log.w(TAG, "Activity is finishing, skipping animations");
                return;
            }
            
            // Load animations with error handling
            Animation fadeIn = null;
            Animation slideUp = null;
            Animation scaleIn = null;
            
            try {
                fadeIn = AnimationUtils.loadAnimation(this, R.anim.fade_in);
                slideUp = AnimationUtils.loadAnimation(this, R.anim.slide_up);
                scaleIn = AnimationUtils.loadAnimation(this, R.anim.scale_in);
            } catch (Exception e) {
                Log.e(TAG, "Error loading animations", e);
                return; // Exit if we can't load animations
            }

            // Apply animations with slight delays for sequential effect
            final Animation finalScaleIn = scaleIn;
            final Animation finalFadeIn = fadeIn;
            final Animation finalSlideUp = slideUp;
            
            mainThreadHandler.postDelayed(() -> {
                try {
                    if (!isBeingDestroyed && !isFinishing()) {
                        if (logoImageView != null && finalScaleIn != null) {
                            logoImageView.startAnimation(finalScaleIn);
                        }
                        View glowEffect = findViewById(R.id.glowEffect);
                        if (glowEffect != null && finalFadeIn != null) {
                            glowEffect.startAnimation(finalFadeIn);
                        }
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error applying first animation", e);
                }
            }, 100);

            mainThreadHandler.postDelayed(() -> {
                try {
                    if (!isBeingDestroyed && !isFinishing()) {
                        View titleView = findViewById(R.id.textViewTitle);
                        if (titleView != null && finalFadeIn != null) {
                            titleView.startAnimation(finalFadeIn);
                        }
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error applying second animation", e);
                }
            }, 400);

            mainThreadHandler.postDelayed(() -> {
                try {
                    if (!isBeingDestroyed && !isFinishing()) {
                        View cardView = findViewById(R.id.cardView);
                        if (cardView != null && finalSlideUp != null) {
                            cardView.startAnimation(finalSlideUp);
                        }
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error applying third animation", e);
                }
            }, 600);
        } catch (Exception e) {
            Log.e(TAG, "Critical error in applyAnimations", e);
        }
    }

    /**
     * Shows a confirmation dialog before importing the database
     */
    private void showImportDbConfirmationDialog() {
        new MaterialAlertDialogBuilder(this)
            .setTitle(R.string.db_import_title)
            .setMessage(R.string.db_import_message)
            .setPositiveButton(R.string.btn_yes, (dialog, which) -> runDatabaseImport(true))
            .setNegativeButton(R.string.btn_cancel, null)
            .show();
    }

    private void runDatabaseImport(boolean showDiagnosticDialog) {
        try {
            if (progressBar != null) {
                progressBar.setVisibility(View.VISIBLE);
            }
            executorService.execute(() -> {
                AuthRepository.DbImportResult result = AuthRepository.copyDatabaseFromSources(this);
                Log.d(TAG, "Database import log:\n" + result.debugDetail);
                mainThreadHandler.post(() -> {
                    if (isBeingDestroyed || isFinishing()) {
                        return;
                    }
                    if (progressBar != null) {
                        progressBar.setVisibility(View.GONE);
                    }
                    if (result.success) {
                        Toast.makeText(LoginActivity.this, R.string.db_update_success, Toast.LENGTH_SHORT).show();
                    } else if (showDiagnosticDialog) {
                        new MaterialAlertDialogBuilder(LoginActivity.this)
                            .setTitle("Import Failed - Technical Details")
                            .setMessage("Please show these details to technical support:\n\n" + result.debugDetail)
                            .setPositiveButton("Copy Details", (dialog, which) -> {
                                android.content.ClipboardManager clipboard =
                                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                                android.content.ClipData clip =
                                    android.content.ClipData.newPlainText("Database Import Diagnostics", result.debugDetail);
                                clipboard.setPrimaryClip(clip);
                                Toast.makeText(LoginActivity.this, "Diagnostic info copied to clipboard", Toast.LENGTH_SHORT).show();
                                attemptLegacyImport();
                            })
                            .setNegativeButton("Try Fallback Method", (dialog, which) -> attemptLegacyImport())
                            .show();
                    } else {
                        Toast.makeText(LoginActivity.this,
                            result.message.isEmpty() ? getString(R.string.db_import_failed) : result.message,
                            Toast.LENGTH_LONG).show();
                        showManualCopyInstructions();
                    }
                });
            });
        } catch (Exception e) {
            Log.e(TAG, "Error initiating database import", e);
            if (progressBar != null) progressBar.setVisibility(View.GONE);
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
            showManualCopyInstructions();
        }
    }

    private void attemptLegacyImport() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (!Environment.isExternalStorageManager()) {
                    try {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                        intent.setData(Uri.parse("package:" + getPackageName()));
                        startActivity(intent);
                        Toast.makeText(this, "Please grant 'All files access' permission and try again",
                                Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        Log.e(TAG, "Error requesting all files access", e);
                        showManualCopyInstructions();
                    }
                } else {
                    runDatabaseImport(false);
                }
            } else {
                if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                        != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(
                        new String[]{
                            Manifest.permission.READ_EXTERNAL_STORAGE,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                        },
                        REQUEST_STORAGE_PERMISSION);
                } else {
                    runDatabaseImport(false);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in legacy import", e);
            showManualCopyInstructions();
        }
    }

    private void showManualCopyInstructions() {
        String detectedDbName = AuthRepository.getFallbackDbDisplayName(this);
        File destDir = AuthRepository.getInternalDbDirectory(this);
        String dbPath = (destDir != null) ? destDir.getAbsolutePath() : "App databases directory";

        new MaterialAlertDialogBuilder(this)
            .setTitle("Manual Copy Required")
            .setMessage("Please copy " + detectedDbName + " from Downloads/" + AuthRepository.DB_DIR
                    + " to this location:\n\n" + dbPath + "\n\nAfter copying, try importing again.")
            .setPositiveButton("Copy Path", (dialog, which) -> {
                android.content.ClipboardManager clipboard =
                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                android.content.ClipData clip =
                    android.content.ClipData.newPlainText("Database Path", dbPath);
                clipboard.setPrimaryClip(clip);
                Toast.makeText(this, "Path copied to clipboard", Toast.LENGTH_SHORT).show();
            })
            .setNegativeButton("OK", null)
            .show();
    }
}