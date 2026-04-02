package com.example.randomname;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.webkit.ConsoleMessage;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private WebView webView;
    private LotteryEngine lotteryEngine;
    private Handler rollHandler;
    private Runnable rollRunnable;
    private boolean isRolling = false;
    private static final int ROLL_INTERVAL_MS = 55;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        lotteryEngine = new LotteryEngine(this);
        rollHandler = new Handler();

        webView = findViewById(R.id.webview);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setAllowFileAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setAllowUniversalAccessFromFileURLs(true);

        // 调试 JS 错误（可选）
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage consoleMessage) {
                Log.d("WebView", "JS: " + consoleMessage.message());
                return true;
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                updateUIWithNumber(lotteryEngine.getCurrentNumber());
                startRolling();
                // 检查 JS 函数是否存在（可选）
                webView.evaluateJavascript("typeof showGlory !== 'undefined'", new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String value) {
                        Log.d("Test", "showGlory exists: " + value);
                    }
                });
            }
        });

        webView.addJavascriptInterface(new LotteryInterface(), "AndroidLottery");
        webView.loadUrl("file:///android_asset/index.html");
    }

    private void startRolling() {
        if (isRolling) return;
        isRolling = true;
        rollRunnable = new Runnable() {
            @Override
            public void run() {
                if (isRolling) {
                    int newNumber = lotteryEngine.generateNextNumber();
                    updateUIWithNumber(newNumber);
                    rollHandler.postDelayed(this, ROLL_INTERVAL_MS);
                }
            }
        };
        rollHandler.post(rollRunnable);
        runOnUiThread(() -> webView.evaluateJavascript("updateRollingState(true);", null));
    }

    private void pauseRolling() {
        if (!isRolling) return;
        isRolling = false;
        rollHandler.removeCallbacks(rollRunnable);
        lotteryEngine.recordCurrentPick();
        int currentNum = lotteryEngine.getCurrentNumber();
        String name = lotteryEngine.getName(currentNum);
        runOnUiThread(() -> {
            webView.evaluateJavascript("updateRollingState(false); showGlory(" + currentNum + ", " + JSONObject.quote(name) + ");", null);
        });
    }

    private void stopRollingWithoutRecording() {
        if (!isRolling) return;
        isRolling = false;
        rollHandler.removeCallbacks(rollRunnable);
        runOnUiThread(() -> webView.evaluateJavascript("updateRollingState(false);", null));
    }

    private void updateUIWithNumber(int number) {
        String name = lotteryEngine.getName(number);
        runOnUiThread(() -> webView.evaluateJavascript("updateDisplayNumber(" + number + ", " + JSONObject.quote(name) + ");", null));
    }

    /**
     * 通过系统分享发送 CSV 文件
     * @param csvContent CSV 格式的字符串
     * @param fileName   文件名（不含路径）
     */
    private void shareCsv(String csvContent, String fileName) {
        try {
            // 1. 将 CSV 内容写入应用缓存目录的临时文件
            File cacheDir = getExternalCacheDir();
            if (cacheDir == null) cacheDir = getCacheDir();
            File csvFile = new File(cacheDir, fileName);
            try (FileOutputStream fos = new FileOutputStream(csvFile)) {
                fos.write(csvContent.getBytes("UTF-8"));
            }

            // 2. 使用 FileProvider 获取文件的 content URI
            Uri fileUri = FileProvider.getUriForFile(this,
                    getPackageName() + ".fileprovider", csvFile);

            // 3. 创建分享 Intent
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("text/csv");
            shareIntent.putExtra(Intent.EXTRA_STREAM, fileUri);
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            // 4. 启动分享选择器
            startActivity(Intent.createChooser(shareIntent, "导出统计表格"));
            Toast.makeText(this, "文件已准备，请选择保存位置", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "导出失败: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private class LotteryInterface {
        @JavascriptInterface
        public void toggleRoll() {
            runOnUiThread(() -> {
                if (isRolling) {
                    pauseRolling();
                } else {
                    startRolling();
                }
            });
        }

        @JavascriptInterface
        public void resetMode(String mode) {
            Log.d("Lottery", "resetMode called with mode: " + mode);
            runOnUiThread(() -> {
                stopRollingWithoutRecording();
                lotteryEngine.reset(mode);
                updateUIWithNumber(lotteryEngine.getCurrentNumber());
                String modeName = mode.equals("repeat") ? "完全随机 (可重复)" : "不重复模式 (抽完为止)";
                webView.evaluateJavascript("document.getElementById('modeName').innerText = '" + modeName + "';", null);
                startRolling();
            });
        }

        @JavascriptInterface
        public String getCurrentMode() {
            return lotteryEngine.getCurrentMode();
        }

        @JavascriptInterface
        public String getStats() {
            return lotteryEngine.getStatsJson();
        }

        @JavascriptInterface
        public int getRemainingCount() {
            return lotteryEngine.getRemainingCount();
        }

        @JavascriptInterface
        public void shareStats(String csvContent) {
            runOnUiThread(() -> {
                String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
                        .format(new Date());
                String fileName = "轮盘统计_" + timestamp + ".csv";
                shareCsv(csvContent, fileName);
            });
        }
    }
}