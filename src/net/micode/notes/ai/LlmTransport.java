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
 * 传输层抽象（维护项 M1）。
 *
 * <p>把"发一个 HTTP 请求"抽成接口，是本次维护在可测试性上最重要的一步：
 * {@link NoteAiService} 依赖本接口而非具体实现，因此单元测试可以用一个
 * 假实现（返回固定 JSON / 抛指定异常）覆盖全部正常与异常分支，
 * 无需联网、无需 Mock 框架。
 *
 * <p>实现方法即"依赖倒置原则（DIP）"的落地：高层策略不依赖低层细节。
 *
 * @author lisi
 */
public interface LlmTransport {

    /**
     * 发送 POST 请求。
     *
     * @param url       目标地址
     * @param jsonBody  请求体（JSON 字符串）
     * @param apiKey    鉴权 key
     * @param timeoutMs 超时（毫秒）
     * @return 响应体文本，非 null
     * @throws LlmException 网络错误或非 2xx 响应
     */
    String post(String url, String jsonBody, String apiKey, int timeoutMs) throws LlmException;
}
