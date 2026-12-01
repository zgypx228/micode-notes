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

package net.micode.notes.voice;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;

import java.util.ArrayList;
import java.util.Locale;

/**
 * 语音输入控制器（维护项 M3 的 Android 适配层）。
 *
 * <h3>职责</h3>
 * 封装 {@link SpeechRecognizer} 的生命周期与回调，把"识别到的一段话"交给
 * {@link TranscriptMerger} 整理，再以回调形式把实时文本交给界面。
 *
 * <h3>两个必须处理好的生命周期问题</h3>
 * <ol>
 *   <li><b>销毁时机</b>：{@code SpeechRecognizer} 必须由主线程创建，
 *       且不使用时必须 {@code destroy()}，否则会持有 Activity 引用造成内存泄漏——
 *       本类提供 {@link #release()} 并在界面 {@code onDestroy} 中调用；</li>
 *   <li><b>空闲超时</b>：连续静音会触发 {@code onError(ERROR_NO_MATCH)}，
 *       若直接提示"识别失败"体验很差。这里区分"没有识别到内容"（安静结束）
 *       与"真正的错误"，前者静默结束。</li>
 * </ol>
 *
 * @author wangwu
 */
public class VoiceNoteController implements RecognitionListener {

    private static final String TAG = "VoiceNote";

    /** 识别结果回调，均在主线程执行。 */
    public interface Listener {
        /** 文本更新（partial 与 final 都会触发），参数为可直接展示的完整文本。 */
        void onTextChanged(String text);

        /** 结束：{@code committedText} 为最终确定的文本，可能为空。 */
        void onFinished(String committedText);

        /** 出错，{@code message} 为面向用户的提示。 */
        void onError(String message);
    }

    private final Activity mActivity;
    private final Listener mListener;
    private final TranscriptMerger mMerger = new TranscriptMerger();

    private SpeechRecognizer mRecognizer;
    private boolean mReleased;

    public VoiceNoteController(Activity activity, Listener listener) {
        mActivity = activity;
        mListener = listener;
    }

    /** 系统是否具备语音识别能力。部分定制 ROM 会移除该服务。 */
    public static boolean isAvailable(Context context) {
        return SpeechRecognizer.isRecognitionAvailable(context);
    }

    /** 开始一次识别。重复调用会先取消上一次。 */
    public void start() {
        if (mReleased || mActivity == null) {
            return;
        }
        mMerger.reset();
        stopRecognizer();

        mRecognizer = SpeechRecognizer.createSpeechRecognizer(mActivity);
        mRecognizer.setRecognitionListener(this);

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.CHINA.toString());
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        // 收紧静音判定，避免说完一句话后要等很久才 final
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L);
        mRecognizer.startListening(intent);
    }

    /** 结束当前识别并返回已确定文本。 */
    public String stop() {
        stopRecognizer();
        return mMerger.getCommittedText();
    }

    /** 释放资源，必须在界面 onDestroy 中调用。 */
    public void release() {
        mReleased = true;
        stopRecognizer();
    }

    private void stopRecognizer() {
        if (mRecognizer == null) {
            return;
        }
        try {
            mRecognizer.cancel();
            mRecognizer.destroy();
        } catch (IllegalStateException e) {
            Log.w(TAG, "destroy recognizer failed", e);
        } finally {
            mRecognizer = null;
        }
    }

    // ---------- RecognitionListener ----------

    @Override
    public void onReadyForSpeech(Bundle params) {
        // 无需处理
    }

    @Override
    public void onBeginningOfSpeech() {
        // 无需处理
    }

    @Override
    public void onRmsChanged(float rmsdB) {
        // 可用于绘制音量波形，本期不做
    }

    @Override
    public void onBufferReceived(byte[] buffer) {
        // 无需处理
    }

    @Override
    public void onEndOfSpeech() {
        // 无需处理，等待 onResults
    }

    @Override
    public void onError(int error) {
        String message;
        switch (error) {
            case SpeechRecognizer.ERROR_NO_MATCH:
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                // 安静结束：不算错误，直接把已有文本交回
                notifyFinished();
                return;
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                message = "网络异常，语音识别需要联网";
                break;
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                message = "缺少录音权限，请在系统设置中授权";
                break;
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                message = "识别服务忙，请稍后再试";
                break;
            default:
                message = "语音识别失败（错误码 " + error + "）";
                break;
        }
        if (mListener != null) {
            mListener.onError(message);
        }
    }

    @Override
    public void onPartialResults(Bundle partialResults) {
        String text = firstResult(partialResults);
        if (text == null) {
            return;
        }
        mMerger.onPartial(text);
        notifyText();
    }

    @Override
    public void onResults(Bundle results) {
        String text = firstResult(results);
        if (text != null) {
            mMerger.onFinal(text);
        }
        notifyFinished();
    }

    @Override
    public void onEvent(int eventType, Bundle params) {
        // 无需处理
    }

    private void notifyText() {
        if (mListener != null) {
            mListener.onTextChanged(mMerger.getText());
        }
    }

    private void notifyFinished() {
        if (mListener != null) {
            mListener.onTextChanged(mMerger.getText());
            mListener.onFinished(mMerger.getCommittedText());
        }
    }

    private static String firstResult(Bundle bundle) {
        if (bundle == null) {
            return null;
        }
        ArrayList<String> list =
                bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (list == null || list.isEmpty()) {
            return null;
        }
        String text = list.get(0);
        return text == null || text.trim().length() == 0 ? null : text;
    }
}
