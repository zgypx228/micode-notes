package net.micode.notes.voice;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

/**
 * {@link TranscriptMerger} 单元测试（维护项 M3）。
 *
 * <p>语音识别回传的是"整段话的当前最佳猜测"，反复重写；跨段续说时还会
 * 重复上一段末尾若干字。本测试重点验证：不重复、不丢字、断句合理。
 *
 * @author wangwu
 */
public class TranscriptMergerTest {

    private TranscriptMerger merger;

    @Before
    public void setUp() {
        merger = new TranscriptMerger();
    }

    @Test
    public void partial_shouldReplaceDraftNotAppend() {
        merger.onPartial("今天");
        merger.onPartial("今天下午");
        merger.onPartial("今天下午三点");
        assertEquals("今天下午三点", merger.getText());
        assertEquals("草稿不应进入已提交文本", "", merger.getCommittedText());
    }

    @Test
    public void final_shouldCommitAndClearDraft() {
        merger.onPartial("今天下午三点开会");
        merger.onFinal("今天下午三点开会");
        assertEquals("今天下午三点开会", merger.getCommittedText());
        assertEquals("今天下午三点开会", merger.getText());
    }

    @Test
    public void multipleFinals_shouldJoinWithComma() {
        merger.onFinal("第一件事");
        merger.onFinal("第二件事");
        assertEquals("第一件事，第二件事", merger.getCommittedText());
    }

    @Test
    public void multipleFinals_shouldNotAddCommaAfterSentenceEnd() {
        merger.onFinal("今天天气不错。");
        merger.onFinal("明天可能下雨");
        assertEquals("今天天气不错。明天可能下雨", merger.getCommittedText());
    }

    @Test
    public void overlappingSegment_shouldNotDuplicate() {
        merger.onFinal("今天下午开会");
        merger.onFinal("下午开会三点半");
        assertEquals("今天下午开会，三点半", merger.getCommittedText());
    }

    @Test
    public void identicalSegment_shouldBeIgnored() {
        merger.onFinal("买牛奶");
        merger.onFinal("买牛奶");
        assertEquals("买牛奶", merger.getCommittedText());
    }

    @Test
    public void removeOverlap_shouldFindLongestOverlap() {
        assertEquals("三点半", TranscriptMerger.removeOverlap("今天下午开会", "下午开会三点半"));
        assertEquals("", TranscriptMerger.removeOverlap("abc", "abc"));
        assertEquals("xyz", TranscriptMerger.removeOverlap("abc", "xyz"));
        assertEquals("abc", TranscriptMerger.removeOverlap("", "abc"));
    }

    @Test
    public void removeOverlap_shouldHandleNullAndEmpty() {
        assertEquals("", TranscriptMerger.removeOverlap(null, null));
        assertEquals("", TranscriptMerger.removeOverlap("abc", null));
        assertEquals("abc", TranscriptMerger.removeOverlap(null, "abc"));
    }

    @Test
    public void getText_shouldIncludeDraftOnTopOfCommitted() {
        merger.onFinal("会议要点");
        merger.onPartial("预算");
        assertEquals("会议要点，预算", merger.getText());
    }

    @Test
    public void getText_shouldNotDuplicateWhenDraftOverlapsCommitted() {
        merger.onFinal("今天下午开会");
        merger.onPartial("开会三点半");
        assertEquals("今天下午开会，三点半", merger.getText());
    }

    @Test
    public void emptyFinal_shouldBeIgnored() {
        merger.onFinal("");
        merger.onFinal("   ");
        merger.onFinal(null);
        assertTrue(merger.isEmpty());
    }

    @Test
    public void reset_shouldClearAll() {
        merger.onFinal("内容");
        merger.reset();
        assertTrue(merger.isEmpty());
        assertEquals("", merger.getText());
    }

    @Test
    public void isCommittedFlag_shouldSurvivePartialOnly() {
        merger.onPartial("草稿");
        assertFalse(merger.isEmpty());
        assertEquals("", merger.getCommittedText());
    }
}
