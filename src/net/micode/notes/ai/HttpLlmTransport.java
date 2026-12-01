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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 基于 {@link HttpURLConnection} 的传输实现（维护项 M1）。
 *
 * <p>刻意不引入 OkHttp 等第三方库：本功能只有一个 POST 请求，
 * 为它引入 800KB 的依赖不划算，也让 APK 体积与依赖面失控。
 * 用 JDK 自带实现即可，且该类不依赖 {@code android.*}，可在 JVM 上直接跑。
 *
 * <p>实现细节：
 * <ul>
 *   <li>显式设置 connectTimeout 与 readTimeout，避免弱网下线程被无限挂起；</li>
 *   <li>非 2xx 时读取 errorStream 作为错误详情，便于定位 401/429 等问题；</li>
 *   <li>finally 中 disconnect，释放底层 socket；</li>
 *   <li>响应体按 UTF-8 解码——中文摘要若按平台默认编码解码会乱码。</li>
 * </ul>
 *
 * @author lisi
 */
public class HttpLlmTransport implements LlmTransport {

    /** 单次读取缓冲区大小。 */
    private static final int BUFFER_SIZE = 4096;

    @Override
    public String post(String url, String jsonBody, String apiKey, int timeoutMs)
            throws LlmException {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("Authorization", "Bearer " + apiKey);
            conn.setRequestProperty("Accept", "application/json");

            byte[] payload = jsonBody.getBytes("UTF-8");
            conn.setFixedLengthStreamingMode(payload.length);
            OutputStream os = conn.getOutputStream();
            try {
                os.write(payload);
                os.flush();
            } finally {
                closeQuietly(os);
            }

            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                String detail = readAll(conn.getErrorStream());
                throw new LlmException(LlmException.Kind.HTTP,
                        "HTTP " + code + (detail.length() > 0 ? ": " + detail : ""));
            }
            return readAll(conn.getInputStream());
        } catch (LlmException e) {
            throw e;
        } catch (IOException e) {
            throw new LlmException(LlmException.Kind.NETWORK,
                    "网络请求失败: " + e.getMessage(), e);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String readAll(InputStream in) throws IOException {
        if (in == null) {
            return "";
        }
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[BUFFER_SIZE];
        int read;
        try {
            while ((read = in.read(chunk)) != -1) {
                buffer.write(chunk, 0, read);
            }
        } finally {
            closeQuietly(in);
        }
        return new String(buffer.toByteArray(), "UTF-8");
    }

    private static void closeQuietly(java.io.Closeable c) {
        if (c == null) {
            return;
        }
        try {
            c.close();
        } catch (IOException ignored) {
            // 关闭失败不影响主流程
        }
    }
}
