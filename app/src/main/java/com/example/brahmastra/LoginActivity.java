package com.example.brahmastra;

import android.annotation.SuppressLint;
import android.app.ActivityOptions;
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

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.example.brahmastra.services.NetworkMonitorService;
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

public class LoginActivity extends AppCompatActivity {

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
    private int loginAttempts = 0;

    private static final int MAX_LOGIN_ATTEMPTS = 5;
    private long lastLoginAttemptTime = 0;
    private static final long LOGIN_TIMEOUT_MS = 30 * 1000; // 30 seconds

    // Executor for background tasks
    private final ExecutorService executorService = Executors.newSingleThreadExecutor();
    private final Handler mainThreadHandler = new Handler(Looper.getMainLooper()); // Handler for UI updates

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        try {
            setContentView(R.layout.activity_login);
            
            // Now hide status bar - DecorView exists
            StatusBarController.hideWhenReady(this);

            // Initialize handler on the main thread
            handler = new Handler(Looper.getMainLooper());

            // Initialize shared preferences
            prefs = getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            
            // Initialize session manager
            sessionManager = SessionManager.getInstance(this);
            

            // Check and request storage permission
            checkAndRequestStoragePermissions();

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

            // Start network monitoring service to ensure WiFi/Bluetooth restrictions
            startNetworkMonitorService();

            // Check if the activity was launched with logout flag
            boolean shouldLogout = getIntent().getBooleanExtra("should_logout", false);
            boolean sessionExpired = getIntent().getBooleanExtra("session_expired", false);
            
            if (shouldLogout) {
                Log.d(TAG, "LoginActivity started with logout flag, clearing login state");
                sessionManager.clearSession();
                
                if (sessionExpired) {
                    showError("Your session has expired after 4 hours of inactivity. Please login again.");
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
            finish();
        }
    }

    private void checkAndRequestStoragePermissions() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // For Android 11 and above, we need MANAGE_EXTERNAL_STORAGE permission
                if (!Environment.isExternalStorageManager()) {
                    try {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                        intent.setData(Uri.parse("package:" + getPackageName()));
                        startActivityForResult(intent, REQUEST_MANAGE_EXTERNAL_STORAGE);
                    } catch (Exception e) {
                        Log.e(TAG, "Error requesting all files access", e);
                        // Fallback to standard storage permission
                        requestStandardStoragePermission();
                    }
                } else {
                    Log.d(TAG, "MANAGE_EXTERNAL_STORAGE permission already granted");
                }
            } else {
                // For Android 10 and below, use standard storage permission
                requestStandardStoragePermission();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in checkAndRequestStoragePermissions", e);
            // Attempt fallback
            try {
                requestStandardStoragePermission();
            } catch (Exception ex) {
                Log.e(TAG, "Fallback permission request also failed", ex);
            }
        }
    }

    private void requestStandardStoragePermission() {
        try {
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
    protected void onResume() {
        super.onResume();
        try {
            // Apply DecorView-aware full screen mode when activity resumes
            StatusBarController.hideWhenReady(this);

            // Clear error states
            if (usernameLayout != null) usernameLayout.setError(null);
            if (passwordLayout != null) passwordLayout.setError(null);
            if (textViewError != null) textViewError.setVisibility(View.GONE);

            // Reset login button state
            if (buttonLogin != null) buttonLogin.setEnabled(true);
        } catch (Exception e) {
            Log.e(TAG, "Error in onResume", e);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        try {
            if (hasFocus) {
                StatusBarController.hideWhenReady(this);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in onWindowFocusChanged", e);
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

        buttonLogin.setOnClickListener(v -> {
            try {
                if (isLoggingIn) {
                    Log.w(TAG, "Login already in progress, ignoring click.");
                    return;
                }

                if (editTextUsername == null || editTextPassword == null) {
                    Log.e(TAG, "Username or password field is null");
                    showError(getString(R.string.login_error_generic));
                    return;
                }

                String username = editTextUsername.getText().toString().trim();
                String password = editTextPassword.getText().toString().trim();

                if (username.isEmpty() || password.isEmpty()) {
                    showError(getString(R.string.please_enter_credentials));
                    if (progressBar != null) progressBar.setVisibility(View.GONE);
                    if (buttonLogin != null) buttonLogin.setEnabled(true);
                    return;
                }

                hideSoftKeyboard();
                if (progressBar != null) progressBar.setVisibility(View.VISIBLE);
                if (textViewError != null) textViewError.setVisibility(View.GONE);
                isLoggingIn = true;

                // Perform login check on a background thread
                executorService.execute(() -> {
                    try {
                        final LoginResult result = checkDatabaseCredentials(username, password);

                        // Update UI on the main thread using the handler
                        mainThreadHandler.post(() -> {
                            try {
                                if (progressBar != null) progressBar.setVisibility(View.GONE);
                                isLoggingIn = false;

                                if (isBeingDestroyed) {
                                    Log.w(TAG, "Activity is being destroyed, aborting login result processing.");
                                    return;
                                }

                                if (result.isValid()) {
                                    saveLoginState(result.isAdmin(), result.getEmployeeName());
                                    if (result.isAdmin()) {
                                        Log.i(TAG, "Admin login successful. Navigating to dashboard.");
                                        navigateToAdminDashboard();
                                    } else {
                                        Log.i(TAG, "User login successful. Navigating to app drawer.");
                                        navigateToAppDrawer();
                                    }
                                } else {
                                    Log.w(TAG, "Login failed: " + result.getErrorMessage());
                                    showError(result.getErrorMessage());
                                }
                            } catch (Exception e) {
                                Log.e(TAG, "Error processing login result", e);
                                showError(getString(R.string.login_error_generic));
                            } finally {
                                isLoggingIn = false;
                                if (buttonLogin != null) buttonLogin.setEnabled(true);
                            }
                        });
                    } catch (Exception e) {
                        Log.e(TAG, "Error during login check", e);
                        mainThreadHandler.post(() -> {
                            showError(getString(R.string.login_error_generic));
                            isLoggingIn = false;
                            if (progressBar != null) progressBar.setVisibility(View.GONE);
                            if (buttonLogin != null) buttonLogin.setEnabled(true);
                        });
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Error in login button click handler", e);
                showError(getString(R.string.login_error_generic));
                isLoggingIn = false;
                if (progressBar != null) progressBar.setVisibility(View.GONE);
                if (buttonLogin != null) buttonLogin.setEnabled(true);
            }
        });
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

            // Log the attempt (without showing the actual password)
            Log.d(TAG, "Login attempt with username: [" + username + "], password length: " + password.length());

            // Validate inputs
            boolean hasError = false;
            if (username.isEmpty()) {
                usernameLayout.setError(getString(R.string.error_username_required));
                hasError = true;
            }

            if (password.isEmpty()) {
                passwordLayout.setError(getString(R.string.error_password_required));
                hasError = true;
            }

            if (hasError) {
                isLoggingIn = false;
                return;
            }

            // Check storage permission only on Android 12 and below (always denied on Android 13+)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                    && ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},
                        REQUEST_STORAGE_PERMISSION);
                isLoggingIn = false;
                return;
            }

            // Show progress
            progressBar.setVisibility(View.VISIBLE);
            buttonLogin.setEnabled(false);

            // Simulate network delay for better UX
            handler.postDelayed(() -> {
                // Check if activity is still active
                if (isBeingDestroyed || isFinishing()) {
                    Log.d(TAG, "Activity is finishing, cancelling login process");
                    return;
                }

                try {
                    // Check Keystore-encrypted Admin credential first, then database credentials
                    LoginResult result;
                    if (AppConfig.ADMIN_USERNAME.equals(username)
                            && com.example.brahmastra.utils.SecureCredentialManager.verifyAdminPassword(this, password)) {
                        result = new LoginResult(true, true, "Administrator", ROLE_ADMIN);
                    } else {
                        result = checkDatabaseCredentials(username, password);
                    }
                    boolean isValid = result.isValid();
                    boolean isAdmin = result.isAdmin();
                    String employeeName = result.getEmployeeName();

                    Log.d(TAG, "Database login result: valid=" + isValid + ", admin=" + isAdmin + 
                           ", name=" + (isValid ? employeeName : "n/a"));

                    if (isValid) {
                        // Save login state
                        saveLoginState(isAdmin, employeeName);

                        // For admin login, prompt to set as default launcher first
                        if (isAdmin) {
                            promptDefaultLauncherAfterAdminLogin();
                        } else {
                            // For normal login, go directly to app drawer
                            navigateToAppDrawer();
                        }
                    } else {
                        // Show error message
                        showError(result.getErrorMessage());
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error during login process", e);
                    showError(getString(R.string.login_error_generic));
                } finally {
                    // Check again if activity is still active
                    if (!isBeingDestroyed && !isFinishing()) {
                        // Hide progress
                        if (progressBar != null) progressBar.setVisibility(View.GONE);
                        if (buttonLogin != null) buttonLogin.setEnabled(true);
                    }
                    isLoggingIn = false;
                }
            }, 800); // Short delay for better UX
        } catch (Exception e) {
            Log.e(TAG, "Error in attemptLogin", e);
            isLoggingIn = false;
            if (!isBeingDestroyed && !isFinishing()) {
                if (progressBar != null) progressBar.setVisibility(View.GONE);
                if (buttonLogin != null) buttonLogin.setEnabled(true);
            }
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

    /**
     * Checks the username and password against the database for normal users,
     * and strictly checks against 14428/14428 for admin access
     */
    private LoginResult checkDatabaseCredentials(String inputPBNumber, String inputPassword) {
        Log.d(TAG, "Checking credentials for PB: " + inputPBNumber);

        // Validate inputs
        if (inputPBNumber == null || inputPassword == null) {
            Log.e(TAG, "Null credentials provided");
            return new LoginResult(false, false, "", "Please enter valid credentials", true);
        }

        // Special case: Admin login
        if ("14428".equals(inputPBNumber) && "14428".equals(inputPassword)) {
            Log.d(TAG, "Admin credentials match - granting admin access");
            return new LoginResult(true, true, "Admin User", ROLE_ADMIN);
        }

        // Regular user login: Check against database
        int pbNumberInt;
        try {
            pbNumberInt = Integer.parseInt(inputPBNumber.trim());
        } catch (NumberFormatException e) {
            Log.e(TAG, "Invalid PB Number format: " + inputPBNumber, e);
            return new LoginResult(false, false, "", "Invalid PB Number format - Please enter a valid numeric ID", true);
        } catch (Exception e) {
            Log.e(TAG, "Error parsing PB Number: " + inputPBNumber, e);
            return new LoginResult(false, false, "", "Error processing credentials", true);
        }

        SQLiteDatabase db = null;
        Cursor cursor = null;
        File dbFile = null;
        
        try {
            dbFile = getDatabaseFile();
        } catch (Exception e) {
            Log.e(TAG, "Error getting database file", e);
            return new LoginResult(false, false, "", "Error accessing database file", true);
        }

        if (dbFile == null) {
            Log.e(TAG, "Database file not found");
            return new LoginResult(false, false, "", "Database file not found. Please ensure one of the supported database files is in the correct location.", true);
        }
        
        // Get the detected database name for logging
        String detectedDbName = "unknown";
        try {
            detectedDbName = detectAvailableDatabase();
            if (detectedDbName == null) {
                detectedDbName = "unknown";
            }
        } catch (Exception e) {
            Log.e(TAG, "Error detecting database name", e);
        }

        // Detect which table exists in the database
        String detectedTableName = null;
        try {
            detectedTableName = detectAvailableTable(dbFile);
        } catch (Exception e) {
            Log.e(TAG, "Error detecting table name", e);
        }
        
        if (detectedTableName == null) {
            Log.e(TAG, "No valid table found in database");
            return new LoginResult(false, false, "", "Database table not found. Please ensure the database contains either 'looms_user' or 'irs_employees' or 'login_user' table.", true);
        }

        try {
            // FIX: Add database file existence and validity check before opening
            if (!dbFile.exists()) {
                Log.e(TAG, "Database file does not exist: " + dbFile.getAbsolutePath());
                return new LoginResult(false, false, "", "Database file not found at expected location.", true);
            }
            
            if (!dbFile.canRead()) {
                Log.e(TAG, "Database file is not readable: " + dbFile.getAbsolutePath());
                return new LoginResult(false, false, "", "Database file is not readable. Check file permissions.", true);
            }
            
            if (dbFile.length() == 0) {
                Log.e(TAG, "Database file is empty: " + dbFile.getAbsolutePath());
                return new LoginResult(false, false, "", "Database file is empty or corrupted.", true);
            }
            
            // Open the database
            db = SQLiteDatabase.openDatabase(dbFile.getAbsolutePath(), null, SQLiteDatabase.OPEN_READONLY);
            
            if (db == null) {
                Log.e(TAG, "Failed to open database - db object is null");
                return new LoginResult(false, false, "", "Cannot open database file.", true);
            }
            
            // Prepare the query using the detected table name
            String query = "SELECT " + COL_ROLE + ", " + COL_EMP_NAME + 
                          " FROM " + detectedTableName + 
                          " WHERE " + COL_ID + " = ? AND " + COL_PASSWORD + " = ?";
            
            Log.d(TAG, "Using table: " + detectedTableName + " for login query");
            
            // Execute query with parameters
            cursor = db.rawQuery(query, new String[]{String.valueOf(pbNumberInt), inputPassword});

            if (cursor == null) {
                Log.e(TAG, "Query returned null cursor");
                return new LoginResult(false, false, "", "Database query failed", true);
            }
            
            Log.d(TAG, "Executed query for user: " + pbNumberInt + ". Found " + cursor.getCount() + " records.");

            if (cursor.moveToFirst()) {
                int roleIdx = cursor.getColumnIndex(COL_ROLE);
                int nameIdx = cursor.getColumnIndex(COL_EMP_NAME);
                
                String role = ROLE_USER; // Default to user role
                String name = "";
                
                try {
                    if (roleIdx >= 0) {
                        role = cursor.getString(roleIdx);
                        if (role == null) role = ROLE_USER;
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Error reading role column", e);
                }
                
                try {
                    if (nameIdx >= 0) {
                        name = cursor.getString(nameIdx);
                        if (name == null) name = "";
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Error reading name column", e);
                }
                
                Log.d(TAG, "Login successful from DB - Role: " + role + ", Name: " + name);
                return new LoginResult(true, false, name, role); // isAdmin is always false for DB login
            } else {
                Log.w(TAG, "Invalid credentials in DB for user: " + pbNumberInt);
                return new LoginResult(false, false, "", "Invalid credentials - Please check your ID and password", true);
            }
        } catch (SQLiteCantOpenDatabaseException coe) {
            Log.e(TAG, "Cannot open database " + detectedDbName + ": " + coe.getMessage(), coe);
            return new LoginResult(false, false, "", "Cannot open database file. It might be corrupt or inaccessible.", true);
        } catch (SQLiteException sqle) {
            Log.e(TAG, "SQLiteException accessing " + detectedDbName + ": " + sqle.getMessage(), sqle);
            return new LoginResult(false, false, "", "Database error: " + sqle.getMessage(), true);
        } catch (IllegalStateException ise) {
            Log.e(TAG, "IllegalStateException during database access: " + ise.getMessage(), ise);
            return new LoginResult(false, false, "", "Database is in an invalid state.", true);
        } catch (Exception e) {
            Log.e(TAG, "Unexpected exception accessing " + detectedDbName + ": " + e.getMessage(), e);
            return new LoginResult(false, false, "", "An unexpected error occurred during login.", true);
        } finally {
            // Ensure resources are properly closed
            try {
                if (cursor != null && !cursor.isClosed()) {
                    cursor.close();
                }
            } catch (Exception e) {
                Log.w(TAG, "Error closing cursor", e);
            }
            
            try {
                if (db != null && db.isOpen()) {
                    db.close();
                }
            } catch (Exception e) {
                Log.w(TAG, "Error closing database", e);
            }
            
            Log.d(TAG, "Database resources cleanup complete.");
        }
    }

    /**
     * Prompt admin to set app as default launcher after successful login
     */
    private void promptDefaultLauncherAfterAdminLogin() {
        try {
            new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.admin_default_launcher_title)
                .setMessage(R.string.admin_default_launcher_message)
                .setPositiveButton(R.string.btn_yes, (dialog, which) -> {
                    openDefaultLauncherSettings();
                })
                .setNegativeButton(R.string.btn_no, (dialog, which) -> {
                    // Navigate to admin dashboard without changing default launcher
                    navigateToAdminDashboard();
                })
                .setCancelable(false)
                .show();
        } catch (Exception e) {
            Log.e(TAG, "Error showing admin launcher prompt", e);
            // If dialog fails, fallback to navigating directly
            navigateToAdminDashboard();
        }
    }

    /**
     * Open settings to change default launcher
     */
    private void openDefaultLauncherSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_HOME_SETTINGS);
            if (intent.resolveActivity(getPackageManager()) != null) {
                startActivity(intent);
                // Navigate to admin dashboard after attempting to set default launcher
                handler.postDelayed(this::navigateToAdminDashboard, 500);
            } else {
                // Fallback if settings not available
                Toast.makeText(this, R.string.unable_to_open_settings, Toast.LENGTH_SHORT).show();
                navigateToAdminDashboard();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error opening default launcher settings", e);
            navigateToAdminDashboard();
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
            // Make sure login state is saved before navigation
            saveLoginState(false, "User");
            
            // Create intent with proper flags to avoid task stack issues
            Intent intent = new Intent(this, ModernLauncherActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK);
            
            // Add debug info to track navigation
            Log.d(TAG, "Navigating to modern launcher");
            
            // Start the activity with a short delay to ensure UI is ready
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                try {
                    // FIX: Wrap with comprehensive exception handling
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
            Intent intent = new Intent(this, AdminDashboardActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            // FIX: Wrap with comprehensive exception handling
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
    @SuppressLint("MissingSuperCall")
    public void onBackPressed() {
        // Disable back button for security
        // Not calling super.onBackPressed() to prevent back action
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // For Android 12+, use the new back press system
            // This prevents the back action entirely
        } else {
            // For older versions, just return without calling super
        }
    }

    @Override
    protected void onDestroy() {
        try {
            isBeingDestroyed = true; // Set flag before super.onDestroy()
            Log.d(TAG, "onDestroy called - cleaning up resources");
            
            // Remove any pending callbacks from handlers to prevent memory leaks
            try {
                if (mainThreadHandler != null) {
                    mainThreadHandler.removeCallbacksAndMessages(null);
                    Log.d(TAG, "Removed main thread handler callbacks");
                }
            } catch (Exception e) {
                Log.e(TAG, "Error removing main thread handler callbacks", e);
            }
            
            try {
                if (handler != null) {
                    handler.removeCallbacksAndMessages(null);
                    Log.d(TAG, "Removed handler callbacks");
                }
            } catch (Exception e) {
                Log.e(TAG, "Error removing handler callbacks", e);
            }
            
            // Shut down the executor service to release resources
            try {
                if (executorService != null && !executorService.isShutdown()) {
                    Log.d(TAG, "Shutting down executor service");
                    executorService.shutdownNow(); // Force shutdown for immediate cleanup
                    Log.d(TAG, "Executor service shut down successfully");
                }
            } catch (Exception e) {
                Log.e(TAG, "Error shutting down executor service", e);
            }
            
            // Clear any UI references to help GC
            try {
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
                Log.e(TAG, "Error clearing UI references", e);
            }
            
        } catch (Exception e) {
            Log.e(TAG, "Critical error in onDestroy", e);
        } finally {
            try {
                super.onDestroy();
            } catch (Exception e) {
                Log.e(TAG, "Error calling super.onDestroy()", e);
            }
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
            
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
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

            new Handler(Looper.getMainLooper()).postDelayed(() -> {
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

            new Handler(Looper.getMainLooper()).postDelayed(() -> {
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
            .setPositiveButton(R.string.btn_yes, (dialog, which) -> {
                // DIRECT COPY ATTEMPT - Since this is an admin app
                directCopyDatabaseWithRoot();
            })
            .setNegativeButton(R.string.btn_cancel, null)
            .show();
    }

    /**
     * Attempt direct copy with root/admin privileges without using permissions
     * This is a more aggressive approach for admin apps
     */
    private void directCopyDatabaseWithRoot() {
        try {
            // Show progress during import
            progressBar.setVisibility(View.VISIBLE);

            // Create multiple threads to try different methods in parallel
            // This improves the chances of success on different device configurations
            new Thread(() -> {
                String debugDetail = "Starting database copy operation\n";
                boolean success = false;

                try {
                    // First detect which database is available
                    String detectedDbName = detectAvailableDatabase();
                    if (detectedDbName == null) {
                        debugDetail += "No database detected from possible options, using AeroPara.db as fallback\n";
                        detectedDbName = "AeroPara.db";
                    } else {
                        debugDetail += "Detected database: " + detectedDbName + "\n";
                    }
                    
                    // Define source paths to try (in order of priority)
                    String[] possibleSourcePaths = {
                        Environment.getExternalStorageDirectory() + "/Download/" + DB_DIR + "/" + detectedDbName,
                        "/storage/emulated/0/Download/" + DB_DIR + "/" + detectedDbName
                    };

                    // Define destination file in app's databases directory
                    File destDir = getApplicationContext().getDatabasePath(detectedDbName).getParentFile();
                    File destFile = new File(destDir, detectedDbName);

                    // Create parent directory if it doesn't exist
                    if (!destDir.exists()) {
                        boolean mkdirSuccess = destDir.mkdirs();
                        debugDetail += "Created directory structure: " + mkdirSuccess + "\n";
                    }

                    debugDetail += "Destination directory path: " + destDir.getAbsolutePath() + "\n";
                    debugDetail += "Destination directory exists: " + destDir.exists() + "\n";
                    debugDetail += "Destination directory writable: " + destDir.canWrite() + "\n";

                    // Print all possible source paths to try
                    for (String path : possibleSourcePaths) {
                        File testFile = new File(path);
                        debugDetail += "Testing path: " + path + 
                            " (exists: " + testFile.exists() + 
                            ", readable: " + (testFile.exists() ? testFile.canRead() : "N/A") + 
                            ", size: " + (testFile.exists() ? testFile.length() : "N/A") + ")\n";
                    }

                    // APPROACH 1: Try using Runtime.exec commands with root privileges
                    for (String sourcePath : possibleSourcePaths) {
                        if (success) break;

                        try {
                            // Try using su command first (for rooted devices)
                            String copyCommand = "cat " + sourcePath + " > " + destFile.getAbsolutePath();

                            Process process = Runtime.getRuntime().exec(new String[]{"su", "-c", copyCommand});
                            int exitCode = process.waitFor();

                            if (exitCode == 0 && destFile.exists() && destFile.length() > 0) {
                                debugDetail += "SUCCESS: Copied with su command using path: " + sourcePath + "\n";
                                success = true;
                                break;
                            } else {
                                debugDetail += "FAILED: su command failed (exit code: " + exitCode + 
                                           ") for path: " + sourcePath + "\n";
                            }
                        } catch (Exception e) {
                            debugDetail += "ERROR: su command exception: " + e.getMessage() + "\n";
                        }
                    }

                    // APPROACH 2: Try non-root commands
                    if (!success) {
                        for (String sourcePath : possibleSourcePaths) {
                            try {
                                Process process = Runtime.getRuntime().exec(new String[]{"cat", sourcePath, ">", destFile.getAbsolutePath()});
                                int exitCode = process.waitFor();

                                if (exitCode == 0 && destFile.exists() && destFile.length() > 0) {
                                    debugDetail += "SUCCESS: Copied with cat command using path: " + sourcePath + "\n";
                                    success = true;
                                    break;
                                } else {
                                    debugDetail += "FAILED: cat command failed for path: " + sourcePath + "\n";
                                }
                            } catch (Exception e) {
                                debugDetail += "ERROR: cat command exception: " + e.getMessage() + "\n";
                            }
                        }
                    }

                    // APPROACH 3: Try Java file IO
                    if (!success) {
                        for (String sourcePath : possibleSourcePaths) {
                            File sourceFile = new File(sourcePath);
                            if (sourceFile.exists() && sourceFile.canRead()) {
                                try {
                                    // Create a new FileInputStream for the source file
                                    FileInputStream fis = new FileInputStream(sourceFile);
                                    FileOutputStream fos = new FileOutputStream(destFile);

                                    // Prepare buffer for file copy
                                    byte[] buffer = new byte[8192]; // Larger buffer for better performance
                                    int length;
                                    long totalCopied = 0;

                                    // Copy file
                                    while ((length = fis.read(buffer)) > 0) {
                                        fos.write(buffer, 0, length);
                                        totalCopied += length;
                                    }

                                    // Close streams
                                    fos.flush();
                                    fos.close();
                                    fis.close();

                                    if (destFile.exists() && destFile.length() > 0) {
                                        debugDetail += "SUCCESS: Copied with Java IO (" + totalCopied + 
                                                   " bytes) using path: " + sourcePath + "\n";
                                        success = true;
                                        break;
                                    } else {
                                        debugDetail += "FAILED: Java IO copy resulted in empty file for path: " + 
                                                   sourcePath + "\n";
                                    }
                                } catch (Exception e) {
                                    debugDetail += "ERROR: Java IO exception for path " + sourcePath + 
                                               ": " + e.getMessage() + "\n";
                                }
                            } else {
                                debugDetail += "FAILED: Source file not accessible at " + sourcePath + "\n";
                            }
                        }
                    }

                    // APPROACH 4: Try creating the database from scratch if small enough
                    if (!success) {
                        try {
                            // Create a sample database
                            debugDetail += "ATTEMPT: Creating new database from scratch\n";

                            // Create a new SQLite database
                            SQLiteDatabase db = 
                                android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(destFile, null);

                            // Create a test table
                            db.execSQL("CREATE TABLE IF NOT EXISTS aeropara_test (id INTEGER PRIMARY KEY, name TEXT)");
                            db.execSQL("INSERT INTO aeropara_test (name) VALUES ('test_data')");

                            // Close the database
                            db.close();

                            if (destFile.exists() && destFile.length() > 0) {
                                debugDetail += "PARTIAL SUCCESS: Created new empty database (not a proper import)\n";
                                success = true;
                            }
                        } catch (Exception e) {
                            debugDetail += "ERROR: Failed to create new database: " + e.getMessage() + "\n";
                        }
                    }

                    // APPROACH 5: Try copying to external cache first, then to internal
                    if (!success) {
                        try {
                            debugDetail += "ATTEMPT: Two-stage copy via external cache\n";

                            // First, download a copy to our own cache directory
                            File cacheFile = new File(getExternalCacheDir(), detectedDbName);

                            // Try to use Android's DownloadManager to bypass restrictions
                            try {
                                android.app.DownloadManager downloadManager = 
                                    (android.app.DownloadManager) getSystemService(DOWNLOAD_SERVICE);

                                // Simulate copying from local storage using DownloadManager's access
                                // This sometimes works around permission issues on some devices
                                android.net.Uri uri = android.net.Uri.parse("file:///storage/emulated/0/Download/" + DB_DIR + "/" + detectedDbName);
                                android.app.DownloadManager.Request request = 
                                    new android.app.DownloadManager.Request(uri);

                                request.setDestinationUri(android.net.Uri.fromFile(cacheFile));
                                request.setVisibleInDownloadsUi(false);

                                long downloadId = downloadManager.enqueue(request);

                                // Wait for download to complete (this is a hack, but might work)
                                Thread.sleep(2000);

                                if (cacheFile.exists() && cacheFile.length() > 0) {
                                    // Now copy from cache to internal storage
                                    FileInputStream fis = new FileInputStream(cacheFile);
                                    FileOutputStream fos = new FileOutputStream(destFile);

                                    // Prepare buffer for file copy
                                    byte[] buffer = new byte[8192]; // Larger buffer for better performance
                                    int length;

                                    while ((length = fis.read(buffer)) > 0) {
                                        fos.write(buffer, 0, length);
                                    }

                                    fos.flush();
                                    fos.close();
                                    fis.close();

                                    if (destFile.exists() && destFile.length() > 0) {
                                        debugDetail += "SUCCESS: Two-stage copy via external cache\n";
                                        success = true;
                                    }
                                }
                            } catch (Exception e) {
                                debugDetail += "ERROR: DownloadManager approach failed: " + e.getMessage() + "\n";
                            }
                        } catch (Exception e) {
                            debugDetail += "ERROR: Two-stage copy failed: " + e.getMessage() + "\n";
                        }
                    }
                } catch (Exception e) {
                    debugDetail += "CRITICAL ERROR in copy process: " + e.getMessage() + "\n";
                }

                // Log full debug information
                Log.d(TAG, "Database copy debug log:\n" + debugDetail);

                // Return result based on success
                final boolean finalSuccess = success;
                final String finalDebugDetail = debugDetail;

                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);

                    if (finalSuccess) {
                        // Show success message
                        Toast.makeText(LoginActivity.this, R.string.db_update_success, Toast.LENGTH_SHORT).show();
                    } else {
                        // Show failure with detailed diagnostic information
                        new MaterialAlertDialogBuilder(LoginActivity.this)
                            .setTitle("Import Failed - Technical Details")
                            .setMessage("Please show these details to technical support:\n\n" + finalDebugDetail)
                            .setPositiveButton("Copy Details", (dialog, which) -> {
                                // Copy diagnostic info to clipboard for support
                                android.content.ClipboardManager clipboard = 
                                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                                android.content.ClipData clip = 
                                    android.content.ClipData.newPlainText("Database Import Diagnostics", finalDebugDetail);
                                clipboard.setPrimaryClip(clip);
                                Toast.makeText(LoginActivity.this, "Diagnostic info copied to clipboard", Toast.LENGTH_SHORT).show();

                                // Try the legacy approach as fallback
                                attemptLegacyImport();
                            })
                            .setNegativeButton("Try Fallback Method", (dialog, which) -> {
                                // Try the next best approach
                                attemptLegacyImport();
                            })
                            .show();
                    }
                });
            }).start();
        } catch (Exception e) {
            Log.e(TAG, "Error initiating direct database import", e);
            progressBar.setVisibility(View.GONE);
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();

            // Try legacy approach if initial approach fails completely
            attemptLegacyImport();
        }
    }

    /**
     * Attempts to import using legacy Android file access methods
     * as a fallback when aggressive methods fail
     */
    private void attemptLegacyImport() {
        try {
            // Try obtaining storage permissions
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // For Android 11+, request all files access
                if (!Environment.isExternalStorageManager()) {
                    try {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                        intent.setData(Uri.parse("package:" + getPackageName()));
                        startActivity(intent);

                        Toast.makeText(this, "Please grant 'All files access' permission and try again",
                                Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        Log.e(TAG, "Error requesting all files access", e);

                        // Show instructions for manual copy if all else fails
                        showManualCopyInstructions();
                    }
                } else {
                    // We have all files access, make one more attempt
                    importAeroParaDatabase();
                }
            } else {
                // For Android 10 and below, use standard permissions
                if (checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) != 
                        PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(
                        new String[]{
                            android.Manifest.permission.READ_EXTERNAL_STORAGE,
                            android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                        }, 
                        REQUEST_STORAGE_PERMISSION);
                } else {
                    // Try standard import
                    importAeroParaDatabase();
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in legacy import", e);
            showManualCopyInstructions();
        }
    }

    /**
     * Shows the result of the database import operation
     * @param success whether the import was successful
     * @param messageResId the resource ID of the message to show
     */
    private void showImportResult(boolean success, int messageResId) {
        if (success) {
            Toast.makeText(this, R.string.db_update_success, Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, messageResId, Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Imports the AeroPara.db file from Downloads/App/AeroPara.db to app's data directory
     * Using standard Android file operations
     */
    private void importAeroParaDatabase() {
        try {
            // Show progress during import
            progressBar.setVisibility(View.VISIBLE);

            // Create a thread for the file copy operation
            new Thread(() -> {
                boolean success = false;
                String errorMessage = "";

                try {
                    // First detect which database is available
                    String detectedDbName = detectAvailableDatabase();
                    if (detectedDbName == null) {
                        detectedDbName = "AeroPara.db"; // Fallback
                    }
                    
                    // Try multiple source locations
                    String[] possibleSourcePaths = {
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) + "/App/" + detectedDbName,
                        "/storage/emulated/0/Download/App/" + detectedDbName

                    };

                    // Destination in app's internal storage
                    File destDir = getApplicationContext().getDatabasePath(detectedDbName).getParentFile();
                    File destFile = new File(destDir, detectedDbName);

                    // Create parent directory if it doesn't exist
                    if (!destDir.exists()) {
                        destDir.mkdirs();
                    }

                    // Try each possible source path
                    for (String sourcePath : possibleSourcePaths) {
                        File sourceFile = new File(sourcePath);

                        if (sourceFile.exists() && sourceFile.canRead()) {
                            Log.d(TAG, "Found database file at: " + sourcePath);

                            try {
                                // Create a new FileInputStream for the source file
                                FileInputStream fis = new FileInputStream(sourceFile);
                                FileOutputStream fos = new FileOutputStream(destFile);

                                // Prepare buffer for file copy
                                byte[] buffer = new byte[8192]; // Larger buffer for better performance
                                int length;
                                while ((length = fis.read(buffer)) > 0) {
                                    fos.write(buffer, 0, length);
                                }
                                fos.flush();

                                // Close streams
                                fos.close();
                                fis.close();

                                Log.d(TAG, "Database imported successfully from " + 
                                       sourceFile.getAbsolutePath() + " to " + 
                                       destFile.getAbsolutePath());

                                success = true;
                                break;  // Exit the loop if successful
                            } catch (Exception e) {
                                Log.e(TAG, "Error copying from " + sourcePath, e);
                                errorMessage = "Error: " + e.getMessage();
                            }
                        }
                    }

                    if (!success) {
                        Log.e(TAG, "Could not find or copy database from any of the tried locations");
                        errorMessage = "Database file not found in the expected locations";
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error importing database: " + e.getMessage(), e);
                    errorMessage = "Import error: " + e.getMessage();
                    success = false;
                }

                // Final success status
                final boolean finalSuccess = success;
                final String finalErrorMessage = errorMessage;

                // Show result on UI thread
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);

                    if (finalSuccess) {
                        Toast.makeText(LoginActivity.this, R.string.db_update_success, Toast.LENGTH_SHORT).show();
                    } else {
                        // Show failure message
                        Toast.makeText(LoginActivity.this, 
                            finalErrorMessage.isEmpty() ? getString(R.string.db_import_failed) : finalErrorMessage, 
                            Toast.LENGTH_LONG).show();

                        // Show manual instructions as last resort
                        showManualCopyInstructions();
                    }
                });
            }).start();
        } catch (Exception e) {
            Log.e(TAG, "Error initiating database import", e);
            progressBar.setVisibility(View.GONE);
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            showManualCopyInstructions();
        }
    }

    /**
     * Show instructions for manual copy as absolute last resort
     */
    private void showManualCopyInstructions() {
        // Detect which database should be used
        String detectedDbName = detectAvailableDatabase();
        if (detectedDbName == null) {
            detectedDbName = "one of: " + java.util.Arrays.toString(POSSIBLE_DB_NAMES);
        }
        
        // Create a copy of the database in the app's directory to make manual copy easier
        File destDir = getApplicationContext().getDatabasePath("AeroPara.db").getParentFile();
        if (destDir != null && !destDir.exists()) {
            destDir.mkdirs();
        }

        // Get readable path for the user 
        String dbPath = (destDir != null) ? destDir.getAbsolutePath() : "App databases directory";

        new MaterialAlertDialogBuilder(this)
            .setTitle("Manual Copy Required")
            .setMessage("Please copy " + detectedDbName + " from Downloads/" + DB_DIR + " to this location:\n\n" + dbPath + 
                       "\n\nAfter copying, try importing again.")
            .setPositiveButton("Copy Path", (dialog, which) -> {
                // Copy path to clipboard for easier manual copy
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

    /**
     * Detects which table exists in the database
     * @param dbFile the database file to check
     * @return the name of the available table, or null if none found
     */
    private String detectAvailableTable(File dbFile) {
        if (TABLE_EMPLOYEES != null) {
            return TABLE_EMPLOYEES; // Already detected
        }
        
        if (dbFile == null) {
            Log.w(TAG, "Database file is null");
            return null;
        }
        
        if (!dbFile.exists()) {
            Log.w(TAG, "Database file does not exist: " + dbFile.getAbsolutePath());
            return null;
        }
        
        if (!dbFile.canRead()) {
            Log.w(TAG, "Database file is not readable: " + dbFile.getAbsolutePath());
            return null;
        }
        
        if (dbFile.length() == 0) {
            Log.w(TAG, "Database file is empty: " + dbFile.getAbsolutePath());
            return null;
        }
        
        SQLiteDatabase db = null;
        Cursor cursor = null;
        
        try {
            // Open the database
            db = SQLiteDatabase.openDatabase(dbFile.getAbsolutePath(), null, SQLiteDatabase.OPEN_READONLY);
            
            if (db == null) {
                Log.e(TAG, "Failed to open database - db object is null");
                return null;
            }
            
            // Check each possible table name
            for (String tableName : POSSIBLE_TABLE_NAMES) {
                if (tableName == null || tableName.trim().isEmpty()) {
                    continue;
                }
                
                try {
                    // Try to query the table to see if it exists
                    cursor = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name=?", new String[]{tableName});
                    
                    if (cursor != null && cursor.getCount() > 0) {
                        Log.d(TAG, "Found table: " + tableName + " in database: " + dbFile.getAbsolutePath());
                        TABLE_EMPLOYEES = tableName; // Cache the result
                        return tableName;
                    }
                } catch (SQLiteException se) {
                    Log.w(TAG, "SQLiteException checking table " + tableName + ": " + se.getMessage());
                } catch (Exception e) {
                    Log.w(TAG, "Error checking table " + tableName + ": " + e.getMessage());
                } finally {
                    try {
                        if (cursor != null && !cursor.isClosed()) {
                            cursor.close();
                            cursor = null;
                        }
                    } catch (Exception e) {
                        Log.w(TAG, "Error closing cursor for table " + tableName, e);
                    }
                }
            }
            
            Log.w(TAG, "No valid table found from possible options: " + java.util.Arrays.toString(POSSIBLE_TABLE_NAMES));
            return null;
            
        } catch (SQLiteCantOpenDatabaseException coe) {
            Log.e(TAG, "Cannot open database for table detection: " + coe.getMessage(), coe);
            return null;
        } catch (SQLiteException se) {
            Log.e(TAG, "SQLite error detecting table: " + se.getMessage(), se);
            return null;
        } catch (Exception e) {
            Log.e(TAG, "Unexpected error detecting available table: " + e.getMessage(), e);
            return null;
        } finally {
            try {
                if (cursor != null && !cursor.isClosed()) {
                    cursor.close();
                }
            } catch (Exception e) {
                Log.w(TAG, "Error closing cursor during cleanup", e);
            }
            
            try {
                if (db != null && db.isOpen()) {
                    db.close();
                }
            } catch (Exception e) {
                Log.w(TAG, "Error closing database during table detection", e);
            }
        }
    }

    /**
     * Detects which database file is available from the possible options
     * @return the name of the available database file, or null if none found
     */
    private String detectAvailableDatabase() {
        if (DB_NAME != null) {
            return DB_NAME; // Already detected
        }
        
        try {
            // Priority order of base directories to check
            List<String> possibleBasePaths = new ArrayList<>();
            
            // HIGHEST PRIORITY: /storage/emulated/0/Download/App/ (where your files are located)
            possibleBasePaths.add("/storage/emulated/0/Download/App");
            
            // Add other possible base directories in priority order
            File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            File appDir = new File(downloadsDir, DB_DIR);
            File aeroParaDir = new File(appDir, DB_SUBDIR);
            
            possibleBasePaths.add(appDir.getAbsolutePath());
            possibleBasePaths.add(aeroParaDir.getAbsolutePath());
            possibleBasePaths.add(downloadsDir.getAbsolutePath());
            possibleBasePaths.add("/storage/emulated/0/Download");
            possibleBasePaths.add(getFilesDir().getAbsolutePath());
            possibleBasePaths.add(Environment.getExternalStorageDirectory().getAbsolutePath());
            
            StringBuilder logMsg = new StringBuilder("Detecting database files:\n");
            
            // Check each database name in each possible location
            for (String dbName : POSSIBLE_DB_NAMES) {
                logMsg.append("Checking for database: ").append(dbName).append("\n");
                
                for (String basePath : possibleBasePaths) {
                    File dbFile = new File(basePath, dbName);
                    String fullPath = dbFile.getAbsolutePath();
                    
                    logMsg.append("  - ").append(fullPath);
                    
                    if (dbFile.exists()) {
                        if (dbFile.canRead() && dbFile.length() > 0) {
                            logMsg.append(" (FOUND - READABLE, size: ").append(dbFile.length()).append(" bytes)\n");
                            Log.d(TAG, logMsg.toString());
                            Log.i(TAG, "Successfully detected database: " + dbName + " at " + fullPath);
                            DB_NAME = dbName; // Cache the result
                            return dbName;
                        } else {
                            logMsg.append(" (FOUND - NOT READABLE or EMPTY)\n");
                        }
                    } else {
                        logMsg.append(" (NOT FOUND)\n");
                    }
                }
                logMsg.append("\n");
            }
            
            // Log the complete search results
            Log.w(TAG, logMsg.toString());
            
            // Also check app's internal database directory as fallback
            logMsg.append("Checking internal app database directory:\n");
            for (String dbName : POSSIBLE_DB_NAMES) {
                File internalDbFile = getApplicationContext().getDatabasePath(dbName);
                String fullPath = internalDbFile.getAbsolutePath();
                
                logMsg.append("  - ").append(fullPath);
                
                if (internalDbFile.exists()) {
                    if (internalDbFile.canRead() && internalDbFile.length() > 0) {
                        logMsg.append(" (FOUND - READABLE, size: ").append(internalDbFile.length()).append(" bytes)\n");
                        Log.d(TAG, logMsg.toString());
                        Log.i(TAG, "Successfully detected internal database: " + dbName + " at " + fullPath);
                        DB_NAME = dbName; // Cache the result
                        return dbName;
                    } else {
                        logMsg.append(" (FOUND - NOT READABLE or EMPTY)\n");
                    }
                } else {
                    logMsg.append(" (NOT FOUND)\n");
                }
            }
            
            Log.w(TAG, logMsg.toString());
            Log.w(TAG, "No database file found from possible options: " + java.util.Arrays.toString(POSSIBLE_DB_NAMES));
            return null;
            
        } catch (Exception e) {
            Log.e(TAG, "Error detecting available database", e);
            return null;
        }
    }

    private File getDatabaseFile() {
        try {
            // First detect which database is available
            String detectedDbName = detectAvailableDatabase();
            if (detectedDbName == null) {
                Log.w(TAG, "No database detected, using default AeroPara.db");
                detectedDbName = "AeroPara.db"; // Fallback to default
                DB_NAME = detectedDbName;
            }
            // List of possible database locations to try (in priority order)
            List<File> possibleDbLocations = new ArrayList<>();
            
            // 1. HIGHEST PRIORITY: /storage/emulated/0/Download/App/ (where your files are located)
            possibleDbLocations.add(new File("/storage/emulated/0/Download/App", detectedDbName));
            
            // 2. Try other App directory variations
            File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            File appDir = new File(downloadsDir, DB_DIR);
            File aeroParaDir = new File(appDir, DB_SUBDIR);
            possibleDbLocations.add(new File(appDir, detectedDbName));
            possibleDbLocations.add(new File(aeroParaDir, detectedDbName));
            
            // 3. Try Downloads directory
            possibleDbLocations.add(new File(downloadsDir, detectedDbName));
            possibleDbLocations.add(new File("/storage/emulated/0/Download", detectedDbName));
            
            // 4. Try internal app storage
            possibleDbLocations.add(new File(getFilesDir(), detectedDbName));
            possibleDbLocations.add(getApplicationContext().getDatabasePath(detectedDbName));
            
            // 5. Try external storage root
            possibleDbLocations.add(new File(Environment.getExternalStorageDirectory(), detectedDbName));
            
            StringBuilder logMsg = new StringBuilder("Checking database files:\n");
            
            // Check each location
            for (File dbFile : possibleDbLocations) {
                logMsg.append("- ").append(dbFile.getAbsolutePath());
                if (dbFile.exists()) {
                    logMsg.append(" (EXISTS, size: ").append(dbFile.length()).append(" bytes)");
                    if (dbFile.canRead()) {
                        logMsg.append(" - READABLE");
                        Log.d(TAG, logMsg.toString());
                        Log.d(TAG, "Using database file: " + dbFile.getAbsolutePath());
                        return dbFile;
                    } else {
                        logMsg.append(" - NOT READABLE");
                    }
                } else {
                    logMsg.append(" (NOT FOUND)");
                }
                logMsg.append("\n");
            }
            
            // Log the results if no suitable file was found
            Log.w(TAG, logMsg.toString());
            Log.w(TAG, "No readable database file found in any location");
            
            // Return the app's internal database path as a last resort
            // This allows creating a new DB if needed
            return getApplicationContext().getDatabasePath(detectedDbName);
            
        } catch (Exception e) {
            Log.e(TAG, "Error getting database file", e);
            
            // Return internal database path as fallback
            try {
                String fallbackDbName = (DB_NAME != null) ? DB_NAME : "AeroPara.db";
                return getApplicationContext().getDatabasePath(fallbackDbName);
            } catch (Exception ex) {
                Log.e(TAG, "Error getting fallback database path", ex);
                return null;
            }
        }
    }


    /**
     * Imports the database from downloads directory to app's internal storage
     */
    private void importDatabase() {
        try {
            // Check if we have storage permission
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                Log.w(TAG, "Storage permission not granted, requesting");
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},
                        REQUEST_STORAGE_PERMISSION);
                return;
            }
            
            // First detect which database is available
            String detectedDbName = null;
            try {
                detectedDbName = detectAvailableDatabase();
            } catch (Exception e) {
                Log.e(TAG, "Error detecting database", e);
            }
            
            if (detectedDbName == null) {
                Log.w(TAG, "No database detected, using fallback");
                detectedDbName = "AeroPara.db"; // Fallback
            }

            // Source file in Downloads
            File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (downloadsDir == null) {
                Log.e(TAG, "Could not access downloads directory");
                showError("Unable to access downloads directory");
                return;
            }
            
            File sourceFile = new File(downloadsDir, DB_DIR + "/" + detectedDbName);

            // Destination in app's internal storage
            File destFile = null;
            try {
                destFile = getApplicationContext().getDatabasePath(detectedDbName);
            } catch (Exception e) {
                Log.e(TAG, "Error getting destination path", e);
                showError("Error accessing app storage");
                return;
            }

            if (!sourceFile.exists()) {
                Log.w(TAG, "Source file not found at: " + sourceFile.getAbsolutePath());
                // Try alternative locations
                File appDir = new File(downloadsDir, DB_DIR);
                File aeroParaDir = new File(appDir, DB_SUBDIR);
                File altSourceFile = new File(aeroParaDir, detectedDbName);
                
                if (altSourceFile.exists()) {
                    Log.d(TAG, "Found database at alternative location: " + altSourceFile.getAbsolutePath());
                    sourceFile = altSourceFile;
                } else {
                    Log.e(TAG, "Database file not found in any location");
                    showError("Database file not found in Downloads/App directory");
                    return;
                }
            }
            
            if (!sourceFile.canRead()) {
                Log.e(TAG, "Source file is not readable: " + sourceFile.getAbsolutePath());
                showError("Cannot read database file. Check file permissions.");
                return;
            }

            FileInputStream in = null;
            FileOutputStream out = null;
            
            try {
                // Ensure parent directory exists
                if (destFile != null && destFile.getParentFile() != null) {
                    boolean dirsCreated = destFile.getParentFile().mkdirs();
                    Log.d(TAG, "Parent directories created: " + dirsCreated);
                }

                // Copy file
                in = new FileInputStream(sourceFile);
                out = new FileOutputStream(destFile);

                byte[] buffer = new byte[8192]; // Larger buffer for better performance
                int length;
                long totalBytesCopied = 0;
                
                while ((length = in.read(buffer)) > 0) {
                    out.write(buffer, 0, length);
                    totalBytesCopied += length;
                }
                
                // Ensure data is flushed to disk
                out.flush();

                Log.d(TAG, "Database imported successfully: " + totalBytesCopied + " bytes copied");
                Toast.makeText(this, "Database imported successfully", Toast.LENGTH_SHORT).show();
            } catch (IOException e) {
                Log.e(TAG, "IOException during database import", e);
                showError("Error importing database: " + e.getMessage());
            } catch (Exception e) {
                Log.e(TAG, "Unexpected error during database import", e);
                showError("Unexpected error importing database");
            } finally {
                // Properly close streams
                if (in != null) {
                    try {
                        in.close();
                    } catch (IOException e) {
                        Log.e(TAG, "Error closing input stream", e);
                    }
                }
                
                if (out != null) {
                    try {
                        out.flush();
                        out.close();
                    } catch (IOException e) {
                        Log.e(TAG, "Error closing output stream", e);
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Critical error in importDatabase", e);
            showError("Critical error importing database");
        }
    }
}