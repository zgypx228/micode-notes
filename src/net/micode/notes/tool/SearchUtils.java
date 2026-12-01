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

package net.micode.notes.tool;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 搜索匹配与摘要高亮工具（维护项 M4：搜索能力增强）。
 *
 * <p>本类把原实现中散落在 {@code NoteEditActivity#getHighlightQueryResult} 里的正则构造与
 * 区间扫描逻辑抽取出来，做了三件事：
 * <ol>
 *   <li><b>安全性</b>：用 {@link Pattern#quote(String)} 把用户输入当作字面量，修复用户输入
 *       {@code "("}、{@code "*"}、{@code "["} 等正则元字符时抛出
 *       {@code PatternSyntaxException} 导致编辑页崩溃的缺陷；</li>
 *   <li><b>一致性</b>：统一使用 {@code CASE_INSENSITIVE | UNICODE_CASE}，
 *       使 "note" 能命中 "Note"，符合用户在便签中搜索的直觉；</li>
 *   <li><b>可复用</b>：提供"摘要截断 + 高亮区间相对映射"能力，使列表页也能对命中位置高亮，
 *       而不只是编辑页。</li>
 * </ol>
 *
 * <p><b>设计约束</b>：本类<b>不依赖 android.* 包</b>，因此可以脱离模拟器以纯 JVM 单元测试
 * 覆盖（见 {@code test/net/micode/notes/tool/SearchUtilsTest.java}）。UI 层只负责把
 * {@link Range} 转换成 {@code BackgroundColorSpan}。
 *
 * @author zhaoliu
 */
public final class SearchUtils {

    /** 查询串最大长度：超过则截断，避免超长正则构造与无效扫描。 */
    public static final int MAX_QUERY_LENGTH = 64;

    /** 摘要截断时命中位置左右保留的字符数。 */
    public static final int DEFAULT_RADIUS = 10;

    /** 摘要截断省略号。使用单字符而非 "..."，可少占 2 个字符宽度。 */
    public static final char ELLIPSIS = '\u2026';

    private SearchUtils() {
        // 工具类，禁止实例化
    }

    /**
     * 把用户输入编译为"安全"的匹配模式。
     *
     * @param query 用户输入的搜索串
     * @return 编译后的 Pattern；查询串为 null、空白或仅含空白时返回 null
     */
    public static Pattern compileQuery(String query) {
        if (query == null) {
            return null;
        }
        String q = query.trim();
        if (q.length() == 0) {
            return null;
        }
        if (q.length() > MAX_QUERY_LENGTH) {
            q = q.substring(0, MAX_QUERY_LENGTH);
        }
        // 关键修复：Pattern.quote 把整串括为 \Q...\E，用户输入不再被解释为正则
        return Pattern.compile(Pattern.quote(q),
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    /**
     * 在文本中查找所有命中区间。
     *
     * @param text  被检索文本，可为 null（视为无命中）
     * @param query 查询串
     * @return 按起点升序排列的区间列表；无命中或查询串非法时返回空列表（不返回 null，
     *         便于调用方直接遍历）
     */
    public static List<Range> findAll(CharSequence text, String query) {
        List<Range> result = new ArrayList<Range>();
        Pattern pattern = compileQuery(query);
        if (text == null || pattern == null) {
            return result;
        }
        Matcher matcher = pattern.matcher(text);
        int from = 0;
        while (from <= text.length() && matcher.find(from)) {
            int start = matcher.start();
            int end = matcher.end();
            if (end <= start) {
                // 理论上 quote 后不会出现零宽匹配，此处防御性跳出，避免死循环
                from = start + 1;
                continue;
            }
            result.add(new Range(start, end));
            from = end;
        }
        return result;
    }

    /**
     * 生成"命中窗口"摘要：以第一处命中为中心，左右各取 {@code radius} 个字符，
     * 并把换行折叠为空格，使摘要可以放进单行 TextView。
     *
     * <p>返回的 {@link Snippet#ranges} 坐标是<b>相对于摘要文本</b>的，
     * 调用方可直接用于 {@code SpannableString#setSpan}。
     *
     * @param text   原始正文（可多行）
     * @param query  查询串
     * @param radius 命中位置左右保留字符数，小于 0 时按 0 处理
     * @return 摘要对象，永不为 null
     */
    public static Snippet extractSnippet(String text, String query, int radius) {
        if (text == null) {
            return new Snippet("", Collections.<Range>emptyList());
        }
        // 折叠换行：列表项单行显示，多行文本会把布局撑破
        String flat = text.replace('\n', ' ').replace('\r', ' ');
        List<Range> all = findAll(flat, query);
        if (all.isEmpty()) {
            int limit = radius <= 0 ? DEFAULT_RADIUS * 2 : radius * 2;
            if (flat.length() <= limit) {
                return new Snippet(flat, Collections.<Range>emptyList());
            }
            return new Snippet(flat.substring(0, limit) + ELLIPSIS,
                    Collections.<Range>emptyList());
        }

        int r = Math.max(0, radius);
        Range first = all.get(0);
        int windowStart = Math.max(0, first.start - r);
        int windowEnd = Math.min(flat.length(), first.end + r);

        StringBuilder sb = new StringBuilder();
        int offset = 0;
        if (windowStart > 0) {
            sb.append(ELLIPSIS);
            offset = 1;
        }
        sb.append(flat, windowStart, windowEnd);
        if (windowEnd < flat.length()) {
            sb.append(ELLIPSIS);
        }
        String snippetText = sb.toString();

        List<Range> relative = new ArrayList<Range>();
        for (Range range : all) {
            if (range.start >= windowStart && range.end <= windowEnd) {
                relative.add(new Range(range.start - windowStart + offset,
                        range.end - windowStart + offset));
            }
        }
        return new Snippet(snippetText, relative);
    }

    /**
     * 转义 SQL LIKE 模式中的通配符（配合 {@code ESCAPE '\\'} 使用）。
     *
     * <p>用户输入的 {@code %} 与 {@code _} 在 LIKE 中具有通配含义，
     * 若不转义，搜索 "100%" 会退化成"以 100 开头的全部便签"，结果与预期严重不符。
     * 反斜杠必须最先替换，否则会把后续插入的转义符再转义一遍。
     *
     * @param raw 原始关键字
     * @return 可直接拼进 LIKE 模式串的文本；raw 为 null 时返回空串
     */
    public static String escapeLikePattern(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /** 命中区间，半开区间 {@code [start, end)}。 */
    public static final class Range implements Comparable<Range> {
        public final int start;
        public final int end;

        public Range(int start, int end) {
            if (start < 0 || end < start) {
                throw new IllegalArgumentException("invalid range: " + start + "," + end);
            }
            this.start = start;
            this.end = end;
        }

        @Override
        public int compareTo(Range other) {
            return start - other.start;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Range)) {
                return false;
            }
            Range other = (Range) o;
            return start == other.start && end == other.end;
        }

        @Override
        public int hashCode() {
            return start * 31 + end;
        }

        @Override
        public String toString() {
            return "[" + start + "," + end + ")";
        }
    }

    /** 摘要结果：单行文本 + 相对高亮区间。 */
    public static final class Snippet {
        public final String text;
        public final List<Range> ranges;

        public Snippet(String text, List<Range> ranges) {
            this.text = text;
            this.ranges = ranges;
        }
    }
}
