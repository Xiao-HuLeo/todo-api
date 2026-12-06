package com.example.todo.dto;

/**
 * 各视图的待办数量，供侧边栏展示。
 *
 * @param all       全部
 * @param open      未完成
 * @param done      已完成
 * @param today     截止日期为当天
 * @param important 重要程度为高
 * @param planned   已设置截止日期
 */
public record TodoCounts(
        long all,
        long open,
        long done,
        long today,
        long important,
        long planned
) {
}
