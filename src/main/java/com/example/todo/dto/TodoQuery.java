package com.example.todo.dto;

import com.example.todo.entity.Todo;

import java.time.LocalDate;
import java.util.List;

/**
 * 列表查询条件。字段为 {@code null} 表示不参与过滤。
 *
 * @param done       完成状态
 * @param keyword    标题关键词（忽略大小写）
 * @param priorities 重要程度，可传多个；为空表示不过滤
 * @param dueDate    截止日期（精确匹配）
 * @param hasDueDate 是否设置了截止日期
 * @param sort       排序方式，缺省为 {@link SortKey#CREATED_AT}
 */
public record TodoQuery(
        Boolean done,
        String keyword,
        List<Todo.Priority> priorities,
        LocalDate dueDate,
        Boolean hasDueDate,
        SortKey sort
) {

    public enum SortKey {
        /** 按创建时间倒序，id 倒序兜底。 */
        CREATED_AT,
        /** 按截止日期升序，未设置日期的排在最后。 */
        DUE_DATE
    }

    public TodoQuery {
        if (sort == null) {
            sort = SortKey.CREATED_AT;
        }
        if (priorities != null && priorities.isEmpty()) {
            priorities = null;
        }
    }

    /** 仅按完成状态与关键词过滤的简写形式。 */
    public static TodoQuery of(Boolean done, String keyword) {
        return new TodoQuery(done, keyword, null, null, null, null);
    }
}
