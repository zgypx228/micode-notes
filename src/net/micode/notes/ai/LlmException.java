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
 * 大模型调用异常（维护项 M1）。
 *
 * <p>受检异常，强制调用方处理。用 {@link Kind} 区分失败原因，
 * 便于 UI 给出差异化提示（"请检查网络" vs "请检查 API Key"），
 * 而不是笼统地弹一句"出错了"。
 *
 * @author lisi
 */
public class LlmException extends Exception {

    private static final long serialVersionUID = 1L;

    /** 失败类型。 */
    public enum Kind {
        /** 配置缺失（无 API Key / 端点非法）。 */
        CONFIG,
        /** 网络层失败（连接超时、DNS、无网络）。 */
        NETWORK,
        /** 服务端返回非 2xx。 */
        HTTP,
        /** 返回体无法解析或缺少必要字段。 */
        PARSE,
        /** 请求被取消（用户离开界面）。 */
        CANCELLED
    }

    private final Kind kind;

    public LlmException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public LlmException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
    }

    public Kind getKind() {
        return kind;
    }
}
