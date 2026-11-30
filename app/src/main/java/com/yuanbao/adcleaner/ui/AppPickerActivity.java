package com.yuanbao.adcleaner.ui;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.yuanbao.adcleaner.R;
import com.yuanbao.adcleaner.core.ModPrefs;
import com.yuanbao.adcleaner.core.PrefsBridge;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 选择「让哪些 App 生效」：不用手打包名，直接勾选即可 */
public class AppPickerActivity extends AppCompatActivity {

    public static final String EXTRA_RESULT = "scope_result";
    private static final String PREFS = ModPrefs.PREFS_NAME;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private AppAdapter adapter;
    private TextView tvCount;
    private SwitchMaterial swUserOnly;
    private final List<AppInfo> loaded = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_app_picker);

        MaterialToolbar toolbar = findViewById(R.id.pickerToolbar);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        tvCount = findViewById(R.id.tvPickCount);
        swUserOnly = findViewById(R.id.swUserOnly);
        EditText etSearch = findViewById(R.id.etAppSearch);
        RecyclerView rv = findViewById(R.id.rvApps);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new AppAdapter();
        rv.setAdapter(adapter);

        Set<String> saved = readSavedScope();
        tvCount.setText("正在读取已安装应用…");

        io.execute(() -> {
            List<AppInfo> data = loadApps(saved);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                loaded.clear();
                loaded.addAll(data);
                applyUserOnly();
                updateCount();
            });
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { adapter.filter(s.toString()); }
            @Override public void afterTextChanged(Editable s) { }
        });

        swUserOnly.setOnCheckedChangeListener((b, c) -> applyUserOnly());

        findViewById(R.id.btnSelectAll).setOnClickListener(v -> {
            adapter.setAllChecked(true, true);
            updateCount();
        });
        findViewById(R.id.btnSelectNone).setOnClickListener(v -> {
            adapter.setAllChecked(false, false);
            updateCount();
        });
        findViewById(R.id.btnInvert).setOnClickListener(v -> {
            adapter.invertVisible();
            updateCount();
        });
        ((MaterialButton) findViewById(R.id.btnPickSave)).setOnClickListener(v -> saveAndFinish());
    }

    private Set<String> readSavedScope() {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        String raw = sp.getString(ModPrefs.KEY_SCOPE, "");
        Set<String> out = new HashSet<>();
        if (raw == null || raw.trim().isEmpty()) return out;
        for (String s : raw.split("[\\s,;]+")) {
            String p = s.trim();
            if (!p.isEmpty() && !ModPrefs.ALL_APPS_MARK.equals(p)) out.add(p);
        }
        return out;
    }

    private List<AppInfo> loadApps(Set<String> saved) {
        PackageManager pm = getPackageManager();
        List<AppInfo> out = new ArrayList<>();

        // 有启动图标的应用 = 用户真正会打开的应用，优先展示
        Set<String> launchable = new HashSet<>();
        try {
            Intent main = new Intent(Intent.ACTION_MAIN, null);
            main.addCategory(Intent.CATEGORY_LAUNCHER);
            for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
                if (ri.activityInfo != null) launchable.add(ri.activityInfo.packageName);
            }
        } catch (Throwable ignored) {
        }

        try {
            // 枚举已安装应用；配合 QUERY_ALL_PACKAGES 在 Android 11+ 才能看全
            for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
                if (ai == null || ai.packageName == null) continue;
                String pkg = ai.packageName;
                if (pkg.equals(getPackageName())) continue;
                if (pkg.equals("org.lsposed.manager") || pkg.equals("android")) continue;

                boolean system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                boolean isUser = launchable.contains(pkg) || !system;
                String label;
                try {
                    label = pm.getApplicationLabel(ai).toString();
                } catch (Throwable t) {
                    label = pkg;
                }
                AppInfo info = new AppInfo(pkg, label, !isUser);
                info.checked = saved.contains(pkg);
                out.add(info);
            }
        } catch (Throwable ignored) {
        }

        Collections.sort(out, new Comparator<AppInfo>() {
            @Override public int compare(AppInfo a, AppInfo b) {
                if (a.checked != b.checked) return a.checked ? -1 : 1;
                if (a.system != b.system) return a.system ? 1 : -1;
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return out;
    }

    private void applyUserOnly() {
        boolean userOnly = swUserOnly.isChecked();
        List<AppInfo> view = new ArrayList<>();
        for (AppInfo a : loaded) {
            if (!userOnly || !a.system) view.add(a);
        }
        adapter.setData(view);
        adapter.filter(((EditText) findViewById(R.id.etAppSearch)).getText().toString());
    }

    private void updateCount() {
        int n = 0;
        for (AppInfo a : loaded) if (a.checked) n++;
        tvCount.setText("已选 " + n + " 个应用  ·  共 " + loaded.size() + " 个可识别");
    }

    private void saveAndFinish() {
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (AppInfo a : loaded) {
            if (a.checked) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(a.packageName);
                n++;
            }
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(ModPrefs.KEY_SCOPE, sb.toString())
                .putBoolean(ModPrefs.KEY_ALL_APPS, false)
                .apply();
        PrefsBridge.publish(this);

        Intent data = new Intent();
        data.putExtra(EXTRA_RESULT, n);
        setResult(RESULT_OK, data);
        Toast.makeText(this, "已保存 " + n + " 个应用，记得在 LSPosed 里也勾选它们", Toast.LENGTH_LONG).show();
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }
}
