package com.yuanbao.adcleaner.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.yuanbao.adcleaner.R;
import com.yuanbao.adcleaner.core.HookLog;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 拦截日志：包名、应用名、成功/失败/跳过/闪退、原因、详情 */
public class LogActivity extends AppCompatActivity {

    private final List<Entry> all = new ArrayList<>();
    private final List<Entry> shown = new ArrayList<>();
    private LogAdapter adapter;
    private String filter = "";
    private TextView tvEmpty, tvStat;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_log);

        MaterialToolbar tb = findViewById(R.id.logToolbar);
        setSupportActionBar(tb);
        tb.setNavigationOnClickListener(v -> finish());

        tvEmpty = findViewById(R.id.tvLogEmpty);
        tvStat = findViewById(R.id.tvLogStat);
        RecyclerView rv = findViewById(R.id.rvLogs);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new LogAdapter();
        rv.setAdapter(adapter);

        findViewById(R.id.btnLogAll).setOnClickListener(v -> setFilter(""));
        findViewById(R.id.btnLogSuccess).setOnClickListener(v -> setFilter(HookLog.SUCCESS));
        findViewById(R.id.btnLogFail).setOnClickListener(v -> setFilter(HookLog.FAIL));
        findViewById(R.id.btnLogCrash).setOnClickListener(v -> setFilter(HookLog.CRASH));
        findViewById(R.id.btnLogSkip).setOnClickListener(v -> setFilter(HookLog.SKIP));
        findViewById(R.id.btnLogRefresh).setOnClickListener(v -> load());
        findViewById(R.id.btnLogClear).setOnClickListener(v -> clear());
        findViewById(R.id.btnLogCopy).setOnClickListener(v -> copyAll());

        load();
    }

    private void setFilter(String f) {
        filter = f;
        refilter();
    }

    private void refilter() {
        shown.clear();
        int s = 0, f = 0, c = 0, k = 0;
        for (Entry e : all) {
            if (HookLog.SUCCESS.equals(e.result)) s++;
            else if (HookLog.FAIL.equals(e.result)) f++;
            else if (HookLog.CRASH.equals(e.result)) c++;
            else k++;
            if (filter.isEmpty() || filter.equals(e.result)) shown.add(e);
        }
        tvStat.setText("共 " + all.size() + " 条  ·  成功 " + s + " / 失败 " + f
                + " / 闪退 " + c + " / 跳过 " + k);
        tvEmpty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    private void load() {
        all.clear();
        // root 全局日志优先，私有回传日志合并
        addFile(HookLog.globalLogFile());
        addFile(new File(getFilesDir(), "logs.jsonl"));
        Collections.sort(all, (a, b) -> Long.compare(b.ts, a.ts));
        if (all.size() > 800) all.subList(800, all.size()).clear();
        refilter();
        if (all.isEmpty()) {
            tvEmpty.setText("还没有拦截日志。\n\n请确认：\n① LSPosed 里模块已启用且勾选了目标 App\n② 强制停止并重新打开目标 App\n③ 若已 root，KSU 里给模块 App 授权 root\n④ 点右上角刷新");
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
                    e.pkg = j.optString("pkg", "");
                    e.app = j.optString("app", "");
                    e.rule = j.optString("rule", "");
                    e.action = j.optString("action", "");
                    e.result = j.optString("result", "");
                    e.reason = j.optString("reason", "");
                    e.detail = j.optString("detail", "");
                    all.add(e);
                } catch (Throwable ignored) { }
            }
        } catch (Throwable ignored) { }
        finally { if (br != null) try { br.close(); } catch (Throwable ignored) { } }
    }

    private void clear() {
        clearQuiet(HookLog.globalLogFile());
        clearQuiet(new File(getFilesDir(), "logs.jsonl"));
        load();
        Toast.makeText(this, "日志已清空", Toast.LENGTH_SHORT).show();
    }

    private static void clearQuiet(File f) {
        try { if (f != null && f.exists()) f.delete(); } catch (Throwable ignored) { }
    }

    private void copyAll() {
        StringBuilder sb = new StringBuilder("轻净 · 广告精简 拦截日志\n\n");
        for (Entry e : shown) {
            sb.append("[").append(e.time).append("] ").append(resultCn(e.result))
                    .append(" | ").append(e.app).append(" (").append(e.pkg).append(")")
                    .append(" | ").append(e.rule).append("\n")
                    .append("  原因：").append(e.reason).append("\n");
            if (!e.detail.isEmpty()) sb.append("  详情：").append(e.detail).append("\n");
            sb.append("\n");
        }
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("adcleaner_logs", sb.toString()));
            Toast.makeText(this, "已复制 " + shown.size() + " 条日志", Toast.LENGTH_SHORT).show();
        }
    }

    private static String resultCn(String r) {
        if (HookLog.SUCCESS.equals(r)) return "✓成功";
        if (HookLog.FAIL.equals(r)) return "✗失败";
        if (HookLog.CRASH.equals(r)) return "⚠闪退/异常";
        return "○跳过";
    }

    private static final class Entry {
        String time, pkg, app, rule, action, result, reason, detail;
        long ts;
    }

    private final class LogAdapter extends RecyclerView.Adapter<LogAdapter.VH> {
        @NonNull @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_log, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int pos) {
            Entry e = shown.get(pos);
            h.badge.setText(resultCn(e.result));
            h.badge.setTextColor(colorOf(e.result));
            h.head.setText(e.app + "  ·  " + e.rule);
            h.pkg.setText(e.time + "  |  " + e.pkg);
            h.reason.setText("原因：" + e.reason);
            if (e.detail.isEmpty()) {
                h.detail.setVisibility(View.GONE);
            } else {
                h.detail.setVisibility(View.VISIBLE);
                h.detail.setText("详情：" + e.detail);
            }
        }

        private int colorOf(String r) {
            if (HookLog.SUCCESS.equals(r)) return 0xFF0FA893;
            if (HookLog.FAIL.equals(r)) return 0xFFE07B39;
            if (HookLog.CRASH.equals(r)) return 0xFFD94F4F;
            return 0xFF77809A;
        }

        @Override public int getItemCount() { return shown.size(); }

        final class VH extends RecyclerView.ViewHolder {
            final TextView badge, head, pkg, reason, detail;
            VH(View v) {
                super(v);
                badge = v.findViewById(R.id.logBadge);
                head = v.findViewById(R.id.logHead);
                pkg = v.findViewById(R.id.logPkg);
                reason = v.findViewById(R.id.logReason);
                detail = v.findViewById(R.id.logDetail);
            }
        }
    }
}
