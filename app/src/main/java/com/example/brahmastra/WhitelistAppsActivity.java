package com.example.brahmastra;

import android.content.Context;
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
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class WhitelistAppsActivity extends AppCompatActivity {
    
    private static final String TAG = "WhitelistAppsActivity";
    private static final String PREF_NAME = "BrahmastraPrefs";
    private static final String KEY_WHITELISTED_APPS = "whitelisted_apps";
    
    private RecyclerView recyclerViewApps;
    private AppListAdapter adapter;
    private TextInputEditText editTextSearch;
    private MaterialButton buttonSave;
    private MaterialButton buttonSelectAllApps;
    private MaterialButton buttonClearAllApps;
    private SwitchMaterial switchShowAllAppsWhitelist;
    private TextView textSelectedAppsCount;
    private ProgressBar progressBar;
    
    private List<AppInfo> allApps = new ArrayList<>();
    private List<AppInfo> filteredApps = new ArrayList<>();
    private Set<String> whitelistedPackages = new HashSet<>();
    private ExecutorService executor = Executors.newSingleThreadExecutor();
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_whitelist_apps);
        
        initViews();
        setupToolbar();
        loadWhitelistedApps();
        setupRecyclerView();
        setupSearchFilter();
        setupSaveButton();
        loadInstalledApps();
    }
    
    private void initViews() {
        recyclerViewApps = findViewById(R.id.recyclerViewApps);
        editTextSearch = findViewById(R.id.editTextSearch);
        buttonSave = findViewById(R.id.buttonSaveWhitelist);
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
                prefs.edit().putBoolean(AppConfig.KEY_SHOW_ALL_APPS, isChecked).apply();
                updateSelectedCountLabel();
            });
        }
        if (buttonSelectAllApps != null) {
            buttonSelectAllApps.setOnClickListener(v -> {
                for (AppInfo app : filteredApps) {
                    whitelistedPackages.add(app.packageName);
                }
                if (adapter != null) adapter.notifyDataSetChanged();
                updateSelectedCountLabel();
            });
        }
        if (buttonClearAllApps != null) {
            buttonClearAllApps.setOnClickListener(v -> {
                whitelistedPackages.clear();
                if (adapter != null) adapter.notifyDataSetChanged();
                updateSelectedCountLabel();
            });
        }
    }

    private void updateSelectedCountLabel() {
        if (textSelectedAppsCount == null) return;
        boolean showAll = switchShowAllAppsWhitelist != null && switchShowAllAppsWhitelist.isChecked();
        if (showAll) {
            textSelectedAppsCount.setText("Showing ALL installed apps (" + allApps.size() + " available)");
        } else {
            textSelectedAppsCount.setText(whitelistedPackages.size() + " apps selected to show");
        }
    }
    
    private void setupToolbar() {
        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowTitleEnabled(false);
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
    }
    
    private void setupSearchFilter() {
        editTextSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                filterApps(s.toString());
            }
            
            @Override
            public void afterTextChanged(Editable s) {}
        });
    }
    
    private void setupSaveButton() {
        buttonSave.setOnClickListener(v -> saveWhitelist());
    }
    
    private void loadInstalledApps() {
        progressBar.setVisibility(View.VISIBLE);
        
        executor.execute(() -> {
            try {
                PackageManager pm = getPackageManager();
                android.content.Intent launcherIntent = new android.content.Intent(android.content.Intent.ACTION_MAIN);
                launcherIntent.addCategory(android.content.Intent.CATEGORY_LAUNCHER);
                List<android.content.pm.ResolveInfo> resolveInfos = pm.queryIntentActivities(launcherIntent, 0);
                List<AppInfo> apps = new ArrayList<>();
                Set<String> seenPackages = new HashSet<>();

                for (android.content.pm.ResolveInfo ri : resolveInfos) {
                    if (ri.activityInfo == null) continue;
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

                // Sort selected apps first, then alphabetically
                Collections.sort(apps, (a, b) -> {
                    boolean aSel = whitelistedPackages.contains(a.packageName);
                    boolean bSel = whitelistedPackages.contains(b.packageName);
                    if (aSel != bSel) return aSel ? -1 : 1;
                    return a.appName.compareToIgnoreCase(b.appName);
                });

                runOnUiThread(() -> {
                    allApps.clear();
                    allApps.addAll(apps);
                    filterApps("");
                    updateSelectedCountLabel();
                    progressBar.setVisibility(View.GONE);
                });
                
            } catch (Exception e) {
                Log.e(TAG, "Error loading installed apps", e);
                runOnUiThread(() -> {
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
                if (app.appName.toLowerCase().contains(lowerQuery) || 
                    app.packageName.toLowerCase().contains(lowerQuery)) {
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
            SharedPreferences.Editor editor = prefs.edit();
            // FIX: Create new immutable copy for storage to prevent modification issues
            Set<String> immutableCopy = new HashSet<>(whitelistedPackages);
            editor.putStringSet(KEY_WHITELISTED_APPS, immutableCopy);
            editor.apply();
            
            Toast.makeText(this, R.string.whitelist_saved, Toast.LENGTH_SHORT).show();
            Log.d(TAG, "Whitelist saved with " + whitelistedPackages.size() + " apps");
        } catch (Exception e) {
            Log.e(TAG, "Error saving whitelist", e);
            Toast.makeText(this, R.string.whitelist_save_failed, Toast.LENGTH_LONG).show();
        }
    }
    
    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (executor != null && !executor.isShutdown()) {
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
        private List<AppInfo> apps;
        private Set<String> whitelistedPackages;
        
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
            AppInfo app = apps.get(position);
            holder.bind(app);
        }
        
        @Override
        public int getItemCount() {
            return apps.size();
        }
        
        class AppViewHolder extends RecyclerView.ViewHolder {
            ImageView imageViewIcon;
            TextView textViewAppName;
            TextView textViewPackageName;
            SwitchMaterial switchWhitelist;
            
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
                com.example.brahmastra.utils.UiPolishUtils.applySquircleClip(imageViewIcon, 12f);
                
                // Set switch state without triggering listener
                switchWhitelist.setOnCheckedChangeListener(null);
                switchWhitelist.setChecked(whitelistedPackages.contains(app.packageName));
                
                // Set up the switch listener
                switchWhitelist.setOnCheckedChangeListener((buttonView, isChecked) -> {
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
    
    /**
     * Get whitelisted apps from SharedPreferences
     */
    public static Set<String> getWhitelistedApps(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        Set<String> whitelist = prefs.getStringSet(KEY_WHITELISTED_APPS, new HashSet<>());
        return whitelist != null ? new HashSet<>(whitelist) : new HashSet<>();
    }
    
    /**
     * Get the SharedPreferences key for whitelisted apps
     */
    public static String getWhitelistKey() {
        return KEY_WHITELISTED_APPS;
    }
}