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

/**
 * Markdown 块（维护项 M2）。
 *
 * <p>只保留便签场景真正需要的语法子集：标题、无序列表、有序列表、清单项、
 * 引用、代码块、分隔线、段落。刻意<b>不</b>实现表格、脚注、嵌入 HTML 等重量级语法——
 * 便签是速记工具，语法越全，用户越记不住，解析器也越容易出边界 bug。
 *
 * <p>不可变值对象：构造后字段不再变化，可安全在多线程间传递（渲染在后台线程，
 * 结果交给 {@code WebView} 在主线程消费）。
 *
 * @author wangwu
 */
public final class MarkdownBlock {

    /** 块类型。 */
    public enum Type {
        /** 一级标题，level 表示 1~6 级。 */
        HEADING,
        /** 普通段落。 */
        PARAGRAPH,
        /** 无序列表项。 */
        UNORDERED_ITEM,
        /** 有序列表项，orderedIndex 记录序号。 */
        ORDERED_ITEM,
        /** 清单项（- [ ] / - [x]），checked 表示是否勾选。 */
        CHECK_ITEM,
        /** 引用块。 */
        QUOTE,
        /** 代码块。 */
        CODE,
        /** 分隔线。 */
        HORIZONTAL_RULE
    }

    private final Type type;
    private final String text;
    private final int level;
    private final int orderedIndex;
    private final boolean checked;

    private MarkdownBlock(Type type, String text, int level, int orderedIndex, boolean checked) {
        this.type = type;
        this.text = text == null ? "" : text;
        this.level = level;
        this.orderedIndex = orderedIndex;
        this.checked = checked;
    }

    public static MarkdownBlock heading(int level, String text) {
        return new MarkdownBlock(Type.HEADING, text, Math.min(6, Math.max(1, level)), 0, false);
    }

    public static MarkdownBlock paragraph(String text) {
        return new MarkdownBlock(Type.PARAGRAPH, text, 0, 0, false);
    }

    public static MarkdownBlock unorderedItem(String text) {
        return new MarkdownBlock(Type.UNORDERED_ITEM, text, 0, 0, false);
    }

    public static MarkdownBlock orderedItem(int index, String text) {
        return new MarkdownBlock(Type.ORDERED_ITEM, text, 0, index, false);
    }

    public static MarkdownBlock checkItem(boolean checked, String text) {
        return new MarkdownBlock(Type.CHECK_ITEM, text, 0, 0, checked);
    }

    public static MarkdownBlock quote(String text) {
        return new MarkdownBlock(Type.QUOTE, text, 0, 0, false);
    }

    public static MarkdownBlock code(String text) {
        return new MarkdownBlock(Type.CODE, text, 0, 0, false);
    }

    public static MarkdownBlock horizontalRule() {
        return new MarkdownBlock(Type.HORIZONTAL_RULE, "", 0, 0, false);
    }

    public Type getType() {
        return type;
    }

    public String getText() {
        return text;
    }

    public int getLevel() {
        return level;
    }

    public int getOrderedIndex() {
        return orderedIndex;
    }

    public boolean isChecked() {
        return checked;
    }

    @Override
    public String toString() {
        return type + "(" + text + ")";
    }
}
