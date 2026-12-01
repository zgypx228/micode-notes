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

package net.micode.notes.ui.selection;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 列表多选状态（维护项 M5：修复"删除后选中项错位/误删"缺陷）。
 *
 * <h3>缺陷背景</h3>
 * 原实现用 {@code HashMap<Integer, Boolean> mSelectedIndex} 保存选中态，
 * <b>键是列表位置下标 position</b>。position 只是"当前游标里的第几行"，并不代表"哪一条便签"：
 * <ul>
 *   <li>删除一便签后，其后所有记录整体前移一位，原先 position=3 的选中标记现在落到了另一条便签上；</li>
 *   <li>按修改时间排序时，用户编辑某条便签会使其跳到列表首位，选中态同样错位；</li>
 *   <li>切换文件夹、搜索过滤后位置语义完全改变，但选中集合不会被清理。</li>
 * </ul>
 * 三者叠加的后果是：用户勾选 A、B 两条，执行删除，实际被删除的可能是 C、D。
 *
 * <h3>修复思路</h3>
 * 把状态的键从"位置"换成"便签 ID"（数据库主键 {@code _id}）。ID 在整个生命周期内稳定，
 * 与列表顺序、可见性、过滤条件无关。UI 层只做一次 {@code position → id} 的换算，
 * 换算结果即为唯一事实。
 *
 * <p><b>设计约束</b>：本类不依赖 {@code android.*}，可用纯 JVM 单元测试覆盖全部状态迁移，
 * 见 {@code test/net/micode/notes/ui/selection/SelectionStateTest.java}。
 *
 * @author sunqi
 */
public class SelectionState {

    /** 已选中的 ID 集合。用 LinkedHashSet 保持勾选顺序，便于"按勾选顺序删除"等后续扩展。 */
    private final Set<Long> mCheckedIds = new LinkedHashSet<Long>();

    /** ID → 是否存在于当前列表。用于统计"当前可选总数"与清理失效 ID。 */
    private final Map<Long, Boolean> mKnownIds = new LinkedHashMap<Long, Boolean>();

    /**
     * 设置某条记录是否被勾选。
     *
     * @param id      记录主键
     * @param checked true 表示勾选
     */
    public void setSelected(long id, boolean checked) {
        if (checked) {
            mCheckedIds.add(id);
        } else {
            mCheckedIds.remove(id);
        }
    }

    /** 查询某条记录是否被勾选。 */
    public boolean isSelected(long id) {
        return mCheckedIds.contains(id);
    }

    /** 反转某条记录的勾选状态，返回反转后的结果。 */
    public boolean toggle(long id) {
        if (mCheckedIds.contains(id)) {
            mCheckedIds.remove(id);
            return false;
        }
        mCheckedIds.add(id);
        return true;
    }

    /** 当前勾选数量。 */
    public int getSelectedCount() {
        return mCheckedIds.size();
    }

    /** 返回已勾选 ID 的只读快照。 */
    public Set<Long> getSelectedIds() {
        return Collections.unmodifiableSet(new LinkedHashSet<Long>(mCheckedIds));
    }

    /**
     * 全选 / 全不选。
     *
     * <p>与旧实现的关键差异：一次性设置整批状态，<b>不在循环里刷新列表</b>，
     * 由调用方在最后统一 {@code notifyDataSetChanged()} 一次，
     * 把旧实现 O(n²) 的刷新降为 O(n)。
     *
     * @param ids     当前列表中"可勾选"的记录 ID（文件夹通常不计入）
     * @param checked true 为全选
     * @return 状态实际发生变化的记录条数，便于判断是否需要刷新
     */
    public int selectAll(Collection<Long> ids, boolean checked) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        int changed = 0;
        for (Long id : ids) {
            if (id == null) {
                continue;
            }
            mKnownIds.put(id, Boolean.TRUE);
            boolean before = mCheckedIds.contains(id);
            if (before != checked) {
                if (checked) {
                    mCheckedIds.add(id);
                } else {
                    mCheckedIds.remove(id);
                }
                changed++;
            }
        }
        return changed;
    }

    /**
     * 与当前列表做对齐：把已经不在列表中的 ID 从选中集合里剔除。
     *
     * <p>这是修复缺陷的<b>核心方法</b>——每次游标变化（删除、编辑后重排、切换文件夹、
     * 搜索结果变化）后调用一次，即可保证"选中集合 ⊆ 可见集合"，从根本上消除
     * "删除 A 却删掉 B"的可能。
     *
     * @param visibleIds 当前列表中真实存在的记录 ID
     * @return 被清理掉的失效 ID（便于日志与测试断言）
     */
    public List<Long> retainAll(Collection<Long> visibleIds) {
        List<Long> removed = new ArrayList<Long>();
        Set<Long> visible = visibleIds == null
                ? Collections.<Long>emptySet()
                : new LinkedHashSet<Long>(visibleIds);

        for (Long id : new ArrayList<Long>(mCheckedIds)) {
            if (!visible.contains(id)) {
                mCheckedIds.remove(id);
                removed.add(id);
            }
        }
        mKnownIds.clear();
        for (Long id : visible) {
            if (id != null) {
                mKnownIds.put(id, Boolean.TRUE);
            }
        }
        return removed;
    }

    /** 清空全部选中态（退出多选模式时调用）。 */
    public void clear() {
        mCheckedIds.clear();
    }

    /**
     * 判断是否"全选"。
     *
     * @param selectableCount 当前列表中可勾选条目总数（通常只统计便签，不含文件夹）
     * @return 有勾选项且勾选数等于可勾选总数时返回 true
     */
    public boolean isAllSelected(int selectableCount) {
        return selectableCount > 0 && mCheckedIds.size() == selectableCount;
    }
}
