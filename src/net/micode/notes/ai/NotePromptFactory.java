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

/**
 * 提示词工厂（维护项 M1）。
 *
 * <p>把"便签正文"翻译成"模型可执行的指令"。集中在此有三点好处：
 * <ol>
 *   <li>提示词版本可独立演进，改提示不必动任何业务流程代码；</li>
 *   <li>输入截断策略只有一处，避免某条调用路径漏截断导致超长请求；</li>
 *   <li>输出格式契约与 {@link AiTagParser} 成对维护，改格式时两边一起改。</li>
 * </ol>
 *
 * <p><b>输出契约</b>（供 {@link AiTagParser} 解析）：
 * <pre>
 * 摘要：不超过 60 字的一句话
 * 标签：标签1；标签2；标签3
 * </pre>
 *
 * <p>本类不依赖 {@code android.*}，由 {@code NotePromptFactoryTest} 覆盖。
 *
 * @author lisi
 */
public final class NotePromptFactory {

    /** 输出摘要的长度上限（字），用于提示词与后置校验。 */
    public static final int SUMMARY_MAX_CHARS = 60;

    /** 期望返回的标签数量上限。 */
    public static final int TAG_MAX_COUNT = 5;

    private static final String SYSTEM_PROMPT =
            "你是便签整理助手。请阅读用户给出的一段便签正文，完成两件事：\n"
            + "1) 用中文写一句话摘要，不超过 " + SUMMARY_MAX_CHARS + " 字，只抓核心信息，不要复述原文；\n"
            + "2) 提炼 " + TAG_MAX_COUNT + " 个以内的主题标签，每个标签 2 到 6 个字，不要带井号。\n"
            + "严格按以下格式输出，不要输出任何多余内容、解释或代码块标记：\n"
            + "摘要：<摘要内容>\n"
            + "标签：<标签1>；<标签2>；<标签3>\n"
            + "若正文过短或无实际内容，摘要写\"内容过短\"，标签留空。";

    private NotePromptFactory() {
    }

    /** 提示词载体：系统指令 + 用户内容。 */
    public static final class Prompt {
        private final String system;
        private final String user;
        private final boolean truncated;

        Prompt(String system, String user, boolean truncated) {
            this.system = system;
            this.user = user;
            this.truncated = truncated;
        }

        public String getSystem() {
            return system;
        }

        public String getUser() {
            return user;
        }

        /** 输入是否被截断，界面可据此提示"仅基于前 N 字生成"。 */
        public boolean isTruncated() {
            return truncated;
        }
    }

    /**
     * 构造摘要提示词。
     *
     * @param noteContent 便签正文，可为 null
     * @return 提示词；正文为空时返回的 user 内容为固定提示语，避免空请求浪费额度
     */
    public static Prompt build(String noteContent) {
        if (noteContent == null) {
            noteContent = "";
        }
        // 统一换行、压缩连续空白，减少无效 token
        String normalized = noteContent.replace("\r\n", "\n").replace('\r', '\n').trim();
        boolean truncated = false;
        if (normalized.length() > LlmConfig.MAX_CONTENT_CHARS) {
            normalized = normalized.substring(0, LlmConfig.MAX_CONTENT_CHARS);
            truncated = true;
        }
        if (normalized.length() == 0) {
            return new Prompt(SYSTEM_PROMPT, "（正文为空）", false);
        }
        return new Prompt(SYSTEM_PROMPT, normalized, truncated);
    }

    /** 供测试与日志使用：读取系统提示词原文。 */
    public static String getSystemPrompt() {
        return SYSTEM_PROMPT;
    }
}
