package net.micode.notes.tool;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

/**
 * {@link SearchUtils} 单元测试（维护项 M4）。
 *
 * <p>测试策略：SearchUtils 刻意不依赖 android.*，因此可用纯 JVM JUnit 直接覆盖，
 * 无需 Robolectric 或真机，执行耗时 &lt; 50ms，适合放进 CI 每次提交都跑。
 *
 * @author zhaoliu
 */
public class SearchUtilsTest {

    // ---------- 1. 回归：正则元字符不得导致崩溃 ----------

    @Test
    public void compileQuery_shouldNotThrowOnRegexMetacharacters() {
        // 修复前：Pattern.compile("(") 抛 PatternSyntaxException，编辑页直接崩溃
        String[] dangerous = {"(", ")", "*", "+", "?", "[", "]", "\\", "{2,", "$", "^", "|"};
        for (String q : dangerous) {
            assertNotNull("查询串 " + q + " 应能编译", SearchUtils.compileQuery(q));
        }
    }

    @Test
    public void findAll_shouldTreatMetacharactersAsLiteral() {
        List<SearchUtils.Range> ranges = SearchUtils.findAll("f(x) = 2 * x", "(");
        assertEquals(1, ranges.size());
        assertEquals("[1,2)", ranges.get(0).toString());

        ranges = SearchUtils.findAll("a*b", "*");
        assertEquals(1, ranges.size());
        assertEquals(1, ranges.get(0).start);
    }

    // ---------- 2. 匹配语义 ----------

    @Test
    public void findAll_shouldBeCaseInsensitive() {
        List<SearchUtils.Range> ranges = SearchUtils.findAll("Note note NOTE", "note");
        assertEquals(3, ranges.size());
        assertEquals("[0,4)", ranges.get(0).toString());
        assertEquals("[5,9)", ranges.get(1).toString());
        assertEquals("[10,14)", ranges.get(2).toString());
    }

    @Test
    public void findAll_shouldReturnNonOverlappingRanges() {
        // "aaa" 中找 "aa"：语义上取不重叠的一处，避免高亮区互相覆盖
        List<SearchUtils.Range> ranges = SearchUtils.findAll("aaa", "aa");
        assertEquals(1, ranges.size());
    }

    @Test
    public void findAll_shouldReturnEmptyListOnBlankInput() {
        assertTrue(SearchUtils.findAll("abc", "").isEmpty());
        assertTrue(SearchUtils.findAll("abc", "   ").isEmpty());
        assertTrue(SearchUtils.findAll("abc", null).isEmpty());
        assertTrue(SearchUtils.findAll(null, "a").isEmpty());
    }

    @Test
    public void compileQuery_shouldReturnNullForBlankQuery() {
        assertNull(SearchUtils.compileQuery(null));
        assertNull(SearchUtils.compileQuery(""));
        assertNull(SearchUtils.compileQuery("  \t "));
    }

    @Test
    public void compileQuery_shouldTruncateOverlongQuery() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < SearchUtils.MAX_QUERY_LENGTH + 30; i++) {
            sb.append('a');
        }
        // 不抛异常即为通过；截断后仍应在同长度文本上命中
        assertNotNull(SearchUtils.compileQuery(sb.toString()));
        assertEquals(1, SearchUtils.findAll(sb.toString(), sb.toString()).size());
    }

    // ---------- 3. 摘要截断与相对区间映射 ----------

    @Test
    public void extractSnippet_shouldCenterOnFirstMatch() {
        String text = "0123456789ABCDEFGHIJsearchKEY0123456789";
        SearchUtils.Snippet snippet = SearchUtils.extractSnippet(text, "search", 5);

        assertTrue("命中在中间应带前置省略号", snippet.text.startsWith("\u2026"));
        assertEquals(1, snippet.ranges.size());
        SearchUtils.Range r = snippet.ranges.get(0);
        // 相对区间必须能准确切回关键字
        assertEquals("search", snippet.text.substring(r.start, r.end));
    }

    @Test
    public void extractSnippet_shouldNotAddLeadingEllipsisWhenMatchAtHead() {
        SearchUtils.Snippet snippet = SearchUtils.extractSnippet("searchabcdefgh", "search", 5);
        assertTrue(!snippet.text.startsWith("\u2026"));
        assertEquals("search", snippet.text.substring(snippet.ranges.get(0).start,
                snippet.ranges.get(0).end));
    }

    @Test
    public void extractSnippet_shouldFlattenNewlines() {
        SearchUtils.Snippet snippet = SearchUtils.extractSnippet("line1\nline2 search here", "search", 5);
        assertTrue("摘要不应包含换行", snippet.text.indexOf('\n') < 0);
        assertEquals("search", snippet.text.substring(snippet.ranges.get(0).start,
                snippet.ranges.get(0).end));
    }

    @Test
    public void extractSnippet_withoutMatch_shouldReturnHeadWithEllipsis() {
        String text = "0123456789012345678901234567890";
        SearchUtils.Snippet snippet = SearchUtils.extractSnippet(text, "zzz", 5);
        assertTrue(snippet.ranges.isEmpty());
        assertTrue(snippet.text.endsWith("\u2026"));
        assertEquals(11, snippet.text.length()); // 10 个字符 + 省略号
    }

    @Test
    public void extractSnippet_onNullText_shouldReturnEmpty() {
        SearchUtils.Snippet snippet = SearchUtils.extractSnippet(null, "a", 5);
        assertEquals("", snippet.text);
        assertTrue(snippet.ranges.isEmpty());
    }

    @Test
    public void extractSnippet_shouldMapAllRangesInsideWindow() {
        SearchUtils.Snippet snippet = SearchUtils.extractSnippet("ab KEY cd KEY ef", "KEY", 10);
        assertEquals(2, snippet.ranges.size());
        for (SearchUtils.Range r : snippet.ranges) {
            assertEquals("KEY", snippet.text.substring(r.start, r.end));
        }
    }

    // ---------- 4. SQL LIKE 模式转义 ----------

    @Test
    public void escapeLikePattern_shouldEscapeWildcards() {
        assertEquals("100\\%", SearchUtils.escapeLikePattern("100%"));
        assertEquals("a\\_b", SearchUtils.escapeLikePattern("a_b"));
        assertEquals("plain", SearchUtils.escapeLikePattern("plain"));
    }

    @Test
    public void escapeLikePattern_shouldEscapeBackslashFirst() {
        // 若不先转义反斜杠，输入 "\%" 会被转成 "\\%" 之外的错误形式
        assertEquals("\\\\\\%", SearchUtils.escapeLikePattern("\\%"));
    }

    @Test
    public void escapeLikePattern_onNull_shouldReturnEmpty() {
        assertEquals("", SearchUtils.escapeLikePattern(null));
    }
}
