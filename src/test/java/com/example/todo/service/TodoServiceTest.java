package com.example.todo.service;

import com.example.todo.dto.TodoQuery;
import com.example.todo.dto.TodoRequest;
import com.example.todo.dto.TodoResponse;
import com.example.todo.entity.Todo;
import com.example.todo.exception.TodoNotFoundException;
import com.example.todo.repository.TodoRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class TodoServiceTest {

    @Mock
    private TodoRepository repository;

    @InjectMocks
    private TodoService service;

    @Test
    @DisplayName("创建待办时会去掉标题首尾空格并使用默认优先级 NONE")
    void createTrimsTitleAndUsesDefaultPriority() {
        TodoRequest request = new TodoRequest("  买牛奶  ", null, null, null);
        given(repository.save(any(Todo.class))).willAnswer(invocation -> {
            Todo saved = invocation.getArgument(0);
            saved.setId(1L);
            return saved;
        });

        TodoResponse response = service.create(request);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.title()).isEqualTo("买牛奶");
        assertThat(response.priority()).isEqualTo(Todo.Priority.NONE);
        assertThat(response.done()).isFalse();
    }

    @Test
    @DisplayName("四级优先级均可显式设置")
    void createAcceptsAllFourPriorities() {
        given(repository.save(any(Todo.class))).willAnswer(invocation -> invocation.getArgument(0));

        for (Todo.Priority priority : Todo.Priority.values()) {
            TodoResponse response = service.create(new TodoRequest("任务", null, priority, null));
            assertThat(response.priority()).isEqualTo(priority);
        }
    }

    @Test
    @DisplayName("查询不存在的待办时抛出 TodoNotFoundException")
    void findByIdThrowsWhenMissing() {
        given(repository.findById(99L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(99L))
                .isInstanceOf(TodoNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    @DisplayName("删除不存在的待办时抛异常且不调用 delete")
    void deleteThrowsWhenMissing() {
        given(repository.findById(99L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(99L))
                .isInstanceOf(TodoNotFoundException.class);
        then(repository).should(never()).delete(any(Todo.class));
    }

    @Test
    @DisplayName("分页查询：size 超过上限时按上限处理")
    @SuppressWarnings("unchecked")
    void findAllClampsPageSize() {
        given(repository.findAll(any(Specification.class), any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        service.findAll(TodoQuery.of(null, null), 0, 500);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        then(repository).should().findAll(any(Specification.class), captor.capture());

        Pageable pageable = captor.getValue();
        assertThat(pageable.getPageSize()).isEqualTo(TodoService.MAX_PAGE_SIZE);
        assertThat(pageable.getPageNumber()).isZero();
        // 排序由 Specification 内的 Criteria API 构造，Pageable 不携带 sort
        assertThat(pageable.getSort().isUnsorted()).isTrue();
    }

    @Test
    @DisplayName("查询条件缺省排序时使用创建时间倒序")
    void queryDefaultsToCreatedAtSort() {
        TodoQuery query = TodoQuery.of(false, null);

        assertThat(query.sort()).isEqualTo(TodoQuery.SortKey.CREATED_AT);
        assertThat(query.priorities()).isNull();
        assertThat(query.done()).isFalse();
    }

    @Test
    @DisplayName("传入空的重要程度列表视为不过滤")
    void emptyPriorityListMeansNoFilter() {
        TodoQuery query = new TodoQuery(null, null, List.of(), null, null, null);

        assertThat(query.priorities()).isNull();
        assertThat(query.sort()).isEqualTo(TodoQuery.SortKey.CREATED_AT);
    }
}
