package com.example.todo.dto;

import java.util.List;

/**
 * 分页查询的统一响应结构。
 *
 * @param items      当前页数据
 * @param page       当前页码，从 0 开始
 * @param size       本次实际生效的每页条数（已按上限截断）
 * @param total      满足过滤条件的总条数（不是当前页条数）
 * @param totalPages 按 {@code total} 与 {@code size} 计算出的总页数
 */
public record PageResponse<T>(
        List<T> items,
        int page,
        int size,
        long total,
        int totalPages
) {

    public static <T> PageResponse<T> of(List<T> items, int page, int size, long total) {
        int totalPages = size <= 0 ? 0 : (int) Math.ceil((double) total / size);
        return new PageResponse<>(items, page, size, total, totalPages);
    }
}
