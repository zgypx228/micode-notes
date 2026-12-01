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
import android.os.AsyncTask;

/**
 * AI 摘要的异步任务（维护项 M1 的界面适配层）。
 *
 * <p>把"读本地缓存 → 调模型 → 回写缓存"整条链路放到后台线程，
 * 回调在主线程触发，界面无需关心线程问题。
 *
 * <p>与 {@link NoteAiService#summarize} 的分工：Service 只管"算"，
 * 本类管"在哪算、算完怎么通知、结果存哪"。这样 Service 保持纯逻辑可测，
 * 而 Android 相关的线程与生命周期问题被隔离在这一个类里。
 *
 * @author lisi
 */
public class NoteAiTask extends AsyncTask<Void, Void, AiResult> {

    /** 结果回调，均在主线程执行。 */
    public interface Callback {
        /** 成功，返回摘要与标签。 */
        void onSuccess(AiResult result);

        /** 失败，{@link LlmException#getKind()} 可用于区分提示文案。 */
        void onFailure(LlmException error);
    }

    private final NoteAiService mService;
    private final AiCacheStore mStore;
    private final LlmConfig mConfig;
    private final long mNoteId;
    private final String mContent;
    private final Callback mCallback;

    private LlmException mError;

    public NoteAiTask(Context context, LlmConfig config, long noteId, String content,
            Callback callback) {
        mConfig = config;
        mService = new NoteAiService(config);
        mStore = new AiCacheStore(context);
        mNoteId = noteId;
        mContent = content;
        mCallback = callback;
    }

    @Override
    protected AiResult doInBackground(Void... params) {
        // 一级：持久化缓存（跨会话）
        AiResult cached = mStore.load(mNoteId);
        if (cached != null) {
            return cached;
        }
        try {
            AiResult result = mService.summarize(mNoteId, mContent);
            mStore.save(mNoteId, result, mConfig.getModel());
            return result;
        } catch (LlmException e) {
            mError = e;
            return null;
        }
    }

    @Override
    protected void onPostExecute(AiResult result) {
        if (result != null) {
            mCallback.onSuccess(result);
        } else if (mError != null) {
            mCallback.onFailure(mError);
        } else {
            mCallback.onFailure(new LlmException(LlmException.Kind.PARSE, "未知错误"));
        }
    }
}
