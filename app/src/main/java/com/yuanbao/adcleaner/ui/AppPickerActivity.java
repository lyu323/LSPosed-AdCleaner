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

/** v2.1.0：自动把应用分成 用户 / 系统 / 游戏，可分类筛选与批量勾选 */
public class AppPickerActivity extends AppCompatActivity {

    public static final String EXTRA_RESULT = "scope_result";
    public static final String EXTRA_MODE = "picker_mode";
    public static final String MODE_SCOPE = "scope";
    public static final String MODE_EXCLUDE = "exclude";

    private static final String PREFS = ModPrefs.PREFS_NAME;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private AppAdapter adapter;
    private TextView tvCount;
    private final List<AppInfo> loaded = new ArrayList<>();
    private String mode = MODE_SCOPE;
    private String prefKey = ModPrefs.KEY_SCOPE;
    private String category = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_app_picker);

        String m = getIntent().getStringExtra(EXTRA_MODE);
        if (MODE_EXCLUDE.equals(m)) { mode = MODE_EXCLUDE; prefKey = ModPrefs.KEY_EXCLUDE; }

        MaterialToolbar toolbar = findViewById(R.id.pickerToolbar);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.setTitle(MODE_EXCLUDE.equals(mode) ? "排除不生效的应用" : "选择生效应用");
        toolbar.setSubtitle("自动分类：用户 / 系统 / 游戏，可按分类一键勾选");

        tvCount = findViewById(R.id.tvPickCount);
        SwitchMaterial swUserOnly = findViewById(R.id.swUserOnly);
        EditText etSearch = findViewById(R.id.etAppSearch);
        RecyclerView rv = findViewById(R.id.rvApps);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new AppAdapter();
        rv.setAdapter(adapter);

        final Set<String> saved = readSaved();
        tvCount.setText("正在识别已安装应用…");

        io.execute(() -> {
            List<AppInfo> data = loadApps(saved);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                loaded.clear();
                loaded.addAll(data);
                adapter.setData(data);
                adapter.setUserOnly(swUserOnly.isChecked());
                adapter.setCategory(category);
                adapter.setQuery(etSearch.getText().toString());
                updateCount();
            });
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { adapter.setQuery(s.toString()); }
            @Override public void afterTextChanged(Editable s) { }
        });
        swUserOnly.setOnCheckedChangeListener((b, c) -> adapter.setUserOnly(c));

        // 分类筛选
        findViewById(R.id.btnCatAll).setOnClickListener(v -> setCat(""));
        findViewById(R.id.btnCatUser).setOnClickListener(v -> setCat(AppInfo.USER));
        findViewById(R.id.btnCatSystem).setOnClickListener(v -> setCat(AppInfo.SYSTEM));
        findViewById(R.id.btnCatGame).setOnClickListener(v -> setCat(AppInfo.GAME));

        // 分类批量：只勾当前分类
        findViewById(R.id.btnCheckCat).setOnClickListener(v -> {
            String c = category.isEmpty() ? AppInfo.USER : category;
            adapter.setCategoryChecked(c, true);
            updateCount();
            Toast.makeText(this, "已勾选「" + catLabel(c) + "」全部应用", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.btnUncheckCat).setOnClickListener(v -> {
            String c = category.isEmpty() ? AppInfo.SYSTEM : category;
            adapter.setCategoryChecked(c, false);
            updateCount();
            Toast.makeText(this, "已取消「" + catLabel(c) + "」勾选", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnSelectAll).setOnClickListener(v -> { adapter.setAllChecked(true, true); updateCount(); });
        findViewById(R.id.btnSelectNone).setOnClickListener(v -> { adapter.setAllChecked(false, false); updateCount(); });
        findViewById(R.id.btnInvert).setOnClickListener(v -> { adapter.invertVisible(); updateCount(); });
        ((MaterialButton) findViewById(R.id.btnPickSave)).setOnClickListener(v -> saveAndFinish());
    }

    private String catLabel(String c) {
        if (AppInfo.GAME.equals(c)) return "游戏";
        if (AppInfo.SYSTEM.equals(c)) return "系统";
        return "用户";
    }

    private void setCat(String c) {
        category = c;
        adapter.setCategory(c);
        updateCount();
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
        } catch (Throwable ignored) { }

        // 游戏包名/名称兜底关键词（ApplicationInfo.category 不够时）
        String[] gameWords = {"game", "games", "游戏", "王者", "和平", "原神", "pubg", "minecraft",
                "genshin", "honkai", "lol", "dnf", "steam", "taptap", "bilibili.game"};

        try {
            for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
                if (ai == null || ai.packageName == null) continue;
                String pkg = ai.packageName;
                if (pkg.equals(getPackageName()) || pkg.equals("android")) continue;

                String label;
                try { label = pm.getApplicationLabel(ai).toString(); }
                catch (Throwable t) { label = pkg; }

                boolean system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                        && !launchable.contains(pkg);
                boolean game = false;
                try {
                    game = (ai.flags & ApplicationInfo.FLAG_IS_GAME) != 0
                            || ai.category == ApplicationInfo.CATEGORY_GAME;
                } catch (Throwable ignored) { }
                if (!game) {
                    String low = (pkg + " " + label).toLowerCase();
                    for (String w : gameWords) if (low.contains(w)) { game = true; break; }
                }

                String cat = game ? AppInfo.GAME : (system ? AppInfo.SYSTEM : AppInfo.USER);
                AppInfo info = new AppInfo(pkg, label, cat);
                info.checked = saved.contains(pkg);
                out.add(info);
            }
        } catch (Throwable ignored) { }

        out.sort(new Comparator<AppInfo>() {
            @Override public int compare(AppInfo a, AppInfo b) {
                if (a.checked != b.checked) return a.checked ? -1 : 1;
                if (!a.category.equals(b.category)) {
                    return catRank(a.category) - catRank(b.category);
                }
                return a.label.compareToIgnoreCase(b.label);
            }
            private int catRank(String c) {
                if (AppInfo.GAME.equals(c)) return 0;
                if (AppInfo.USER.equals(c)) return 1;
                return 2;
            }
        });
        return out;
    }

    private void updateCount() {
        int n = 0, g = 0, u = 0, s = 0;
        for (AppInfo a : loaded) {
            if (a.checked) n++;
            if (AppInfo.GAME.equals(a.category)) g++;
            else if (AppInfo.SYSTEM.equals(a.category)) s++;
            else u++;
        }
        String what = MODE_EXCLUDE.equals(mode) ? "排除" : "已选";
        tvCount.setText(what + " " + n + " 个  ·  用户 " + u + " / 系统 " + s + " / 游戏 " + g
                + (category.isEmpty() ? "" : "  ·  当前筛选：" + catLabel(category)));
    }

    private void saveAndFinish() {
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (AppInfo a : loaded) {
            if (a.checked) { if (sb.length() > 0) sb.append('\n'); sb.append(a.packageName); n++; }
        }
        SharedPreferences.Editor e = getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(prefKey, sb.toString());
        if (MODE_SCOPE.equals(mode)) e.putBoolean(ModPrefs.KEY_ALL_APPS, false);
        e.apply();
        PrefsBridge.publish(this);

        Intent data = new Intent();
        data.putExtra(EXTRA_RESULT, n);
        setResult(RESULT_OK, data);
        Toast.makeText(this, MODE_EXCLUDE.equals(mode)
                ? "已保护 " + n + " 个应用" : "已保存 " + n + " 个应用，记得在 LSPosed 里也勾选",
                Toast.LENGTH_LONG).show();
        finish();
    }

    @Override
    protected void onDestroy() { super.onDestroy(); io.shutdownNow(); }
}
