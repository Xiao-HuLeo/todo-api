package com.example.todo.service;

import com.example.todo.dto.PageResponse;
import com.example.todo.dto.TodoRequest;
import com.example.todo.dto.TodoResponse;
import com.example.todo.entity.Todo;
import com.example.todo.exception.TodoNotFoundException;
import com.example.todo.repository.TodoRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class TodoService {

    /** 单页条数上限，超过此值的请求按此值处理。 */
    public static final int MAX_PAGE_SIZE = 20;

    /** 未传 size 时使用的默认值。 */
    public static final int DEFAULT_PAGE_SIZE = 20;

    private static final char LIKE_ESCAPE = '\\';

    private final TodoRepository repository;

    public TodoService(TodoRepository repository) {
        this.repository = repository;
    }

    /**
     * 分页查询待办。过滤、排序与分页全部下推到数据库执行。
     *
     * @param done    完成状态过滤，null 表示不过滤
     * @param keyword 标题关键词过滤（忽略大小写），null 或空白表示不过滤
     * @param page    页码，从 0 开始
     * @param size    每页条数，超过 {@link #MAX_PAGE_SIZE} 时按上限处理
     */
    public PageResponse<TodoResponse> findAll(Boolean done, String keyword, int page, int size) {
        int effectiveSize = Math.min(size, MAX_PAGE_SIZE);
        // createdAt 可能出现同值，补上 id 作为次级排序键，保证翻页结果稳定、不重不漏
        Pageable pageable = PageRequest.of(page, effectiveSize,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));

        Page<Todo> result = repository.findAll(buildSpecification(done, keyword), pageable);
        List<TodoResponse> items = result.getContent().stream()
                .map(TodoResponse::from)
                .toList();
        return PageResponse.of(items, page, effectiveSize, result.getTotalElements());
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

    private Specification<Todo> buildSpecification(Boolean done, String keyword) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (done != null) {
                predicates.add(cb.equal(root.get("done"), done));
            }
            String normalized = keyword == null ? "" : keyword.trim();
            if (!normalized.isEmpty()) {
                String pattern = "%" + escapeLike(normalized.toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.like(cb.lower(root.get("title")), pattern, LIKE_ESCAPE));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /** 转义 LIKE 通配符，避免用户输入的 % 或 _ 被当成通配符。 */
    private String escapeLike(String value) {
        return value.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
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
