package com.example.todo.exception;

public class TodoNotFoundException extends RuntimeException {

    public TodoNotFoundException(Long id) {
        super("未找到 id 为 " + id + " 的待办事项");
    }
}
