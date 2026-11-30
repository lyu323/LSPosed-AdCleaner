package com.yuanbao.adcleaner.ui;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** 读取公开仓库 latest release，并在应用内直接下载 APK（不跳浏览器） */
public final class UpdateChecker {

    public static final String REPO = "lyu323/LSPosed-AdCleaner";
    public static final String REPO_URL = "https://github.com/" + REPO;
    private static final String API =
            "https://api.github.com/repos/" + REPO + "/releases/latest";

    public interface Progress {
        void onProgress(int percent, long downloaded, long total);
    }

    public static final class Result {
        public String tag;
        public String url = REPO_URL;
        /** Release 里第一个 .apk 附件的直链 */
        public String apkUrl;
        public String apkName;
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
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", "AdCleaner-Android");

            int code = conn.getResponseCode();
            if (code == 404) return r;
            if (code != 200) {
                r.error = "HTTP " + code;
                return r;
            }

            InputStream in = conn.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();

            JSONObject j = new JSONObject(out.toString("UTF-8"));
            r.tag = j.optString("tag_name", null);
            r.url = j.optString("html_url", REPO_URL);
            r.body = j.optString("body", "");

            JSONArray assets = j.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.optJSONObject(i);
                    if (a == null) continue;
                    String name = a.optString("name", "");
                    if (!name.endsWith(".apk")) continue;
                    String link = a.optString("browser_download_url", null);
                    if (link != null && !link.isEmpty()) {
                        r.apkUrl = link;
                        r.apkName = name;
                        break;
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

    /**
     * 把 APK 下载到应用私有目录。GitHub Release 会 302 到资源域名，
     * HttpURLConnection 默认跟随重定向，手机网络下可正常取回。
     *
     * @return 下载后的文件；失败返回 null
     */
    public static File download(String apkUrl, String fileName, File dir, Progress progress) {
        HttpURLConnection conn = null;
        File outFile = null;
        try {
            if (!dir.exists() && !dir.mkdirs()) return null;
            String safe = (fileName == null || !fileName.endsWith(".apk"))
                    ? "AdCleaner-update.apk" : fileName.replaceAll("[^A-Za-z0-9._-]", "_");
            outFile = new File(dir, safe);

            URL u = new URL(apkUrl);
            conn = (HttpURLConnection) u.openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", "AdCleaner-Android");
            conn.setRequestProperty("Accept", "*/*");
            conn.connect();

            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;

            long total = conn.getContentLength();
            InputStream in = conn.getInputStream();
            FileOutputStream fos = new FileOutputStream(outFile);
            byte[] buf = new byte[8192];
            long done = 0;
            int n;
            int lastPct = -1;
            while ((n = in.read(buf)) > 0) {
                fos.write(buf, 0, n);
                done += n;
                if (progress != null && total > 0) {
                    int pct = (int) (done * 100 / total);
                    if (pct != lastPct) {
                        lastPct = pct;
                        progress.onProgress(pct, done, total);
                    }
                }
            }
            fos.flush();
            fos.close();
            in.close();

            if (outFile.length() < 100 * 1024) {
                outFile.delete();
                return null;
            }
            if (progress != null) progress.onProgress(100, outFile.length(), outFile.length());
            return outFile;
        } catch (Exception e) {
            if (outFile != null && outFile.exists()) outFile.delete();
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
