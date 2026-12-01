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

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

/**
 * 大模型配置的读写（维护项 M1）。
 *
 * <p>API Key 属于敏感凭据，这里不做硬编码也不写入代码仓库，
 * 而是由用户在设置页填写后存进 {@link SharedPreferences}。
 *
 * <p><b>安全说明</b>：{@code SharedPreferences} 在已 root 设备上可被读取，
 * 生产环境应改用 Android Keystore 加密或服务端代理转发（客户端不持有 key）。
 * 本课程实践选择"客户端直连 + 用户自填 key"，是为演示 LLM 集成路径，
 * 该局限已在维护报告"遗留问题"一节记录。
 *
 * @author lisi
 */
public final class AiSettings {

    /** 偏好键：API Key。 */
    private static final String KEY_API_KEY = "pref_ai_api_key";

    /** 偏好键：服务端点。 */
    private static final String KEY_ENDPOINT = "pref_ai_endpoint";

    /** 偏好键：模型名。 */
    private static final String KEY_MODEL = "pref_ai_model";

    private AiSettings() {
    }

    /** 从偏好中装配配置对象。 */
    public static LlmConfig load(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        LlmConfig config = new LlmConfig();
        config.setApiKey(prefs.getString(KEY_API_KEY, ""));
        config.setEndpoint(prefs.getString(KEY_ENDPOINT, LlmConfig.DEFAULT_ENDPOINT));
        config.setModel(prefs.getString(KEY_MODEL, LlmConfig.DEFAULT_MODEL));
        return config;
    }

    /** 保存配置。 */
    public static void save(Context context, LlmConfig config) {
        SharedPreferences.Editor editor =
                PreferenceManager.getDefaultSharedPreferences(context).edit();
        editor.putString(KEY_API_KEY, config.getApiKey());
        editor.putString(KEY_ENDPOINT, config.getEndpoint());
        editor.putString(KEY_MODEL, config.getModel());
        editor.apply();
    }
}
