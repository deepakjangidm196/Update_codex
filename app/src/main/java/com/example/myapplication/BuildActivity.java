package com.example.myapplication;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class BuildActivity extends AppCompatActivity {

    private File projectDir;
    private ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_build);
        projectDir = getExternalFilesDir(null);

        setupNav();
        loadProjectInfo();
        setupButtons();
    }

    private void setupNav() {
        BottomNavigationView nav = findViewById(R.id.bottomNav);
        if (nav == null) return;
        nav.setSelectedItemId(R.id.nav_build);
        nav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_editor) {
                startActivity(new Intent(this, MainActivity.class));
                finish(); return true;
            } else if (id == R.id.nav_ai) {
                startActivity(new Intent(this, MainActivity.class).putExtra("nav","ai"));
                finish(); return true;
            } else if (id == R.id.nav_files) {
                startActivity(new Intent(this, MainActivity.class).putExtra("nav","files"));
                finish(); return true;
            } else if (id == R.id.nav_terminal) {
                startActivity(new Intent(this, MainActivity.class).putExtra("nav","terminal"));
                finish(); return true;
            }
            return true;
        });
    }

    private void loadProjectInfo() {
        List<File> files = getFiles();
        long totalSize = 0;
        for (File f : files) totalSize += f.length();

        TextView tvName = findViewById(R.id.tvProjectName);
        TextView tvCount = findViewById(R.id.tvFileCount);
        TextView tvSize = findViewById(R.id.tvProjectSize);

        if (tvName != null) tvName.setText("Project: " + (projectDir != null ? projectDir.getName() : "MyApp"));
        if (tvCount != null) tvCount.setText("Files: " + files.size());
        if (tvSize != null) tvSize.setText("Total size: " + formatSize(totalSize));

        // Set HTML file selector
        TextView tvHtml = findViewById(R.id.tvSelectedHtml);
        if (tvHtml != null) {
            // Find HTML files
            List<String> htmlFiles = new ArrayList<>();
            for (File f : files) {
                if (f.getName().endsWith(".html") || f.getName().endsWith(".htm")) {
                    htmlFiles.add(f.getName());
                }
            }
            if (!htmlFiles.isEmpty()) tvHtml.setText(htmlFiles.get(0));
            else tvHtml.setText("No HTML file found");

            // Click to select different HTML file
            tvHtml.setOnClickListener(v -> {
                if (htmlFiles.isEmpty()) { Toast.makeText(this,"No HTML files in project",Toast.LENGTH_SHORT).show(); return; }
                new AlertDialog.Builder(this).setTitle("Select HTML File")
                    .setItems(htmlFiles.toArray(new String[0]), (d, w) -> tvHtml.setText(htmlFiles.get(w)))
                    .show();
            });
        }
    }

    private void setupButtons() {
        // ── HTML PREVIEW ──
        Button btnPreview = findViewById(R.id.btnPreviewHtml);
        if (btnPreview != null) {
            btnPreview.setOnClickListener(v -> {
                TextView tvHtml = findViewById(R.id.tvSelectedHtml);
                String filename = tvHtml != null ? tvHtml.getText().toString() : "index.html";
                openHtmlPreview(filename);
            });
        }

        // ── ZIP EXPORT ──
        Button btnZip = findViewById(R.id.btnExportZip);
        if (btnZip != null) {
            btnZip.setOnClickListener(v -> exportZip());
        }

        // ── APK BUILD ──
        Button btnBuild = findViewById(R.id.btnBuildApk);
        if (btnBuild != null) {
            btnBuild.setOnClickListener(v -> buildApk());
        }

        Button btnDebug = findViewById(R.id.btnDebugBuild);
        if (btnDebug != null) {
            btnDebug.setOnClickListener(v -> {
                updateBuildLog("Build type: Debug selected");
                if (btnBuild != null) btnBuild.setText("🔨  Build Debug APK");
            });
        }

        Button btnRelease = findViewById(R.id.btnReleaseBuild);
        if (btnRelease != null) {
            btnRelease.setOnClickListener(v -> {
                updateBuildLog("Build type: Release selected");
                if (btnBuild != null) btnBuild.setText("🔨  Build Release APK");
            });
        }
    }

    // ═══════════════════════════════════
    // HTML PREVIEW
    // ═══════════════════════════════════
    private void openHtmlPreview(String filename) {
        File htmlFile = new File(projectDir, filename);
        if (!htmlFile.exists()) {
            Toast.makeText(this, "File not found: " + filename, Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            // Read HTML content
            BufferedReader br = new BufferedReader(new FileReader(htmlFile));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append("\n");
            br.close();

            String htmlContent = sb.toString();

            // Inject linked CSS files
            htmlContent = injectLinkedFiles(htmlContent, filename);

            // Open preview activity
            Intent intent = new Intent(this, HtmlPreviewActivity.class);
            intent.putExtra("html", htmlContent);
            intent.putExtra("filename", filename);
            startActivity(intent);

        } catch (Exception e) {
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private String injectLinkedFiles(String html, String baseFile) {
        // Inject CSS files
        List<File> files = getFiles();
        StringBuilder cssContent = new StringBuilder();
        for (File f : files) {
            if (f.getName().endsWith(".css")) {
                try {
                    BufferedReader br = new BufferedReader(new FileReader(f));
                    StringBuilder css = new StringBuilder(); String line;
                    while ((line = br.readLine()) != null) css.append(line).append("\n");
                    br.close();
                    cssContent.append("<style>").append(css).append("</style>\n");
                } catch (Exception ignored) {}
            }
        }

        // Inject JS files
        StringBuilder jsContent = new StringBuilder();
        for (File f : files) {
            if (f.getName().endsWith(".js") && !f.getName().equals("service-worker.js")) {
                try {
                    BufferedReader br = new BufferedReader(new FileReader(f));
                    StringBuilder js = new StringBuilder(); String line;
                    while ((line = br.readLine()) != null) js.append(line).append("\n");
                    br.close();
                    jsContent.append("<script>").append(js).append("</script>\n");
                } catch (Exception ignored) {}
            }
        }

        // Inject before </head>
        if (cssContent.length() > 0) {
            html = html.replace("</head>", cssContent + "</head>");
        }
        // Inject before </body>
        if (jsContent.length() > 0) {
            html = html.replace("</body>", jsContent + "</body>");
        }
        return html;
    }

    // ═══════════════════════════════════
    // ZIP EXPORT
    // ═══════════════════════════════════
    private void exportZip() {
        TextView tvStatus = findViewById(R.id.tvZipStatus);
        Button btnZip = findViewById(R.id.btnExportZip);
        if (btnZip != null) { btnZip.setEnabled(false); btnZip.setText("⏳ Packing..."); }
        if (tvStatus != null) tvStatus.setText("Creating ZIP...");

        executor.execute(() -> {
            try {
                List<File> files = getFiles();
                if (files.isEmpty()) {
                    runOnUiThread(() -> { Toast.makeText(this,"No files to export",Toast.LENGTH_SHORT).show(); resetZipBtn(); });
                    return;
                }

                // Create ZIP file
                File zipFile = new File(getExternalFilesDir("exports"), "MyProject_" + System.currentTimeMillis() + ".zip");
                zipFile.getParentFile().mkdirs();

                ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zipFile));
                byte[] buffer = new byte[4096];

                for (File f : files) {
                    FileInputStream fis = new FileInputStream(f);
                    zos.putNextEntry(new ZipEntry(f.getName()));
                    int len;
                    while ((len = fis.read(buffer)) > 0) zos.write(buffer, 0, len);
                    fis.close();
                    zos.closeEntry();
                }
                zos.close();

                final File finalZip = zipFile;
                runOnUiThread(() -> {
                    if (tvStatus != null) tvStatus.setText("✓ ZIP created: " + finalZip.getName() + "\nSize: " + formatSize(finalZip.length()));
                    resetZipBtn();

                    // Share dialog
                    new AlertDialog.Builder(this)
                        .setTitle("ZIP Export Complete!")
                        .setMessage("File: " + finalZip.getName() + "\nSize: " + formatSize(finalZip.length()) + "\n\nShare karna chahte ho?")
                        .setPositiveButton("Share 📤", (d, w) -> shareFile(finalZip))
                        .setNegativeButton("OK", null)
                        .show();
                });

            } catch (Exception e) {
                runOnUiThread(() -> {
                    Toast.makeText(this, "ZIP Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    resetZipBtn();
                });
            }
        });
    }

    private void resetZipBtn() {
        Button btnZip = findViewById(R.id.btnExportZip);
        if (btnZip != null) { btnZip.setEnabled(true); btnZip.setText("📦  Export Project as ZIP"); }
    }

    private void shareFile(File file) {
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("application/zip");
            shareIntent.putExtra(Intent.EXTRA_STREAM, uri);
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(shareIntent, "Share ZIP via..."));
        } catch (Exception e) {
            // Fallback — open file location
            Toast.makeText(this, "ZIP saved at: " + file.getAbsolutePath(), Toast.LENGTH_LONG).show();
        }
    }

    // ═══════════════════════════════════
    // APK BUILD
    // ═══════════════════════════════════
    private void buildApk() {
        EditText etAppName = findViewById(R.id.etAppName);
        EditText etPackage = findViewById(R.id.etPackageName);
        String appName = etAppName != null && !etAppName.getText().toString().trim().isEmpty()
            ? etAppName.getText().toString().trim() : "MyApp";
        String packageName = etPackage != null && !etPackage.getText().toString().trim().isEmpty()
            ? etPackage.getText().toString().trim() : "com.myapp.project";

        // Validate package name
        if (!packageName.matches("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+")) {
            Toast.makeText(this, "Invalid package name! Example: com.myapp.project", Toast.LENGTH_LONG).show();
            return;
        }

        updateBuildLog("⏳ Starting build...\n");
        updateBuildLog("App: " + appName + "\n");
        updateBuildLog("Package: " + packageName + "\n");

        // Check if AIDE is installed
        boolean aideInstalled = isAppInstalled("com.aide.ui") || isAppInstalled("com.aide.pro");

        if (aideInstalled) {
            buildWithAide(appName, packageName);
        } else {
            showApkBuildGuide(appName, packageName);
        }
    }

    private boolean isAppInstalled(String packageName) {
        try {
            getPackageManager().getPackageInfo(packageName, 0);
            return true;
        } catch (Exception e) { return false; }
    }

    private void buildWithAide(String appName, String pkg) {
        updateBuildLog("✓ AIDE detected!\n");
        updateBuildLog("Opening AIDE for build...\n");

        // Try to open AIDE with project
        try {
            Intent intent = new Intent();
            intent.setPackage("com.aide.ui");
            intent.setAction(Intent.ACTION_VIEW);
            if (projectDir != null) intent.setData(Uri.fromFile(projectDir));
            startActivity(intent);
            updateBuildLog("✓ AIDE opened!\nProject folder: " + projectDir);
        } catch (Exception e) {
            updateBuildLog("❌ AIDE open error: " + e.getMessage());
            showApkBuildGuide(appName, pkg);
        }
    }

    private void showApkBuildGuide(String appName, String pkg) {
        updateBuildLog("ℹ️ AIDE not installed\nShowing build guide...\n");

        new AlertDialog.Builder(this)
            .setTitle("APK Build Guide")
            .setMessage(
                "APK banane ke 3 tarike:\n\n" +
                "━━━━━━━━━━━━━━━━━━━\n" +
                "1️⃣  AIDE App (Recommended)\n" +
                "• Play Store se AIDE install karo\n" +
                "• Is app ka project AIDE mein kholo\n" +
                "• Build → Generate APK\n\n" +
                "━━━━━━━━━━━━━━━━━━━\n" +
                "2️⃣  Online (No install needed)\n" +
                "• Project ZIP export karo\n" +
                "• appinventor.mit.edu ya\n" +
                "• buildroid.com par upload karo\n\n" +
                "━━━━━━━━━━━━━━━━━━━\n" +
                "3️⃣  GitHub Actions (Auto)\n" +
                "• Code GitHub par push karo\n" +
                "• Actions se APK auto build hoga\n\n" +
                "App: " + appName + "\nPackage: " + pkg
            )
            .setPositiveButton("Install AIDE", (d, w) -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.aide.ui")));
                } catch(Exception e) { Toast.makeText(this,"Play Store open nahi hua",Toast.LENGTH_SHORT).show(); }
            })
            .setNeutralButton("Export ZIP", (d, w) -> exportZip())
            .setNegativeButton("Close", null)
            .show();

        updateBuildLog("\nOptions:\n• AIDE install karo (Play Store)\n• Ya ZIP export karke online build karo");
    }

    private void updateBuildLog(String text) {
        runOnUiThread(() -> {
            TextView tvLog = findViewById(R.id.tvBuildLog);
            if (tvLog != null) {
                String current = tvLog.getText().toString();
                if (current.equals("Build log yahan dikhega...")) current = "";
                tvLog.setText(current + text);
            }
        });
    }

    private List<File> getFiles() {
        List<File> list = new ArrayList<>();
        if (projectDir != null && projectDir.exists()) {
            File[] all = projectDir.listFiles();
            if (all != null) {
                Arrays.sort(all, (a, b) -> a.getName().compareTo(b.getName()));
                for (File f : all) if (!f.isDirectory()) list.add(f);
            }
        }
        return list;
    }

    private String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1048576) return (bytes/1024) + " KB";
        return String.format("%.1f MB", bytes/1048576.0);
    }
}
