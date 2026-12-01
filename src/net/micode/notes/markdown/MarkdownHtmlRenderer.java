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

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Markdown → HTML 渲染器（维护项 M2）。
 *
 * <h3>安全设计（重点）</h3>
 * 便签正文是<b>用户可控输入</b>，而预览用 {@code WebView} 展示。
 * 若直接把原文拼进 HTML，用户写下 {@code <script>} 就会被执行——
 * 这在 WebView 里等价于任意代码执行，是典型的存储型 XSS。
 *
 * <p>因此本类的顺序被严格固定：
 * <ol>
 *   <li>先对<b>全部文本</b>做 HTML 转义（{@code & < > " '}）；</li>
 *   <li>再对转义后的文本应用 {@code **粗体**}、{@code *斜体*}、{@code `代码`}
 *       等行内标记——这些标记字符本身不受转义影响，故仍可被识别；</li>
 *   <li>最后由本类生成标签。用户输入的任何 {@code < >} 都已成为实体，
 *       不可能再变成标签。</li>
 * </ol>
 *
 * <p>不依赖 {@code android.*}，由 {@code MarkdownHtmlRendererTest} 覆盖，
 * 其中包含专门的 XSS 用例。
 *
 * @author wangwu
 */
public final class MarkdownHtmlRenderer {

    private static final Pattern BOLD = Pattern.compile("\\*\\*(.+?)\\*\\*");
    private static final Pattern ITALIC = Pattern.compile("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)");
    private static final Pattern CODE_SPAN = Pattern.compile("`([^`]+?)`");
    private static final Pattern STRIKE = Pattern.compile("~~(.+?)~~");

    /** 预览页样式：移动端友好的排版，避免横向滚动。 */
    private static final String STYLE =
            "body{margin:0;padding:16px;font-family:-apple-system,'Helvetica Neue',"
            + "'PingFang SC','Microsoft YaHei',sans-serif;font-size:16px;line-height:1.7;"
            + "color:#222;word-wrap:break-word;overflow-wrap:break-word;}"
            + "h1,h2,h3,h4,h5,h6{margin:1.1em 0 .5em;font-weight:600;line-height:1.3;}"
            + "h1{font-size:1.5em;}h2{font-size:1.3em;}h3{font-size:1.15em;}"
            + "h4,h5,h6{font-size:1em;}"
            + "p{margin:.55em 0;}"
            + "ul,ol{margin:.5em 0;padding-left:1.5em;}"
            + "li{margin:.2em 0;}"
            + "blockquote{margin:.6em 0;padding:.4em .9em;border-left:3px solid #d0d0d0;"
            + "color:#555;background:#fafafa;}"
            + "pre{margin:.7em 0;padding:.8em;background:#f5f5f5;border-radius:6px;"
            + "overflow-x:auto;}"
            + "code{font-family:Menlo,Consolas,monospace;font-size:.92em;}"
            + "p code,li code{background:#f0f0f0;padding:1px 4px;border-radius:3px;}"
            + "hr{border:0;border-top:1px solid #e0e0e0;margin:1.2em 0;}"
            + ".task{list-style:none;margin-left:-1.2em;}"
            + "del{color:#888;}";

    private MarkdownHtmlRenderer() {
    }

    /** 渲染完整 HTML 文档（含 {@code <html>} 外壳与内联样式），供 WebView 直接加载。 */
    public static String renderDocument(String markdown) {
        StringBuilder sb = new StringBuilder(markdown == null ? 0 : markdown.length() * 2 + 512);
        sb.append("<!DOCTYPE html><html><head><meta charset=\"utf-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
                .append("<style>").append(STYLE).append("</style></head><body>");
        sb.append(render(MarkdownParser.parse(markdown)));
        sb.append("</body></html>");
        return sb.toString();
    }

    /**
     * 渲染块列表为 HTML 片段。
     *
     * <p>列表项需要"合并相邻同类项"，因此用显式的 open/close 状态管理，
     * 而不是为每个 li 生成一对 ul——否则预览区每个条目都会带独立缩进。
     */
    public static String render(List<MarkdownBlock> blocks) {
        StringBuilder sb = new StringBuilder();
        String openList = null;
        for (int i = 0; i < blocks.size(); i++) {
            MarkdownBlock block = blocks.get(i);
            String needed = listTagOf(block);
            if (openList != null && !openList.equals(needed)) {
                sb.append("</").append(openList).append('>');
                openList = null;
            }
            if (needed != null && openList == null) {
                sb.append('<').append(needed).append('>');
                openList = needed;
            }
            appendBlock(sb, block);
        }
        if (openList != null) {
            sb.append("</").append(openList).append('>');
        }
        return sb.toString();
    }

    private static String listTagOf(MarkdownBlock block) {
        switch (block.getType()) {
            case UNORDERED_ITEM:
                return "ul";
            case ORDERED_ITEM:
                return "ol";
            case CHECK_ITEM:
                return "ul";
            default:
                return null;
        }
    }

    private static void appendBlock(StringBuilder sb, MarkdownBlock block) {
        switch (block.getType()) {
            case HEADING:
                sb.append("<h").append(block.getLevel()).append('>')
                        .append(renderInline(block.getText()))
                        .append("</h").append(block.getLevel()).append('>');
                break;
            case PARAGRAPH:
                if (block.getText().length() == 0) {
                    sb.append("<p>&nbsp;</p>");
                } else {
                    sb.append("<p>").append(renderInline(block.getText())).append("</p>");
                }
                break;
            case UNORDERED_ITEM:
                sb.append("<li>").append(renderInline(block.getText())).append("</li>");
                break;
            case ORDERED_ITEM:
                sb.append("<li value=\"").append(block.getOrderedIndex()).append("\">")
                        .append(renderInline(block.getText())).append("</li>");
                break;
            case CHECK_ITEM:
                sb.append("<li class=\"task\"><input type=\"checkbox\" disabled")
                        .append(block.isChecked() ? " checked" : "")
                        .append("> ").append(renderInline(block.getText())).append("</li>");
                break;
            case QUOTE:
                sb.append("<blockquote>").append(renderInline(block.getText()))
                        .append("</blockquote>");
                break;
            case CODE:
                sb.append("<pre><code>").append(escapeHtml(block.getText()))
                        .append("</code></pre>");
                break;
            case HORIZONTAL_RULE:
                sb.append("<hr>");
                break;
            default:
                break;
        }
    }

    /**
     * 渲染行内标记。
     *
     * <p><b>本方法自己负责转义</b>：入参是用户原文，输出才含 HTML 标签。
     * 把转义收进方法内部，是为了让调用方"不可能忘记转义"——
     * 安全边界只有一个入口，比要求每个调用点自觉调用 escapeHtml 可靠得多。
     *
     * <p>顺序很重要：先粗体（{@code **}），再斜体（{@code *}），
     * 否则 {@code **x**} 会被斜体规则先吃掉一对星号。
     */
    public static String renderInline(String rawText) {
        if (rawText == null || rawText.length() == 0) {
            return "";
        }
        String s = escapeHtml(rawText);
        s = replace(CODE_SPAN, s, "<code>", "</code>");
        s = replace(STRIKE, s, "<del>", "</del>");
        s = replace(BOLD, s, "<strong>", "</strong>");
        s = replace(ITALIC, s, "<em>", "</em>");
        return s;
    }

    private static String replace(Pattern pattern, String input, String open, String close) {
        Matcher m = pattern.matcher(input);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            m.appendReplacement(out, Matcher.quoteReplacement(open + m.group(1) + close));
        }
        m.appendTail(out);
        return out.toString();
    }

    /**
     * HTML 转义。除常见的四字符外，还转义单引号——
     * HTML 属性用双引号包裹时单引号虽无害，但统一转义可避免后续改动引入漏洞。
     */
    public static String escapeHtml(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length() + 16);
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            switch (c) {
                case '&':
                    sb.append("&amp;");
                    break;
                case '<':
                    sb.append("&lt;");
                    break;
                case '>':
                    sb.append("&gt;");
                    break;
                case '"':
                    sb.append("&quot;");
                    break;
                case '\'':
                    sb.append("&#39;");
                    break;
                default:
                    sb.append(c);
                    break;
            }
        }
        return sb.toString();
    }
}
