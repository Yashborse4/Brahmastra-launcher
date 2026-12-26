package com.example.brahmastra.sheets;

import android.content.Context;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.brahmastra.R;
import com.example.brahmastra.widgets.WidgetRegistry;
import com.example.brahmastra.widgets.WidgetSlotHost;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.List;
import java.util.Locale;

/**
 * Material 3 Widget Picker modal bottom sheet.
 * Lists all built-in in-process kiosk widgets with live mini-previews, page selector,
 * style variants, and enable/disable toggles.
 */
public class WidgetPickerBottomSheet extends BottomSheetDialog {

    public interface OnWidgetsChangedListener {
        void onWidgetsChanged();
    }

    @Nullable
    private final OnWidgetsChangedListener listener;

    public WidgetPickerBottomSheet(@NonNull Context context, @Nullable OnWidgetsChangedListener listener) {
        super(context, R.style.ThemeOverlay_Brahmastra_BottomSheetDialog);
        this.listener = listener;
    }

    public static WidgetPickerBottomSheet show(@NonNull Context context, @Nullable OnWidgetsChangedListener listener) {
        if (context instanceof android.app.Activity) {
            android.app.Activity act = (android.app.Activity) context;
            if (act.isFinishing() || act.isDestroyed()) {
                return null;
            }
        }
        WidgetPickerBottomSheet sheet = new WidgetPickerBottomSheet(context, listener);
        sheet.show();
        return sheet;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.bottom_sheet_widget_picker);

        RecyclerView recyclerView = findViewById(R.id.widgetPickerRecyclerView);
        if (recyclerView != null) {
            recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
            recyclerView.setAdapter(new WidgetPickerAdapter(getContext(), WidgetRegistry.getAllWidgets()));
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        FrameLayout bottomSheet = findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (bottomSheet != null) {
            bottomSheet.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(bottomSheet);
            behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            behavior.setSkipCollapsed(true);
        }
    }

    private void notifyChanged() {
        if (listener != null) {
            listener.onWidgetsChanged();
        }
    }

    private class WidgetPickerAdapter extends RecyclerView.Adapter<WidgetPickerAdapter.WidgetViewHolder> {

        private final Context context;
        private final List<WidgetRegistry.WidgetSpec> specs;
        private final WidgetSlotHost previewFactory;

        WidgetPickerAdapter(@NonNull Context context, @NonNull List<WidgetRegistry.WidgetSpec> specs) {
            this.context = context;
            this.specs = specs;
            this.previewFactory = new WidgetSlotHost(context);
        }

        @NonNull
        @Override
        public WidgetViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_widget_picker, parent, false);
            return new WidgetViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull WidgetViewHolder holder, int position) {
            holder.bind(specs.get(position));
        }

        @Override
        public int getItemCount() {
            return specs.size();
        }

        class WidgetViewHolder extends RecyclerView.ViewHolder {
            final TextView title;
            final TextView description;
            final MaterialSwitch toggleSwitch;
            final ChipGroup pageChipGroup;
            final Chip chipPage0;
            final Chip chipPage1;
            final ChipGroup styleChipGroup;
            final FrameLayout previewHost;
            private boolean updatingSwitchFromPage = false;

            WidgetViewHolder(@NonNull View itemView) {
                super(itemView);
                title = itemView.findViewById(R.id.widgetItemTitle);
                description = itemView.findViewById(R.id.widgetItemDescription);
                toggleSwitch = itemView.findViewById(R.id.widgetItemSwitch);
                pageChipGroup = itemView.findViewById(R.id.widgetPageChipGroup);
                chipPage0 = itemView.findViewById(R.id.chipPage0);
                chipPage1 = itemView.findViewById(R.id.chipPage1);
                styleChipGroup = itemView.findViewById(R.id.widgetStyleChipGroup);
                previewHost = itemView.findViewById(R.id.widgetPreviewHost);
            }

            void bind(@NonNull WidgetRegistry.WidgetSpec spec) {
                title.setText(spec.title);
                description.setText(spec.description);

                toggleSwitch.setOnCheckedChangeListener(null);
                boolean enabled = WidgetRegistry.isWidgetEnabled(context, spec.id);
                toggleSwitch.setChecked(enabled);
                toggleSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
                    if (updatingSwitchFromPage) return;
                    btn.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    WidgetRegistry.setWidgetEnabled(context, spec.id, isChecked);
                    notifyChanged();
                });

                pageChipGroup.setOnCheckedStateChangeListener(null);
                int assignedPage = WidgetRegistry.getWidgetPage(context, spec.id);
                if (assignedPage == 1) {
                    chipPage1.setChecked(true);
                } else {
                    chipPage0.setChecked(true);
                }
                pageChipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
                    if (checkedIds.isEmpty()) return;
                    int id = checkedIds.get(0);
                    int page = (id == R.id.chipPage1) ? 1 : 0;
                    WidgetRegistry.setWidgetPage(context, spec.id, page);
                    if (!WidgetRegistry.isWidgetEnabled(context, spec.id)) {
                        WidgetRegistry.setWidgetEnabled(context, spec.id, true);
                        updatingSwitchFromPage = true;
                        try {
                            toggleSwitch.setChecked(true);
                        } finally {
                            updatingSwitchFromPage = false;
                        }
                    }
                    notifyChanged();
                });

                bindStyleChips(spec);
                renderPreview(spec);
            }

            private void bindStyleChips(@NonNull WidgetRegistry.WidgetSpec spec) {
                styleChipGroup.setOnCheckedStateChangeListener(null);
                styleChipGroup.removeAllViews();

                if (spec.styleVariants.isEmpty()) {
                    styleChipGroup.setVisibility(View.GONE);
                    return;
                }
                styleChipGroup.setVisibility(View.VISIBLE);

                String activeVariant = WidgetRegistry.WIDGET_M3_CLOCK.equals(spec.id)
                        ? WidgetRegistry.getClockStyle(context)
                        : WidgetRegistry.getAtAGlanceVariant(context);

                for (String variant : spec.styleVariants) {
                    try {
                        Chip chip = new Chip(context);
                        chip.setId(View.generateViewId());
                        chip.setCheckable(true);
                        chip.setText(formatVariantLabel(variant));
                        chip.setChecked(variant.equals(activeVariant));
                        chip.setTag(variant);
                        styleChipGroup.addView(chip);
                    } catch (Exception ignored) {
                        // Skip chip gracefully if context lacks Material chip attr
                    }
                }

                styleChipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
                    if (checkedIds.isEmpty()) return;
                    View checkedView = group.findViewById(checkedIds.get(0));
                    if (checkedView == null || !(checkedView.getTag() instanceof String)) return;
                    String chosen = (String) checkedView.getTag();
                    if (WidgetRegistry.WIDGET_M3_CLOCK.equals(spec.id)) {
                        WidgetRegistry.setClockStyle(context, chosen);
                    } else if (WidgetRegistry.WIDGET_AT_A_GLANCE.equals(spec.id)) {
                        WidgetRegistry.setAtAGlanceVariant(context, chosen);
                    }
                    renderPreview(spec);
                    notifyChanged();
                });
            }

            private void renderPreview(@NonNull WidgetRegistry.WidgetSpec spec) {
                previewHost.removeAllViews();
                try {
                    View preview = previewFactory.createWidgetView(context, spec.id, true);
                    if (preview != null) {
                        previewHost.addView(preview);
                    }
                } catch (Exception ignored) {
                    // Keep picker usable even if a widget preview fails to inflate
                }
            }

            @NonNull
            private String formatVariantLabel(@NonNull String variant) {
                if ("analog".equals(variant)) return "Analog Scallop";
                if (variant.isEmpty()) return variant;
                return variant.substring(0, 1).toUpperCase(Locale.ROOT) + variant.substring(1);
            }
        }
    }
}
