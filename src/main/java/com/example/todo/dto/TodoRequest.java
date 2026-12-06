package com.example.todo.dto;

import com.example.todo.entity.Todo;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record TodoRequest(

        @NotBlank(message = "title 不能为空")
        @Size(max = 120, message = "title 最多 120 个字符")
        String title,

        @Size(max = 1000, message = "description 最多 1000 个字符")
        String description,

        Todo.Priority priority,

        LocalDate dueDate
) {
}
