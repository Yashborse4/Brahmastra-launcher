package com.example.brahmastra;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;
import com.example.brahmastra.utils.IconShapeHelper;
import com.example.brahmastra.utils.UiPolishUtils;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class WhitelistAppsActivity extends BaseKioskActivity {

    private static final String TAG = "WhitelistAppsActivity";
    private static final String PREF_NAME = AppConfig.PREF_NAME;
    private static final String KEY_WHITELISTED_APPS = AppConfig.KEY_WHITELISTED_APPS;

    private RecyclerView recyclerViewApps;
    private AppListAdapter adapter;
    private TextInputEditText editTextSearch;
    private ExtendedFloatingActionButton fabSaveWhitelist;
    private MaterialButton buttonSelectAllApps;
    private MaterialButton buttonClearAllApps;
    private MaterialSwitch switchShowAllAppsWhitelist;
    private TextView textSelectedAppsCount;
    private CircularProgressIndicator progressBar;

    private final List<AppInfo> allApps = new ArrayList<>();
    private final List<AppInfo> filteredApps = new ArrayList<>();
    private Set<String> whitelistedPackages = new HashSet<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiPolishUtils.enableEdgeToEdge(this);
        if (!enforceAdminAccess()) {
            return;
        }
        setContentView(R.layout.activity_whitelist_apps);

        initViews();
        applyEdgeToEdgeInsets();
        setupToolbar();
        loadWhitelistedApps();
        setupRecyclerView();
        setupSearchFilter();
        setupSaveButton();
        loadInstalledApps();
    }

    @Override
    protected void onResumeKiosk() {
        enforceAdminAccess();
    }

    private boolean enforceAdminAccess() {
        if (sessionManager != null && !sessionManager.validateSessionAndLogoutIfExpired(this)) {
            return false;
        }
        if (sessionManager == null || !sessionManager.isAdmin()) {
            Toast.makeText(this, "Admin privileges required", Toast.LENGTH_SHORT).show();
            authorizeKioskExit();
            Intent intent = new Intent(this, ModernLauncherActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
            return false;
        }
        return true;
    }

    private void initViews() {
        recyclerViewApps = findViewById(R.id.recyclerViewApps);
        editTextSearch = findViewById(R.id.editTextSearch);
        fabSaveWhitelist = findViewById(R.id.fabSaveWhitelist);
        buttonSelectAllApps = findViewById(R.id.buttonSelectAllApps);
        buttonClearAllApps = findViewById(R.id.buttonClearAllApps);
        switchShowAllAppsWhitelist = findViewById(R.id.switchShowAllAppsWhitelist);
        textSelectedAppsCount = findViewById(R.id.textSelectedAppsCount);
        progressBar = findViewById(R.id.progressBar);

        SharedPreferences prefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
        if (switchShowAllAppsWhitelist != null) {
            boolean showAll = prefs.getBoolean(AppConfig.KEY_SHOW_ALL_APPS, false);
            switchShowAllAppsWhitelist.setChecked(showAll);
            switchShowAllAppsWhitelist.setOnCheckedChangeListener((buttonView, isChecked) -> {
                UiPolishUtils.performTapHaptic(buttonView);
                prefs.edit().putBoolean(AppConfig.KEY_SHOW_ALL_APPS, isChecked).apply();
                final boolean showAllNow = isChecked;
                final Context appCtx = getApplicationContext();
                executor.execute(() -> {
                    com.example.brahmastra.managers.KioskAppEnforcer.syncDeviceOwnerSuspension(appCtx);
                    if (!showAllNow) {
                        com.example.brahmastra.managers.KioskAppEnforcer.killAllDisallowedBackgroundApps(appCtx);
                    }
                });
                sendRefreshBroadcast();
                updateSelectedCountLabel();
            });
        }
        if (buttonSelectAllApps != null) {
            buttonSelectAllApps.setOnClickListener(v -> {
                UiPolishUtils.performTapHaptic(v);
                for (AppInfo app : allApps) {
                    whitelistedPackages.add(app.packageName);
                }
                if (adapter != null) adapter.notifyDataSetChanged();
                updateSelectedCountLabel();
            });
        }
        if (buttonClearAllApps != null) {
            buttonClearAllApps.setOnClickListener(v -> {
                UiPolishUtils.performTapHaptic(v);
                whitelistedPackages.clear();
                if (adapter != null) adapter.notifyDataSetChanged();
                updateSelectedCountLabel();
            });
        }
    }

    private void applyEdgeToEdgeInsets() {
        View root = findViewById(R.id.whitelistRoot);
        AppBarLayout appBar = findViewById(R.id.whitelistAppBar);
        if (root == null || appBar == null) {
            return;
        }
        final int baseRecyclerBottom = recyclerViewApps.getPaddingBottom();
        final int baseFabMargin = (int) (16 * getResources().getDisplayMetrics().density);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            appBar.setPadding(bars.left, bars.top, bars.right, 0);
            recyclerViewApps.setPadding(
                    recyclerViewApps.getPaddingLeft(),
                    recyclerViewApps.getPaddingTop(),
                    recyclerViewApps.getPaddingRight(),
                    baseRecyclerBottom + bars.bottom
            );
            if (fabSaveWhitelist != null && fabSaveWhitelist.getLayoutParams() instanceof CoordinatorLayout.LayoutParams) {
                CoordinatorLayout.LayoutParams lp = (CoordinatorLayout.LayoutParams) fabSaveWhitelist.getLayoutParams();
                lp.bottomMargin = baseFabMargin + bars.bottom;
                lp.rightMargin = baseFabMargin + bars.right;
                fabSaveWhitelist.setLayoutParams(lp);
            }
            return insets;
        });
    }

    private void updateSelectedCountLabel() {
        if (textSelectedAppsCount == null) return;
        boolean showAll = switchShowAllAppsWhitelist != null && switchShowAllAppsWhitelist.isChecked();
        if (showAll) {
            textSelectedAppsCount.setText("Showing ALL (" + allApps.size() + ")");
        } else {
            int visibleSelected = 0;
            for (AppInfo app : allApps) {
                if (whitelistedPackages.contains(app.packageName)) {
                    visibleSelected++;
                }
            }
            textSelectedAppsCount.setText(visibleSelected == 1 ? "1 app selected" : visibleSelected + " apps selected");
        }
    }

    private void setupToolbar() {
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowTitleEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());
    }

    private void loadWhitelistedApps() {
        SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
        Set<String> savedSet = prefs.getStringSet(KEY_WHITELISTED_APPS, null);
        if (savedSet == null) {
            whitelistedPackages = new HashSet<>();
            Collections.addAll(whitelistedPackages, AppConfig.ALLOWED_PACKAGES);
        } else {
            whitelistedPackages = new HashSet<>(savedSet);
        }
        updateSelectedCountLabel();
        Log.d(TAG, "Loaded " + whitelistedPackages.size() + " whitelisted apps");
    }

    private void setupRecyclerView() {
        adapter = new AppListAdapter(filteredApps, whitelistedPackages);
        recyclerViewApps.setLayoutManager(new LinearLayoutManager(this));
        recyclerViewApps.setAdapter(adapter);
        recyclerViewApps.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (fabSaveWhitelist == null) return;
                if (dy > 8 && fabSaveWhitelist.isExtended()) {
                    fabSaveWhitelist.shrink();
                } else if (dy < -8 && !fabSaveWhitelist.isExtended()) {
                    fabSaveWhitelist.extend();
                }
            }
        });
    }

    private void setupSearchFilter() {
        editTextSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                filterApps(s != null ? s.toString() : "");
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    private void setupSaveButton() {
        if (fabSaveWhitelist != null) {
            fabSaveWhitelist.setOnClickListener(v -> {
                UiPolishUtils.performTapHaptic(v);
                saveWhitelist();
            });
        }
    }

    private void loadInstalledApps() {
        progressBar.setVisibility(View.VISIBLE);

        executor.execute(() -> {
            try {
                PackageManager pm = getPackageManager();
                Intent launcherIntent = new Intent(Intent.ACTION_MAIN);
                launcherIntent.addCategory(Intent.CATEGORY_LAUNCHER);
                List<android.content.pm.ResolveInfo> resolveInfos = pm.queryIntentActivities(launcherIntent, 0);
                List<AppInfo> apps = new ArrayList<>();
                Set<String> seenPackages = new HashSet<>();

                for (android.content.pm.ResolveInfo ri : resolveInfos) {
                    if (ri.activityInfo == null) continue;
                    if (!ri.activityInfo.enabled
                            || (ri.activityInfo.applicationInfo != null && !ri.activityInfo.applicationInfo.enabled)) {
                        continue;
                    }
                    String pkg = ri.activityInfo.packageName;
                    if (pkg.equals(getPackageName()) || seenPackages.contains(pkg)) {
                        continue;
                    }
                    seenPackages.add(pkg);
                    try {
                        String appName = ri.loadLabel(pm).toString();
                        Drawable icon = ri.loadIcon(pm);
                        apps.add(new AppInfo(appName, pkg, icon));
                    } catch (Exception e) {
                        Log.w(TAG, "Error loading app info for " + pkg, e);
                    }
                }

                // Also include ACTION_MAIN-only packages (matching launcher fallback)
                Intent mainOnlyIntent = new Intent(Intent.ACTION_MAIN);
                List<android.content.pm.ResolveInfo> mainResolveInfos = pm.queryIntentActivities(mainOnlyIntent, 0);
                for (android.content.pm.ResolveInfo ri : mainResolveInfos) {
                    if (ri.activityInfo == null || !ri.activityInfo.enabled) continue;
                    if (ri.activityInfo.applicationInfo != null && !ri.activityInfo.applicationInfo.enabled) continue;
                    String pkg = ri.activityInfo.packageName;
                    if (pkg.equals(getPackageName()) || seenPackages.contains(pkg)) {
                        continue;
                    }
                    seenPackages.add(pkg);
                    try {
                        String appName = ri.loadLabel(pm).toString();
                        Drawable icon = ri.loadIcon(pm);
                        apps.add(new AppInfo(appName, pkg, icon));
                    } catch (Exception e) {
                        Log.w(TAG, "Error loading ACTION_MAIN app info for " + pkg, e);
                    }
                }

                // Sort selected apps first, then alphabetically
                Collections.sort(apps, (a, b) -> {
                    boolean aSel = whitelistedPackages.contains(a.packageName);
                    boolean bSel = whitelistedPackages.contains(b.packageName);
                    if (aSel != bSel) return aSel ? -1 : 1;
                    return a.appName.compareToIgnoreCase(b.appName);
                });

                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    allApps.clear();
                    allApps.addAll(apps);
                    String currentQuery = editTextSearch != null && editTextSearch.getText() != null
                            ? editTextSearch.getText().toString()
                            : "";
                    filterApps(currentQuery);
                    updateSelectedCountLabel();
                    progressBar.setVisibility(View.GONE);
                });

            } catch (Exception e) {
                Log.e(TAG, "Error loading installed apps", e);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(this, "Error loading apps: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private boolean isSystemApp(PackageInfo packageInfo) {
        return (packageInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
    }

    private void filterApps(String query) {
        filteredApps.clear();

        if (query.isEmpty()) {
            filteredApps.addAll(allApps);
        } else {
            String lowerQuery = query.toLowerCase();
            for (AppInfo app : allApps) {
                if (app.appName.toLowerCase().contains(lowerQuery)
                        || app.packageName.toLowerCase().contains(lowerQuery)) {
                    filteredApps.add(app);
                }
            }
        }

        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    private void saveWhitelist() {
        try {
            SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
            Set<String> cleanCopy = new HashSet<>();
            for (String pkg : whitelistedPackages) {
                if (pkg != null && !pkg.trim().isEmpty()) {
                    cleanCopy.add(pkg.trim());
                }
            }
            List<String> sorted = new ArrayList<>(cleanCopy);
            Collections.sort(sorted);
            String csv = android.text.TextUtils.join(",", sorted);

            prefs.edit()
                    .putStringSet(KEY_WHITELISTED_APPS, cleanCopy)
                    .putString("whitelisted_apps_csv", csv)
                    .putBoolean("whitelist_initialized", true)
                    .apply();

            final Context appCtx = getApplicationContext();
            final boolean showAllNow = AppConfig.isShowAllAppsEnabled(appCtx);
            executor.execute(() -> {
                com.example.brahmastra.managers.KioskAppEnforcer.syncDeviceOwnerSuspension(appCtx);
                if (!showAllNow) {
                    com.example.brahmastra.managers.KioskAppEnforcer.killAllDisallowedBackgroundApps(appCtx);
                }
            });
            sendRefreshBroadcast();

            Toast.makeText(this, R.string.whitelist_saved, Toast.LENGTH_SHORT).show();
            Log.d(TAG, "Whitelist saved with " + cleanCopy.size() + " apps");
        } catch (Exception e) {
            Log.e(TAG, "Error saving whitelist", e);
            Toast.makeText(this, R.string.whitelist_save_failed, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (!executor.isShutdown()) {
            executor.shutdown();
        }
    }

    public static class AppInfo {
        public final String appName;
        public final String packageName;
        public final Drawable icon;

        public AppInfo(String appName, String packageName, Drawable icon) {
            this.appName = appName;
            this.packageName = packageName;
            this.icon = icon;
        }
    }

    private class AppListAdapter extends RecyclerView.Adapter<AppListAdapter.AppViewHolder> {
        private final List<AppInfo> apps;
        private final Set<String> whitelistedPackages;

        public AppListAdapter(List<AppInfo> apps, Set<String> whitelistedPackages) {
            this.apps = apps;
            this.whitelistedPackages = whitelistedPackages;
        }

        @NonNull
        @Override
        public AppViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_whitelist_app, parent, false);
            return new AppViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull AppViewHolder holder, int position) {
            holder.bind(apps.get(position));
        }

        @Override
        public int getItemCount() {
            return apps.size();
        }

        class AppViewHolder extends RecyclerView.ViewHolder {
            final ImageView imageViewIcon;
            final TextView textViewAppName;
            final TextView textViewPackageName;
            final MaterialSwitch switchWhitelist;

            public AppViewHolder(@NonNull View itemView) {
                super(itemView);
                imageViewIcon = itemView.findViewById(R.id.imageViewIcon);
                textViewAppName = itemView.findViewById(R.id.textViewAppName);
                textViewPackageName = itemView.findViewById(R.id.textViewPackageName);
                switchWhitelist = itemView.findViewById(R.id.switchWhitelist);
            }

            public void bind(AppInfo app) {
                textViewAppName.setText(app.appName);
                textViewPackageName.setText(app.packageName);
                imageViewIcon.setImageDrawable(app.icon);
                IconShapeHelper.applyIconShape(imageViewIcon);

                switchWhitelist.setOnCheckedChangeListener(null);
                switchWhitelist.setChecked(whitelistedPackages.contains(app.packageName));

                switchWhitelist.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    UiPolishUtils.performTapHaptic(buttonView);
                    if (isChecked) {
                        whitelistedPackages.add(app.packageName);
                    } else {
                        whitelistedPackages.remove(app.packageName);
                    }
                    updateSelectedCountLabel();
                });
                itemView.setOnClickListener(v -> switchWhitelist.toggle());
            }
        }
    }

    private void sendRefreshBroadcast() {
        try {
            Intent intent = new Intent(AppConfig.ACTION_REFRESH_APP_LIST);
            intent.setPackage(getPackageName());
            sendBroadcast(intent);
        } catch (Exception e) {
            Log.w(TAG, "Failed to send refresh broadcast", e);
        }
    }

    public static Set<String> getWhitelistedApps(Context context) {
        return AppConfig.getEffectiveAllowedPackages(context);
    }

    public static String getWhitelistKey() {
        return KEY_WHITELISTED_APPS;
    }
}
