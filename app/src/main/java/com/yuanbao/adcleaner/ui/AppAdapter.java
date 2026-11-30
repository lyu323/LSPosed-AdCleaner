package com.yuanbao.adcleaner.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.yuanbao.adcleaner.R;

import java.util.ArrayList;
import java.util.List;

public final class AppAdapter extends RecyclerView.Adapter<AppAdapter.VH> {

    private final List<AppInfo> all = new ArrayList<>();
    private final List<AppInfo> shown = new ArrayList<>();

    public void setData(List<AppInfo> data) {
        all.clear();
        all.addAll(data);
        filter("");
    }

    public void filter(String query) {
        String q = query == null ? "" : query.trim().toLowerCase();
        shown.clear();
        for (AppInfo a : all) {
            if (q.isEmpty()
                    || a.label.toLowerCase().contains(q)
                    || a.packageName.toLowerCase().contains(q)) {
                shown.add(a);
            }
        }
        notifyDataSetChanged();
    }

    /** 当前过滤结果全选 / 全不选 */
    public void setAllChecked(boolean checked, boolean onlyVisible) {
        List<AppInfo> target = onlyVisible ? shown : all;
        for (AppInfo a : target) a.checked = checked;
        notifyDataSetChanged();
    }

    public void invertVisible() {
        for (AppInfo a : shown) a.checked = !a.checked;
        notifyDataSetChanged();
    }

    public List<AppInfo> all() {
        return all;
    }

    public int visibleCount() {
        return shown.size();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_app, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        AppInfo a = shown.get(position);
        h.name.setText(a.label);
        h.pkg.setText(a.packageName + (a.system ? "  · 系统应用" : ""));
        h.check.setOnCheckedChangeListener(null);
        h.check.setChecked(a.checked);
        h.check.setOnCheckedChangeListener((b, c) -> a.checked = c);
        h.itemView.setOnClickListener(v -> {
            a.checked = !a.checked;
            h.check.setChecked(a.checked);
        });
    }

    @Override
    public int getItemCount() {
        return shown.size();
    }

    static final class VH extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView pkg;
        final CheckBox check;

        VH(View v) {
            super(v);
            name = v.findViewById(R.id.appName);
            pkg = v.findViewById(R.id.appPkg);
            check = v.findViewById(R.id.appCheck);
        }
    }
}
