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
 * 请求体构造器（维护项 M1）。
 *
 * <p>手写 JSON 而不用反射式序列化，原因有二：其一，Android 侧只有
 * {@code org.json} 可用，它没有"对象转 JSON"能力；其二，请求体结构固定且极简，
 * 手写更可控、无额外依赖。
 *
 * <p><b>安全要点</b>：必须对字符串做完整转义。便签正文是用户自由输入，
 * 出现引号、反斜杠、换行、制表符乃至 {@code U+0000} 都是常态；
 * 少转义一个引号，服务端就会收到残破的 JSON 并返回 400，
 * 这类 bug 在真机上极难复现（取决于用户恰好输入了什么），因此在此集中处理。
 *
 * <p>转义规则遵循 RFC 8259：{@code " \ } 与所有 {@code < 0x20} 的控制字符必须转义，
 * 控制字符统一用 {@code \\uXXXX} 形式。
 *
 * @author lisi
 */
public final class LlmRequestBuilder {

    private LlmRequestBuilder() {
    }

    /**
     * 构造 OpenAI 兼容的 chat/completions 请求体。
     *
     * @param model     模型名
     * @param system    系统指令
     * @param user      用户内容
     * @param maxTokens 最大输出 token
     * @return 可直接作为 HTTP body 的 JSON 字符串
     */
    public static String buildChatRequest(String model, String system, String user, int maxTokens) {
        StringBuilder sb = new StringBuilder(256);
        sb.append('{');
        sb.append("\"model\":").append(quote(model)).append(',');
        sb.append("\"messages\":[");
        sb.append("{\"role\":\"system\",\"content\":").append(quote(system)).append("},");
        sb.append("{\"role\":\"user\",\"content\":").append(quote(user)).append('}');
        sb.append("],");
        // 低温度：摘要与打标需要稳定、可复现的结果，不需要发散
        sb.append("\"temperature\":0.3,");
        sb.append("\"max_tokens\":").append(maxTokens);
        sb.append('}');
        return sb.toString();
    }

    /**
     * 把任意文本转义为合法的 JSON 字符串字面量（含首尾双引号）。
     *
     * @param raw 原始文本，null 视为空串
     * @return 带引号的 JSON 字符串
     */
    public static String quote(String raw) {
        String s = raw == null ? "" : raw;
        StringBuilder sb = new StringBuilder(s.length() + 16);
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                case '\b':
                    sb.append("\\b");
                    break;
                case '\f':
                    sb.append("\\f");
                    break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                    break;
            }
        }
        sb.append('"');
        return sb.toString();
    }
}
