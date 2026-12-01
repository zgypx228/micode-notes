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

package net.micode.notes.ui;

import android.content.Context;
import android.database.Cursor;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CursorAdapter;

import net.micode.notes.data.Notes;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;


/**
 * 列表适配器：继承 CursorAdapter，把 note 表游标行包装为 {@link NoteItemData} 后交给
 * {@link NotesListItem} 渲染；同时维护多选状态（mSelectedIndex）与便签计数。
 * <p>已识别缺陷：多选状态以"位置下标"为键，列表因删除/刷新发生位置漂移后选中项会错位。
 *
 * @author MiNotes 维护小组
 */
public class NotesListAdapter extends CursorAdapter {
    private static final String TAG = "NotesListAdapter";
    private Context mContext;
    private HashMap<Integer, Boolean> mSelectedIndex;
    private int mNotesCount;
    private boolean mChoiceMode;
    /** 当前搜索串，非空时列表项摘要按命中位置截取并高亮（维护项 M4）。 */
    private String mHighlightQuery;

    public static class AppWidgetAttribute {
        public int widgetId;
        public int widgetType;
    };

    public NotesListAdapter(Context context) {
        super(context, null);
        mSelectedIndex = new HashMap<Integer, Boolean>();
        mContext = context;
        mNotesCount = 0;
    }

    @Override
    /**
     * 创建列表项视图。CursorAdapter 的复用机制要求 newView 只负责"造壳"，不绑定数据。
     */
    public View newView(Context context, Cursor cursor, ViewGroup parent) {
        return new NotesListItem(context);
    }

    @Override
    /**
     * 把游标当前行绑定到列表项视图。
     * <p>每次绑定都新建 NoteItemData，好处是视图不持有过期游标；
     * 代价是频繁 GC，后续可用 ViewHolder + 复用对象优化。
     */
    public void bindView(View view, Context context, Cursor cursor) {
        if (view instanceof NotesListItem) {
            NoteItemData itemData = new NoteItemData(context, cursor);
            ((NotesListItem) view).bind(context, itemData, mChoiceMode,
                    isSelectedItem(cursor.getPosition()), mHighlightQuery);
        }
    }

    /**
     * 设置某一项的选中状态。
     * <p>【缺陷定位】此处以 position 作为 mSelectedIndex 的键，而 position 是"当前列表位置"，
     * 删除、筛选、排序后同一 position 会指向不同便签，导致选中态串位甚至误删。
     * 修复方案见维护记录 M5：改用便签 ID（getItemId）作为键。
     */
    public void setCheckedItem(final int position, final boolean checked) {
        mSelectedIndex.put(position, checked);
        notifyDataSetChanged();
    }

    /**
     * 设置列表的搜索关键字。设置后会触发一次重绘，使已显示的列表项立即按新关键字高亮。
     *
     * @param query 搜索串，null 或空白表示取消高亮
     */
    public void setHighlightQuery(String query) {
        if (query == null ? mHighlightQuery == null : query.equals(mHighlightQuery)) {
            return;
        }
        mHighlightQuery = query;
        notifyDataSetChanged();
    }

    public String getHighlightQuery() {
        return mHighlightQuery;
    }

    public boolean isInChoiceMode() {
        return mChoiceMode;
    }

    public void setChoiceMode(boolean mode) {
        mSelectedIndex.clear();
        mChoiceMode = mode;
    }

    /**
     * 全选 / 全不选。
     * <p>遍历中反复调用 setCheckedItem，而后者每次都 notifyDataSetChanged，
     * 形成 O(n²) 的无效刷新；属于性能层面的质量问题，维护中一并优化为批量提交。
     */
    public void selectAll(boolean checked) {
        Cursor cursor = getCursor();
        for (int i = 0; i < getCount(); i++) {
            if (cursor.moveToPosition(i)) {
                if (NoteItemData.getNoteType(cursor) == Notes.TYPE_NOTE) {
                    setCheckedItem(i, checked);
                }
            }
        }
    }

    /**
     * 收集所有已勾选项对应的便签 ID。
     * <p>由于键是 position，这里必须再通过 getItemId(position) 换算成 ID，
     * 正是这层"位置→ID"的间接映射在列表变化后失效，构成缺陷根因。
     */
    public HashSet<Long> getSelectedItemIds() {
        HashSet<Long> itemSet = new HashSet<Long>();
        for (Integer position : mSelectedIndex.keySet()) {
            if (mSelectedIndex.get(position) == true) {
                Long id = getItemId(position);
                if (id == Notes.ID_ROOT_FOLDER) {
                    Log.d(TAG, "Wrong item id, should not happen");
                } else {
                    itemSet.add(id);
                }
            }
        }

        return itemSet;
    }

    public HashSet<AppWidgetAttribute> getSelectedWidget() {
        HashSet<AppWidgetAttribute> itemSet = new HashSet<AppWidgetAttribute>();
        for (Integer position : mSelectedIndex.keySet()) {
            if (mSelectedIndex.get(position) == true) {
                Cursor c = (Cursor) getItem(position);
                if (c != null) {
                    AppWidgetAttribute widget = new AppWidgetAttribute();
                    NoteItemData item = new NoteItemData(mContext, c);
                    widget.widgetId = item.getWidgetId();
                    widget.widgetType = item.getWidgetType();
                    itemSet.add(widget);
                    /**
                     * Don't close cursor here, only the adapter could close it
                     */
                } else {
                    Log.e(TAG, "Invalid cursor");
                    return null;
                }
            }
        }
        return itemSet;
    }

    public int getSelectedCount() {
        Collection<Boolean> values = mSelectedIndex.values();
        if (null == values) {
            return 0;
        }
        Iterator<Boolean> iter = values.iterator();
        int count = 0;
        while (iter.hasNext()) {
            if (true == iter.next()) {
                count++;
            }
        }
        return count;
    }

    /**
     * 判断是否已全选。注意 mNotesCount 只统计 TODO 类型为便签的项，
     * 文件夹不计入，否则"全选"判定会永远为假。
     */
    public boolean isAllSelected() {
        int checkedCount = getSelectedCount();
        return (checkedCount != 0 && checkedCount == mNotesCount);
    }

    public boolean isSelectedItem(final int position) {
        if (null == mSelectedIndex.get(position)) {
            return false;
        }
        return mSelectedIndex.get(position);
    }

    @Override
    protected void onContentChanged() {
        super.onContentChanged();
        calcNotesCount();
    }

    @Override
    public void changeCursor(Cursor cursor) {
        super.changeCursor(cursor);
        calcNotesCount();
    }

    /**
     * 重新统计列表中的便签数量（不含文件夹）。onContentChanged 与 changeCursor 时都会调用，
     * 保证全选状态判定使用的是最新计数。
     */
    private void calcNotesCount() {
        mNotesCount = 0;
        for (int i = 0; i < getCount(); i++) {
            Cursor c = (Cursor) getItem(i);
            if (c != null) {
                if (NoteItemData.getNoteType(c) == Notes.TYPE_NOTE) {
                    mNotesCount++;
                }
            } else {
                Log.e(TAG, "Invalid cursor");
                return;
            }
        }
    }
}
