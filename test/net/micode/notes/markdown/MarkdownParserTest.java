package net.micode.notes.markdown;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

/**
 * {@link MarkdownParser} 单元测试（维护项 M2）。
 *
 * @author wangwu
 */
public class MarkdownParserTest {

    @Test
    public void parse_headings() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("# 一级\n## 二级\n###### 六级");
        assertEquals(3, blocks.size());
        assertEquals(MarkdownBlock.Type.HEADING, blocks.get(0).getType());
        assertEquals(1, blocks.get(0).getLevel());
        assertEquals("一级", blocks.get(0).getText());
        assertEquals(2, blocks.get(1).getLevel());
        assertEquals(6, blocks.get(2).getLevel());
    }

    @Test
    public void parse_shouldNotTreatHashTopicAsHeading() {
        // "#话题" 在便签里常作为标签使用，不应被当成标题
        List<MarkdownBlock> blocks = MarkdownParser.parse("#工作 今天要交周报");
        assertEquals(MarkdownBlock.Type.PARAGRAPH, blocks.get(0).getType());
    }

    @Test
    public void parse_unorderedList() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("- 牛奶\n- 鸡蛋");
        assertEquals(2, blocks.size());
        assertEquals(MarkdownBlock.Type.UNORDERED_ITEM, blocks.get(0).getType());
        assertEquals("鸡蛋", blocks.get(1).getText());
    }

    @Test
    public void parse_orderedList() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("1. 第一步\n2. 第二步");
        assertEquals(2, blocks.size());
        assertEquals(MarkdownBlock.Type.ORDERED_ITEM, blocks.get(0).getType());
        assertEquals(1, blocks.get(0).getOrderedIndex());
        assertEquals(2, blocks.get(1).getOrderedIndex());
        assertEquals("第二步", blocks.get(1).getText());
    }

    @Test
    public void parse_checkItems() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("- [x] 已完成\n- [ ] 未完成");
        assertEquals(2, blocks.size());
        assertTrue(blocks.get(0).isChecked());
        assertEquals("已完成", blocks.get(0).getText());
        assertFalse(blocks.get(1).isChecked());
        assertEquals("未完成", blocks.get(1).getText());
    }

    @Test
    public void parse_quote() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("> 引用一句话");
        assertEquals(MarkdownBlock.Type.QUOTE, blocks.get(0).getType());
        assertEquals("引用一句话", blocks.get(0).getText());
    }

    @Test
    public void parse_fencedCode() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("```\nint a = 1;\nint b = 2;\n```");
        assertEquals(1, blocks.size());
        assertEquals(MarkdownBlock.Type.CODE, blocks.get(0).getType());
        assertEquals("int a = 1;\nint b = 2;", blocks.get(0).getText());
    }

    @Test
    public void parse_unclosedCodeKeepsRemainingLines() {
        // 容错：未闭合围栏不能丢内容
        List<MarkdownBlock> blocks = MarkdownParser.parse("```\ncode line 1\ncode line 2");
        assertEquals(1, blocks.size());
        assertEquals(MarkdownBlock.Type.CODE, blocks.get(0).getType());
        assertTrue(blocks.get(0).getText().contains("code line 2"));
    }

    @Test
    public void parse_horizontalRule() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("---");
        assertEquals(1, blocks.size());
        assertEquals(MarkdownBlock.Type.HORIZONTAL_RULE, blocks.get(0).getType());
    }

    @Test
    public void parse_consecutiveBlankLinesCollapse() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("第一段\n\n\n\n第二段");
        long blankCount = 0;
        for (MarkdownBlock b : blocks) {
            if (b.getType() == MarkdownBlock.Type.PARAGRAPH && b.getText().length() == 0) {
                blankCount++;
            }
        }
        assertEquals("连续空行应折叠为一个空段落", 1, blankCount);
    }

    @Test
    public void parse_emptyInput() {
        assertTrue(MarkdownParser.parse(null).isEmpty());
        assertTrue(MarkdownParser.parse("").isEmpty());
        assertTrue(MarkdownParser.parse("   \n  ").isEmpty());
    }

    @Test
    public void parse_crlfShouldBeHandled() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("# 标题\r\n- 条目\r\n正文");
        assertEquals(3, blocks.size());
        assertEquals("条目", blocks.get(1).getText());
        assertFalse(blocks.get(2).getText().contains("\r"));
    }
}
