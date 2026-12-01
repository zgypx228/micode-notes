package net.micode.notes.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/**
 * {@link AiTagParser} 单元测试（维护项 M1）。
 *
 * <p>核心思想：大模型输出不可控，解析器必须"宽容输入、严格输出"。
 * 下面 12 个用例覆盖了实测中出现的各类格式偏差。
 *
 * @author lisi
 */
public class AiTagParserTest {

    @Test
    public void parse_standardFormat() {
        AiResult r = AiTagParser.parse("摘要：明天下午三点在三楼会议室讨论产品方案\n标签：工作；会议；产品");
        assertEquals("明天下午三点在三楼会议室讨论产品方案", r.getSummary());
        assertEquals(Arrays.asList("工作", "会议", "产品"), r.getTags());
    }

    @Test
    public void parse_englishColon() {
        AiResult r = AiTagParser.parse("摘要: 需要尽快回复客户邮件\n标签: 工作, 邮件");
        assertEquals("需要尽快回复客户邮件", r.getSummary());
        assertEquals(Arrays.asList("工作", "邮件"), r.getTags());
    }

    @Test
    public void parse_codeFenceWrapped() {
        AiResult r = AiTagParser.parse("```\n摘要：买牛奶和鸡蛋\n标签：生活；购物\n```");
        assertEquals("买牛奶和鸡蛋", r.getSummary());
        assertEquals(Arrays.asList("生活", "购物"), r.getTags());
    }

    @Test
    public void parse_bulletAndHashPrefixedTags() {
        AiResult r = AiTagParser.parse("- 标签：#工作；#会议");
        assertEquals(Arrays.asList("工作", "会议"), r.getTags());
    }

    @Test
    public void parse_commaAndIdeographicComma() {
        AiResult r = AiTagParser.parse("摘要：清单\n标签：待办，重要、紧急");
        assertEquals(Arrays.asList("待办", "重要", "紧急"), r.getTags());
    }

    @Test
    public void parse_missingSummaryLineFallsBackToFirstLine() {
        AiResult r = AiTagParser.parse("这段话本身就是摘要\n标签：随笔");
        assertEquals("这段话本身就是摘要", r.getSummary());
        assertEquals(Arrays.asList("随笔"), r.getTags());
    }

    @Test
    public void parse_dedupesCaseInsensitively() {
        AiResult r = AiTagParser.parse("摘要：x\n标签：Work；work；WORK");
        assertEquals(1, r.getTags().size());
    }

    @Test
    public void parse_limitsTagCount() {
        AiResult r = AiTagParser.parse("摘要：x\n标签：a；b；c；d；e；f；g");
        assertEquals(NotePromptFactory.TAG_MAX_COUNT, r.getTags().size());
    }

    @Test
    public void parse_stripsQuotesAroundTag() {
        AiResult r = AiTagParser.parse("摘要：x\n标签：“工作”；[生活]");
        assertEquals(Arrays.asList("工作", "生活"), r.getTags());
    }

    @Test
    public void parse_truncatesOverlongTag() {
        String longTag = "一二三四五六七八九十十一十二十三";
        AiResult r = AiTagParser.parse("摘要：x\n标签：" + longTag);
        assertEquals(12, r.getTags().get(0).length());
    }

    @Test
    public void parse_emptyInput() {
        assertTrue(AiTagParser.parse(null).isEmpty());
        assertTrue(AiTagParser.parse("").isEmpty());
        assertTrue(AiTagParser.parse("   \n  \n").isEmpty());
    }

    @Test
    public void parse_summaryOnlyWithoutTags() {
        AiResult r = AiTagParser.parse("摘要：只有摘要没有标签");
        assertEquals("只有摘要没有标签", r.getSummary());
        assertTrue(r.getTags().isEmpty());
        assertFalse(r.isEmpty());
    }

    @Test
    public void parse_colonInsideSummaryIsPreserved() {
        AiResult r = AiTagParser.parse("摘要：会议要点：预算与排期\n标签：会议");
        assertEquals("会议要点：预算与排期", r.getSummary());
        List<String> tags = r.getTags();
        assertEquals(1, tags.size());
    }
}
