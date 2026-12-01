/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.micode.notes.markdown;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Environment;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Toast;

import net.micode.notes.R;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;

/**
 * Markdown 预览与导出界面（维护项 M2）。
 *
 * <h3>安全设置（逐条说明理由）</h3>
 * <ul>
 *   <li>{@code setJavaScriptEnabled(false)}：预览只需静态排版，禁用 JS 后
 *       即使渲染器出现转义漏洞，也无法执行脚本；</li>
 *   <li>{@code setAllowFileAccess(false)}：禁止页面读取本地文件，
 *       阻断"拼接 file:// 路径读取便签数据库"一类攻击；</li>
 *   <li>内容通过 {@code loadDataWithBaseURL(null, ...)} 注入而非加载本地文件，
 *       避免给页面一个可解析相对路径的来源。</li>
 * </ul>
 *
 * <p>这三条是 WebView 承载用户内容时的最低要求，缺一不可。
 *
 * @author wangwu
 */
public class MarkdownPreviewActivity extends Activity {

    private static final String TAG = "MarkdownPreview";

    /** 传入待预览正文的 Intent extra。 */
    public static final String EXTRA_CONTENT = "net.micode.notes.markdown.content";

    /** 传入便签标题（用于导出文件名）的 Intent extra。 */
    public static final String EXTRA_TITLE = "net.micode.notes.markdown.title";

    private static final int MENU_EXPORT_HTML = Menu.FIRST + 1;
    private static final int MENU_EXPORT_MD = Menu.FIRST + 2;

    private String mContent = "";
    private String mTitle = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.markdown_preview);

        Intent intent = getIntent();
        if (intent != null) {
            String content = intent.getStringExtra(EXTRA_CONTENT);
            if (content != null) {
                mContent = content;
            }
            String title = intent.getStringExtra(EXTRA_TITLE);
            if (title != null) {
                mTitle = title;
            }
        }

        WebView webView = (WebView) findViewById(R.id.markdown_webview);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);

        String html = MarkdownHtmlRenderer.renderDocument(mContent);
        // mimeType 必须显式指定 utf-8，否则中文会乱码
        webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(Menu.NONE, MENU_EXPORT_HTML, Menu.NONE, R.string.markdown_export_html);
        menu.add(Menu.NONE, MENU_EXPORT_MD, Menu.NONE, R.string.markdown_export_md);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        switch (item.getItemId()) {
            case MENU_EXPORT_HTML:
                export(true);
                return true;
            case MENU_EXPORT_MD:
                export(false);
                return true;
            default:
                return super.onOptionsItemSelected(item);
        }
    }

    /**
     * 导出到外部存储的 NotesExport 目录。
     *
     * @param asHtml true 导出渲染后的 HTML，false 导出 Markdown 源文
     */
    private void export(boolean asHtml) {
        String state = Environment.getExternalStorageState();
        if (!Environment.MEDIA_MOUNTED.equals(state)) {
            Toast.makeText(this, R.string.markdown_export_no_storage, Toast.LENGTH_SHORT).show();
            return;
        }
        File dir = new File(Environment.getExternalStorageDirectory(), "NotesExport");
        if (!dir.exists() && !dir.mkdirs()) {
            Toast.makeText(this, R.string.markdown_export_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        String baseName = buildFileName();
        File target = new File(dir, baseName + (asHtml ? ".html" : ".md"));
        String payload = asHtml
                ? MarkdownHtmlRenderer.renderDocument(mContent)
                : mContent;

        Writer writer = null;
        try {
            writer = new OutputStreamWriter(new FileOutputStream(target), "UTF-8");
            writer.write(payload);
            writer.flush();
            Toast.makeText(this, getString(R.string.markdown_export_done) + target.getAbsolutePath(),
                    Toast.LENGTH_LONG).show();
        } catch (IOException e) {
            Log.e(TAG, "export failed", e);
            Toast.makeText(this, R.string.markdown_export_failed, Toast.LENGTH_SHORT).show();
        } finally {
            if (writer != null) {
                try {
                    writer.close();
                } catch (IOException ignored) {
                    // 关闭失败无需处理
                }
            }
        }
    }

    /** 由标题生成安全文件名：去掉路径分隔符与非法字符，空标题用时间戳兜底。 */
    private String buildFileName() {
        String name = mTitle == null ? "" : mTitle.trim();
        name = name.replaceAll("[\\\\/:*?\"<>|\\s]+", "_");
        if (name.length() == 0) {
            name = "note_" + System.currentTimeMillis();
        }
        if (name.length() > 40) {
            name = name.substring(0, 40);
        }
        return name;
    }
}
