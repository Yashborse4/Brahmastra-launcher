package com.example.brahmastra.adapters;

import androidx.recyclerview.widget.DiffUtil;

import com.example.brahmastra.models.AppInfo;

import java.util.List;
import java.util.Objects;

/**
 * Shared DiffUtil.Callback for comparing lists of {@link AppInfo} items.
 */
public final class AppInfoDiffCallback extends DiffUtil.Callback {

    private final List<AppInfo> oldList;
    private final List<AppInfo> newList;

    public AppInfoDiffCallback(List<AppInfo> oldList, List<AppInfo> newList) {
        this.oldList = oldList;
        this.newList = newList;
    }

    @Override
    public int getOldListSize() {
        return oldList.size();
    }

    @Override
    public int getNewListSize() {
        return newList.size();
    }

    @Override
    public boolean areItemsTheSame(int oldItemPosition, int newItemPosition) {
        return Objects.equals(
                oldList.get(oldItemPosition).getPackageName(),
                newList.get(newItemPosition).getPackageName()
        );
    }

    @Override
    public boolean areContentsTheSame(int oldItemPosition, int newItemPosition) {
        AppInfo oldItem = oldList.get(oldItemPosition);
        AppInfo newItem = newList.get(newItemPosition);
        return Objects.equals(oldItem.getLabel(), newItem.getLabel());
    }
}
