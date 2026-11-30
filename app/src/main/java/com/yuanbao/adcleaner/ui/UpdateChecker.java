package com.yuanbao.adcleaner.ui;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** 读取公开仓库的 latest release，不需要任何令牌 */
public final class UpdateChecker {

    public static final String REPO = "lyu323/LSPosed-AdCleaner";
    public static final String REPO_URL = "https://github.com/" + REPO;
    private static final String API =
            "https://api.github.com/repos/" + REPO + "/releases/latest";

    public static final class Result {
        public String tag;
        public String url = REPO_URL;
        /** Release 里第一个 .apk 附件的直链，没有则为 null */
        public String apkUrl;
        public String body;
        public String error;
    }

    private UpdateChecker() {
    }

    /** 必须在子线程调用 */
    public static Result check() {
        Result r = new Result();
        HttpURLConnection conn = null;
        try {
            URL u = new URL(API);
            conn = (HttpURLConnection) u.openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", "AdCleaner-Android");

            int code = conn.getResponseCode();
            if (code == 404) {
                return r; // 还没有发过 Release，tag 保持 null
            }
            if (code != 200) {
                r.error = "HTTP " + code;
                return r;
            }

            InputStream in = conn.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            in.close();

            JSONObject j = new JSONObject(out.toString("UTF-8"));
            r.tag = j.optString("tag_name", null);
            r.url = j.optString("html_url", REPO_URL);
            r.body = j.optString("body", "");

            // v1.0.1：优先给出 APK 直链，点「前往下载」直接下载安装包
            JSONArray assets = j.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.optJSONObject(i);
                    if (a != null && a.optString("name", "").endsWith(".apk")) {
                        String link = a.optString("browser_download_url", null);
                        if (link != null && !link.isEmpty()) {
                            r.apkUrl = link;
                            break;
                        }
                    }
                }
            }
        } catch (Exception e) {
            r.error = e.getClass().getSimpleName();
        } finally {
            if (conn != null) conn.disconnect();
        }
        return r;
    }
}
