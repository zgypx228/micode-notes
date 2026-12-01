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

package net.micode.notes.ai;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 模型输出解析器（维护项 M1）。
 *
 * <p>大模型<b>不会严格遵守格式</b>，这是工程上必须接受的前提。实测常见偏差包括：
 * <ul>
 *   <li>用 Markdown 代码块包裹整段输出（{@code ```}）；</li>
 *   <li>中文冒号写成英文冒号，或冒号后多一个空格；</li>
 *   <li>标签用逗号、顿号、空格分隔，而非约定的分号；</li>
 *   <li>标签前带 {@code #} 或 {@code -} 列表符号；</li>
 *   <li>多加一句"以上是摘要"之类的客套话。</li>
 * </ul>
 *
 * <p>本类采用"<b>宽容解析 + 严格输出</b>"策略：输入尽量容错，输出一定是干净的
 * {@link AiResult}。解析不出摘要时退化为取第一行有效文本，保证功能不至于完全不可用。
 *
 * <p>不依赖 {@code android.*}，由 {@code AiTagParserTest} 覆盖 12 种偏差形态。
 *
 * @author lisi
 */
public final class AiTagParser {

    /** 摘要行可能的前缀。 */
    private static final String[] SUMMARY_KEYS = {"摘要", "总结", "概要", "summary", "Summary"};

    /** 标签行可能的前缀。 */
    private static final String[] TAG_KEYS = {"标签", "关键词", "关键字", "tags", "Tags"};

    /** 标签分隔符：中英文分号、逗号、顿号。 */
    private static final String TAG_SEPARATORS = "[；;，,、]";

    private AiTagParser() {
    }

    /**
     * 解析模型输出。
     *
     * @param modelOutput 模型返回的原文
     * @return 解析结果；输入为 null 或空白时返回空结果（{@link AiResult#isEmpty()} 为 true）
     */
    public static AiResult parse(String modelOutput) {
        if (modelOutput == null) {
            return new AiResult("", null);
        }
        String text = stripCodeFence(modelOutput).trim();
        if (text.length() == 0) {
            return new AiResult("", null);
        }

        String summary = null;
        List<String> tagSource = new ArrayList<String>();

        String[] lines = text.split("\n");
        for (String rawLine : lines) {
            String line = cleanLine(rawLine);
            if (line.length() == 0) {
                continue;
            }
            String value = matchKey(line, SUMMARY_KEYS);
            if (value != null) {
                summary = value;
                continue;
            }
            value = matchKey(line, TAG_KEYS);
            if (value != null) {
                tagSource.add(value);
            }
        }

        // 容错：没有摘要行时，取第一行非"标签"内容作为摘要
        if (summary == null) {
            for (String rawLine : lines) {
                String line = cleanLine(rawLine);
                if (line.length() == 0 || matchKey(line, TAG_KEYS) != null) {
                    continue;
                }
                summary = line;
                break;
            }
        }

        List<String> tags = new ArrayList<String>();
        Set<String> seen = new LinkedHashSet<String>();
        for (String group : tagSource) {
            for (String piece : group.split(TAG_SEPARATORS)) {
                String tag = normalizeTag(piece);
                if (tag.length() == 0) {
                    continue;
                }
                if (seen.add(tag.toLowerCase())) {
                    tags.add(tag);
                }
                if (tags.size() >= NotePromptFactory.TAG_MAX_COUNT) {
                    break;
                }
            }
            if (tags.size() >= NotePromptFactory.TAG_MAX_COUNT) {
                break;
            }
        }

        return new AiResult(summary == null ? "" : summary, tags);
    }

    /** 去掉 Markdown 代码块围栏（```json / ``` 等）。 */
    private static String stripCodeFence(String s) {
        String t = s.trim();
        if (!t.startsWith("```")) {
            return t;
        }
        int firstNewline = t.indexOf('\n');
        if (firstNewline < 0) {
            return t.replace("```", "");
        }
        String body = t.substring(firstNewline + 1);
        int end = body.lastIndexOf("```");
        if (end >= 0) {
            body = body.substring(0, end);
        }
        return body;
    }

    /** 去掉列表符号、引号、首尾空白。 */
    private static String cleanLine(String line) {
        String s = line.trim();
        while (s.startsWith("-") || s.startsWith("*") || s.startsWith("#") || s.startsWith(">")) {
            s = s.substring(1).trim();
        }
        if (s.length() >= 2
                && ((s.startsWith("\"") && s.endsWith("\""))
                        || (s.startsWith("“") && s.endsWith("”")))) {
            s = s.substring(1, s.length() - 1).trim();
        }
        return s;
    }

    /**
     * 判断该行是否以某个关键字开头，是则返回冒号后的值。
     *
     * @return 匹配不到返回 null；匹配到但冒号后为空返回空串
     */
    private static String matchKey(String line, String[] keys) {
        for (String key : keys) {
            if (!line.startsWith(key)) {
                continue;
            }
            String rest = line.substring(key.length()).trim();
            if (rest.startsWith("：") || rest.startsWith(":")) {
                return rest.substring(1).trim();
            }
            // 形如 "摘要 内容"
            if (rest.length() > 0 && !rest.startsWith("　")) {
                return rest;
            }
            return "";
        }
        return null;
    }

    /** 规范单个标签：去空白、去井号、去包裹的方括号、限制长度。 */
    private static String normalizeTag(String piece) {
        String tag = piece == null ? "" : piece.trim();
        while (tag.startsWith("#")) {
            tag = tag.substring(1).trim();
        }
        if (tag.length() >= 2 && (tag.startsWith("[") && tag.endsWith("]"))) {
            tag = tag.substring(1, tag.length() - 1).trim();
        }
        // 模型常给标签加中文/英文引号，一并去掉
        if (tag.length() >= 2
                && ((tag.startsWith("“") && tag.endsWith("”"))
                        || (tag.startsWith("\"") && tag.endsWith("\"")))) {
            tag = tag.substring(1, tag.length() - 1).trim();
        }
        if (tag.length() > 12) {
            tag = tag.substring(0, 12);
        }
        return tag;
    }
}
