package com.example.myapplication;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends AppCompatActivity {

    // ═══════════════════════════════════
    // CONFIG — Apni Groq key yahan rakho
    // ═══════════════════════════════════
    private static final String GROQ_API_KEY  = "APNI_KEY_YAHAN";
    private static final String GROQ_URL      = "https://api.groq.com/openai/v1/chat/completions";
    private static final String GROQ_MODEL    = "llama-3.3-70b-versatile";
    private static final String PISTON_URL    = "https://emkc.org/api/v2/piston/execute";
    private static final String PREFS         = "CodeXPrefs";
    private static final String KEY_CODE      = "code";
    private static final String KEY_FILE      = "filename";

    // Piston language map
    private static final String[][] LANG_MAP = {
        {".js",   "javascript", "18.15.0"},
        {".jsx",  "javascript", "18.15.0"},
        {".ts",   "typescript", "5.0.3"},
        {".py",   "python",     "3.10.0"},
        {".java", "java",       "15.0.2"},
        {".kt",   "kotlin",     "1.8.20"},
        {".cpp",  "c++",        "10.2.0"},
        {".c",    "c",          "10.2.0"},
        {".cs",   "csharp",     "6.12.0"},
        {".go",   "go",         "1.16.2"},
        {".rb",   "ruby",       "3.0.1"},
        {".php",  "php",        "8.2.3"},
        {".rs",   "rust",       "1.50.0"},
        {".sh",   "bash",       "5.2.0"},
        {".r",    "r",          "4.1.1"},
        {".swift","swift",      "5.3.3"},
        {".lua",  "lua",        "5.4.4"},
        {".pl",   "perl",       "5.36.0"},
    };

    private WebView webView;
    private String currentFile = "main.js";
    private String currentCode = "";
    private ArrayList<String[]> chatHistory = new ArrayList<>();
    private ExecutorService executor = Executors.newSingleThreadExecutor();
    private File projectDir;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        projectDir = getExternalFilesDir(null);
        createDefaultFiles();
        setContentView(R.layout.activity_editor);

        // Check if launched from BuildActivity with nav intent
        String nav = getIntent().getStringExtra("nav");
        if ("ai".equals(nav)) {
            setContentView(R.layout.activity_ai_chat);
            setupNav(R.id.nav_ai);
            loadChatForFile(currentFile);
            setupChat();
        } else if ("files".equals(nav)) {
            setContentView(R.layout.activity_file_manager);
            setupNav(R.id.nav_files);
            setupFiles();
        } else if ("terminal".equals(nav)) {
            setContentView(R.layout.activity_terminal);
            setupNav(R.id.nav_terminal);
            setupTerminal();
        } else {
            setupNav(R.id.nav_editor);
            setupEditor();
        }
    }

    // ═══════════════════════════════════
    // NAVIGATION
    // ═══════════════════════════════════
    private void setupNav(int selectedId) {
        BottomNavigationView nav = findViewById(R.id.bottomNav);
        if (nav == null) return;
        nav.setSelectedItemId(selectedId);
        nav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_editor) {
                setContentView(R.layout.activity_editor);
                setupNav(R.id.nav_editor);
                setupEditor();
            } else if (id == R.id.nav_ai) {
                loadChatForFile(currentFile);
                setContentView(R.layout.activity_ai_chat);
                setupNav(R.id.nav_ai);
                setupChat();
            } else if (id == R.id.nav_files) {
                setContentView(R.layout.activity_file_manager);
                setupNav(R.id.nav_files);
                setupFiles();
            } else if (id == R.id.nav_build) {
                // Open BuildActivity
                startActivity(new Intent(this, BuildActivity.class));
            } else if (id == R.id.nav_terminal) {
                setContentView(R.layout.activity_terminal);
                setupNav(R.id.nav_terminal);
                setupTerminal();
            }
            return true;
        });
    }

    // ═══════════════════════════════════
    // EDITOR
    // ═══════════════════════════════════
    private void setupEditor() {
        webView = findViewById(R.id.monacoWebView);
        if (webView == null) return;

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setCacheMode(WebSettings.LOAD_CACHE_ELSE_NETWORK);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);

        webView.addJavascriptInterface(new JsBridge(), "CodexBridge");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) { loadCode(); }
        });
        webView.loadUrl("file:///android_asset/editor.html");

        // Update filename in topbar
        TextView tv = findViewById(R.id.tvProjectFile);
        if (tv != null) tv.setText("MyApp / " + currentFile);

        // Symbol buttons
        int[] sIds = {R.id.btnBraces, R.id.btnParens, R.id.btnBrackets, R.id.btnSemicolon,
                      R.id.btnColon, R.id.btnDot, R.id.btnArrow, R.id.btnEquals,
                      R.id.btnPlus, R.id.btnMinus, R.id.btnQuote, R.id.btnHash};
        String[] syms = {"{}","()","[]",";",":",".","=>","=","+","-","\"\"","#"};
        for (int i = 0; i < sIds.length; i++) {
            View b = findViewById(sIds[i]);
            final String sym = syms[i];
            if (b != null) b.setOnClickListener(v -> insert(sym));
        }

        // Snippet buttons
        int[] snIds = {R.id.btnSnippetFn, R.id.btnSnippetLog, R.id.btnSnippetIf,
                       R.id.btnSnippetFor, R.id.btnSnippetTry, R.id.btnSnippetClass,
                       R.id.btnSnippetReturn, R.id.btnSnippetConst, R.id.btnSnippetLet,
                       R.id.btnSnippetPrint};
        String[] snips = {
            "function name() {\n\t\n}",
            "console.log();",
            "if (condition) {\n\t\n}",
            "for (let i = 0; i < n; i++) {\n\t\n}",
            "try {\n\t\n} catch (err) {\n\tconsole.error(err);\n}",
            "class Name {\n\tconstructor() {\n\t\t\n\t}\n}",
            "return ;",
            "const  = ;",
            "let  = ;",
            "console.log();"
        };
        for (int i = 0; i < snIds.length; i++) {
            View b = findViewById(snIds[i]);
            final String sn = snips[i];
            if (b != null) b.setOnClickListener(v -> insert(sn));
        }

        // Run button — Piston execution
        View btnRun = findViewById(R.id.btnRun);
        if (btnRun != null) btnRun.setOnClickListener(v -> runCodeWithPiston());

        // Save button
        View btnSave = findViewById(R.id.btnSave);
        if (btnSave != null) btnSave.setOnClickListener(v -> saveCode());

        // Search → find bar in WebView
        View btnSearch = findViewById(R.id.ibSearch);
        if (btnSearch != null) {
            btnSearch.setOnClickListener(v -> {
                if (webView != null) webView.evaluateJavascript("window.openFindReplace()", null);
            });
        }

        // Three dots menu
        View btnMore = findViewById(R.id.ibMore);
        if (btnMore != null) {
            btnMore.setOnClickListener(v -> {
                PopupMenu popup = new PopupMenu(this, btnMore);
                popup.getMenu().add(0, 1, 0, "▶️  Run Code");
                popup.getMenu().add(0, 2, 0, "🔍  Find & Replace");
                popup.getMenu().add(0, 3, 0, "💾  Save File");
                popup.getMenu().add(0, 4, 0, "📋  Copy All Code");
                popup.getMenu().add(0, 5, 0, "🌐  Change Language");
                popup.getMenu().add(0, 6, 0, "➕  New Tab");
                popup.getMenu().add(0, 7, 0, "🗑️  Clear Editor");
                popup.getMenu().add(0, 8, 0, "🔨  Build / Preview");
                popup.setOnMenuItemClickListener(item -> {
                    switch (item.getItemId()) {
                        case 1: runCodeWithPiston(); break;
                        case 2: if (webView != null) webView.evaluateJavascript("window.openFindReplace()", null); break;
                        case 3: saveCode(); break;
                        case 4: copyAllCode(); break;
                        case 5: showLanguageDialog(); break;
                        case 6: if (webView != null) webView.evaluateJavascript("window.addNewTab()", null); break;
                        case 7:
                            new AlertDialog.Builder(this).setTitle("Clear Editor?")
                                .setPositiveButton("Clear", (d, w) -> {
                                    if (webView != null) webView.evaluateJavascript("editor.setValue('');", null);
                                })
                                .setNegativeButton("Cancel", null).show();
                            break;
                        case 8: startActivity(new Intent(this, BuildActivity.class)); break;
                    }
                    return true;
                });
                popup.show();
            });
        }
    }

    private void showLanguageDialog() {
        String[] langs  = {"JavaScript","TypeScript","Python","Java","Kotlin","C++","C","Go","Rust","PHP","Ruby","Swift","Bash","HTML","CSS","Markdown"};
        String[] modes  = {"javascript","javascript","python","text/x-java","text/x-kotlin","text/x-c++src","text/x-csrc","text/x-go","text/x-rustsrc","text/x-php","text/x-ruby","text/x-swift","shell","htmlmixed","css","markdown"};
        String[] exts   = {".js",".ts",".py",".java",".kt",".cpp",".c",".go",".rs",".php",".rb",".swift",".sh",".html",".css",".md"};
        new AlertDialog.Builder(this).setTitle("Select Language")
            .setItems(langs, (d, w) -> {
                if (webView != null) {
                    webView.evaluateJavascript("window.setLanguage('" + modes[w] + "')", null);
                    String base = currentFile.contains(".") ? currentFile.substring(0, currentFile.lastIndexOf('.')) : currentFile;
                    currentFile = base + exts[w];
                    TextView tv = findViewById(R.id.tvProjectFile);
                    if (tv != null) tv.setText("MyApp / " + currentFile);
                    Toast.makeText(this, "Language: " + langs[w], Toast.LENGTH_SHORT).show();
                }
            }).show();
    }

    private void copyAllCode() {
        if (webView == null) return;
        webView.evaluateJavascript("window.getCode()", val -> {
            if (val == null) return;
            String code = unescapeJs(val);
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("code", code));
            runOnUiThread(() -> Toast.makeText(this, "✓ Copied!", Toast.LENGTH_SHORT).show());
        });
    }

    private void insert(String text) {
        if (webView == null) return;
        String esc = text.replace("\\","\\\\").replace("'","\\'").replace("\n","\\n").replace("\t","\\t");
        webView.evaluateJavascript("window.insertText('" + esc + "')", null);
    }

    private void loadCode() {
        SharedPreferences p = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String code = p.getString(KEY_CODE, "// CodeX AI\n");
        String file = p.getString(KEY_FILE, "main.js");
        currentFile = file;
        currentCode = code;
        String lang = cmLangFrom(file);
        String esc = code.replace("\\","\\\\").replace("'","\\'")
                         .replace("\n","\\n").replace("\r","").replace("\t","\\t");
        if (webView != null)
            webView.evaluateJavascript("window.setCode('" + esc + "','" + lang + "','" + file + "')", null);
        runOnUiThread(() -> {
            TextView tv = findViewById(R.id.tvProjectFile);
            if (tv != null) tv.setText("MyApp / " + currentFile);
        });
    }

    private void saveCode() {
        if (webView == null) return;
        webView.evaluateJavascript("window.getCode()", val -> {
            if (val == null) return;
            String code = unescapeJs(val);
            currentCode = code;
            getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_CODE, code).putString(KEY_FILE, currentFile).apply();
            writeFile(currentFile, code);
            if (webView != null) webView.evaluateJavascript("window.saveCurrentTab()", null);
            runOnUiThread(() -> Toast.makeText(this, "✓ Saved: " + currentFile, Toast.LENGTH_SHORT).show());
        });
    }

    // ═══════════════════════════════════
    // PISTON — Real Code Execution
    // ═══════════════════════════════════
    private void runCodeWithPiston() {
        if (webView == null) return;
        String[] langInfo = getLangInfo(currentFile);
        if (langInfo == null) {
            Toast.makeText(this, "⚠️ Language not supported!\nSupported: .js .py .java .cpp .c .ts .kt .go .rb .php .rs .sh", Toast.LENGTH_LONG).show();
            return;
        }
        webView.evaluateJavascript("window.getCode()", val -> {
            if (val == null) return;
            String code = unescapeJs(val);
            currentCode = code;
            runOnUiThread(() -> {
                setContentView(R.layout.activity_terminal);
                setupNav(R.id.nav_terminal);
                setupTerminal();
                TextView out = findViewById(R.id.tvTerminalOutput);
                ScrollView sv = findViewById(R.id.terminalScrollView);
                if (out != null) {
                    out.setText("CodeX AI Terminal\n\n$ run " + currentFile + "\n⏳ Running on Piston server...\n");
                    if (sv != null) sv.post(() -> sv.fullScroll(ScrollView.FOCUS_DOWN));
                }
                final String[] info = langInfo;
                final String finalCode = code;
                executor.execute(() -> {
                    String result = executePiston(finalCode, info[0], info[1]);
                    runOnUiThread(() -> {
                        TextView outF = findViewById(R.id.tvTerminalOutput);
                        ScrollView svF = findViewById(R.id.terminalScrollView);
                        if (outF != null) {
                            outF.setText("CodeX AI Terminal\n\n$ run " + currentFile
                                + "\n▶ Language: " + info[0] + " " + info[1] + "\n\n"
                                + result + "\n\n$ ");
                            if (svF != null) svF.post(() -> svF.fullScroll(ScrollView.FOCUS_DOWN));
                        }
                    });
                });
            });
        });
    }

    private String executePiston(String code, String language, String version) {
        try {
            URL url = new URL(PISTON_URL);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setDoOutput(true);
            conn.setConnectTimeout(30000);
            conn.setReadTimeout(30000);

            JSONObject file = new JSONObject();
            file.put("name", currentFile);
            file.put("content", code);
            JSONArray files = new JSONArray();
            files.put(file);
            JSONObject body = new JSONObject();
            body.put("language", language);
            body.put("version", version);
            body.put("files", files);

            OutputStream os = conn.getOutputStream();
            os.write(body.toString().getBytes("UTF-8"));
            os.close();

            int responseCode = conn.getResponseCode();
            BufferedReader br = new BufferedReader(new InputStreamReader(
                responseCode == 200 ? conn.getInputStream() : conn.getErrorStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();

            if (responseCode != 200) return "❌ Server Error " + responseCode + "\n" + sb;

            JSONObject resp = new JSONObject(sb.toString());
            JSONObject run = resp.getJSONObject("run");
            String stdout = run.optString("stdout", "");
            String stderr = run.optString("stderr", "");
            int exitCode  = run.optInt("code", 0);

            StringBuilder result = new StringBuilder();
            if (!stdout.isEmpty()) result.append(stdout);
            if (!stderr.isEmpty()) { if (result.length() > 0) result.append("\n"); result.append("⚠️ Stderr:\n").append(stderr); }
            if (result.length() == 0) result.append("(No output)");
            result.append("\n\n✓ Exit code: ").append(exitCode);
            return result.toString();

        } catch (Exception e) {
            return "❌ Connection Error!\n" + e.getMessage() + "\n\nCheck internet connection.";
        }
    }

    private String[] getLangInfo(String filename) {
        String ext = filename.contains(".") ? filename.substring(filename.lastIndexOf('.')) : "";
        for (String[] entry : LANG_MAP) { if (entry[0].equals(ext)) return new String[]{entry[1], entry[2]}; }
        return null;
    }

    private String unescapeJs(String val) {
        if (val == null || val.length() < 2) return "";
        return val.substring(1, val.length() - 1)
            .replace("\\n", "\n").replace("\\t", "\t")
            .replace("\\'", "'").replace("\\\"", "\"").replace("\\\\", "\\");
    }

    private String cmLangFrom(String f) {
        if (f.endsWith(".js") || f.endsWith(".jsx") || f.endsWith(".ts")) return "javascript";
        if (f.endsWith(".py")) return "python";
        if (f.endsWith(".java")) return "text/x-java";
        if (f.endsWith(".kt")) return "text/x-kotlin";
        if (f.endsWith(".html") || f.endsWith(".htm")) return "htmlmixed";
        if (f.endsWith(".css")) return "css";
        if (f.endsWith(".xml")) return "xml";
        if (f.endsWith(".cpp") || f.endsWith(".c")) return "text/x-c++src";
        if (f.endsWith(".md")) return "markdown";
        if (f.endsWith(".json")) return "javascript";
        return "javascript";
    }

    // JS Bridge
    class JsBridge {
        @JavascriptInterface
        public void onCodeChanged(String code) {
            currentCode = code;
            getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_CODE, code).apply();
        }
        @JavascriptInterface
        public void onEditorReady() { runOnUiThread(() -> loadCode()); }
        @JavascriptInterface
        public void onSave(String code) {
            currentCode = code;
            writeFile(currentFile, code);
            runOnUiThread(() -> Toast.makeText(MainActivity.this, "✓ Saved!", Toast.LENGTH_SHORT).show());
        }
        @JavascriptInterface
        public void onTabSwitch(String filename, String code) {
            currentFile = filename;
            currentCode = code;
            getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_FILE, filename).putString(KEY_CODE, code).apply();
            runOnUiThread(() -> {
                TextView tv = findViewById(R.id.tvProjectFile);
                if (tv != null) tv.setText("MyApp / " + filename);
            });
        }
    }

    // AI Suggest handlers
    public void onAcceptSuggestion(View v) {
        insert(".then(data => setUsers(data.filter(u => u.active)))\n.catch(err => handleError(err, 'users'))");
        View c = findViewById(R.id.aiSuggestionCard);
        if (c != null) c.setVisibility(View.GONE);
        Toast.makeText(this, "✓ Inserted!", Toast.LENGTH_SHORT).show();
    }

    public void onDismissSuggestion(View v) {
        View c = findViewById(R.id.aiSuggestionCard);
        if (c != null) c.setVisibility(View.GONE);
    }

    public void onExplainSuggestion(View v) {
        loadChatForFile(currentFile);
        setContentView(R.layout.activity_ai_chat);
        setupNav(R.id.nav_ai);
        setupChat();
    }

    // ═══════════════════════════════════
    // FILE MANAGER
    // ═══════════════════════════════════
    private void setupFiles() {
        RecyclerView rv = findViewById(R.id.rvFileTree);
        if (rv == null) return;
        List<File> files = getFiles();
        TextView tvPath = findViewById(R.id.tvCurrentPath);
        if (tvPath != null && projectDir != null) tvPath.setText(projectDir.getAbsolutePath());

        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setAdapter(new FileAdapter(files, file -> {
            try {
                BufferedReader br = new BufferedReader(new FileReader(file));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append("\n");
                br.close();
                currentFile = file.getName();
                currentCode = sb.toString();
                getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_CODE, currentCode).putString(KEY_FILE, currentFile).apply();
                loadChatForFile(currentFile);
                Toast.makeText(this, "Opening " + file.getName(), Toast.LENGTH_SHORT).show();
                setContentView(R.layout.activity_editor);
                setupNav(R.id.nav_editor);
                setupEditor();
            } catch (Exception e) {
                Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }, file -> showDeleteDialog(file)));

        ImageButton ibNew = findViewById(R.id.ibNewFile);
        if (ibNew != null) ibNew.setOnClickListener(v -> showNewFileDialog());
    }

    private void showNewFileDialog() {
        String[] types = {"JavaScript (.js)","Python (.py)","Java (.java)","Kotlin (.kt)",
                          "C++ (.cpp)","HTML (.html)","CSS (.css)","TypeScript (.ts)",
                          "Go (.go)","Rust (.rs)","PHP (.php)","Custom name..."};
        String[] defNames = {"main.js","main.py","Main.java","Main.kt","main.cpp",
                             "index.html","style.css","main.ts","main.go","main.rs","index.php",""};
        String[] defContent = {
            "// JavaScript\nconsole.log(\"Hello World!\");\n",
            "# Python\nprint(\"Hello World!\")\n",
            "public class Main {\n\tpublic static void main(String[] args) {\n\t\tSystem.out.println(\"Hello World!\");\n\t}\n}\n",
            "fun main() {\n\tprintln(\"Hello World!\")\n}\n",
            "#include <iostream>\nusing namespace std;\nint main() {\n\tcout << \"Hello World!\" << endl;\n\treturn 0;\n}\n",
            "<!DOCTYPE html>\n<html>\n<head><title>My Page</title></head>\n<body>\n\t<h1>Hello World!</h1>\n</body>\n</html>\n",
            "/* CSS */\nbody {\n\tbackground: #050508;\n\tcolor: #f0f0ff;\n}\n",
            "// TypeScript\nconst message: string = \"Hello World!\";\nconsole.log(message);\n",
            "package main\nimport \"fmt\"\nfunc main() {\n\tfmt.Println(\"Hello World!\")\n}\n",
            "fn main() {\n\tprintln!(\"Hello World!\");\n}\n",
            "<?php\necho \"Hello World!\";\n?>\n",
            ""
        };

        new AlertDialog.Builder(this).setTitle("New File — Select Type")
            .setItems(types, (d, w) -> {
                if (w == types.length - 1) {
                    showCustomFileDialog();
                } else {
                    String name = defNames[w];
                    String content = defContent[w];
                    File f = new File(projectDir, name);
                    if (f.exists()) {
                        int n = 2;
                        while (new File(projectDir, name.replace(".", n + ".")).exists()) n++;
                        name = name.replace(".", n + ".");
                    }
                    writeFile(name, content);
                    final String finalName = name;
                    Toast.makeText(this, "✓ " + finalName + " created!", Toast.LENGTH_SHORT).show();
                    setupFiles();
                }
            }).show();
    }

    private void showCustomFileDialog() {
        AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setTitle("File Name");
        EditText et = new EditText(this);
        et.setHint("filename.js");
        et.setTextColor(Color.WHITE);
        et.setPadding(40, 20, 40, 20);
        b.setView(et);
        b.setPositiveButton("Create", (d, w) -> {
            String name = et.getText().toString().trim();
            if (!name.isEmpty()) {
                writeIfNew(name, "// " + name + "\n");
                Toast.makeText(this, "✓ " + name + " created!", Toast.LENGTH_SHORT).show();
                setupFiles();
            }
        });
        b.setNegativeButton("Cancel", null);
        b.show();
    }

    private void showDeleteDialog(File file) {
        new AlertDialog.Builder(this)
            .setTitle("Delete " + file.getName() + "?")
            .setMessage("Permanently delete this file?")
            .setPositiveButton("Delete", (d, w) -> {
                getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .remove("chat_" + file.getName().replace(".", "_")).apply();
                if (file.delete()) {
                    Toast.makeText(this, "✓ Deleted", Toast.LENGTH_SHORT).show();
                    setupFiles();
                }
            })
            .setNegativeButton("Cancel", null).show();
    }

    private void createDefaultFiles() {
        writeIfNew("main.js",    "// main.js\nconsole.log(\"Hello from CodeX AI!\");\n");
        writeIfNew("main.py",    "# main.py\nprint(\"Hello from Python!\")\n");
        writeIfNew("style.css",  "/* style.css */\nbody {\n  background: #050508;\n  color: #f0f0ff;\n}\n");
        writeIfNew("index.html", "<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n\t<meta charset=\"UTF-8\">\n\t<title>My App</title>\n\t<link rel=\"stylesheet\" href=\"style.css\">\n</head>\n<body>\n\t<h1>Hello from CodeX AI!</h1>\n\t<script src=\"main.js\"></script>\n</body>\n</html>\n");
        writeIfNew("README.md",  "# My Project\nBuilt with CodeX AI\n");
    }

    private void writeIfNew(String name, String content) {
        File f = new File(projectDir, name);
        if (!f.exists()) writeFile(name, content);
    }

    void writeFile(String name, String content) {
        try {
            FileWriter fw = new FileWriter(new File(projectDir, name));
            fw.write(content);
            fw.close();
        } catch (Exception e) {
            runOnUiThread(() -> Toast.makeText(this, "Save error: " + e.getMessage(), Toast.LENGTH_SHORT).show());
        }
    }

    List<File> getFiles() {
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

    // File RecyclerView Adapter
    static class FileAdapter extends RecyclerView.Adapter<FileAdapter.VH> {
        interface Click { void on(File f); }
        List<File> files;
        Click click, lClick;

        FileAdapter(List<File> f, Click c, Click lc) { files = f; click = c; lClick = lc; }

        @Override
        public VH onCreateViewHolder(ViewGroup p, int t) {
            return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_file_tree, p, false));
        }

        @Override
        public void onBindViewHolder(VH h, int i) {
            File f = files.get(i);
            h.name.setText(f.getName());
            long sz = f.length();
            h.meta.setText(sz < 1024 ? sz + "b" : sz < 1048576 ? (sz / 1024) + "kb" : (sz / 1048576) + "mb");
            String n = f.getName();
            int bg = n.endsWith(".js")  || n.endsWith(".jsx") ? 0x1AF7DF1E :
                     n.endsWith(".py")                         ? 0x1A3776AB :
                     n.endsWith(".css")                        ? 0x1A264DE4 :
                     n.endsWith(".json")                       ? 0x1AEC4899 :
                     n.endsWith(".md")                         ? 0x1A10B981 :
                     n.endsWith(".html") || n.endsWith(".htm") ? 0x1AEF4444 :
                     n.endsWith(".java")                       ? 0x1AED8B00 :
                     n.endsWith(".kt")                         ? 0x1A7F52FF :
                     n.endsWith(".cpp")  || n.endsWith(".c")  ? 0x1A00599C :
                     n.endsWith(".ts")                         ? 0x1A3178C6 :
                                                                 0x1A1A1A28;
            h.icon.setBackgroundColor(bg);
            h.itemView.setOnClickListener(v -> click.on(f));
            h.itemView.setOnLongClickListener(v -> { lClick.on(f); return true; });
        }

        @Override
        public int getItemCount() { return files.size(); }

        static class VH extends RecyclerView.ViewHolder {
            TextView name, meta;
            View icon;
            VH(View v) {
                super(v);
                name = v.findViewById(R.id.tvFileName);
                meta = v.findViewById(R.id.tvFileMeta);
                icon = v.findViewById(R.id.ivFileIcon);
            }
        }
    }

    // ═══════════════════════════════════
    // AI CHAT — file-wise persistent
    // ═══════════════════════════════════
    private void loadChatForFile(String fileName) {
        chatHistory.clear();
        SharedPreferences p = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String saved = p.getString("chat_" + fileName.replace(".", "_"), "");
        if (!saved.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(saved);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    chatHistory.add(new String[]{obj.getString("role"), obj.getString("content")});
                }
            } catch (Exception ignored) {}
        }
    }

    private void saveChatForFile(String fileName) {
        try {
            JSONArray arr = new JSONArray();
            for (String[] msg : chatHistory) {
                JSONObject obj = new JSONObject();
                obj.put("role", msg[0]);
                obj.put("content", msg[1]);
                arr.put(obj);
            }
            getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("chat_" + fileName.replace(".", "_"), arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    private void setupChat() {
        EditText et = findViewById(R.id.etChatInput);
        ImageButton ib = findViewById(R.id.ibSend);
        LinearLayout ll = findViewById(R.id.llChatMessages);
        ScrollView sv = findViewById(R.id.chatScrollView);
        if (et == null || ib == null || ll == null) return;

        TextView tvTitle = findViewById(R.id.tvAiName);
        if (tvTitle != null) tvTitle.setText("CodeX AI — " + currentFile);
        TextView tvStatus = findViewById(R.id.tvAiStatus);
        if (tvStatus != null) tvStatus.setText("● Chat: " + currentFile);

        if (chatHistory.isEmpty()) {
            addAi(ll, sv, "Namaste! 👋 Main CodeX AI hoon.\n\nCurrent file: " + currentFile + "\n\nMain help kar sakta hoon:\n• Code likhne mein\n• Bugs fix karne mein\n• Code explain karne mein");
        } else {
            for (String[] m : chatHistory) {
                if (m[0].equals("user")) addUser(ll, m[1]);
                else addAi(ll, sv, m[1]);
            }
            sv.post(() -> sv.fullScroll(ScrollView.FOCUS_DOWN));
        }

        ib.setOnClickListener(v -> sendMsg(et, ll, sv));
        et.setOnEditorActionListener((v, a, e) -> { sendMsg(et, ll, sv); return true; });

        // Three dots on AI screen
        View btnMore = findViewById(R.id.ibAiMore);
        if (btnMore != null) {
            btnMore.setOnClickListener(v -> {
                PopupMenu popup = new PopupMenu(this, btnMore);
                popup.getMenu().add(0, 1, 0, "🗑️  Clear This Chat");
                popup.getMenu().add(0, 2, 0, "📋  Copy Last Response");
                popup.getMenu().add(0, 3, 0, "▶️  Run Current Code");
                popup.setOnMenuItemClickListener(item -> {
                    if (item.getItemId() == 1) {
                        new AlertDialog.Builder(this).setTitle("Clear Chat?")
                            .setPositiveButton("Clear", (d, w) -> {
                                chatHistory.clear();
                                saveChatForFile(currentFile);
                                ll.removeAllViews();
                                addAi(ll, sv, "Chat clear! Kuch poochho 😊");
                            }).setNegativeButton("Cancel", null).show();
                    } else if (item.getItemId() == 2 && !chatHistory.isEmpty()) {
                        String last = chatHistory.get(chatHistory.size() - 1)[1];
                        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("resp", last));
                        Toast.makeText(this, "✓ Copied!", Toast.LENGTH_SHORT).show();
                    } else if (item.getItemId() == 3) {
                        runCodeWithPiston();
                    }
                    return true;
                });
                popup.show();
            });
        }

        // Quick suggestion pills
        int[] pills = {R.id.pillDebug, R.id.pillTests, R.id.pillExplain, R.id.pillOptimize, R.id.pillRefactor};
        String[] pt  = {"Debug karo", "Tests likhao", "Explain karo", "Optimize karo", "Refactor karo"};
        for (int i = 0; i < pills.length; i++) {
            View p = findViewById(pills[i]);
            final String t = pt[i];
            if (p != null) p.setOnClickListener(v -> { et.setText(t); sendMsg(et, ll, sv); });
        }
    }

    private void sendMsg(EditText et, LinearLayout ll, ScrollView sv) {
        String msg = et.getText().toString().trim();
        if (msg.isEmpty()) return;
        addUser(ll, msg);
        chatHistory.add(new String[]{"user", msg});
        saveChatForFile(currentFile);
        et.setText("");
        sv.post(() -> sv.fullScroll(ScrollView.FOCUS_DOWN));

        TextView typing = new TextView(this);
        typing.setText("✦ CodeX AI typing...");
        typing.setTextColor(Color.parseColor("#06B6D4"));
        typing.setTextSize(11f);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tp.setMargins(16, 8, 0, 8);
        typing.setLayoutParams(tp);
        ll.addView(typing);
        sv.post(() -> sv.fullScroll(ScrollView.FOCUS_DOWN));

        executor.execute(() -> {
            String resp = callGroq(msg);
            runOnUiThread(() -> {
                ll.removeView(typing);
                addAi(ll, sv, resp);
                chatHistory.add(new String[]{"ai", resp});
                saveChatForFile(currentFile);
                sv.post(() -> sv.fullScroll(ScrollView.FOCUS_DOWN));
            });
        });
    }

    private String callGroq(String msg) {
        try {
            URL url = new URL(GROQ_URL);
            HttpURLConnection c = (HttpURLConnection) url.openConnection();
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Authorization", "Bearer " + GROQ_API_KEY);
            c.setDoOutput(true);
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);

            JSONArray msgs = new JSONArray();
            JSONObject sys = new JSONObject();
            sys.put("role", "system");
            sys.put("content", "Tu CodeX AI hai — expert programming assistant. Hinglish mein baat kar. Current file: " + currentFile + ". Code examples de. Short answers.");
            msgs.put(sys);

            int st = Math.max(0, chatHistory.size() - 8);
            for (int i = st; i < chatHistory.size(); i++) {
                JSONObject m = new JSONObject();
                m.put("role", chatHistory.get(i)[0].equals("user") ? "user" : "assistant");
                m.put("content", chatHistory.get(i)[1]);
                msgs.put(m);
            }
            JSONObject um = new JSONObject();
            um.put("role", "user");
            um.put("content", msg);
            msgs.put(um);

            JSONObject body = new JSONObject();
            body.put("model", GROQ_MODEL);
            body.put("messages", msgs);
            body.put("max_tokens", 1024);
            body.put("temperature", 0.7);

            OutputStream os = c.getOutputStream();
            os.write(body.toString().getBytes("UTF-8"));
            os.close();

            int code = c.getResponseCode();
            BufferedReader br = new BufferedReader(new InputStreamReader(
                code == 200 ? c.getInputStream() : c.getErrorStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();

            if (code != 200) return "❌ API Error " + code + "\n" + sb;
            return new JSONObject(sb.toString())
                .getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").getString("content");

        } catch (Exception e) {
            return "❌ Connection error!\n" + e.getMessage();
        }
    }

    private void addUser(LinearLayout ll, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(13f);
        tv.setPadding(24, 16, 24, 16);
        tv.setBackgroundColor(Color.parseColor("#6366F1"));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.gravity = android.view.Gravity.END;
        p.setMargins(80, 6, 16, 6);
        tv.setLayoutParams(p);
        tv.setMaxWidth(700);
        ll.addView(tv);
    }

    private void addAi(LinearLayout ll, ScrollView sv, String text) {
        TextView label = new TextView(this);
        label.setText("✦ CodeX AI");
        label.setTextColor(Color.parseColor("#06B6D4"));
        label.setTextSize(10f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(16, 10, 0, 2);
        label.setLayoutParams(lp);
        ll.addView(label);

        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#F0F0FF"));
        tv.setTextSize(13f);
        tv.setPadding(24, 16, 24, 16);
        tv.setBackgroundColor(Color.parseColor("#0F0F18"));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.gravity = android.view.Gravity.START;
        p.setMargins(16, 0, 80, 6);
        tv.setLayoutParams(p);
        tv.setMaxWidth(700);
        ll.addView(tv);
    }

    // ═══════════════════════════════════
    // TERMINAL
    // ═══════════════════════════════════
    private void setupTerminal() {
        TextView out = findViewById(R.id.tvTerminalOutput);
        EditText inp = findViewById(R.id.etTerminalInput);
        ImageButton ib = findViewById(R.id.ibTerminalSend);
        ScrollView sv = findViewById(R.id.terminalScrollView);
        if (out == null || inp == null) return;
        ib.setOnClickListener(v -> runCmd(inp, out, sv));
        inp.setOnEditorActionListener((v, a, e) -> { runCmd(inp, out, sv); return true; });
    }

    private void runCmd(EditText inp, TextView out, ScrollView sv) {
        String cmd = inp.getText().toString().trim();
        if (cmd.isEmpty()) return;
        String cl = cmd.toLowerCase();
        inp.setText("");

        // Real execution via Piston
        if (cl.startsWith("run ") || cl.equals("run")) {
            String fname = cl.equals("run") ? currentFile : cmd.substring(4).trim();
            File f = new File(projectDir, fname);
            if (!f.exists()) { appendOut(out, sv, cmd, "Error: File not found: " + fname); return; }
            String[] langInfo = getLangInfo(fname);
            if (langInfo == null) { appendOut(out, sv, cmd, "Error: Language not supported for " + fname); return; }
            appendOut(out, sv, cmd, "⏳ Running " + fname + " via Piston...");
            try {
                BufferedReader br = new BufferedReader(new FileReader(f));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append("\n");
                br.close();
                final String code = sb.toString();
                final String[] info = langInfo;
                executor.execute(() -> {
                    String result = executePiston(code, info[0], info[1]);
                    runOnUiThread(() -> {
                        TextView outF = findViewById(R.id.tvTerminalOutput);
                        ScrollView svF = findViewById(R.id.terminalScrollView);
                        if (outF != null) {
                            outF.setText(outF.getText() + "\n[" + info[0] + " " + info[1] + "]\n" + result + "\n\n$ ");
                            if (svF != null) svF.post(() -> svF.fullScroll(ScrollView.FOCUS_DOWN));
                        }
                    });
                });
            } catch (Exception e) { appendOut(out, sv, "", "Error: " + e.getMessage()); }
            return;
        }

        String result;
        if (cl.equals("help"))
            result = "Commands:\n  run [file]  - Run via Piston\n  ls          - List files\n  cat [file]  - Show file\n  touch [name]- Create file\n  rm [file]   - Delete file\n  mkdir [dir] - New folder\n  pwd         - Path\n  whoami      - User\n  date        - Date\n  echo [text] - Print\n  clear       - Clear\n  languages   - Supported langs";
        else if (cl.equals("clear")) { out.setText("CodeX AI Terminal v3.0\n\n$ "); return; }
        else if (cl.equals("ls")) {
            StringBuilder sb = new StringBuilder();
            for (File f : getFiles()) { sb.append(f.getName()); long sz=f.length(); sb.append("  (").append(sz<1024?sz+"b":sz<1048576?(sz/1024)+"kb":(sz/1048576)+"mb").append(")\n"); }
            result = sb.toString().trim();
        }
        else if (cl.equals("pwd"))    result = projectDir != null ? projectDir.getAbsolutePath() : "/storage";
        else if (cl.equals("whoami")) result = "codex-user@CodeXAI";
        else if (cl.equals("date"))   result = new Date().toString();
        else if (cl.equals("node") || cl.equals("node --version"))   result = "v18.15.0 (via Piston)";
        else if (cl.equals("python") || cl.equals("python --version")) result = "Python 3.10.0 (via Piston)";
        else if (cl.equals("languages"))
            result = "Supported:\n  .js → JavaScript\n  .py → Python\n  .java → Java\n  .cpp/.c → C/C++\n  .ts → TypeScript\n  .kt → Kotlin\n  .go → Go\n  .rb → Ruby\n  .php → PHP\n  .rs → Rust\n  .sh → Bash";
        else if (cl.startsWith("echo ")) result = cmd.substring(5);
        else if (cl.startsWith("cat ")) {
            String fname = cmd.substring(4).trim();
            File f = new File(projectDir, fname);
            if (f.exists()) {
                try {
                    BufferedReader br = new BufferedReader(new FileReader(f));
                    StringBuilder sb = new StringBuilder(); String l;
                    while ((l = br.readLine()) != null) sb.append(l).append("\n");
                    br.close(); result = sb.toString().trim();
                } catch (Exception e) { result = "Error: " + e.getMessage(); }
            } else result = "cat: " + fname + ": No such file";
        }
        else if (cl.startsWith("touch ")) { String n=cmd.substring(6).trim(); writeIfNew(n,""); result="Created: "+n; }
        else if (cl.startsWith("mkdir ")) { new File(projectDir,cmd.substring(6).trim()).mkdirs(); result="Directory created: "+cmd.substring(6).trim(); }
        else if (cl.startsWith("rm ")) { String n=cmd.substring(3).trim(); File f=new File(projectDir,n); result=f.delete()?"Deleted: "+n:"rm: "+n+": No such file"; }
        else result = "bash: " + cmd + ": command not found\nType 'help'";

        appendOut(out, sv, cmd, result);
    }

    private void appendOut(TextView out, ScrollView sv, String cmd, String result) {
        if (out == null) return;
        String cur = out.getText().toString();
        if (!cmd.isEmpty()) cur += cmd + "\n";
        out.setText(cur + result + "\n\n$ ");
        if (sv != null) sv.post(() -> sv.fullScroll(ScrollView.FOCUS_DOWN));
    }
}
