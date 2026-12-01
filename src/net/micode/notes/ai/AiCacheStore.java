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

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import net.micode.notes.data.NotesDatabaseHelper;
import net.micode.notes.data.NotesDatabaseHelper.AiCacheColumns;
import net.micode.notes.data.NotesDatabaseHelper.TABLE;

import java.util.ArrayList;
import java.util.List;

/**
 * AI 摘要持久化缓存（维护项 M1）。
 *
 * <p>两级缓存中的第二级：{@link NoteAiService} 的内存缓存负责本次会话内的快速命中，
 * 本类负责跨会话持久化——用户今天生成的摘要，明天打开同一条便签仍然可见，
 * 不必重新付费调用模型。
 *
 * <p>失效策略：便签内容变更时由 {@code NoteEditActivity} 调用 {@link #remove(long)}，
 * 与内存缓存 {@link NoteAiService#invalidate(long)} 同步失效，避免"正文改了摘要没变"。
 *
 * @author lisi
 */
public class AiCacheStore {

    /** 标签序列化分隔符，用不可见控制符避免与用户输入的关键字冲突。 */
    private static final String TAG_SEPARATOR = "\u0001";

    private final NotesDatabaseHelper mHelper;

    public AiCacheStore(Context context) {
        mHelper = NotesDatabaseHelper.getInstance(context);
    }

    /**
     * 写入或覆盖一条摘要。
     *
     * @param noteId 便签 ID
     * @param result 摘要与标签
     * @param model  生成该结果所用的模型名，便于换模型后判断是否需要重算
     */
    public void save(long noteId, AiResult result, String model) {
        if (result == null || result.isEmpty()) {
            return;
        }
        ContentValues values = new ContentValues();
        values.put(AiCacheColumns.NOTE_ID, noteId);
        values.put(AiCacheColumns.SUMMARY, result.getSummary());
        values.put(AiCacheColumns.TAGS, join(result.getTags()));
        values.put(AiCacheColumns.MODEL, model == null ? "" : model);
        values.put(AiCacheColumns.UPDATED_DATE, System.currentTimeMillis());
        SQLiteDatabase db = mHelper.getWritableDatabase();
        db.insertWithOnConflict(TABLE.AI_CACHE, null, values,
                SQLiteDatabase.CONFLICT_REPLACE);
    }

    /**
     * 读取一条摘要。
     *
     * @return 无缓存时返回 null（而非空对象），便于调用方区分"没算过"与"算了但为空"
     */
    public AiResult load(long noteId) {
        SQLiteDatabase db = mHelper.getReadableDatabase();
        Cursor cursor = db.query(TABLE.AI_CACHE,
                new String[] {AiCacheColumns.SUMMARY, AiCacheColumns.TAGS},
                AiCacheColumns.NOTE_ID + "=?", new String[] {String.valueOf(noteId)},
                null, null, null);
        if (cursor == null) {
            return null;
        }
        try {
            if (!cursor.moveToFirst()) {
                return null;
            }
            String summary = cursor.getString(0);
            List<String> tags = split(cursor.getString(1));
            AiResult result = new AiResult(summary, tags);
            return result.isEmpty() ? null : result;
        } finally {
            cursor.close();
        }
    }

    /** 删除某条便签的缓存（正文变更或便签被删除时调用）。 */
    public void remove(long noteId) {
        mHelper.getWritableDatabase().delete(TABLE.AI_CACHE,
                AiCacheColumns.NOTE_ID + "=?", new String[] {String.valueOf(noteId)});
    }

    /** 清空全部缓存。 */
    public void clearAll() {
        mHelper.getWritableDatabase().delete(TABLE.AI_CACHE, null, null);
    }

    private static String join(List<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < tags.size(); i++) {
            if (i > 0) {
                sb.append(TAG_SEPARATOR);
            }
            sb.append(tags.get(i));
        }
        return sb.toString();
    }

    private static List<String> split(String raw) {
        List<String> tags = new ArrayList<String>();
        if (raw == null || raw.length() == 0) {
            return tags;
        }
        for (String part : raw.split(TAG_SEPARATOR)) {
            String tag = part.trim();
            if (tag.length() > 0) {
                tags.add(tag);
            }
        }
        return tags;
    }
}
