package com.yuanbao.adcleaner.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.yuanbao.adcleaner.BuildConfig;
import com.yuanbao.adcleaner.R;
import com.yuanbao.adcleaner.core.AdRules;
import com.yuanbao.adcleaner.core.Rule;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 模块设置页。UI 侧不引用任何 Xposed 类，模块自身进程可正常运行。 */
public class MainActivity extends AppCompatActivity {

    // 与 ModPrefs.PREFS_NAME 保持一致；这里写字面量，避免 UI 侧加载 Xposed 相关类
    private static final String PREFS = "adcleaner_settings";
    private static final String KEY_MASTER = "master_enabled";
    private static final String KEY_DEBUG = "debug_log";
    private static final String KEY_SCOPE = "scope_packages";
    private static final String KEY_CUSTOM = "custom_blocks";

    private android.content.SharedPreferences sp;
    private SwitchMaterial swMaster;
    private SwitchMaterial swDebug;
    private EditText etScope;
    private EditText etCustom;
    private TextView tvVersion;
    private TextView tvUpdate;
    private MaterialButton btnDownload;
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        sp = getSharedPreferences(PREFS, MODE_PRIVATE);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        swMaster = findViewById(R.id.swMaster);
        swDebug = findViewById(R.id.swDebug);
        etScope = findViewById(R.id.etScope);
        etCustom = findViewById(R.id.etCustom);
        tvVersion = findViewById(R.id.tvVersion);
        tvUpdate = findViewById(R.id.tvUpdate);
        btnDownload = findViewById(R.id.btnDownload);

        swMaster.setChecked(sp.getBoolean(KEY_MASTER, true));
        swDebug.setChecked(sp.getBoolean(KEY_DEBUG, false));
        swMaster.setOnCheckedChangeListener((b, checked) ->
                sp.edit().putBoolean(KEY_MASTER, checked).apply());
        swDebug.setOnCheckedChangeListener((b, checked) ->
                sp.edit().putBoolean(KEY_DEBUG, checked).apply());

        etScope.setText(sp.getString(KEY_SCOPE, AdRules.DEFAULT_SCOPE));
        etCustom.setText(sp.getString(KEY_CUSTOM, ""));

        tvVersion.setText("当前版本  " + BuildConfig.APP_VERSION + "  ·  规则 " + AdRules.all().size() + " 条");
        tvUpdate.setText("点「检查更新」从 GitHub 获取最新版本");

        buildRuleCards();

        findViewById(R.id.btnSave).setOnClickListener(v -> save(true));
        findViewById(R.id.btnCheckUpdate).setOnClickListener(v -> checkUpdate());
        findViewById(R.id.btnRepo).setOnClickListener(v -> openUrl(UpdateChecker.REPO_URL));

        // 输入框失焦自动保存，避免忘记点保存
        View.OnFocusChangeListener autoSave = (v, hasFocus) -> {
            if (!hasFocus) save(false);
        };
        etScope.setOnFocusChangeListener(autoSave);
        etCustom.setOnFocusChangeListener(autoSave);
    }

    private void buildRuleCards() {
        LinearLayout box = findViewById(R.id.rulesContainer);
        for (Rule r : AdRules.all()) {
            View item = LayoutInflater.from(this).inflate(R.layout.item_rule, box, false);
            ((TextView) item.findViewById(R.id.ruleTitle)).setText(r.title);
            ((TextView) item.findViewById(R.id.ruleDesc)).setText(r.desc);

            SwitchMaterial sw = item.findViewById(R.id.ruleSwitch);
            sw.setChecked(sp.getBoolean(r.key(), r.defaultOn));
            sw.setOnCheckedChangeListener((b, checked) ->
                    sp.edit().putBoolean(r.key(), checked).apply());
            box.addView(item);
        }
    }

    private void save(boolean showToast) {
        sp.edit()
                .putBoolean(KEY_MASTER, swMaster.isChecked())
                .putBoolean(KEY_DEBUG, swDebug.isChecked())
                .putString(KEY_SCOPE, etScope.getText().toString().trim())
                .putString(KEY_CUSTOM, etCustom.getText().toString().trim())
                .apply();
        if (showToast) {
            Toast.makeText(this, "已保存，重启目标 App 后生效", Toast.LENGTH_SHORT).show();
        }
    }

    private void checkUpdate() {
        tvUpdate.setText("正在检查更新…");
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
                    btnDownload.setOnClickListener(v -> openUrl(res.url));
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
