package com.yuanbao.adcleaner.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.yuanbao.adcleaner.BuildConfig;
import com.yuanbao.adcleaner.R;
import com.yuanbao.adcleaner.core.AdRules;
import com.yuanbao.adcleaner.core.GlobalRules;
import com.yuanbao.adcleaner.core.ModPrefs;
import com.yuanbao.adcleaner.core.PrefsBridge;
import com.yuanbao.adcleaner.core.Rule;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 模块设置页：默认零配置可用，高级功能折叠，避免小白看不懂 */
public class MainActivity extends AppCompatActivity {

    private static final String PREFS = ModPrefs.PREFS_NAME;

    private SharedPreferences sp;
    private SwitchMaterial swMaster, swAllApps, swGlobal, swDebug;
    private EditText etScope, etCustom, etExtra;
    private TextView tvVersion, tvUpdate, tvAppCount, tvFeature;
    private MaterialButton btnDownload, btnAdvanced;
    private View advancedBox;
    private boolean advancedOpen = false;
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<Intent> picker =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
                updateAppCount();
                Toast.makeText(this, "已更新生效应用列表", Toast.LENGTH_SHORT).show();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        sp = getSharedPreferences(PREFS, MODE_PRIVATE);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        swMaster = findViewById(R.id.swMaster);
        swAllApps = findViewById(R.id.swAllApps);
        swGlobal = findViewById(R.id.swGlobal);
        swDebug = findViewById(R.id.swDebug);
        etScope = findViewById(R.id.etScope);
        etCustom = findViewById(R.id.etCustom);
        etExtra = findViewById(R.id.etExtraWords);
        tvVersion = findViewById(R.id.tvVersion);
        tvUpdate = findViewById(R.id.tvUpdate);
        tvAppCount = findViewById(R.id.tvAppCount);
        tvFeature = findViewById(R.id.tvFeatureCount);
        btnDownload = findViewById(R.id.btnDownload);
        btnAdvanced = findViewById(R.id.btnAdvanced);
        advancedBox = findViewById(R.id.advancedBox);

        swMaster.setChecked(sp.getBoolean(ModPrefs.KEY_MASTER, true));
        swAllApps.setChecked(sp.getBoolean(ModPrefs.KEY_ALL_APPS, true));
        swGlobal.setChecked(sp.getBoolean(ModPrefs.KEY_GLOBAL, true));
        swDebug.setChecked(sp.getBoolean(ModPrefs.KEY_DEBUG, false));
        swMaster.setOnCheckedChangeListener((b, c) -> save(false));
        swAllApps.setOnCheckedChangeListener((b, c) -> { save(false); updateAppCount(); });
        swGlobal.setOnCheckedChangeListener((b, c) -> save(false));
        swDebug.setOnCheckedChangeListener((b, c) -> save(false));

        etScope.setText(sp.getString(ModPrefs.KEY_SCOPE, ""));
        etCustom.setText(sp.getString(ModPrefs.KEY_CUSTOM, ""));
        etExtra.setText(sp.getString(ModPrefs.KEY_EXTRA, ""));

        tvVersion.setText("当前版本  v" + BuildConfig.APP_VERSION
                + "  ·  规则 " + AdRules.all().size() + " 条");
        tvFeature.setText("已内置 " + GlobalRules.featureCount()
                + " 条广告特征（SDK / 域名 / 资源 id / 文案），自动识别，无需手填");
        tvUpdate.setText("点「检查更新」从 GitHub 获取最新 APK");
        updateAppCount();

        buildRuleCards();

        findViewById(R.id.btnPickApps).setOnClickListener(v ->
                picker.launch(new Intent(this, AppPickerActivity.class)));
        findViewById(R.id.btnOpenManager).setOnClickListener(v -> openManager());
        findViewById(R.id.btnCopyAll).setOnClickListener(v -> copyScope());
        findViewById(R.id.btnReset).setOnClickListener(v -> resetRecommended());
        findViewById(R.id.btnEnableAllRules).setOnClickListener(v -> enableAllRules());
        btnAdvanced.setOnClickListener(v -> toggleAdvanced());
        findViewById(R.id.btnSave).setOnClickListener(v -> save(true));
        findViewById(R.id.btnCheckUpdate).setOnClickListener(v -> checkUpdate());
        findViewById(R.id.btnRepo).setOnClickListener(v -> openUrl(UpdateChecker.REPO_URL));

        View.OnFocusChangeListener autoSave = (v, hasFocus) -> { if (!hasFocus) save(false); };
        etScope.setOnFocusChangeListener(autoSave);
        etCustom.setOnFocusChangeListener(autoSave);
        etExtra.setOnFocusChangeListener(autoSave);

        save(false);
    }

    private void buildRuleCards() {
        LinearLayout box = findViewById(R.id.rulesContainer);
        for (Rule r : AdRules.all()) {
            View item = LayoutInflater.from(this).inflate(R.layout.item_rule, box, false);
            ((TextView) item.findViewById(R.id.ruleTitle)).setText(r.title);
            ((TextView) item.findViewById(R.id.ruleDesc)).setText(r.desc);
            SwitchMaterial sw = item.findViewById(R.id.ruleSwitch);
            sw.setChecked(sp.getBoolean(r.key(), r.defaultOn));
            sw.setOnCheckedChangeListener((b, c) -> {
                sp.edit().putBoolean(r.key(), c).apply();
                PrefsBridge.publish(this);
            });
            box.addView(item);
        }
    }

    private void enableAllRules() {
        SharedPreferences.Editor e = sp.edit();
        for (Rule r : AdRules.all()) e.putBoolean(r.key(), true);
        e.putBoolean(ModPrefs.KEY_GLOBAL, true).apply();
        PrefsBridge.publish(this);
        swGlobal.setChecked(true);
        // 刷新卡片显示
        LinearLayout box = findViewById(R.id.rulesContainer);
        for (int i = 0; i < box.getChildCount(); i++) {
            SwitchMaterial s = box.getChildAt(i).findViewById(R.id.ruleSwitch);
            if (s != null) s.setChecked(true);
        }
        Toast.makeText(this, "已开启全部规则，重启目标 App 生效", Toast.LENGTH_SHORT).show();
    }

    private void resetRecommended() {
        SharedPreferences.Editor e = sp.edit();
        e.putBoolean(ModPrefs.KEY_MASTER, true)
                .putBoolean(ModPrefs.KEY_ALL_APPS, true)
                .putBoolean(ModPrefs.KEY_GLOBAL, true)
                .putBoolean(ModPrefs.KEY_DEBUG, false)
                .putString(ModPrefs.KEY_SCOPE, "")
                .putString(ModPrefs.KEY_CUSTOM, "")
                .putString(ModPrefs.KEY_EXTRA, "");
        for (Rule r : AdRules.all()) e.putBoolean(r.key(), r.defaultOn);
        e.apply();
        PrefsBridge.publish(this);
        Toast.makeText(this, "已恢复推荐设置，重启目标 App 生效", Toast.LENGTH_SHORT).show();
        recreate();
    }

    private void toggleAdvanced() {
        advancedOpen = !advancedOpen;
        advancedBox.setVisibility(advancedOpen ? View.VISIBLE : View.GONE);
        btnAdvanced.setText(advancedOpen ? "收起高级设置 ▲" : "高级设置（自定义 / 调试）▼");
    }

    private void updateAppCount() {
        if (sp.getBoolean(ModPrefs.KEY_ALL_APPS, true)) {
            tvAppCount.setText("已应用到全部应用（自动识别，跳过系统关键进程）");
            return;
        }
        String raw = sp.getString(ModPrefs.KEY_SCOPE, "");
        int n = 0;
        if (raw != null && !raw.trim().isEmpty()) {
            for (String s : raw.split("[\\s,;]+")) if (!s.trim().isEmpty()) n++;
        }
        tvAppCount.setText("已指定 " + n + " 个应用生效");
    }

    private void copyScope() {
        String raw = sp.getString(ModPrefs.KEY_SCOPE, "");
        if (raw == null || raw.trim().isEmpty()) raw = "当前为「应用到全部」模式，无需填包名";
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("scope", raw));
            Toast.makeText(this, "已复制包名清单", Toast.LENGTH_SHORT).show();
        }
    }

    private void openManager() {
        try {
            Intent i = getPackageManager().getLaunchIntentForPackage("org.lsposed.manager");
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } else {
                Toast.makeText(this, "未找到 LSPosed 管理器", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "无法打开管理器", Toast.LENGTH_SHORT).show();
        }
    }

    private void save(boolean showToast) {
        sp.edit()
                .putBoolean(ModPrefs.KEY_MASTER, swMaster.isChecked())
                .putBoolean(ModPrefs.KEY_ALL_APPS, swAllApps.isChecked())
                .putBoolean(ModPrefs.KEY_GLOBAL, swGlobal.isChecked())
                .putBoolean(ModPrefs.KEY_DEBUG, swDebug.isChecked())
                .putString(ModPrefs.KEY_SCOPE, etScope.getText().toString().trim())
                .putString(ModPrefs.KEY_CUSTOM, etCustom.getText().toString().trim())
                .putString(ModPrefs.KEY_EXTRA, etExtra.getText().toString().trim())
                .apply();
        PrefsBridge.publish(this);
        if (showToast) Toast.makeText(this, "已保存，重启目标 App 后生效", Toast.LENGTH_SHORT).show();
    }

    private void checkUpdate() {
        tvUpdate.setText("正在检查更新…");
        btnDownload.setOnClickListener(null);
        btnDownload.setVisibility(View.GONE);
        io.execute(() -> {
            final UpdateChecker.Result res = UpdateChecker.check();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (res.error != null) {
                    tvUpdate.setText("检查失败：" + res.error + "，可直接打开仓库查看");
                    return;
                }
                if (res.tag == null || res.tag.isEmpty()) {
                    tvUpdate.setText("仓库暂未发布 Release，当前已是最新源码版本");
                    return;
                }
                String local = BuildConfig.APP_VERSION;
                String remote = res.tag.startsWith("v") ? res.tag.substring(1) : res.tag;
                boolean hasNew = !local.equals(remote);
                tvUpdate.setText("当前 " + local + "   ·   最新 " + res.tag
                        + (hasNew ? "   ·   有新版本" : "   ·   已是最新"));
                if (hasNew) {
                    btnDownload.setVisibility(View.VISIBLE);
                    final String target = res.apkUrl != null ? res.apkUrl : res.url;
                    btnDownload.setText(res.apkUrl != null ? "下载新 APK" : "前往下载");
                    btnDownload.setOnClickListener(v -> openUrl(target));
                }
            });
        });
    }

    private void openUrl(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "无法打开链接", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }
}
