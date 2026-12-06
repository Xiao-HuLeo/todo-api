package com.example.todo.service;

import com.example.todo.dto.PageResponse;
import com.example.todo.dto.TodoCounts;
import com.example.todo.dto.TodoQuery;
import com.example.todo.dto.TodoRequest;
import com.example.todo.dto.TodoResponse;
import com.example.todo.entity.Todo;
import com.example.todo.exception.TodoNotFoundException;
import com.example.todo.repository.TodoRepository;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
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
     * @param query 过滤条件，各字段为 null 表示不参与过滤
     * @param page  页码，从 0 开始
     * @param size  每页条数，超过 {@link #MAX_PAGE_SIZE} 时按上限处理
     */
    public PageResponse<TodoResponse> findAll(TodoQuery query, int page, int size) {
        int effectiveSize = Math.min(size, MAX_PAGE_SIZE);
        // 排序在 Specification 内用 Criteria API 显式构造，Pageable 不携带 sort。
        // 原因：Spring Data JPA 的 Criteria 查询不支持 Sort 的 nullsLast()，会抛 UnsupportedOperationException。
        Pageable pageable = PageRequest.of(page, effectiveSize);

        Page<Todo> result = repository.findAll(buildSpecification(query), pageable);
        List<TodoResponse> items = result.getContent().stream()
                .map(TodoResponse::from)
                .toList();
        return PageResponse.of(items, page, effectiveSize, result.getTotalElements());
    }

    /**
     * 统计各视图的待办数量。
     *
     * @param today 当天日期，由调用方传入，便于测试固定时间
     */
    public TodoCounts counts(LocalDate today) {
        return new TodoCounts(
                repository.count(buildSpecification(TodoQuery.of(null, null))),
                repository.count(buildSpecification(TodoQuery.of(false, null))),
                repository.count(buildSpecification(TodoQuery.of(true, null))),
                repository.count(buildSpecification(
                        new TodoQuery(null, null, null, today, null, null))),
                repository.count(buildSpecification(
                        new TodoQuery(null, null, List.of(Todo.Priority.HIGH), null, null, null))),
                repository.count(buildSpecification(
                        new TodoQuery(null, null, null, null, true, null)))
        );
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

    private Specification<Todo> buildSpecification(TodoQuery query) {
        return (root, criteriaQuery, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (query.done() != null) {
                predicates.add(cb.equal(root.get("done"), query.done()));
            }
            String normalized = query.keyword() == null ? "" : query.keyword().trim();
            if (!normalized.isEmpty()) {
                String pattern = "%" + escapeLike(normalized.toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.like(cb.lower(root.get("title")), pattern, LIKE_ESCAPE));
            }
            if (query.priorities() != null) {
                predicates.add(root.get("priority").in(query.priorities()));
            }
            if (query.dueDate() != null) {
                predicates.add(cb.equal(root.get("dueDate"), query.dueDate()));
            }
            if (query.hasDueDate() != null) {
                predicates.add(query.hasDueDate()
                        ? cb.isNotNull(root.get("dueDate"))
                        : cb.isNull(root.get("dueDate")));
            }

            // 排序只对数据查询生效，count 查询不需要 order by
            if (criteriaQuery.getResultType() != Long.class && criteriaQuery.getResultType() != long.class) {
                criteriaQuery.orderBy(buildOrders(query.sort(), root, cb));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * 构造排序规则。
     *
     * <p>createdAt 与 dueDate 都可能出现同值，统一补 id 作为次级排序键，保证翻页结果稳定、不重不漏。
     * dueDate 升序时，未设置日期的记录通过 case 表达式排到最后。
     */
    private List<Order> buildOrders(TodoQuery.SortKey sortKey, Root<Todo> root, CriteriaBuilder cb) {
        List<Order> orders = new ArrayList<>();
        switch (sortKey) {
            case DUE_DATE -> {
                orders.add(cb.asc(cb.selectCase()
                        .when(cb.isNull(root.get("dueDate")), 1)
                        .otherwise(0)));
                orders.add(cb.asc(root.get("dueDate")));
                orders.add(cb.desc(root.get("id")));
            }
            case CREATED_AT -> {
                orders.add(cb.desc(root.get("createdAt")));
                orders.add(cb.desc(root.get("id")));
            }
        }
        return orders;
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
