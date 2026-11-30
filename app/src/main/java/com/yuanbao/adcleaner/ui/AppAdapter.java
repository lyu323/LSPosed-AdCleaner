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
    private String query = "";
    private String category = "";   // 空 = 全部分类
    private boolean userOnly = false;

    public void setData(List<AppInfo> data) {
        all.clear();
        all.addAll(data);
        refilter();
    }

    public void setQuery(String q) { query = q == null ? "" : q.trim().toLowerCase(); refilter(); }
    public void setCategory(String c) { category = c == null ? "" : c; refilter(); }
    public void setUserOnly(boolean u) { userOnly = u; refilter(); }

    private void refilter() {
        shown.clear();
        for (AppInfo a : all) {
            if (userOnly && AppInfo.SYSTEM.equals(a.category)) continue;
            if (!category.isEmpty() && !category.equals(a.category)) continue;
            if (!query.isEmpty()
                    && !a.label.toLowerCase().contains(query)
                    && !a.packageName.toLowerCase().contains(query)) continue;
            shown.add(a);
        }
        notifyDataSetChanged();
    }

    public void setAllChecked(boolean checked, boolean onlyVisible) {
        List<AppInfo> target = onlyVisible ? shown : all;
        for (AppInfo a : target) a.checked = checked;
        notifyDataSetChanged();
    }

    /** 按分类批量勾选 / 取消，不受当前筛选影响 */
    public void setCategoryChecked(String cat, boolean checked) {
        for (AppInfo a : all) if (cat.equals(a.category)) a.checked = checked;
        notifyDataSetChanged();
    }

    public void invertVisible() {
        for (AppInfo a : shown) a.checked = !a.checked;
        notifyDataSetChanged();
    }

    public List<AppInfo> all() { return all; }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_app, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        AppInfo a = shown.get(position);
        h.name.setText(a.label);
        h.pkg.setText(a.packageName + "  ·  " + a.categoryLabel());
        h.check.setOnCheckedChangeListener(null);
        h.check.setChecked(a.checked);
        h.check.setOnCheckedChangeListener((b, c) -> a.checked = c);
        h.itemView.setOnClickListener(v -> { a.checked = !a.checked; h.check.setChecked(a.checked); });
    }

    @Override
    public int getItemCount() { return shown.size(); }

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
