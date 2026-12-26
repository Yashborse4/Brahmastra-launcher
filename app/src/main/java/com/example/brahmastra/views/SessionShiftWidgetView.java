package com.example.brahmastra.views;

import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.example.brahmastra.R;
import com.example.brahmastra.utils.LauncherPreferences;
import com.example.brahmastra.utils.MonetColorScheme;
import com.example.brahmastra.utils.SessionManager;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/**
 * In-process Material 3 Session & Shift Countdown widget.
 * Displays remaining 30-minute session time, signed-in user role badge, and
 * a locally persisted editable shift note via {@link LauncherPreferences}.
 */
public class SessionShiftWidgetView extends FrameLayout {

    private TextView userTitle;
    private TextView countdownText;
    private TextView roleBadge;
    private LinearProgressIndicator progressBar;
    private TextView shiftNoteText;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refreshSession();
            handler.postDelayed(this, 60_000L);
        }
    };

    public SessionShiftWidgetView(Context context) {
        super(context);
        init(context);
    }

    public SessionShiftWidgetView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public SessionShiftWidgetView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        LayoutInflater.from(context).inflate(R.layout.widget_session_shift, this, true);
        userTitle = findViewById(R.id.sessionShiftUserTitle);
        countdownText = findViewById(R.id.sessionShiftCountdown);
        roleBadge = findViewById(R.id.sessionShiftRoleBadge);
        progressBar = findViewById(R.id.sessionShiftProgress);
        shiftNoteText = findViewById(R.id.sessionShiftNoteText);

        findViewById(R.id.sessionShiftNoteContainer).setOnClickListener(v -> showEditNoteDialog());
        refreshThemeColors();
        refreshSession();
    }

    public void refreshThemeColors() {
        Context ctx = getContext();
        if (ctx == null) return;
        MonetColorScheme scheme = MonetColorScheme.fromPreferences(ctx);
        if (getChildCount() > 0 && getChildAt(0) instanceof com.google.android.material.card.MaterialCardView) {
            LauncherPreferences prefs = LauncherPreferences.getInstance(ctx);
            com.google.android.material.card.MaterialCardView card =
                    (com.google.android.material.card.MaterialCardView) getChildAt(0);
            com.example.brahmastra.utils.WidgetStyleHelper.applyWidgetSurface(
                    card, scheme, prefs.getWidgetSurface(), prefs.getWidgetCornerRadius());
        }
        if (roleBadge != null) {
            roleBadge.setBackgroundTintList(ColorStateList.valueOf(scheme.primaryContainer));
            roleBadge.setTextColor(scheme.onPrimaryContainer);
        }
        if (progressBar != null) {
            progressBar.setIndicatorColor(scheme.primary);
            progressBar.setTrackColor(scheme.surfaceContainerHighest);
        }
        if (userTitle != null) {
            userTitle.setTextColor(scheme.onSurface);
        }
        if (countdownText != null) {
            countdownText.setTextColor(scheme.onSurfaceVariant);
        }
        if (shiftNoteText != null) {
            shiftNoteText.setTextColor(scheme.onSurfaceVariant);
        }
    }

    public void refreshSession() {
        Context ctx = getContext();
        if (ctx == null) {
            return;
        }
        SessionManager sm = SessionManager.getInstance(ctx);
        String name = sm.getEmployeeName();
        boolean isAdmin = sm.isAdmin();
        long remainingMs = sm.getRemainingSessionTimeMs();
        long totalMs = SessionManager.getSessionTimeoutMs();

        if (userTitle != null) {
            String display = TextUtils.isEmpty(name) ? (isAdmin ? "Administrator" : "Operator") : name;
            userTitle.setText("Active Shift • " + display);
        }
        if (roleBadge != null) {
            roleBadge.setText(isAdmin ? "ADMIN" : "USER");
        }
        if (countdownText != null) {
            long totalMin = Math.max(0L, remainingMs / 60_000L);
            long hrs = totalMin / 60L;
            long mins = totalMin % 60L;
            countdownText.setText(hrs + "h " + mins + "m remaining in session");
        }
        if (progressBar != null) {
            int pct = totalMs > 0 ? (int) Math.round(((double) remainingMs / totalMs) * 100.0) : 0;
            progressBar.setProgress(Math.max(0, Math.min(100, pct)));
        }
        if (shiftNoteText != null) {
            String note = LauncherPreferences.getInstance(ctx).getShiftNote();
            if (TextUtils.isEmpty(note)) {
                shiftNoteText.setText("Tap to add a local shift note or handoff reminder");
            } else {
                shiftNoteText.setText(note);
            }
        }
    }

    private void showEditNoteDialog() {
        Context ctx = getContext();
        if (ctx == null) {
            return;
        }
        if (ctx instanceof android.app.Activity) {
            android.app.Activity act = (android.app.Activity) ctx;
            if (act.isFinishing() || act.isDestroyed()) {
                return;
            }
        }
        LauncherPreferences prefs = LauncherPreferences.getInstance(ctx);
        String current = prefs.getShiftNote();

        TextInputLayout inputLayout = new TextInputLayout(ctx);
        int pad = Math.round(16f * getResources().getDisplayMetrics().density);
        inputLayout.setPadding(pad, pad / 2, pad, 0);
        inputLayout.setHint("Shift note / reminder");

        TextInputEditText editText = new TextInputEditText(ctx);
        editText.setText(current);
        editText.setMaxLines(3);
        inputLayout.addView(editText);

        try {
            new MaterialAlertDialogBuilder(ctx)
                    .setTitle("Edit Shift Note")
                    .setView(inputLayout)
                    .setPositiveButton("Save", (d, w) -> {
                        String updated = editText.getText() != null ? editText.getText().toString().trim() : "";
                        prefs.setShiftNote(updated);
                        refreshSession();
                    })
                    .setNeutralButton("Clear", (d, w) -> {
                        prefs.setShiftNote("");
                        refreshSession();
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        } catch (Exception ignored) {
            // Guard against detached window / preview context
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, 60_000L);
        refreshSession();
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(ticker);
        super.onDetachedFromWindow();
    }
}
