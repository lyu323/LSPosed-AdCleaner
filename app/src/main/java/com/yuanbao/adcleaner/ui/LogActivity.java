package com.yuanbao.adcleaner.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.yuanbao.adcleaner.R;
import com.yuanbao.adcleaner.core.HookLog;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 拦截日志 v3.2.0：真实宿主应用、命中统计、安全护栏诊断 */
public class LogActivity extends AppCompatActivity {

    private final List<Entry> all = new ArrayList<>();
    private final List<Entry> shown = new ArrayList<>();
    private final List<String> apps = new ArrayList<>();
    private LogAdapter adapter;
    private String filter = "";
    private String appFilter = "";
    private TextView tvEmpty, tvStat, tvScope, tvFilterNow, tvHit, tvAdvice;
    private LinearLayout appChips;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable autoRefresh = new Runnable() {
        @Override public void run() {
            load(false);
            h.postDelayed(this, 4000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_log);

        MaterialToolbar tb = findViewById(R.id.logToolbar);
        setSupportActionBar(tb);
        tb.setNavigationOnClickListener(v -> finish());

        tvEmpty = findViewById(R.id.tvLogEmpty);
        tvStat = findViewById(R.id.tvLogStat);
        tvScope = findViewById(R.id.tvLogScope);
        tvFilterNow = findViewById(R.id.tvLogFilterNow);
        tvHit = findViewById(R.id.tvLogHit);
        tvAdvice = findViewById(R.id.tvLogAdvice);
        appChips = findViewById(R.id.appChips);
        RecyclerView rv = findViewById(R.id.rvLogs);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new LogAdapter();
        rv.setAdapter(adapter);

        findViewById(R.id.btnLogAll).setOnClickListener(v -> setFilter(""));
        findViewById(R.id.btnLogSuccess).setOnClickListener(v -> setFilter(HookLog.SUCCESS));
        findViewById(R.id.btnLogFail).setOnClickListener(v -> setFilter(HookLog.FAIL));
        findViewById(R.id.btnLogCrash).setOnClickListener(v -> setFilter(HookLog.CRASH));
        findViewById(R.id.btnLogSkip).setOnClickListener(v -> setFilter(HookLog.SKIP));
        findViewById(R.id.btnLogDiag).setOnClickListener(v -> setFilter(HookLog.DIAG));
        findViewById(R.id.btnLogRefresh).setOnClickListener(v -> load(true));
        findViewById(R.id.btnLogClear).setOnClickListener(v -> clear());
        findViewById(R.id.btnLogCopy).setOnClickListener(v -> copyAll());
        findViewById(R.id.btnLogExport).setOnClickListener(v -> exportFile());
        findViewById(R.id.btnLogApps).setOnClickListener(v -> buildAppChips(true));

        load(true);
    }

    @Override protected void onResume() { super.onResume(); h.post(autoRefresh); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(autoRefresh); }

    private void setFilter(String f) { filter = f; refilter(); }

    private void refilter() {
        shown.clear();
        int s = 0, f = 0, c = 0, k = 0, d = 0;
        for (Entry e : all) {
            switch (e.result) {
                case HookLog.SUCCESS: s++; break;
                case HookLog.FAIL: f++; break;
                case HookLog.CRASH: c++; break;
                case HookLog.SKIP: k++; break;
                default: d++; break;
            }
            if (!filter.isEmpty() && !filter.equals(e.result)) continue;
            if (!appFilter.isEmpty() && !appFilter.equals(e.showPkg)) continue;
            shown.add(e);
        }
        tvStat.setText("共 " + all.size() + " 条  ·  成功 " + s + " / 失败 " + f
                + " / 闪退 " + c + " / 跳过 " + k + " / 诊断 " + d);
        tvFilterNow.setText(appFilter.isEmpty() ? "应用：全部"
                : "应用：" + (appNameOf(appFilter).isEmpty() ? appFilter : appNameOf(appFilter)));
        tvEmpty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    private String appNameOf(String pkg) {
        for (Entry e : all) if (pkg.equals(e.showPkg) && !e.app.isEmpty()) return e.app;
        return "";
    }

    private void load(boolean toast) {
        all.clear();
        addFile(HookLog.globalLogFile());
        addFile(HookLog.rotatedLogFile());
        addFile(new File(getFilesDir(), "logs.jsonl"));
        addCrashFiles();
        Collections.sort(all, (a, b) -> Long.compare(b.ts, a.ts));
        if (all.size() > 1200) all.subList(1200, all.size()).clear();
        buildAppChips(false);
        buildScopeDiagnose();
        buildHitStat();
        refilter();
        if (all.isEmpty()) {
            tvEmpty.setText("还没有日志。\n\n排查顺序：\n① LSPosed 里模块已启用且勾选了目标 App\n"
                    + "② 强制停止并重新打开目标 App\n③ 给模块 App 授权 root（KSU 超级用户）\n"
                    + "④ 日志页会自动刷新，或点下方「刷新」");
        } else if (toast) {
            Toast.makeText(this, "已加载 " + all.size() + " 条（自动刷新已开）", Toast.LENGTH_SHORT).show();
        }
    }

    private void addFile(File f) {
        if (f == null || !f.exists() || !f.canRead()) return;
        BufferedReader br = null;
        try {
            br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8));
            String line;
            while ((line = br.readLine()) != null) {
                try {
                    JSONObject j = new JSONObject(line);
                    Entry e = new Entry();
                    e.time = j.optString("time", "");
                    e.ts = j.optLong("ts", 0);
                    e.showPkg = j.optString("pkg", "");
                    e.app = j.optString("app", "");
                    e.inject = j.optString("inject", "");
                    e.host = j.optString("host", "");
                    e.fg = j.optString("fg", "");
                    e.proc = j.optString("proc", "");
                    e.pid = j.optInt("pid", 0);
                    e.rule = j.optString("rule", "");
                    e.action = j.optString("action", "");
                    e.result = j.optString("result", "");
                    e.reason = j.optString("reason", "");
                    e.detail = j.optString("detail", "");
                    if (e.showPkg.isEmpty()) e.showPkg = e.host.isEmpty() ? e.inject : e.host;
                    if (e.app.isEmpty() || e.app.equals(e.showPkg)) e.app = e.showPkg;
                    all.add(e);
                } catch (Throwable ignored) { }
            }
        } catch (Throwable ignored) { }
        finally { if (br != null) try { br.close(); } catch (Throwable ignored) { } }
    }

    private void addCrashFiles() {
        File dir = HookLog.crashDir();
        File[] fs = dir != null ? dir.listFiles() : null;
        if (fs == null) return;
        for (File f : fs) {
            if (!f.getName().endsWith(".log")) continue;
            try {
                byte[] b = new byte[(int) f.length()];
                FileInputStream in = new FileInputStream(f);
                int off = 0, n;
                while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
                in.close();
                String text = new String(b, StandardCharsets.UTF_8);
                String pkg = "";
                for (String line : text.split("\\n")) {
                    if (line.startsWith("应用:") && line.contains("(")) {
                        int a = line.lastIndexOf('(');
                        pkg = line.substring(a + 1, line.length() - 1).trim();
                    }
                }
                Entry e = new Entry();
                e.time = new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS", java.util.Locale.getDefault())
                        .format(new java.util.Date(f.lastModified()));
                e.ts = f.lastModified();
                e.showPkg = pkg; e.app = pkg; e.inject = pkg; e.host = pkg; e.fg = pkg;
                e.rule = "crash_file"; e.action = "独立崩溃文件";
                e.result = HookLog.CRASH;
                e.reason = "目标 App 闪退（独立文件，已强制落盘）";
                e.detail = text.replace('\n', '|');
                all.add(e);
            } catch (Throwable ignored) { }
        }
    }

    private void buildAppChips(boolean forceShow) {
        apps.clear();
        Set<String> seen = new HashSet<>();
        Map<String, String> names = new LinkedHashMap<>();
        for (Entry e : all) {
            if (e.showPkg.isEmpty() || seen.contains(e.showPkg)) continue;
            seen.add(e.showPkg);
            names.put(e.showPkg, e.app);
        }
        apps.addAll(names.keySet());
        appChips.removeAllViews();
        for (String pkg : apps) {
            MaterialButton b = new MaterialButton(this, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            b.setText(names.get(pkg).isEmpty() ? pkg : shortName(names.get(pkg), pkg));
            b.setTextSize(10f);
            b.setMinHeight(0);
            b.setMinimumHeight(0);
            b.setPadding(14, 4, 14, 4);
            b.setOnClickListener(v -> {
                appFilter = appFilter.equals(pkg) ? "" : pkg;
                refilter();
            });
            appChips.addView(b);
        }
        MaterialButton all = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        all.setText("全部应用");
        all.setTextSize(10f);
        all.setMinHeight(0);
        all.setMinimumHeight(0);
        all.setPadding(14, 4, 14, 4);
        all.setOnClickListener(v -> { appFilter = ""; refilter(); });
        appChips.addView(all, 0);
        if (forceShow) {
            Toast.makeText(this, "已列出 " + apps.size() + " 个应用，点名字筛选", Toast.LENGTH_SHORT).show();
        }
    }

    private static String shortName(String app, String pkg) {
        if (app.length() <= 10) return app;
        return app.substring(0, 9) + "…";
    }

    /** 作用域诊断：兼容 v3.2.0 的 inject / ready / parasitic_package 三类引擎日志 */
    private void buildScopeDiagnose() {
        StringBuilder sb = new StringBuilder("作用域诊断（模块实际注入过哪些进程）：\n");
        Map<String, String> best = new LinkedHashMap<>();
        int parasitic = 0;
        for (Entry e : all) {
            if ("engine".equals(e.rule) && "parasitic_package".equals(e.action)) parasitic++;
            if (!"engine".equals(e.rule)) continue;
            if (!"inject".equals(e.action) && !"ready".equals(e.action)
                    && !"start".equals(e.action) && !"duplicate".equals(e.action)) continue;
            String mark;
            if (e.reason.contains("不在作用域")) mark = "○排除";
            else if (e.reason.contains("重复")) mark = "◆去重";
            else if (e.reason.contains("装载完成")) mark = "✓生效";
            else mark = "✓注入";
            String line = "  " + mark + "  " + (e.app.isEmpty() ? e.showPkg : e.app)
                    + "  " + e.showPkg + "  " + e.reason;
            String old = best.get(e.showPkg);
            // 「规则装载完成」优先于「模块已注入」，让状态一眼可确认
            if (old == null || (e.reason.contains("装载完成") && !old.contains("装载完成"))) {
                best.put(e.showPkg, line);
            }
        }
        if (best.isEmpty()) sb.append("  暂无注入记录 —— 目标 App 没被 LSPosed 勾选，或模块未启用");
        else for (String l : best.values()) sb.append(l).append('\n');
        if (parasitic > 0) {
            sb.append("  ◆ 已忽略 ").append(parasitic)
                    .append(" 次 WebView 寄生包回调（v3.2.0 起不再重复装载规则）");
        }
        tvScope.setText(sb.toString().trim());
    }

    /** 命中统计：直接回答「到底有没有拦到」 */
    private void buildHitStat() {
        Map<String, Integer> hits = new LinkedHashMap<>();
        int guard = 0, patrol = 0;
        for (Entry e : all) {
            if (!HookLog.SUCCESS.equals(e.result)) continue;
            if (e.reason.contains("安全护栏")) { guard++; continue; }
            if (e.reason.contains("巡检") || e.reason.startsWith("延迟巡检")) { patrol++; }
            if ("engine".equals(e.rule)) continue;
            Integer n = hits.get(e.rule);
            hits.put(e.rule, n == null ? 1 : n + 1);
        }
        StringBuilder sb = new StringBuilder("实际拦截命中：");
        if (hits.isEmpty()) sb.append(" 暂无（规则已装载但还没匹配到广告 View）");
        else {
            for (Map.Entry<String, Integer> en : hits.entrySet()) {
                sb.append(" ").append(en.getKey()).append("×").append(en.getValue());
            }
        }
        tvHit.setText(sb.toString());

        StringBuilder adv = new StringBuilder();
        if (guard > 0) adv.append("✓ 安全护栏已拦下 ").append(guard)
                .append(" 次高风险吞调用（这些正是黑屏/卡启动的来源）\n");
        if (patrol > 0) adv.append("✓ 延迟巡检命中 ").append(patrol).append(" 次（异步弹出的广告）\n");
        boolean strongOn = false, safeOn = true;
        for (Entry e : all) {
            if (e.detail.contains("强拦截=true")) strongOn = true;
            if (e.detail.contains("安全护栏=false")) safeOn = false;
        }
        if (strongOn && !safeOn) adv.append("⚠ 检测到「强拦截 + 关闭安全护栏」，可能出现黑屏，建议回设置页恢复推荐\n");
        else if (strongOn) adv.append("✓ 强拦截已开，但安全护栏生效：只记录不吞调用，不会黑屏\n");
        if (adv.length() == 0) adv.append("提示：日志按「宿主应用」归属；点上方「按应用」可单独看某个 App。");
        tvAdvice.setText(adv.toString().trim());
    }

    private void clear() {
        clearQuiet(HookLog.globalLogFile());
        clearQuiet(HookLog.rotatedLogFile());
        clearQuiet(new File(getFilesDir(), "logs.jsonl"));
        File dir = HookLog.crashDir();
        File[] fs = dir != null ? dir.listFiles() : null;
        if (fs != null) for (File f : fs) f.delete();
        load(false);
        Toast.makeText(this, "日志已清空", Toast.LENGTH_SHORT).show();
    }

    private static void clearQuiet(File f) {
        try { if (f != null && f.exists()) f.delete(); } catch (Throwable ignored) { }
    }

    private String dump() {
        StringBuilder sb = new StringBuilder("轻净 · 广告精简 拦截日志\n\n");
        sb.append(tvScope.getText()).append("\n\n");
        sb.append(tvHit.getText()).append("\n");
        sb.append(tvAdvice.getText()).append("\n\n");
        for (Entry e : shown) {
            sb.append("[").append(e.time).append("] ").append(resultCn(e.result))
                    .append(" | ").append(e.app).append(" (").append(e.showPkg).append(")")
                    .append(" | ").append(e.rule).append("\n")
                    .append("  宿主=").append(e.host)
                    .append(" / 前台=").append(e.fg)
                    .append(" / 注入=").append(e.inject)
                    .append(" / 进程=").append(e.proc).append("(pid ").append(e.pid).append(")\n")
                    .append("  原因：").append(e.reason).append("\n");
            if (!e.detail.isEmpty()) sb.append("  详情：").append(e.detail).append("\n");
            sb.append("\n");
        }
        return sb.toString();
    }

    private void copyAll() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("adcleaner_logs", dump()));
            Toast.makeText(this, "已复制 " + shown.size() + " 条", Toast.LENGTH_SHORT).show();
        }
    }

    private void exportFile() {
        try {
            File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            if (dir == null) dir = getFilesDir();
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, "adcleaner_logs_"
                    + new java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault())
                    .format(new java.util.Date()) + ".txt");
            FileOutputStream fos = new FileOutputStream(f);
            OutputStreamWriter w = new OutputStreamWriter(fos, StandardCharsets.UTF_8);
            w.write(dump());
            w.flush(); w.close();
            try { fos.getFD().sync(); } catch (Throwable ignored) { }
            Toast.makeText(this, "已导出：" + f.getAbsolutePath(), Toast.LENGTH_LONG).show();
        } catch (Throwable e) {
            Toast.makeText(this, "导出失败，可改用「复制」", Toast.LENGTH_SHORT).show();
        }
    }

    private static String resultCn(String r) {
        if (HookLog.SUCCESS.equals(r)) return "✓成功";
        if (HookLog.FAIL.equals(r)) return "✗失败";
        if (HookLog.CRASH.equals(r)) return "⚠闪退";
        if (HookLog.DIAG.equals(r)) return "◆诊断";
        return "○跳过";
    }

    private static final class Entry {
        String time, showPkg, app, inject, host, fg, proc, rule, action, result, reason, detail;
        int pid;
        long ts;
    }

    private final class LogAdapter extends RecyclerView.Adapter<LogAdapter.VH> {
        @NonNull @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_log, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int pos) {
            Entry e = shown.get(pos);
            holder.badge.setText(resultCn(e.result));
            holder.badge.setTextColor(colorOf(e.result));
            holder.head.setText(e.app + "  ·  " + e.rule);
            holder.pkg.setText(e.time + "  |  " + e.showPkg);
            StringBuilder host = new StringBuilder();
            if (!e.host.isEmpty() && !e.host.equals(e.showPkg)) host.append(" 宿主=").append(e.host);
            if (!e.fg.isEmpty() && !e.fg.equals(e.showPkg)) host.append(" 前台=").append(e.fg);
            if (!e.inject.isEmpty() && !e.inject.equals(e.showPkg)) host.append(" 注入=").append(e.inject);
            if (!e.proc.isEmpty()) host.append(" 进程=").append(e.proc);
            if (host.length() == 0) host.append(" 宿主=").append(e.showPkg);
            holder.host.setText(host.toString().trim());
            holder.reason.setText("原因：" + e.reason);
            if (e.detail.isEmpty()) {
                holder.detail.setVisibility(View.GONE);
            } else {
                holder.detail.setVisibility(View.VISIBLE);
                holder.detail.setText("详情：" + e.detail);
            }
        }

        private int colorOf(String r) {
            if (HookLog.SUCCESS.equals(r)) return 0xFF0FA893;
            if (HookLog.FAIL.equals(r)) return 0xFFE07B39;
            if (HookLog.CRASH.equals(r)) return 0xFFD94F4F;
            if (HookLog.DIAG.equals(r)) return 0xFF5B6BB5;
            return 0xFF77809A;
        }

        @Override public int getItemCount() { return shown.size(); }

        final class VH extends RecyclerView.ViewHolder {
            final TextView badge, head, pkg, host, reason, detail;
            VH(View v) {
                super(v);
                badge = v.findViewById(R.id.logBadge);
                head = v.findViewById(R.id.logHead);
                pkg = v.findViewById(R.id.logPkg);
                host = v.findViewById(R.id.logHost);
                reason = v.findViewById(R.id.logReason);
                detail = v.findViewById(R.id.logDetail);
            }
        }
    }
}
