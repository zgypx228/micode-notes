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

import java.util.ArrayList;
import java.util.List;

/**
 * Markdown 解析器（维护项 M2）。
 *
 * <p>把便签正文解析为 {@link MarkdownBlock} 列表。设计上采用"逐行状态机"：
 * 一次扫描、单一游标，代码块用开/关标记切换状态——这是处理围栏式语法最稳妥的做法，
 * 比正则整体匹配更易处理嵌套与未闭合等异常输入。
 *
 * <p><b>容错约定</b>：
 * <ul>
 *   <li>未闭合的代码块视为"一直到文末都是代码"，不丢内容、不报错；</li>
 *   <li>连续空行折叠为一个空行，避免预览区出现大片留白；</li>
 *   <li>既不符合任何语法的行按普通段落处理，保证"写什么就能看到什么"。</li>
 * </ul>
 *
 * <p>不依赖 {@code android.*}，由 {@code MarkdownParserTest} 与
 * {@code MarkdownHtmlRendererTest} 覆盖。
 *
 * @author wangwu
 */
public final class MarkdownParser {

    /** 代码块围栏标记。 */
    private static final String FENCE = "```";

    private MarkdownParser() {
    }

    /**
     * 解析正文。
     *
     * @param source 便签正文，可为 null
     * @return 块列表，元素顺序与原文一致；空输入返回空列表（不返回 null）
     */
    public static List<MarkdownBlock> parse(String source) {
        List<MarkdownBlock> blocks = new ArrayList<MarkdownBlock>();
        if (source == null || source.trim().length() == 0) {
            return blocks;
        }

        String[] lines = source.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        boolean inCode = false;
        StringBuilder codeBuffer = new StringBuilder();
        boolean lastLineBlank = false;

        for (String rawLine : lines) {
            String line = rawLine == null ? "" : rawLine;

            if (inCode) {
                if (line.trim().startsWith(FENCE)) {
                    flushCode(blocks, codeBuffer);
                    inCode = false;
                } else {
                    codeBuffer.append(line).append('\n');
                }
                continue;
            }

            if (line.trim().startsWith(FENCE)) {
                inCode = true;
                codeBuffer.setLength(0);
                lastLineBlank = false;
                continue;
            }

            if (line.trim().length() == 0) {
                // 折叠连续空行：仅在上一行非空时插入一个空段落作为视觉间隔
                if (!lastLineBlank && !blocks.isEmpty()) {
                    blocks.add(MarkdownBlock.paragraph(""));
                    lastLineBlank = true;
                }
                continue;
            }
            lastLineBlank = false;

            String trimmed = line.trim();

            if (isHorizontalRule(trimmed)) {
                blocks.add(MarkdownBlock.horizontalRule());
                continue;
            }

            int headingLevel = headingLevel(trimmed);
            if (headingLevel > 0) {
                blocks.add(MarkdownBlock.heading(headingLevel,
                        trimmed.substring(headingLevel).trim()));
                continue;
            }

            if (trimmed.startsWith(">")) {
                blocks.add(MarkdownBlock.quote(trimmed.substring(1).trim()));
                continue;
            }

            if (isCheckItem(trimmed)) {
                boolean checked = trimmed.length() > 3 && trimmed.charAt(3) == 'x'
                        || trimmed.length() > 3 && trimmed.charAt(3) == 'X';
                String text = trimmed.length() > 5 ? trimmed.substring(5).trim() : "";
                blocks.add(MarkdownBlock.checkItem(checked, text));
                continue;
            }

            if ((trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("+ "))) {
                blocks.add(MarkdownBlock.unorderedItem(trimmed.substring(2).trim()));
                continue;
            }

            int ordered = orderedIndex(trimmed);
            if (ordered > 0) {
                blocks.add(MarkdownBlock.orderedItem(ordered, stripOrderedPrefix(trimmed)));
                continue;
            }

            blocks.add(MarkdownBlock.paragraph(trimmed));
        }

        // 未闭合代码块：按"到文末为止都是代码"收尾，避免内容丢失
        if (inCode) {
            flushCode(blocks, codeBuffer);
        }
        return blocks;
    }

    private static void flushCode(List<MarkdownBlock> blocks, StringBuilder buffer) {
        String code = buffer.toString();
        if (code.endsWith("\n")) {
            code = code.substring(0, code.length() - 1);
        }
        blocks.add(MarkdownBlock.code(code));
    }

    /** 判断是否为 1~6 级标题，"# " 形式（允许 # 后无空格但整行较短）。 */
    private static int headingLevel(String line) {
        int level = 0;
        while (level < line.length() && line.charAt(level) == '#') {
            level++;
        }
        if (level == 0 || level > 6) {
            return 0;
        }
        // 必须整行都是 #（形如 "###"），或 # 后紧跟空格，避免误判 "#话题" 这类正文
        if (level == line.length()) {
            return level;
        }
        return line.charAt(level) == ' ' ? level : 0;
    }

    private static boolean isHorizontalRule(String line) {
        if (line.length() < 3) {
            return false;
        }
        char c = line.charAt(0);
        if (c != '-' && c != '*' && c != '_') {
            return false;
        }
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch != c && ch != ' ') {
                return false;
            }
        }
        int count = 0;
        for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) == c) {
                count++;
            }
        }
        return count >= 3;
    }

    private static boolean isCheckItem(String line) {
        return line.startsWith("- [ ]") || line.startsWith("- [x]") || line.startsWith("- [X]");
    }

    /** 解析有序列表序号，非有序列表返回 -1。 */
    private static int orderedIndex(String line) {
        int i = 0;
        while (i < line.length() && Character.isDigit(line.charAt(i))) {
            i++;
        }
        if (i == 0 || i > 3 || i >= line.length()) {
            return -1;
        }
        char sep = line.charAt(i);
        if (sep != '.' && sep != ')') {
            return -1;
        }
        try {
            return Integer.parseInt(line.substring(0, i));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String stripOrderedPrefix(String line) {
        int i = 0;
        while (i < line.length() && Character.isDigit(line.charAt(i))) {
            i++;
        }
        return line.substring(Math.min(line.length(), i + 1)).trim();
    }
}
