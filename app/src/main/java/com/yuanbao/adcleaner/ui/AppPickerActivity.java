package com.yuanbao.adcleaner.ui;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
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

/** 复用同一个选择器：既可以勾选生效应用，也可以勾选要排除的应用 */
public class AppPickerActivity extends AppCompatActivity {

    public static final String EXTRA_RESULT = "scope_result";
    public static final String EXTRA_MODE = "picker_mode";
    public static final String MODE_SCOPE = "scope";
    public static final String MODE_EXCLUDE = "exclude";

    private static final String PREFS = ModPrefs.PREFS_NAME;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private AppAdapter adapter;
    private TextView tvCount;
    private SwitchMaterial swUserOnly;
    private final List<AppInfo> loaded = new ArrayList<>();
    private String mode = MODE_SCOPE;
    private String prefKey = ModPrefs.KEY_SCOPE;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_app_picker);

        String m = getIntent().getStringExtra(EXTRA_MODE);
        if (MODE_EXCLUDE.equals(m)) {
            mode = MODE_EXCLUDE;
            prefKey = ModPrefs.KEY_EXCLUDE;
        }

        MaterialToolbar toolbar = findViewById(R.id.pickerToolbar);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        if (MODE_EXCLUDE.equals(mode)) {
            toolbar.setTitle("排除不生效的应用");
            toolbar.setSubtitle("被勾选的 App 不会被精简，适合保护银行 / 支付类应用");
        } else {
            toolbar.setTitle("选择生效应用");
            toolbar.setSubtitle("勾选后保存，也可全选 / 反选");
        }

        tvCount = findViewById(R.id.tvPickCount);
        swUserOnly = findViewById(R.id.swUserOnly);
        EditText etSearch = findViewById(R.id.etAppSearch);
        RecyclerView rv = findViewById(R.id.rvApps);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new AppAdapter();
        rv.setAdapter(adapter);

        final Set<String> saved = readSaved();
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

    private Set<String> readSaved() {
        String raw = getSharedPreferences(PREFS, MODE_PRIVATE).getString(prefKey, "");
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
            for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
                if (ai == null || ai.packageName == null) continue;
                String pkg = ai.packageName;
                if (pkg.equals(getPackageName())) continue;
                if (pkg.equals("android")) continue;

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

        out.sort(new Comparator<AppInfo>() {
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
        String what = MODE_EXCLUDE.equals(mode) ? "排除" : "已选";
        tvCount.setText(what + " " + n + " 个应用  ·  共 " + loaded.size() + " 个可识别");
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
        SharedPreferences.Editor e = getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(prefKey, sb.toString());
        if (MODE_SCOPE.equals(mode)) e.putBoolean(ModPrefs.KEY_ALL_APPS, false);
        e.apply();
        PrefsBridge.publish(this);

        Intent data = new Intent();
        data.putExtra(EXTRA_RESULT, n);
        setResult(RESULT_OK, data);
        String tip = MODE_EXCLUDE.equals(mode)
                ? "已保护 " + n + " 个应用，不会被精简"
                : "已保存 " + n + " 个应用，记得在 LSPosed 里也勾选它们";
        Toast.makeText(this, tip, Toast.LENGTH_LONG).show();
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }
}
