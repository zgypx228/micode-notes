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

package net.micode.notes.voice;

/**
 * 语音识别文本合并器（维护项 M3）。
 *
 * <h3>为什么需要它</h3>
 * Android 的 {@code SpeechRecognizer} 回传的是"整段话的当前最佳猜测"，
 * 而非"增量片段"：用户说"今天下午三点开会"，回调序列大致是
 * {@code 今天} → {@code 今天下午} → {@code 今天下午三点} → …（final）。
 *
 * <p>直接拼接会导致 "今天今天下午今天下午三点" 这样的重复文本。
 * 本类负责把"反复重写的草稿"整理成干净的结果：
 * <ul>
 *   <li>partial 阶段只更新"草稿"，不污染已确定文本；</li>
 *   <li>final 到达时才提交，并做<b>最长后缀/前缀重叠消除</b>——识别引擎在跨段
 *       续说时常常重复上一段末尾几个字；</li>
 *   <li>提交时按中文习惯补标点，避免整段话没有断句。</li>
 * </ul>
 *
 * <p>不依赖 {@code android.*}，由 {@code TranscriptMergerTest} 覆盖。
 *
 * @author wangwu
 */
public class TranscriptMerger {

    /** 句末标点：已以此结尾则不再追加逗号。 */
    private static final String SENTENCE_END = "。！？!?…；;";

    /** 重叠判定的最大长度，防止长文本 O(n^2) 比较。 */
    private static final int MAX_OVERLAP_SCAN = 20;

    /** 已确定的文本。 */
    private final StringBuilder committed = new StringBuilder();

    /** 当前的 partial 草稿。 */
    private String pending = "";

    /** 是否已提交过内容（决定提交时是否补标点）。 */
    private boolean hasCommitted;

    /** 更新草稿（partial 回调）。 */
    public void onPartial(String draft) {
        pending = draft == null ? "" : draft.trim();
    }

    /**
     * 提交一段识别结果（final 回调）。
     *
     * @param segment 识别引擎给出的最终文本
     */
    public void onFinal(String segment) {
        String text = segment == null ? "" : segment.trim();
        pending = "";
        if (text.length() == 0) {
            return;
        }
        text = removeOverlap(committed.toString(), text);
        if (text.length() == 0) {
            return;
        }
        if (hasCommitted && !endsWithPunctuation(committed)) {
            // 上一段没有句末标点，说明句子未完，用逗号衔接更符合中文书写习惯
            committed.append('，');
        }
        committed.append(text);
        hasCommitted = true;
    }

    /**
     * 当前完整文本 = 已确定文本 + 草稿。
     *
     * <p>界面可以实时把它显示在输入框里，用户边说边看到结果。
     */
    public String getText() {
        if (pending.length() == 0) {
            return committed.toString();
        }
        if (committed.length() == 0) {
            return pending;
        }
        String tail = committed.toString();
        String merged = removeOverlap(tail, pending);
        if (merged.length() == 0) {
            return tail;
        }
        if (!endsWithPunctuation(committed)) {
            return tail + '，' + merged;
        }
        return tail + merged;
    }

    /** 真实已提交的文本（不含草稿），用于"停止录音"后取最终结果。 */
    public String getCommittedText() {
        return committed.toString();
    }

    /** 是否识别到过任何内容。 */
    public boolean isEmpty() {
        return committed.length() == 0 && pending.length() == 0;
    }

    /** 重置，用于开始新一次识别。 */
    public void reset() {
        committed.setLength(0);
        pending = "";
        hasCommitted = false;
    }

    /**
     * 消除拼接处的重叠。
     *
     * <p>例如已有 "今天下午开会"，新片段 "下午开会三点半"，
     * 最长重叠 "下午开会"（长度 4），只追加 "三点半"。
     *
     * @return 需要追加的部分（可能为空串）
     */
    static String removeOverlap(String existing, String incoming) {
        if (existing == null || existing.length() == 0) {
            return incoming == null ? "" : incoming;
        }
        if (incoming == null || incoming.length() == 0) {
            return "";
        }
        // 若新片段完全被已有文本结尾包含，则无需追加
        if (existing.endsWith(incoming)) {
            return "";
        }
        int max = Math.min(Math.min(existing.length(), incoming.length()), MAX_OVERLAP_SCAN);
        for (int k = max; k > 0; k--) {
            if (existing.regionMatches(existing.length() - k, incoming, 0, k)) {
                return incoming.substring(k);
            }
        }
        return incoming;
    }

    private static boolean endsWithPunctuation(CharSequence text) {
        if (text == null || text.length() == 0) {
            return false;
        }
        char last = text.charAt(text.length() - 1);
        return SENTENCE_END.indexOf(last) >= 0;
    }
}
