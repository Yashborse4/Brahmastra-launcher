package com.example.brahmastra;

import com.example.brahmastra.utils.TodoListHelper;
import com.example.brahmastra.widgets.WidgetRegistry;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * JVM unit tests for TodoListHelper CRUD, persistence, and row-span sizing.
 */
public class TodoListHelperTest {

    @Test
    public void todoList_addToggleUpdateDeleteAndRoundTrip() {
        List<TodoListHelper.TodoItem> items = Collections.emptyList();
        items = TodoListHelper.addItem(items, "Buy milk");
        items = TodoListHelper.addItem(items, "Ship update");
        assertEquals(2, items.size());
        assertEquals("Ship update", items.get(0).text);
        assertEquals(2, TodoListHelper.countRemaining(items));

        String firstId = items.get(0).id;
        items = TodoListHelper.toggleItem(items, firstId);
        assertTrue(items.get(0).done);
        assertEquals(1, TodoListHelper.countRemaining(items));
        assertEquals(1, TodoListHelper.countCompleted(items));

        items = TodoListHelper.updateItemText(items, firstId, "Ship v2 update");
        assertEquals("Ship v2 update", items.get(0).text);

        String serialized = TodoListHelper.serialize(items);
        List<TodoListHelper.TodoItem> restored = TodoListHelper.parse(serialized);
        assertEquals(2, restored.size());
        assertEquals("Ship v2 update", restored.get(0).text);
        assertTrue(restored.get(0).done);
        assertFalse(restored.get(1).done);

        items = TodoListHelper.clearCompleted(restored);
        assertEquals(1, items.size());
        assertEquals("Buy milk", items.get(0).text);

        items = TodoListHelper.deleteItem(items, items.get(0).id);
        assertTrue(items.isEmpty());
    }

    @Test
    public void todoList_rowSpanSizingAndRegistryCost() {
        assertEquals(2, WidgetRegistry.getWidgetRowCost(WidgetRegistry.WIDGET_TODO_LIST));
        assertEquals("S", TodoListHelper.getSizeBadgeLabel(1));
        assertEquals("M", TodoListHelper.getSizeBadgeLabel(2));
        assertEquals("L", TodoListHelper.getSizeBadgeLabel(3));
        assertEquals("XL", TodoListHelper.getSizeBadgeLabel(4));
        assertTrue(TodoListHelper.getMaxVisibleItemsForRowSpan(1) < TodoListHelper.getMaxVisibleItemsForRowSpan(2));
        assertTrue(TodoListHelper.getMaxVisibleItemsForRowSpan(2) < TodoListHelper.getMaxVisibleItemsForRowSpan(3));
        assertTrue(TodoListHelper.getMaxVisibleItemsForRowSpan(3) < TodoListHelper.getMaxVisibleItemsForRowSpan(4));
    }
}
