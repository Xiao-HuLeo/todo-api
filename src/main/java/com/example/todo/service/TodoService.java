package com.example.todo.service;

import com.example.todo.dto.TodoRequest;
import com.example.todo.dto.TodoResponse;
import com.example.todo.entity.Todo;
import com.example.todo.exception.TodoNotFoundException;
import com.example.todo.repository.TodoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class TodoService {

    private final TodoRepository repository;

    public TodoService(TodoRepository repository) {
        this.repository = repository;
    }

    public List<TodoResponse> findAll(Boolean done, String keyword) {
        String normalized = keyword == null ? null : keyword.trim().toLowerCase(Locale.ROOT);
        return repository.findAllByOrderByCreatedAtDesc().stream()
                .filter(todo -> done == null || todo.isDone() == done)
                .filter(todo -> normalized == null
                        || todo.getTitle().toLowerCase(Locale.ROOT).contains(normalized))
                .map(TodoResponse::from)
                .toList();
    }

    public TodoResponse findById(Long id) {
        return TodoResponse.from(getOrThrow(id));
    }

    @Transactional
    public TodoResponse create(TodoRequest request) {
        Todo todo = new Todo();
        apply(todo, request);
        return TodoResponse.from(repository.save(todo));
    }

    @Transactional
    public TodoResponse update(Long id, TodoRequest request) {
        Todo todo = getOrThrow(id);
        apply(todo, request);
        return TodoResponse.from(repository.save(todo));
    }

    @Transactional
    public TodoResponse toggleDone(Long id) {
        Todo todo = getOrThrow(id);
        todo.setDone(!todo.isDone());
        return TodoResponse.from(repository.save(todo));
    }

    @Transactional
    public void delete(Long id) {
        Todo todo = getOrThrow(id);
        repository.delete(todo);
    }

    private Todo getOrThrow(Long id) {
        return repository.findById(id).orElseThrow(() -> new TodoNotFoundException(id));
    }

    private void apply(Todo todo, TodoRequest request) {
        todo.setTitle(request.title().trim());
        todo.setDescription(request.description());
        todo.setDueDate(request.dueDate());
        if (request.priority() != null) {
            todo.setPriority(request.priority());
        }
    }
}
