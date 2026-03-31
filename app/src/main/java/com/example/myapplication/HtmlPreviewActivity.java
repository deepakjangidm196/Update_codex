package com.example.myapplication;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

public class HtmlPreviewActivity extends Activity {

    private WebView webView;
    private String htmlContent;
    private String filename;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_html_preview);

        htmlContent = getIntent().getStringExtra("html");
        filename    = getIntent().getStringExtra("filename");

        setupWebView();
        setupButtons();
    }

    private void setupWebView() {
        webView = findViewById(R.id.previewWebView);
        if (webView == null) return;

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                TextView tvUrl = findViewById(R.id.tvPreviewUrl);
                if (tvUrl != null) tvUrl.setText("file:///" + filename);
            }
        });

        // Title
        TextView tvTitle = findViewById(R.id.tvPreviewTitle);
        if (tvTitle != null) tvTitle.setText("🌐 " + (filename != null ? filename : "Preview"));

        // Load HTML
        webView.loadDataWithBaseURL("file:///android_asset/", htmlContent, "text/html", "UTF-8", null);
    }

    private void setupButtons() {
        // Back button
        ImageButton ibBack = findViewById(R.id.ibPreviewBack);
        if (ibBack != null) ibBack.setOnClickListener(v -> finish());

        // Refresh
        ImageButton ibRefresh = findViewById(R.id.ibPreviewRefresh);
        if (ibRefresh != null) ibRefresh.setOnClickListener(v -> {
            if (webView != null) {
                webView.loadDataWithBaseURL("file:///android_asset/", htmlContent, "text/html", "UTF-8", null);
                Toast.makeText(this, "Refreshed!", Toast.LENGTH_SHORT).show();
            }
        });

        // More menu
        ImageButton ibMore = findViewById(R.id.ibPreviewShare);
        if (ibMore != null) {
            ibMore.setOnClickListener(v -> {
                PopupMenu popup = new PopupMenu(this, ibMore);
                popup.getMenu().add(0, 1, 0, "🔄  Refresh");
                popup.getMenu().add(0, 2, 0, "📱  Mobile View");
                popup.getMenu().add(0, 3, 0, "🖥️  Desktop View");
                popup.getMenu().add(0, 4, 0, "⬅️  Back");
                popup.setOnMenuItemClickListener(item -> {
                    if (item.getItemId() == 1 && webView != null) {
                        webView.loadDataWithBaseURL("file:///android_asset/", htmlContent, "text/html", "UTF-8", null);
                    } else if (item.getItemId() == 2 && webView != null) {
                        webView.getSettings().setUseWideViewPort(false);
                        webView.reload();
                        Toast.makeText(this,"Mobile view",Toast.LENGTH_SHORT).show();
                    } else if (item.getItemId() == 3 && webView != null) {
                        webView.getSettings().setUseWideViewPort(true);
                        webView.reload();
                        Toast.makeText(this,"Desktop view",Toast.LENGTH_SHORT).show();
                    } else if (item.getItemId() == 4) {
                        finish();
                    }
                    return true;
                });
                popup.show();
            });
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }
}
