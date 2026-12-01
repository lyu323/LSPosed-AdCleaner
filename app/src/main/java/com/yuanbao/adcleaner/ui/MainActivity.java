package com.yuanbao.adcleaner.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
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
import com.yuanbao.adcleaner.core.ConfigBridge;
import com.yuanbao.adcleaner.core.GlobalRules;
import com.yuanbao.adcleaner.core.HookLog;
import com.yuanbao.adcleaner.core.ModPrefs;
import com.yuanbao.adcleaner.core.PrefsBridge;
import com.yuanbao.adcleaner.core.Rule;
import com.yuanbao.adcleaner.core.RulePack;

import org.json.JSONObject;

import java.io.File;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** v3.0.0：在线规则库 / 强拦截 / 拦截日志 / 清理旧版 / 应用内更新 */
public class MainActivity extends AppCompatActivity {

    private static final String PREFS = ModPrefs.PREFS_NAME;

    private SharedPreferences sp;
    private SwitchMaterial swMaster, swAllApps, swGlobal, swDebug, swStrong, swRuleAuto;
    private SwitchMaterial swForegroundOnly, swHookWebview;
    private SwitchMaterial swSafeStrong, swSplashWatch, swDeepTextHide, swBigViewGuard;
    private EditText etScope, etCustom, etExtra;
    private TextView tvVersion, tvUpdate, tvAppCount, tvFeatureCount;
    private TextView tvStatRules, tvStatApps, tvStatFeatures, tvPresetNow;
    private TextView tvCategoryNow, tvDiagnose, tvRulePack, tvRootState;
    private MaterialButton btnDownload, btnAdvanced, btnUninstallLegacy, btnRuleUpdate;
    private ProgressBar pbUpdate;
    private View advancedBox;
    private boolean advancedOpen = false;
    private UpdateChecker.Result latest;
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<Intent> picker =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
                refreshStatus();
                Toast.makeText(this, "应用列表已更新", Toast.LENGTH_SHORT).show();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        setSupportActionBar((MaterialToolbar) findViewById(R.id.toolbar));

        swMaster = findViewById(R.id.swMaster);
        swAllApps = findViewById(R.id.swAllApps);
        swGlobal = findViewById(R.id.swGlobal);
        swDebug = findViewById(R.id.swDebug);
        swStrong = findViewById(R.id.swSafe);
        swRuleAuto = findViewById(R.id.swRuleAuto);
        swForegroundOnly = findViewById(R.id.swForegroundOnly);
        swHookWebview = findViewById(R.id.swHookWebview);
        swSafeStrong = findViewById(R.id.swSafeStrong);
        swSplashWatch = findViewById(R.id.swSplashWatch);
        swDeepTextHide = findViewById(R.id.swDeepTextHide);
        swBigViewGuard = findViewById(R.id.swBigViewGuard);
        etScope = findViewById(R.id.etScope);
        etCustom = findViewById(R.id.etCustom);
        etExtra = findViewById(R.id.etExtraWords);
        tvVersion = findViewById(R.id.tvVersion);
        tvUpdate = findViewById(R.id.tvUpdate);
        tvAppCount = findViewById(R.id.tvAppCount);
        tvFeatureCount = findViewById(R.id.tvFeatureCount);
        tvStatRules = findViewById(R.id.tvStatRules);
        tvStatApps = findViewById(R.id.tvStatApps);
        tvStatFeatures = findViewById(R.id.tvStatFeatures);
        tvPresetNow = findViewById(R.id.tvPresetNow);
        tvCategoryNow = findViewById(R.id.tvCategoryNow);
        tvDiagnose = findViewById(R.id.tvDiagnose);
        tvRulePack = findViewById(R.id.tvRulePack);
        tvRootState = findViewById(R.id.tvRootState);
        btnDownload = findViewById(R.id.btnDownload);
        btnAdvanced = findViewById(R.id.btnAdvanced);
        btnUninstallLegacy = findViewById(R.id.btnUninstallLegacy);
        btnRuleUpdate = findViewById(R.id.btnRuleUpdate);
        pbUpdate = findViewById(R.id.pbUpdate);
        advancedBox = findViewById(R.id.advancedBox);

        swMaster.setChecked(sp.getBoolean(ModPrefs.KEY_MASTER, true));
        swAllApps.setChecked(sp.getBoolean(ModPrefs.KEY_ALL_APPS, true));
        swGlobal.setChecked(sp.getBoolean(ModPrefs.KEY_GLOBAL, true));
        swDebug.setChecked(sp.getBoolean(ModPrefs.KEY_DEBUG, false));
        swStrong.setChecked(sp.getBoolean(ModPrefs.KEY_STRONG, false));
        swRuleAuto.setChecked(sp.getBoolean(ModPrefs.KEY_RULEPACK_AUTO, true));
        swForegroundOnly.setChecked(sp.getBoolean(ModPrefs.KEY_FOREGROUND_ONLY, false));
        swHookWebview.setChecked(sp.getBoolean(ModPrefs.KEY_HOOK_WEBVIEW, false));
        swSafeStrong.setChecked(sp.getBoolean(ModPrefs.KEY_SAFE_STRONG, true));
        swSplashWatch.setChecked(sp.getBoolean(ModPrefs.KEY_SPLASH_WATCH, true));
        swDeepTextHide.setChecked(sp.getBoolean(ModPrefs.KEY_DEEP_TEXT_HIDE, true));
        swBigViewGuard.setChecked(sp.getBoolean(ModPrefs.KEY_BIG_VIEW_GUARD, true));
        swMaster.setOnCheckedChangeListener((b, c) -> save(false));
        swAllApps.setOnCheckedChangeListener((b, c) -> { save(false); refreshStatus(); });
        swGlobal.setOnCheckedChangeListener((b, c) -> save(false));
        swDebug.setOnCheckedChangeListener((b, c) -> save(false));
        swStrong.setOnCheckedChangeListener((b, c) -> { save(false); refreshStatus(); });
        swRuleAuto.setOnCheckedChangeListener((b, c) -> save(false));
        swForegroundOnly.setOnCheckedChangeListener((b, c) -> save(false));
        swHookWebview.setOnCheckedChangeListener((b, c) -> { save(false); refreshStatus(); });
        swSafeStrong.setOnCheckedChangeListener((b, c) -> { save(false); refreshStatus(); });
        swSplashWatch.setOnCheckedChangeListener((b, c) -> save(false));
        swDeepTextHide.setOnCheckedChangeListener((b, c) -> save(false));
        swBigViewGuard.setOnCheckedChangeListener((b, c) -> save(false));

        etScope.setText(sp.getString(ModPrefs.KEY_SCOPE, ""));
        etCustom.setText(sp.getString(ModPrefs.KEY_CUSTOM, ""));
        etExtra.setText(sp.getString(ModPrefs.KEY_EXTRA, ""));

        tvVersion.setText("v" + BuildConfig.APP_VERSION + "  ·  独立签名 / 在线规则库");
        tvFeatureCount.setText("内置 " + GlobalRules.featureCount()
                + " 条基线特征 + 在线规则库，可联网更新，不用等发版");
        tvUpdate.setText("点「检查更新」，新版本会直接在应用内下载并安装");
        refreshStatus();
        buildRuleCards();

        if (legacyInstalled()) {
            btnUninstallLegacy.setVisibility(View.VISIBLE);
            btnUninstallLegacy.setOnClickListener(v -> cleanLegacy());
        } else {
            btnUninstallLegacy.setVisibility(View.GONE);
        }

        findViewById(R.id.btnPickApps).setOnClickListener(v -> openPicker(AppPickerActivity.MODE_SCOPE));
        findViewById(R.id.btnPickExclude).setOnClickListener(v -> openPicker(AppPickerActivity.MODE_EXCLUDE));
        findViewById(R.id.btnOpenManager).setOnClickListener(v -> openManager());
        findViewById(R.id.btnCopyAll).setOnClickListener(v -> copyScope());
        findViewById(R.id.btnReset).setOnClickListener(v -> resetRecommended());
        findViewById(R.id.btnFixBlackScreen).setOnClickListener(v -> fixBlackScreen());
        findViewById(R.id.btnEnableAllRules).setOnClickListener(v -> applyPreset("aggressive"));
        findViewById(R.id.btnPresetSimple).setOnClickListener(v -> applyPreset("simple"));
        findViewById(R.id.btnPresetBalanced).setOnClickListener(v -> applyPreset("balanced"));
        findViewById(R.id.btnPresetAggressive).setOnClickListener(v -> applyPreset("aggressive"));

        findViewById(R.id.btnCatAll).setOnClickListener(v -> setCategories(""));
        findViewById(R.id.btnCatUser).setOnClickListener(v -> setCategories(ModPrefs.CAT_USER));
        findViewById(R.id.btnCatGame).setOnClickListener(v -> setCategories(ModPrefs.CAT_GAME));
        findViewById(R.id.btnCatUserGame).setOnClickListener(v ->
                setCategories(ModPrefs.CAT_USER + "," + ModPrefs.CAT_GAME));
        findViewById(R.id.btnCatPick).setOnClickListener(v -> openPicker(AppPickerActivity.MODE_SCOPE));

        findViewById(R.id.btnExportCfg).setOnClickListener(v -> exportConfig());
        findViewById(R.id.btnImportCfg).setOnClickListener(v -> importConfig());
        findViewById(R.id.btnCopyDiagnose).setOnClickListener(v -> copyDiagnose());
        findViewById(R.id.btnOpenLogs).setOnClickListener(v ->
                startActivity(new Intent(this, LogActivity.class)));
        btnRuleUpdate.setOnClickListener(v -> updateRulePack());
        btnAdvanced.setOnClickListener(v -> toggleAdvanced());
        findViewById(R.id.btnSave).setOnClickListener(v -> save(true));
        findViewById(R.id.btnCheckUpdate).setOnClickListener(v -> checkUpdate());
        findViewById(R.id.btnRepo).setOnClickListener(v -> openUrl(UpdateChecker.REPO_URL));

        View.OnFocusChangeListener autoSave = (v, hasFocus) -> { if (!hasFocus) save(false); };
        etScope.setOnFocusChangeListener(autoSave);
        etCustom.setOnFocusChangeListener(autoSave);
        etExtra.setOnFocusChangeListener(autoSave);

        save(false);
        detectRoot();
        if (sp.getBoolean(ModPrefs.KEY_RULEPACK_AUTO, true)) updateRulePackSilent();
        cleanLegacySilent();
    }

    // ---------------- 在线规则库 ----------------

    private void updateRulePackSilent() {
        io.execute(() -> {
            RulePack.Status s = RulePack.download(this);
            runOnUiThread(() -> { if (!isFinishing() && !isDestroyed()) showRulePack(s, false); });
        });
    }

    private void updateRulePack() {
        tvRulePack.setText("正在从 GitHub 更新识别库…");
        btnRuleUpdate.setEnabled(false);
        io.execute(() -> {
            RulePack.Status s = RulePack.download(this);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                btnRuleUpdate.setEnabled(true);
                showRulePack(s, true);
                ConfigBridge.publish(MainActivity.this);
            });
        });
    }

    private void showRulePack(RulePack.Status s, boolean toast) {
        if (s != null && s.ok) {
            tvRulePack.setText("识别库：" + s.version + "  ·  " + s.date
                    + "  ·  " + s.total + " 条特征（内置基线 + 在线库合并）");
            if (toast) Toast.makeText(this, "识别库已更新到 " + s.version, Toast.LENGTH_SHORT).show();
        } else {
            tvRulePack.setText("识别库：" + RulePack.currentVersion(this)
                    + " (" + RulePack.currentTime(this) + ")"
                    + "  ·  在线更新失败，正在使用内置基线"
                    + (s != null && s.error != null ? "：" + s.error : ""));
            if (toast) Toast.makeText(this, "更新失败，已回退内置基线", Toast.LENGTH_SHORT).show();
        }
    }

    private void detectRoot() {
        io.execute(() -> {
            boolean root = false;
            try {
                Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "id -u"});
                java.io.BufferedReader br = new java.io.BufferedReader(
                        new java.io.InputStreamReader(p.getInputStream()));
                String line = br.readLine();
                br.close();
                p.waitFor();
                root = line != null && line.trim().equals("0");
            } catch (Throwable ignored) { }
            final boolean ok = root;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                tvRootState.setText(ok
                        ? "Root：已授权 ✓ 配置与识别库写入 /data/local/tmp，所有 App 进程实时可读，设置立即生效"
                        : "Root：未授权（可在 KSU / Magisk 里授权）。未授权时走 ContentProvider + XSharedPreferences，部分 ROM 可能延迟生效");
                if (ok) ConfigBridge.createGlobalDir();
            });
        });
    }

    // ---------------- 单图标 / 清理旧版 ----------------

    private void cleanLegacySilent() {
        io.execute(() -> {
            String[] olds = {
                    "com.yuanbao.adcleaner",
                    "org.matrix.vector.manager"
            };
            for (String p : olds) {
                if (!hasPackage(p)) continue;
                try {
                    Process pr = Runtime.getRuntime().exec(new String[]{"su", "-c", "pm uninstall " + p});
                    pr.waitFor();
                    pr.destroy();
                } catch (Throwable ignored) { }
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                btnUninstallLegacy.setVisibility(legacyInstalled() ? View.VISIBLE : View.GONE);
            });
        });
    }

    private void cleanLegacy() {
        io.execute(() -> {
            StringBuilder done = new StringBuilder();
            String[] olds = {"com.yuanbao.adcleaner", "org.matrix.vector.manager"};
            for (String p : olds) {
                if (!hasPackage(p)) continue;
                boolean ok = false;
                try {
                    Process pr = Runtime.getRuntime().exec(new String[]{"su", "-c", "pm uninstall " + p});
                    pr.waitFor();
                    pr.destroy();
                    ok = !hasPackage(p);
                } catch (Throwable ignored) { }
                if (!ok) startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + p))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                done.append(p).append(ok ? " 已清理\n" : " 需手动确认\n");
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                btnUninstallLegacy.setVisibility(legacyInstalled() ? View.VISIBLE : View.GONE);
                Toast.makeText(this, done.length() == 0 ? "没有旧版残留" : done.toString().trim(),
                        Toast.LENGTH_LONG).show();
            });
        });
    }

    private void openPicker(String mode) {
        Intent i = new Intent(this, AppPickerActivity.class);
        i.putExtra(AppPickerActivity.EXTRA_MODE, mode);
        picker.launch(i);
    }

    private void setCategories(String cats) {
        sp.edit().putString(ModPrefs.KEY_CATEGORIES, cats)
                .putBoolean(ModPrefs.KEY_ALL_APPS, true).apply();
        ConfigBridge.publish(this);
        swAllApps.setChecked(true);
        refreshStatus();
        Toast.makeText(this, cats.isEmpty() ? "已切换为全部应用" : "已按分类自动生效", Toast.LENGTH_SHORT).show();
    }

    private void buildRuleCards() {
        LinearLayout box = findViewById(R.id.rulesContainer);
        box.removeAllViews();
        int idx = 1;
        for (Rule r : AdRules.all()) {
            View item = LayoutInflater.from(this).inflate(R.layout.item_rule, box, false);
            ((TextView) item.findViewById(R.id.ruleTitle)).setText(idx + ". " + r.title);
            ((TextView) item.findViewById(R.id.ruleDesc)).setText(r.desc);
            SwitchMaterial sw = item.findViewById(R.id.ruleSwitch);
            sw.setChecked(sp.getBoolean(r.key(), r.defaultOn));
            sw.setOnCheckedChangeListener((b, c) -> {
                sp.edit().putBoolean(r.key(), c).apply();
                ConfigBridge.publish(this);
                refreshStatus();
            });
            box.addView(item);
            idx++;
        }
    }

    private void refreshStatus() {
        int on = 0;
        for (Rule r : AdRules.all()) if (sp.getBoolean(r.key(), r.defaultOn)) on++;
        tvStatRules.setText(on + " / " + AdRules.all().size() + " 条规则启用");

        String cats = sp.getString(ModPrefs.KEY_CATEGORIES, "");
        if (sp.getBoolean(ModPrefs.KEY_ALL_APPS, true)) {
            tvStatApps.setText(cats.isEmpty() ? "全局生效" : "按分类生效");
            tvAppCount.setText(cats.isEmpty()
                    ? "已应用到全部应用（自动识别，跳过系统关键进程与管理器）"
                    : "当前分类：" + catText(cats) + "，自动识别新装应用");
        } else {
            int n = countPackages(sp.getString(ModPrefs.KEY_SCOPE, ""));
            tvStatApps.setText("指定 " + n + " 个应用");
            tvAppCount.setText("已指定 " + n + " 个应用生效");
        }
        tvCategoryNow.setText("当前：" + (cats.isEmpty() ? "不分类（全部）" : catText(cats)));

        int ex = countPackages(sp.getString(ModPrefs.KEY_EXCLUDE, ""));
        tvStatFeatures.setText(GlobalRules.featureCount() + " 基线特征"
                + (ex > 0 ? " · 排除 " + ex + " 个" : ""));

        String p = sp.getString(ModPrefs.KEY_PRESET, "balanced");
        boolean strong = sp.getBoolean(ModPrefs.KEY_STRONG, false);
        boolean safe = sp.getBoolean(ModPrefs.KEY_SAFE_STRONG, true);
        tvPresetNow.setText("当前预设：" + ("simple".equals(p) ? "极简" : "aggressive".equals(p) ? "激进" : "均衡")
                + "  ·  " + (strong ? (safe ? "强拦截（安全护栏生效，不会黑屏）" : "强拦截（护栏已关，高风险）")
                : "安全模式（推荐）"));
        tvDiagnose.setText(diagnoseText());
    }

    private String catText(String cats) {
        StringBuilder sb = new StringBuilder();
        if (cats.contains(ModPrefs.CAT_USER)) sb.append("用户 ");
        if (cats.contains(ModPrefs.CAT_GAME)) sb.append("游戏 ");
        if (cats.contains(ModPrefs.CAT_SYSTEM)) sb.append("系统 ");
        return sb.toString().trim();
    }

    private static int countPackages(String raw) {
        if (raw == null || raw.trim().isEmpty()) return 0;
        int n = 0;
        for (String s : raw.split("[\\s,;]+")) if (!s.trim().isEmpty()) n++;
        return n;
    }

    private void applyPreset(String mode) {
        SharedPreferences.Editor e = sp.edit();
        e.putString(ModPrefs.KEY_PRESET, mode)
                .putBoolean(ModPrefs.KEY_GLOBAL, true)
                .putBoolean(ModPrefs.KEY_MASTER, true)
                .putBoolean(ModPrefs.KEY_STRONG, "aggressive".equals(mode))
                .putBoolean(ModPrefs.KEY_SAFE_STRONG, true) // 无论哪种预设，护栏都强制开
                .putBoolean(ModPrefs.KEY_SPLASH_WATCH, true)
                .putBoolean(ModPrefs.KEY_BIG_VIEW_GUARD, true);
        for (Rule r : AdRules.all()) {
            boolean on;
            if (r.action.startsWith("STRONG_")) {
                // v3.2.0：吞调用类高风险规则永不因预设被打开
                on = false;
            } else if ("simple".equals(mode)) {
                on = r.id.equals("hide_ad_views") || r.id.equals("auto_skip_splash")
                        || r.id.equals("block_ad_url") || r.id.equals("webview_intercept");
            } else if ("aggressive".equals(mode)) {
                on = true;
            } else {
                on = r.defaultOn;
            }
            e.putBoolean(r.key(), on);
        }
        e.apply();
        ConfigBridge.publish(this);

        swGlobal.setChecked(true);
        swMaster.setChecked(true);
        swStrong.setChecked("aggressive".equals(mode));
        LinearLayout box = findViewById(R.id.rulesContainer);
        for (int i = 0; i < box.getChildCount(); i++) {
            SwitchMaterial s = box.getChildAt(i).findViewById(R.id.ruleSwitch);
            if (s == null) continue;
            Rule r = AdRules.all().get(i);
            s.setOnCheckedChangeListener(null);
            s.setChecked(sp.getBoolean(r.key(), r.defaultOn));
            s.setOnCheckedChangeListener((b, c) -> {
                sp.edit().putBoolean(r.key(), c).apply();
                ConfigBridge.publish(this);
                refreshStatus();
            });
        }
        refreshStatus();
        Toast.makeText(this, "已切换预设，重启目标 App 生效", Toast.LENGTH_SHORT).show();
    }

    private String diagnoseText() {
        StringBuilder sb = new StringBuilder();
        sb.append("模块：").append(BuildConfig.MODULE_PACKAGE).append('\n');
        sb.append("版本：v").append(BuildConfig.APP_VERSION).append(" (").append(getVersionCode()).append(")\n");
        sb.append("签名：").append(signatureSha256()).append('\n');
        sb.append("识别库：").append(RulePack.currentVersion(this)).append(" / ").append(RulePack.currentTime(this)).append('\n');
        sb.append("配置通道：").append(new File(ConfigBridge.GLOBAL_CONFIG).exists()
                ? "root 全局 JSON ✓" : "XSharedPreferences（建议授权 root）").append('\n');
        sb.append("系统：Android ").append(Build.VERSION.RELEASE).append(" / API ").append(Build.VERSION.SDK_INT)
                .append(" / ").append(Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "-").append('\n');
        sb.append("设备：").append(Build.MODEL).append('\n');
        sb.append("LSPosed 管理器：").append(hasPackage("org.lsposed.manager") ? "已安装" : "未检测到").append('\n');
        sb.append("强拦截：").append(sp.getBoolean(ModPrefs.KEY_STRONG, false) ? "开" : "关").append('\n');
        sb.append("安全护栏（防黑屏）：").append(sp.getBoolean(ModPrefs.KEY_SAFE_STRONG, true) ? "开（推荐）" : "关（高风险）").append('\n');
        sb.append("开屏延迟巡检：").append(sp.getBoolean(ModPrefs.KEY_SPLASH_WATCH, true) ? "开" : "关").append('\n');
        sb.append("大布局保护：").append(sp.getBoolean(ModPrefs.KEY_BIG_VIEW_GUARD, true) ? "开" : "关").append('\n');
        sb.append("仅前台生效：").append(sp.getBoolean(ModPrefs.KEY_FOREGROUND_ONLY, false) ? "开" : "关").append('\n');
        sb.append("Hook 系统 WebView：").append(sp.getBoolean(ModPrefs.KEY_HOOK_WEBVIEW, false) ? "开" : "关（默认排除）").append('\n');
        sb.append("日志归属：宿主 View / 前台应用 / 注入包 三字段分离");
        return sb.toString();
    }

    private int getVersionCode() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode; }
        catch (Exception e) { return -1; }
    }

    private String signatureSha256() {
        try {
            PackageInfo pi;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pi = getPackageManager().getPackageInfo(getPackageName(),
                        PackageManager.GET_SIGNING_CERTIFICATES);
                Signature[] sigs = pi.signingInfo.getApkContentsSigners();
                if (sigs != null && sigs.length > 0) return sha(sigs[0].toByteArray());
            } else {
                pi = getPackageManager().getPackageInfo(getPackageName(), PackageManager.GET_SIGNATURES);
                if (pi.signatures != null && pi.signatures.length > 0) return sha(pi.signatures[0].toByteArray());
            }
        } catch (Throwable ignored) { }
        return "读取失败";
    }

    private static String sha(byte[] b) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(b);
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < Math.min(h.length, 8); i++) s.append(String.format("%02X", h[i]));
            return s.toString() + "…";
        } catch (Exception e) { return "计算失败"; }
    }

    private boolean hasPackage(String pkg) {
        try { getPackageManager().getPackageInfo(pkg, 0); return true; }
        catch (Exception e) { return false; }
    }

    private boolean legacyInstalled() {
        return hasPackage(BuildConfig.LEGACY_PACKAGE) || hasPackage("org.matrix.vector.manager");
    }

    private void copyDiagnose() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("adcleaner_diagnose", diagnoseText()));
            Toast.makeText(this, "诊断信息已复制", Toast.LENGTH_SHORT).show();
        }
    }

    private void exportConfig() {
        try {
            JSONObject j = new JSONObject();
            j.put(ModPrefs.KEY_MASTER, swMaster.isChecked());
            j.put(ModPrefs.KEY_ALL_APPS, swAllApps.isChecked());
            j.put(ModPrefs.KEY_GLOBAL, swGlobal.isChecked());
            j.put(ModPrefs.KEY_DEBUG, swDebug.isChecked());
            j.put(ModPrefs.KEY_STRONG, swStrong.isChecked());
            j.put(ModPrefs.KEY_FOREGROUND_ONLY, swForegroundOnly.isChecked());
            j.put(ModPrefs.KEY_HOOK_WEBVIEW, swHookWebview.isChecked());
            j.put(ModPrefs.KEY_SAFE_STRONG, swSafeStrong.isChecked());
            j.put(ModPrefs.KEY_SPLASH_WATCH, swSplashWatch.isChecked());
            j.put(ModPrefs.KEY_DEEP_TEXT_HIDE, swDeepTextHide.isChecked());
            j.put(ModPrefs.KEY_BIG_VIEW_GUARD, swBigViewGuard.isChecked());
            j.put(ModPrefs.KEY_SCOPE, etScope.getText().toString().trim());
            j.put(ModPrefs.KEY_EXCLUDE, sp.getString(ModPrefs.KEY_EXCLUDE, ""));
            j.put(ModPrefs.KEY_CATEGORIES, sp.getString(ModPrefs.KEY_CATEGORIES, ""));
            j.put(ModPrefs.KEY_CUSTOM, etCustom.getText().toString().trim());
            j.put(ModPrefs.KEY_EXTRA, etExtra.getText().toString().trim());
            j.put(ModPrefs.KEY_PRESET, sp.getString(ModPrefs.KEY_PRESET, "balanced"));
            JSONObject rules = new JSONObject();
            for (Rule r : AdRules.all()) rules.put(r.key(), sp.getBoolean(r.key(), r.defaultOn));
            j.put("rules", rules);
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("adcleaner_config", j.toString()));
                Toast.makeText(this, "配置已复制", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) { Toast.makeText(this, "导出失败", Toast.LENGTH_SHORT).show(); }
    }

    private void importConfig() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || cm.getPrimaryClip() == null || cm.getPrimaryClip().getItemCount() == 0) {
                Toast.makeText(this, "剪贴板为空", Toast.LENGTH_SHORT).show(); return;
            }
            String text = String.valueOf(cm.getPrimaryClip().getItemAt(0).getText());
            JSONObject j = new JSONObject(text);
            SharedPreferences.Editor e = sp.edit();
            e.putBoolean(ModPrefs.KEY_MASTER, j.optBoolean(ModPrefs.KEY_MASTER, true))
                    .putBoolean(ModPrefs.KEY_ALL_APPS, j.optBoolean(ModPrefs.KEY_ALL_APPS, true))
                    .putBoolean(ModPrefs.KEY_GLOBAL, j.optBoolean(ModPrefs.KEY_GLOBAL, true))
                    .putBoolean(ModPrefs.KEY_DEBUG, j.optBoolean(ModPrefs.KEY_DEBUG, false))
                    .putBoolean(ModPrefs.KEY_STRONG, j.optBoolean(ModPrefs.KEY_STRONG, false))
                    .putBoolean(ModPrefs.KEY_FOREGROUND_ONLY, j.optBoolean(ModPrefs.KEY_FOREGROUND_ONLY, false))
                    .putBoolean(ModPrefs.KEY_HOOK_WEBVIEW, j.optBoolean(ModPrefs.KEY_HOOK_WEBVIEW, false))
                    .putBoolean(ModPrefs.KEY_SAFE_STRONG, j.optBoolean(ModPrefs.KEY_SAFE_STRONG, true))
                    .putBoolean(ModPrefs.KEY_SPLASH_WATCH, j.optBoolean(ModPrefs.KEY_SPLASH_WATCH, true))
                    .putBoolean(ModPrefs.KEY_DEEP_TEXT_HIDE, j.optBoolean(ModPrefs.KEY_DEEP_TEXT_HIDE, true))
                    .putBoolean(ModPrefs.KEY_BIG_VIEW_GUARD, j.optBoolean(ModPrefs.KEY_BIG_VIEW_GUARD, true))
                    .putString(ModPrefs.KEY_SCOPE, j.optString(ModPrefs.KEY_SCOPE, ""))
                    .putString(ModPrefs.KEY_EXCLUDE, j.optString(ModPrefs.KEY_EXCLUDE, ""))
                    .putString(ModPrefs.KEY_CATEGORIES, j.optString(ModPrefs.KEY_CATEGORIES, ""))
                    .putString(ModPrefs.KEY_CUSTOM, j.optString(ModPrefs.KEY_CUSTOM, ""))
                    .putString(ModPrefs.KEY_EXTRA, j.optString(ModPrefs.KEY_EXTRA, ""))
                    .putString(ModPrefs.KEY_PRESET, j.optString(ModPrefs.KEY_PRESET, "balanced"));
            JSONObject rules = j.optJSONObject("rules");
            if (rules != null) for (Rule r : AdRules.all()) e.putBoolean(r.key(), rules.optBoolean(r.key(), r.defaultOn));
            e.apply();
            ConfigBridge.publish(this);
            Toast.makeText(this, "导入成功", Toast.LENGTH_SHORT).show();
            recreate();
        } catch (Exception e) { Toast.makeText(this, "配置格式不对", Toast.LENGTH_SHORT).show(); }
    }

    private void resetRecommended() {
        SharedPreferences.Editor e = sp.edit();
        e.putBoolean(ModPrefs.KEY_MASTER, true)
                .putBoolean(ModPrefs.KEY_ALL_APPS, true)
                .putBoolean(ModPrefs.KEY_GLOBAL, true)
                .putBoolean(ModPrefs.KEY_DEBUG, false)
                .putBoolean(ModPrefs.KEY_STRONG, false)
                .putBoolean(ModPrefs.KEY_RULEPACK_AUTO, true)
                .putBoolean(ModPrefs.KEY_FOREGROUND_ONLY, false)
                .putBoolean(ModPrefs.KEY_HOOK_WEBVIEW, false)
                .putBoolean(ModPrefs.KEY_SAFE_STRONG, true)
                .putBoolean(ModPrefs.KEY_SPLASH_WATCH, true)
                .putBoolean(ModPrefs.KEY_DEEP_TEXT_HIDE, true)
                .putBoolean(ModPrefs.KEY_BIG_VIEW_GUARD, true)
                .putBoolean(ModPrefs.KEY_QUIET_MISSING, true)
                .putString(ModPrefs.KEY_SCOPE, "")
                .putString(ModPrefs.KEY_EXCLUDE, "")
                .putString(ModPrefs.KEY_CATEGORIES, "")
                .putString(ModPrefs.KEY_CUSTOM, "")
                .putString(ModPrefs.KEY_EXTRA, "")
                .putString(ModPrefs.KEY_PRESET, "balanced");
        for (Rule r : AdRules.all()) e.putBoolean(r.key(), r.defaultOn);
        e.apply();
        ConfigBridge.publish(this);
        Toast.makeText(this, "已恢复推荐设置", Toast.LENGTH_SHORT).show();
        recreate();
    }

    /** ★ v3.2.0「一键修复」：关强拦截 / 开安全护栏 / 开延迟巡检 / 高风险规则强制关 */
    private void fixBlackScreen() {
        SharedPreferences.Editor e = sp.edit();
        e.putBoolean(ModPrefs.KEY_STRONG, false)
                .putBoolean(ModPrefs.KEY_SAFE_STRONG, true)
                .putBoolean(ModPrefs.KEY_SPLASH_WATCH, true)
                .putBoolean(ModPrefs.KEY_DEEP_TEXT_HIDE, true)
                .putBoolean(ModPrefs.KEY_BIG_VIEW_GUARD, true)
                .putBoolean(ModPrefs.KEY_QUIET_MISSING, true)
                .putBoolean(ModPrefs.KEY_HOOK_WEBVIEW, false)
                .putString(ModPrefs.KEY_PRESET, "balanced");
        String[] dangerous = {"block_ad_dialog", "block_ad_intent", "block_ad_activity",
                "block_ad_deeplink", "trim_recommend", "block_sdk_init", "block_ad_toast"};
        for (String id : dangerous) e.putBoolean("rule_" + id, false);
        e.apply();
        ConfigBridge.publish(this);
        Toast.makeText(this,
                "已修复：关闭强拦截、开启安全护栏与延迟巡检。\n强制停止并重新打开目标 App 生效",
                Toast.LENGTH_LONG).show();
        recreate();
    }

    private void toggleAdvanced() {
        advancedOpen = !advancedOpen;
        advancedBox.setVisibility(advancedOpen ? View.VISIBLE : View.GONE);
        btnAdvanced.setText(advancedOpen ? "收起高级设置 ▲" : "高级设置（自定义 / 调试）▼");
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
            if (i == null) i = getPackageManager().getLaunchIntentForPackage("com.lyu323.lightclean.manager");
            if (i == null) i = getPackageManager().getLaunchIntentForPackage("org.matrix.vector.manager");
            if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); }
            else Toast.makeText(this, "未找到 LSPosed 管理器", Toast.LENGTH_SHORT).show();
        } catch (Exception e) { Toast.makeText(this, "无法打开管理器", Toast.LENGTH_SHORT).show(); }
    }

    private void save(boolean showToast) {
        sp.edit()
                .putBoolean(ModPrefs.KEY_MASTER, swMaster.isChecked())
                .putBoolean(ModPrefs.KEY_ALL_APPS, swAllApps.isChecked())
                .putBoolean(ModPrefs.KEY_GLOBAL, swGlobal.isChecked())
                .putBoolean(ModPrefs.KEY_DEBUG, swDebug.isChecked())
                .putBoolean(ModPrefs.KEY_STRONG, swStrong.isChecked())
                .putBoolean(ModPrefs.KEY_RULEPACK_AUTO, swRuleAuto.isChecked())
                .putBoolean(ModPrefs.KEY_FOREGROUND_ONLY, swForegroundOnly.isChecked())
                .putBoolean(ModPrefs.KEY_HOOK_WEBVIEW, swHookWebview.isChecked())
                .putBoolean(ModPrefs.KEY_SAFE_STRONG, swSafeStrong.isChecked())
                .putBoolean(ModPrefs.KEY_SPLASH_WATCH, swSplashWatch.isChecked())
                .putBoolean(ModPrefs.KEY_DEEP_TEXT_HIDE, swDeepTextHide.isChecked())
                .putBoolean(ModPrefs.KEY_BIG_VIEW_GUARD, swBigViewGuard.isChecked())
                .putBoolean(ModPrefs.KEY_QUIET_MISSING, true)
                .putString(ModPrefs.KEY_SCOPE, etScope.getText().toString().trim())
                .putString(ModPrefs.KEY_CUSTOM, etCustom.getText().toString().trim())
                .putString(ModPrefs.KEY_EXTRA, etExtra.getText().toString().trim())
                .apply();
        // 关键：推到 root 全局目录，让所有目标 App 进程立即读到最新配置
        ConfigBridge.publish(this);
        if (showToast) Toast.makeText(this, "已保存并下发配置，重启目标 App 后生效", Toast.LENGTH_SHORT).show();
    }

    private void checkUpdate() {
        tvUpdate.setText("正在检查更新…");
        pbUpdate.setVisibility(View.GONE);
        btnDownload.setOnClickListener(null);
        btnDownload.setVisibility(View.GONE);
        latest = null;
        io.execute(() -> {
            final UpdateChecker.Result res = UpdateChecker.check();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (res.error != null) { tvUpdate.setText("检查失败：" + res.error + "，可打开仓库查看"); return; }
                if (res.tag == null || res.tag.isEmpty()) { tvUpdate.setText("仓库暂未发布 Release"); return; }
                String local = BuildConfig.APP_VERSION;
                String remote = res.tag.startsWith("v") ? res.tag.substring(1) : res.tag;
                boolean hasNew = !local.equals(remote);
                latest = res;
                if (!hasNew) { tvUpdate.setText("当前 v" + local + "   ·   已是最新版本"); return; }
                if (res.apkUrl == null) {
                    tvUpdate.setText("最新 " + res.tag + "（该 Release 未附 APK）");
                    btnDownload.setVisibility(View.VISIBLE);
                    btnDownload.setText("打开 Release 页面");
                    btnDownload.setOnClickListener(v -> openUrl(res.url));
                    return;
                }
                tvUpdate.setText("当前 v" + local + "   ·   最新 " + res.tag + "\n点击右侧按钮在应用内下载并安装");
                btnDownload.setVisibility(View.VISIBLE);
                btnDownload.setText("应用内下载并安装");
                btnDownload.setOnClickListener(v -> startDownload());
            });
        });
    }

    private void startDownload() {
        if (latest == null || latest.apkUrl == null) return;
        final String url = latest.apkUrl;
        final String name = latest.apkName;
        pbUpdate.setVisibility(View.VISIBLE);
        pbUpdate.setProgress(0);
        btnDownload.setEnabled(false);
        tvUpdate.setText("正在下载 " + (name == null ? "APK" : name) + " …  0%");
        io.execute(() -> {
            File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            File f = UpdateChecker.download(url, name, dir,
                    (pct, done, total) -> runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        pbUpdate.setProgress(pct);
                        tvUpdate.setText("正在下载 …  " + pct + "%  (" + (done / 1024 / 1024) + " MB)");
                    }));
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                btnDownload.setEnabled(true);
                if (f == null) {
                    pbUpdate.setVisibility(View.GONE);
                    tvUpdate.setText("应用内下载失败，可改用浏览器下载");
                    btnDownload.setText("改用浏览器下载");
                    btnDownload.setOnClickListener(v -> openUrl(url));
                    return;
                }
                tvUpdate.setText("下载完成（" + (f.length() / 1024 / 1024) + " MB），正在调起系统安装…");
                if (!ApkInstaller.install(MainActivity.this, f)) {
                    tvUpdate.setText("无法调起安装器，请手动安装下载目录里的 APK");
                    btnDownload.setText("改用浏览器下载");
                    btnDownload.setOnClickListener(v -> openUrl(url));
                }
            });
        });
    }

    private void openUrl(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) { Toast.makeText(this, "无法打开链接", Toast.LENGTH_SHORT).show(); }
    }

    @Override
    protected void onDestroy() { super.onDestroy(); io.shutdownNow(); }
}
