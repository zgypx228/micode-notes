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
 * 大模型接入配置（维护项 M1）。
 *
 * <p>只做数据承载与合法性校验，不含任何 IO，因此可被单元测试直接覆盖。
 * 采用 OpenAI 兼容的 /chat/completions 协议，便于在自建服务、代理网关与
 * 各家兼容接口之间切换，避免绑定单一厂商。
 *
 * @author lisi
 */
public class LlmConfig {

    /** 默认端点：OpenAI 兼容协议的对话补全接口。 */
    public static final String DEFAULT_ENDPOINT = "https://api.openai.com/v1/chat/completions";

    /** 默认模型。选小参数模型即可，本场景只做摘要与打标，无需强推理。 */
    public static final String DEFAULT_MODEL = "gpt-4o-mini";

    /** 默认超时（毫秒）。移动网络抖动频繁，给足 20 秒。 */
    public static final int DEFAULT_TIMEOUT_MS = 20000;

    /** 默认最大输出 token。摘要 + 标签用不到 512。 */
    public static final int DEFAULT_MAX_TOKENS = 512;

    /** 输入正文最大字符数，超出即截断，控制 token 成本。 */
    public static final int MAX_CONTENT_CHARS = 1500;

    private String endpoint = DEFAULT_ENDPOINT;
    private String apiKey = "";
    private String model = DEFAULT_MODEL;
    private int timeoutMs = DEFAULT_TIMEOUT_MS;
    private int maxTokens = DEFAULT_MAX_TOKENS;

    public String getEndpoint() {
        return endpoint;
    }

    /**
     * 设置服务端点。
     *
     * @param endpoint 必须是 http(s) 绝对地址，否则忽略本次设置并保留原值
     */
    public void setEndpoint(String endpoint) {
        if (endpoint != null && (endpoint.startsWith("https://") || endpoint.startsWith("http://"))) {
            this.endpoint = endpoint;
        }
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        if (model != null && model.trim().length() > 0) {
            this.model = model.trim();
        }
    }

    public int getTimeoutMs() {
        return timeoutMs;
    }

    /** 设置超时；小于 1 秒按 1 秒处理，避免误设导致请求立即失败。 */
    public void setTimeoutMs(int timeoutMs) {
        this.timeoutMs = Math.max(1000, timeoutMs);
    }

    public int getMaxTokens() {
        return maxTokens;
    }

    /** 设置最大输出 token；限定在 [64, 4096]，防止误配导致费用失控。 */
    public void setMaxTokens(int maxTokens) {
        this.maxTokens = Math.min(4096, Math.max(64, maxTokens));
    }

    /** 配置是否可用于发起请求（必须有 key 与端点）。 */
    public boolean isValid() {
        return apiKey != null && apiKey.length() > 0 && endpoint != null && endpoint.length() > 0;
    }
}
