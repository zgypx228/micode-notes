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
import net.micode.notes.ui.selection.SelectionState;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;


/**
 * 列表适配器：继承 CursorAdapter，把 note 表游标行包装为 {@link NoteItemData} 后交给
 * {@link NotesListItem} 渲染；同时维护多选状态与便签计数。
 * <p><b>维护项 M5</b>：多选状态已由"位置下标"改为"便签 ID"键控（见 {@link SelectionState}），
 * 修复原实现中删除 / 排序 / 过滤后选中项错位、进而误删其它便签的缺陷。
 *
 * @author MiNotes 维护小组
 */
public class NotesListAdapter extends CursorAdapter {
    private static final String TAG = "NotesListAdapter";
    private Context mContext;
    /** 以便签 ID 为键的多选状态（M5）。 */
    private final SelectionState mSelection = new SelectionState();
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
        mContext = context;
        mNotesCount = 0;
    }
    /**
     * 创建列表项视图。CursorAdapter 的复用机制要求 newView 只负责"造壳"，不绑定数据。
     */
    @Override
    public View newView(Context context, Cursor cursor, ViewGroup parent) {
        return new NotesListItem(context);
    }
    /**
     * 把游标当前行绑定到列表项视图。
     * <p>每次绑定都新建 NoteItemData，好处是视图不持有过期游标；
     * 代价是频繁 GC，后续可用 ViewHolder + 复用对象优化。
     */
    @Override
    public void bindView(View view, Context context, Cursor cursor) {
        if (view instanceof NotesListItem) {
            NoteItemData itemData = new NoteItemData(context, cursor);
            ((NotesListItem) view).bind(context, itemData, mChoiceMode,
                    isSelectedItem(cursor.getPosition()), mHighlightQuery);
        }
    }

    /**
     * 设置某一项的选中状态。
     *
     * <p><b>M5 修复点</b>：这里先把 position 换算成稳定的便签 ID，再交给 {@link SelectionState}。
     * 换算只发生在"用户点击的那一刻"，此后无论列表如何变化，状态都绑定在 ID 上。
     */
    public void setCheckedItem(final int position, final boolean checked) {
        long id = getItemId(position);
        if (id == Notes.ID_ROOT_FOLDER) {
            Log.d(TAG, "Wrong item id, should not happen");
            return;
        }
        mSelection.setSelected(id, checked);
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
        mSelection.clear();
        mChoiceMode = mode;
    }

    /**
     * 全选 / 全不选。
     *
     * <p><b>M5 顺带优化</b>：原实现循环调用 setCheckedItem，而后者每次
     * notifyDataSetChanged，N 条记录触发 N 次完整重绘（O(n²)）；
     * 现改为先收集 ID 批量提交，最后只刷新一次。
     */
    public void selectAll(boolean checked) {
        Cursor cursor = getCursor();
        if (cursor == null) {
            return;
        }
        List<Long> ids = new ArrayList<Long>();
        for (int i = 0; i < getCount(); i++) {
            if (cursor.moveToPosition(i) && NoteItemData.getNoteType(cursor) == Notes.TYPE_NOTE) {
                ids.add(cursor.getLong(cursor.getColumnIndexOrThrow(Notes.NoteColumns.ID)));
            }
        }
        if (mSelection.selectAll(ids, checked) > 0) {
            notifyDataSetChanged();
        }
    }

    /**
     * 收集所有已勾选项对应的便签 ID。
     *
     * <p><b>M5 修复点</b>：状态的键本身就是 ID，无需再从 position 反查，
     * 因此不存在"位置已失效导致 ID 换算错误"的可能——这正是缺陷的根因被消除之处。
     */
    public HashSet<Long> getSelectedItemIds() {
        return new HashSet<Long>(mSelection.getSelectedIds());
    }

    public HashSet<AppWidgetAttribute> getSelectedWidget() {
        HashSet<AppWidgetAttribute> itemSet = new HashSet<AppWidgetAttribute>();
        for (int position = 0; position < getCount(); position++) {
            if (isSelectedItem(position)) {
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
        return mSelection.getSelectedCount();
    }

    /**
     * 判断是否已全选。注意 mNotesCount 只统计 TODO 类型为便签的项，
     * 文件夹不计入，否则"全选"判定会永远为假。
     */
    public boolean isAllSelected() {
        return mSelection.isAllSelected(mNotesCount);
    }

    public boolean isSelectedItem(final int position) {
        if (position < 0 || position >= getCount()) {
            return false;
        }
        return mSelection.isSelected(getItemId(position));
    }

    @Override
    protected void onContentChanged() {
        super.onContentChanged();
        calcNotesCount();
        syncSelection();
    }

    @Override
    public void changeCursor(Cursor cursor) {
        super.changeCursor(cursor);
        calcNotesCount();
        syncSelection();
    }

    /**
     * 重新统计列表中的便签数量（不含文件夹）。onContentChanged 与 changeCursor 时都会调用，
     * 保证全选状态判定使用的是最新计数。
     */
    /**
     * 让选中集合与当前游标对齐（M5 核心）。
     *
     * <p>删除、编辑后重排、切换文件夹、搜索结果变化等所有会引起游标更换的场景，
     * 都会走到这里；把"已不在列表中的 ID"从选中集合剔除，
     * 从机制上保证"用户勾选的就是最终被删除的"。
     */
    private void syncSelection() {
        Cursor cursor = getCursor();
        if (cursor == null || cursor.isClosed()) {
            mSelection.retainAll(null);
            return;
        }
        int idIndex = cursor.getColumnIndex(Notes.NoteColumns.ID);
        if (idIndex < 0) {
            return;
        }
        List<Long> visible = new ArrayList<Long>(cursor.getCount());
        for (int i = 0; i < cursor.getCount(); i++) {
            if (cursor.moveToPosition(i)) {
                visible.add(cursor.getLong(idIndex));
            }
        }
        List<Long> removed = mSelection.retainAll(visible);
        if (!removed.isEmpty()) {
            Log.d(TAG, "syncSelection: drop stale selection " + removed);
        }
    }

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
