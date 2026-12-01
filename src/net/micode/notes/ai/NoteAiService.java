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

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AI 摘要与标签服务（维护项 M1 的编排层）。
 *
 * <p>职责：串起"提示词构造 → 传输 → 解析"，并做一层结果缓存。
 * 不直接持有任何 Android 组件，因此可完整单测（见 {@code NoteAiServiceTest}）。
 *
 * <h3>为什么需要缓存</h3>
 * 用户往往反复打开同一条便签。若每次都调模型，既慢（2~5 秒）又费钱。
 * 这里用 32 条容量的 LRU（{@link LinkedHashMap} 的 accessOrder 模式），
 * 命中时零延迟返回；便签被再次编辑时由调用方 {@link #invalidate(long)} 主动失效。
 *
 * <h3>线程模型</h3>
 * 方法内部对缓存加锁，但<b>网络请求在锁外执行</b>——否则一次慢请求会阻塞
 * 所有对其它便签的并发请求，这是常见的锁使用错误。
 *
 * @author lisi
 */
public class NoteAiService {

    /** 缓存容量。一条摘要约 100 字节，32 条可忽略不计。 */
    private static final int CACHE_CAPACITY = 32;

    private final LlmConfig config;
    private final LlmTransport transport;

    /** LRU 缓存：容量超限时淘汰最久未访问的条目。 */
    private final Map<Long, AiResult> cache = new LinkedHashMap<Long, AiResult>(
            CACHE_CAPACITY, 0.75f, true) {
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, AiResult> eldest) {
            return size() > CACHE_CAPACITY;
        }
    };

    public NoteAiService(LlmConfig config) {
        this(config, new HttpLlmTransport());
    }

    /** 允许注入传输实现，供单元测试替换为假实现。 */
    public NoteAiService(LlmConfig config, LlmTransport transport) {
        if (config == null || transport == null) {
            throw new IllegalArgumentException("config and transport must not be null");
        }
        this.config = config;
        this.transport = transport;
    }

    /**
     * 为一条便签生成摘要与标签。
     *
     * @param noteId  便签 ID，用作缓存键
     * @param content 便签正文
     * @return 解析后的结果
     * @throws LlmException 配置缺失、网络失败、响应非法
     */
    public AiResult summarize(long noteId, String content) throws LlmException {
        AiResult cached = getFromCache(noteId);
        if (cached != null) {
            return cached;
        }
        if (!config.isValid()) {
            throw new LlmException(LlmException.Kind.CONFIG,
                    "未配置大模型 API Key，请先在设置中填写");
        }

        NotePromptFactory.Prompt prompt = NotePromptFactory.build(content);
        String body = LlmRequestBuilder.buildChatRequest(config.getModel(), prompt.getSystem(),
                prompt.getUser(), config.getMaxTokens());

        // 注意：网络耗时操作不持有 cache 锁
        String response = transport.post(config.getEndpoint(), body, config.getApiKey(),
                config.getTimeoutMs());
        String modelOutput = LlmResponseParser.extractContent(response);
        AiResult result = AiTagParser.parse(modelOutput);

        if (result.isEmpty()) {
            throw new LlmException(LlmException.Kind.PARSE, "模型输出无法解析");
        }
        putIntoCache(noteId, result);
        return result;
    }

    /** 使某条便签的缓存失效（便签内容变更后调用）。 */
    public void invalidate(long noteId) {
        synchronized (cache) {
            cache.remove(noteId);
        }
    }

    /** 清空全部缓存（切换账号或修改模型配置后调用）。 */
    public void clearCache() {
        synchronized (cache) {
            cache.clear();
        }
    }

    /** 当前缓存条数，供测试断言。 */
    int cachedCount() {
        synchronized (cache) {
            return cache.size();
        }
    }

    private AiResult getFromCache(long noteId) {
        synchronized (cache) {
            return cache.get(noteId);
        }
    }

    private void putIntoCache(long noteId, AiResult result) {
        synchronized (cache) {
            cache.put(noteId, result);
        }
    }
}
