package net.micode.notes.ui.selection;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

/**
 * {@link SelectionState} 单元测试（维护项 M5）。
 *
 * <p>复现路径即缺陷复现步骤：勾选 → 列表变化 → 删除。测试断言"删掉的永远是用户勾选的那几条"。
 *
 * @author sunqi
 */
public class SelectionStateTest {

    private SelectionState state;

    @Before
    public void setUp() {
        state = new SelectionState();
    }

    @Test
    public void setSelected_shouldTrackById() {
        state.setSelected(101L, true);
        state.setSelected(102L, true);
        state.setSelected(101L, false);

        assertFalse(state.isSelected(101L));
        assertTrue(state.isSelected(102L));
        assertEquals(1, state.getSelectedCount());
    }

    @Test
    public void toggle_shouldFlipState() {
        assertTrue(state.toggle(7L));
        assertTrue(state.isSelected(7L));
        assertFalse(state.toggle(7L));
        assertFalse(state.isSelected(7L));
    }

    /**
     * 缺陷复现：勾选 2、4 号便签后，删除 1 号便签导致后续条目整体前移。
     * 旧实现（position 为键）会把选中态错误地留在 position 上，从而删错对象；
     * 新实现以 ID 为键，列表怎么挪都不影响。
     */
    @Test
    public void selection_shouldSurvivePositionShift() {
        long idOfSecond = 1002L;
        long idOfFourth = 1004L;
        state.setSelected(idOfSecond, true);
        state.setSelected(idOfFourth, true);

        // 删除第一条后，剩余记录前移一位：原 position 1、3 变成 position 0、2
        List<Long> afterDelete = Arrays.asList(1002L, 1003L, 1004L, 1005L);
        List<Long> removed = state.retainAll(afterDelete);

        assertTrue("被勾选的记录仍在列表中，不应被清理", removed.isEmpty());
        assertEquals(new HashSet<Long>(Arrays.asList(1002L, 1004L)), state.getSelectedIds());
        assertEquals(2, state.getSelectedCount());
    }

    @Test
    public void retainAll_shouldDropIdsNoLongerVisible() {
        state.setSelected(1L, true);
        state.setSelected(2L, true);
        state.setSelected(3L, true);

        // 2 号被其它入口删除，或切换到不含它的文件夹
        List<Long> removed = state.retainAll(Arrays.asList(1L, 3L));

        assertEquals(Collections.singletonList(2L), removed);
        assertEquals(new HashSet<Long>(Arrays.asList(1L, 3L)), state.getSelectedIds());
    }

    @Test
    public void retainAll_shouldNotTouchUncheckedIds() {
        state.setSelected(1L, true);
        state.retainAll(Collections.<Long>emptyList());
        assertEquals(0, state.getSelectedCount());
    }

    @Test
    public void selectAll_shouldReturnChangedCount() {
        List<Long> ids = Arrays.asList(1L, 2L, 3L);
        assertEquals(3, state.selectAll(ids, true));
        // 再全选一次，状态无变化
        assertEquals(0, state.selectAll(ids, true));
        assertEquals(3, state.getSelectedCount());
        // 全不选
        assertEquals(3, state.selectAll(ids, false));
        assertEquals(0, state.getSelectedCount());
    }

    @Test
    public void selectAll_onEmptyList_shouldBeNoop() {
        assertEquals(0, state.selectAll(Collections.<Long>emptyList(), true));
        assertEquals(0, state.selectAll(null, true));
        assertEquals(0, state.getSelectedCount());
    }

    @Test
    public void selectAll_shouldIgnoreNullIds() {
        assertEquals(1, state.selectAll(Arrays.asList(1L, null), true));
        assertEquals(1, state.getSelectedCount());
    }

    @Test
    public void isAllSelected_shouldRequireNonZeroCount() {
        assertFalse("空列表不应判定为全选", state.isAllSelected(0));
        state.selectAll(Arrays.asList(1L, 2L), true);
        assertTrue(state.isAllSelected(2));
        state.setSelected(1L, false);
        assertFalse(state.isAllSelected(2));
    }

    @Test
    public void clear_shouldResetSelection() {
        state.selectAll(Arrays.asList(1L, 2L), true);
        state.clear();
        assertEquals(0, state.getSelectedCount());
        assertFalse(state.isSelected(1L));
    }

    @Test(expected = UnsupportedOperationException.class)
    public void getSelectedIds_shouldBeReadOnly() {
        state.setSelected(1L, true);
        state.getSelectedIds().add(2L);
    }
}
