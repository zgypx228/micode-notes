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

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * 响应解析器（维护项 M1）。
 *
 * <p>只负责"从 OpenAI 兼容响应体中取出文本"，不解释业务语义
 * （业务语义交给 {@link AiTagParser}）。这种拆分让"换协议"与"换输出格式"
 * 两件事互不干扰。
 *
 * <p>健壮性处理：
 * <ul>
 *   <li>服务端可能返回 {@code {"error":{...}}} 而非 choices，优先识别并转为
 *       {@link LlmException.Kind#HTTP}，把原始错误信息透出；</li>
 *   <li>choices 可能为空数组（被内容过滤拦截），抛出 PARSE 而非返回空串；</li>
 *   <li>message.content 可能为 null（调用工具时），同样按 PARSE 处理。</li>
 * </ul>
 *
 * @author lisi
 */
public final class LlmResponseParser {

    private LlmResponseParser() {
    }

    /**
     * 提取首个候选的文本内容。
     *
     * @param responseBody HTTP 响应体
     * @return 模型输出文本，非 null
     * @throws LlmException 响应非法、被过滤或缺少内容时
     */
    public static String extractContent(String responseBody) throws LlmException {
        if (responseBody == null || responseBody.trim().length() == 0) {
            throw new LlmException(LlmException.Kind.PARSE, "响应体为空");
        }
        try {
            JSONObject root = new JSONObject(responseBody);

            if (root.has("error")) {
                JSONObject err = root.optJSONObject("error");
                String msg = err == null ? root.optString("error") : err.optString("message");
                throw new LlmException(LlmException.Kind.HTTP, "服务端错误: " + msg);
            }

            JSONArray choices = root.optJSONArray("choices");
            if (choices == null || choices.length() == 0) {
                throw new LlmException(LlmException.Kind.PARSE, "响应缺少 choices");
            }
            JSONObject first = choices.optJSONObject(0);
            if (first == null) {
                throw new LlmException(LlmException.Kind.PARSE, "choices[0] 非法");
            }
            JSONObject message = first.optJSONObject("message");
            if (message == null) {
                throw new LlmException(LlmException.Kind.PARSE, "响应缺少 message");
            }
            String content = message.optString("content", null);
            if (content == null || content.trim().length() == 0) {
                throw new LlmException(LlmException.Kind.PARSE, "模型未返回内容");
            }
            return content;
        } catch (JSONException e) {
            throw new LlmException(LlmException.Kind.PARSE, "响应不是合法 JSON: " + e.getMessage(), e);
        }
    }
}
