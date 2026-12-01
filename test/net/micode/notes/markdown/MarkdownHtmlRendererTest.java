package net.micode.notes.markdown;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * {@link MarkdownHtmlRenderer} 单元测试（维护项 M2）。
 *
 * <p>最重要的是最后一组 XSS 用例：预览用 WebView 承载用户内容，
 * 一旦转义失效即为"存储型 XSS"，攻击者只需让受害者打开一条便签。
 *
 * @author wangwu
 */
public class MarkdownHtmlRendererTest {

    private static String render(String markdown) {
        return MarkdownHtmlRenderer.render(MarkdownParser.parse(markdown));
    }

    @Test
    public void render_heading() {
        assertEquals("<h1>标题</h1>", render("# 标题"));
    }

    @Test
    public void render_paragraph() {
        assertEquals("<p>普通文本</p>", render("普通文本"));
    }

    @Test
    public void render_unorderedListGroupsIntoOneUl() {
        String html = render("- 一\n- 二\n- 三");
        assertEquals("<ul><li>一</li><li>二</li><li>三</li></ul>", html);
        assertEquals("三个条目应共用一个 ul", 1, countOccurrences(html, "<ul>"));
    }

    @Test
    public void render_orderedList() {
        String html = render("1. 一\n2. 二");
        assertTrue(html.startsWith("<ol>"));
        assertTrue(html.contains("<li value=\"2\">二</li>"));
    }

    @Test
    public void render_switchesListTypeAndClosesPrevious() {
        String html = render("- 无序\n1. 有序");
        assertEquals("<ul><li>无序</li></ul><ol><li value=\"1\">有序</li></ol>", html);
    }

    @Test
    public void render_checkItem() {
        String html = render("- [x] 完成");
        assertTrue(html.contains("type=\"checkbox\""));
        assertTrue(html.contains("checked"));
    }

    @Test
    public void render_quoteAndRule() {
        assertTrue(render("> 引用").contains("<blockquote>引用</blockquote>"));
        assertTrue(render("---").contains("<hr>"));
    }

    @Test
    public void render_codeBlockEscapesContent() {
        String html = render("```\nif (a < b) { c(); }\n```");
        assertTrue(html.contains("<pre><code>"));
        assertTrue("代码中的 < 必须转义", html.contains("a &lt; b"));
        assertFalse(html.contains("a < b"));
    }

    @Test
    public void renderInline_boldItalicStrikeCode() {
        assertEquals("<strong>粗</strong>", MarkdownHtmlRenderer.renderInline("**粗**"));
        assertEquals("<em>斜</em>", MarkdownHtmlRenderer.renderInline("*斜*"));
        assertEquals("<del>删</del>", MarkdownHtmlRenderer.renderInline("~~删~~"));
        assertEquals("<code>x=1</code>", MarkdownHtmlRenderer.renderInline("`x=1`"));
    }

    @Test
    public void renderInline_boldWinsOverItalic() {
        // **x** 不应被斜体规则先吃掉
        assertEquals("<strong>x</strong>", MarkdownHtmlRenderer.renderInline("**x**"));
    }

    @Test
    public void escapeHtml_shouldEscapeAllFiveChars() {
        assertEquals("&amp;", MarkdownHtmlRenderer.escapeHtml("&"));
        assertEquals("&lt;", MarkdownHtmlRenderer.escapeHtml("<"));
        assertEquals("&gt;", MarkdownHtmlRenderer.escapeHtml(">"));
        assertEquals("&quot;", MarkdownHtmlRenderer.escapeHtml("\""));
        assertEquals("&#39;", MarkdownHtmlRenderer.escapeHtml("'"));
    }

    // ---------- XSS ----------

    @Test
    public void xss_scriptTagMustBeEscaped() {
        String html = render("<script>alert(1)</script>");
        assertFalse("不能出现可执行的 script 标签", html.contains("<script>"));
        assertTrue(html.contains("&lt;script&gt;"));
    }

    @Test
    public void xss_imageOnErrorMustBeEscaped() {
        String html = render("<img src=x onerror=alert(1)>");
        assertFalse(html.contains("<img"));
        assertTrue(html.contains("&lt;img"));
    }

    @Test
    public void xss_inlineMarkerCannotBreakOutOfTag() {
        // 即使配合行内标记，也不能闭合标签注入属性
        String html = MarkdownHtmlRenderer.renderInline("**<b>**");
        assertFalse(html.contains("<b>"));
        assertTrue(html.contains("&lt;b&gt;"));
    }

    @Test
    public void renderDocument_shouldBeWellFormedAndUtf8() {
        String doc = MarkdownHtmlRenderer.renderDocument("# 中文标题");
        assertTrue(doc.startsWith("<!DOCTYPE html>"));
        assertTrue(doc.contains("charset=\"utf-8\""));
        assertTrue(doc.contains("<h1>中文标题</h1>"));
        assertTrue(doc.endsWith("</body></html>"));
    }

    @Test
    public void renderDocument_onNull_shouldNotThrow() {
        String doc = MarkdownHtmlRenderer.renderDocument(null);
        assertTrue(doc.contains("<body>"));
    }

    private static int countOccurrences(String haystack, String needle) {
        int count = 0;
        int from = 0;
        while (true) {
            int idx = haystack.indexOf(needle, from);
            if (idx < 0) {
                return count;
            }
            count++;
            from = idx + needle.length();
        }
    }
}
