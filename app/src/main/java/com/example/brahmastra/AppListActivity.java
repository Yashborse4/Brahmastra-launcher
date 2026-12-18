package com.example.brahmastra;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.brahmastra.adapters.AppAdapter;
import com.example.brahmastra.models.AppInfo;

import java.util.ArrayList;
import java.util.List;

public class AppListActivity extends AppCompatActivity implements AppAdapter.OnAppClickListener {
    private static final String TAG = "AppListActivity";
    private RecyclerView recyclerView;
    private ProgressBar progressBar;
    private TextView emptyView;
    private AppAdapter adapter;
    private List<AppInfo> appList;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_app_list);

        try {
            recyclerView = findViewById(R.id.recyclerViewApps);
            progressBar = findViewById(R.id.progressBar);
            emptyView = findViewById(R.id.emptyView);
            
            if (emptyView != null) {
                emptyView.setText(R.string.no_apps_found);
            }

            // Setup RecyclerView
            if (recyclerView != null) {
                recyclerView.setLayoutManager(new GridLayoutManager(this, 3));
                appList = new ArrayList<>();
                adapter = new AppAdapter(appList, this);
                recyclerView.setAdapter(adapter);
            }

            // Load apps
            loadInstalledApps();
        } catch (Exception e) {
            Log.e(TAG, "Error in onCreate", e);
            Toast.makeText(this, "Error initializing app list", Toast.LENGTH_SHORT).show();
        }
    }

    private void loadInstalledApps() {
        try {
            if (progressBar != null) {
                progressBar.setVisibility(View.VISIBLE);
            }
            if (recyclerView != null) {
                recyclerView.setVisibility(View.GONE);
            }
            if (emptyView != null) {
                emptyView.setVisibility(View.GONE);
            }

            new Thread(() -> {
                try {
                    PackageManager pm = getPackageManager();
                    List<ApplicationInfo> packages = pm.getInstalledApplications(PackageManager.GET_META_DATA);
                    
                    List<AppInfo> newAppList = new ArrayList<>();
                    for (ApplicationInfo packageInfo : packages) {
                        try {
                            // Only include non-system apps with a launch intent
                            if ((packageInfo.flags & ApplicationInfo.FLAG_SYSTEM) == 0 && 
                                    pm.getLaunchIntentForPackage(packageInfo.packageName) != null) {
                                String appName = pm.getApplicationLabel(packageInfo).toString();
                                Drawable appIcon = pm.getApplicationIcon(packageInfo);
                                newAppList.add(new AppInfo(packageInfo.packageName, appName, appIcon));
                            }
                        } catch (Exception e) {
                            Log.e(TAG, "Error processing app: " + packageInfo.packageName, e);
                        }
                    }

                    runOnUiThread(() -> {
                        try {
                            appList.clear();
                            appList.addAll(newAppList);
                            
                            if (adapter != null) {
                                adapter.updateApps(appList);
                                adapter.notifyDataSetChanged();
                            }
                            
                            if (progressBar != null) {
                                progressBar.setVisibility(View.GONE);
                            }
                            
                            if (appList.isEmpty()) {
                                if (emptyView != null) {
                                    emptyView.setVisibility(View.VISIBLE);
                                }
                                if (recyclerView != null) {
                                    recyclerView.setVisibility(View.GONE);
                                }
                            } else {
                                if (emptyView != null) {
                                    emptyView.setVisibility(View.GONE);
                                }
                                if (recyclerView != null) {
                                    recyclerView.setVisibility(View.VISIBLE);
                                }
                            }
                        } catch (Exception e) {
                            Log.e(TAG, "Error updating UI", e);
                        }
                    });
                } catch (Exception e) {
                    Log.e(TAG, "Error loading apps", e);
                    runOnUiThread(() -> {
                        Toast.makeText(AppListActivity.this, "Error loading apps", Toast.LENGTH_SHORT).show();
                        if (progressBar != null) progressBar.setVisibility(View.GONE);
                        if (emptyView != null) {
                            emptyView.setText(R.string.error_loading_apps);
                            emptyView.setVisibility(View.VISIBLE);
                        }
                        if (recyclerView != null) recyclerView.setVisibility(View.GONE);
                    });
                }
            }).start();
        } catch (Exception e) {
            Log.e(TAG, "Error in loadInstalledApps", e);
            if (progressBar != null) progressBar.setVisibility(View.GONE);
            if (emptyView != null) {
                emptyView.setText(R.string.error_loading_apps);
                emptyView.setVisibility(View.VISIBLE);
            }
            if (recyclerView != null) recyclerView.setVisibility(View.GONE);
        }
    }

    @Override
    public void onAppClick(String packageName) {
        try {
            // Launch the app
            PackageManager pm = getPackageManager();
            Intent launchIntent = pm.getLaunchIntentForPackage(packageName);
            if (launchIntent != null) {
                startActivity(launchIntent);
            } else {
                Toast.makeText(this, R.string.unable_to_launch, Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error launching app: " + packageName, e);
            Toast.makeText(this, R.string.error_launching_app, Toast.LENGTH_SHORT).show();
        }
    }
} 