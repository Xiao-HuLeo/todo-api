package com.example.todo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TodoApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("完整的增删改查流程")
    void fullCrudFlow() throws Exception {
        String body = """
                {"title":"买牛奶","description":"超市买两盒","priority":"HIGH","dueDate":"2026-12-10"}
                """;

        String created = mockMvc.perform(post("/api/todos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.title").value("买牛奶"))
                .andExpect(jsonPath("$.done").value(false))
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode createdNode = objectMapper.readTree(created);
        long id = createdNode.get("id").asLong();

        mockMvc.perform(get("/api/todos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.total").value(1));

        mockMvc.perform(patch("/api/todos/{id}/toggle", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.done").value(true));

        mockMvc.perform(put("/api/todos/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"买牛奶 v2\",\"priority\":\"LOW\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("买牛奶 v2"))
                .andExpect(jsonPath("$.priority").value("LOW"))
                .andExpect(jsonPath("$.done").value(true));

        mockMvc.perform(delete("/api/todos/{id}", id))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/todos/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("标题为空时返回 400 并给出字段级错误")
    void createWithBlankTitleReturns400() throws Exception {
        mockMvc.perform(post("/api/todos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.title").exists());
    }

    @Test
    @DisplayName("非法枚举值返回 400 而不是 500")
    void createWithInvalidEnumReturns400() throws Exception {
        mockMvc.perform(post("/api/todos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"测试\",\"priority\":\"URGENT\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("不传 priority 时默认为 NONE，四级取值均可写入")
    void prioritySupportsFourLevels() throws Exception {
        mockMvc.perform(post("/api/todos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"未设置优先级\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.priority").value("NONE"));

        for (String priority : new String[]{"NONE", "LOW", "MEDIUM", "HIGH"}) {
            mockMvc.perform(post("/api/todos")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"优先级 " + priority + "\",\"priority\":\"" + priority + "\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.priority").value(priority));
        }
    }

    @Test
    @DisplayName("按完成状态与关键词过滤")
    void filterByDoneAndKeyword() throws Exception {
        createTodo("学 Spring Boot");
        long secondId = createTodo("学 Docker");

        mockMvc.perform(patch("/api/todos/{id}/toggle", secondId))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/todos").param("done", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.total").value(1));

        mockMvc.perform(get("/api/todos").param("keyword", "docker"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].title").value("学 Docker"));
    }

    @Test
    @DisplayName("默认返回第一页，size 为 20，并携带总数与总页数")
    void listDefaultsToFirstPageWithTotal() throws Exception {
        for (int i = 1; i <= 25; i++) {
            createTodo("待办 " + i);
        }

        mockMvc.perform(get("/api/todos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.items.length()").value(20))
                .andExpect(jsonPath("$.total").value(25))
                .andExpect(jsonPath("$.totalPages").value(2));

        mockMvc.perform(get("/api/todos").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.items.length()").value(5))
                .andExpect(jsonPath("$.total").value(25));
    }

    @Test
    @DisplayName("相邻两页数据不重不漏")
    void pagesDoNotOverlap() throws Exception {
        for (int i = 1; i <= 25; i++) {
            createTodo("待办 " + i);
        }

        Set<Long> ids = new HashSet<>();
        for (String page : new String[]{"0", "1"}) {
            String body = mockMvc.perform(get("/api/todos").param("page", page))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            objectMapper.readTree(body).get("items")
                    .forEach(item -> ids.add(item.get("id").asLong()));
        }

        assertThat(ids).hasSize(25);
    }

    @Test
    @DisplayName("size 超过上限时按上限处理")
    void pageSizeIsCapped() throws Exception {
        for (int i = 1; i <= 25; i++) {
            createTodo("待办 " + i);
        }

        mockMvc.perform(get("/api/todos").param("size", "500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.items.length()").value(20))
                .andExpect(jsonPath("$.total").value(25));
    }

    @Test
    @DisplayName("越界页码返回空列表但保留总数")
    void outOfRangePageReturnsEmptyItems() throws Exception {
        createTodo("唯一待办");

        mockMvc.perform(get("/api/todos").param("page", "99"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.page").value(99));
    }

    @Test
    @DisplayName("非法分页参数返回 400")
    void invalidPageParamsReturn400() throws Exception {
        mockMvc.perform(get("/api/todos").param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/todos").param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("total 统计的是过滤之后的结果")
    void totalReflectsFilters() throws Exception {
        for (int i = 1; i <= 10; i++) {
            createTodo("待办 " + i);
        }
        long doneId = createTodo("已完成的事");
        mockMvc.perform(patch("/api/todos/{id}/toggle", doneId))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/todos").param("done", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items.length()").value(1));

        mockMvc.perform(get("/api/todos").param("keyword", "待办"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(10));
    }

    @Test
    @DisplayName("关键词中的 % 与 _ 不会被当作通配符")
    void keywordWildcardsAreEscaped() throws Exception {
        createTodo("完成 100% 的目标");
        createTodo("普通待办");

        mockMvc.perform(get("/api/todos").param("keyword", "100%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].title").value("完成 100% 的目标"));
    }

    @Test
    @DisplayName("按重要程度过滤：单个与多个取值")
    void filterByPriority() throws Exception {
        createTodoWith("高优", "HIGH", null);
        createTodoWith("中优", "MEDIUM", null);
        createTodoWith("低优", "LOW", null);
        createTodoWith("未设置", null, null);

        mockMvc.perform(get("/api/todos").param("priority", "HIGH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].title").value("高优"));

        mockMvc.perform(get("/api/todos").param("priority", "HIGH", "LOW"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));

        mockMvc.perform(get("/api/todos").param("priority", "NONE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].title").value("未设置"));
    }

    @Test
    @DisplayName("按截止日期过滤：精确匹配与是否设置日期")
    void filterByDueDate() throws Exception {
        createTodoWith("今天到期", null, "2026-12-07");
        createTodoWith("明天到期", null, "2026-12-08");
        createTodoWith("没有日期", null, null);

        mockMvc.perform(get("/api/todos").param("dueDate", "2026-12-07"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].title").value("今天到期"));

        mockMvc.perform(get("/api/todos").param("hasDueDate", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));

        mockMvc.perform(get("/api/todos").param("hasDueDate", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].title").value("没有日期"));
    }

    @Test
    @DisplayName("多个过滤条件同时生效")
    void filtersCombine() throws Exception {
        createTodoWith("今天的高优", "HIGH", "2026-12-07");
        createTodoWith("今天的低优", "LOW", "2026-12-07");
        createTodoWith("别天的高优", "HIGH", "2026-12-08");

        mockMvc.perform(get("/api/todos")
                        .param("priority", "HIGH")
                        .param("dueDate", "2026-12-07"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].title").value("今天的高优"));
    }

    @Test
    @DisplayName("按截止日期排序时，未设置日期的排在最后")
    void sortByDueDatePutsNullsLast() throws Exception {
        createTodoWith("没有日期", null, null);
        createTodoWith("12-08", null, "2026-12-08");
        createTodoWith("12-07", null, "2026-12-07");

        mockMvc.perform(get("/api/todos").param("sort", "DUE_DATE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].title").value("12-07"))
                .andExpect(jsonPath("$.items[1].title").value("12-08"))
                .andExpect(jsonPath("$.items[2].title").value("没有日期"));
    }

    @Test
    @DisplayName("统计接口返回各视图数量")
    void countsReflectData() throws Exception {
        createTodoWith("今天的高优", "HIGH", LocalDate.now().toString());
        createTodoWith("别天的高优", "HIGH", "2030-01-01");
        createTodoWith("没有日期", "LOW", null);
        long doneId = createTodoWith("已完成", null, null);
        mockMvc.perform(patch("/api/todos/{id}/toggle", doneId)).andExpect(status().isOk());

        mockMvc.perform(get("/api/todos/counts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.all").value(4))
                .andExpect(jsonPath("$.open").value(3))
                .andExpect(jsonPath("$.done").value(1))
                .andExpect(jsonPath("$.today").value(1))
                .andExpect(jsonPath("$.important").value(2))
                .andExpect(jsonPath("$.planned").value(2));
    }

    @Test
    @DisplayName("查询参数取值非法时返回 400 而不是 500")
    void invalidQueryParamsReturn400() throws Exception {
        mockMvc.perform(get("/api/todos").param("priority", "URGENT"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/todos").param("dueDate", "2026-13-45"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/todos").param("sort", "RANDOM"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    private long createTodo(String title) throws Exception {
        return createTodoWith(title, null, null);
    }

    private long createTodoWith(String title, String priority, String dueDate) throws Exception {
        StringBuilder body = new StringBuilder("{\"title\":\"").append(title).append("\"");
        if (priority != null) {
            body.append(",\"priority\":\"").append(priority).append("\"");
        }
        if (dueDate != null) {
            body.append(",\"dueDate\":\"").append(dueDate).append("\"");
        }
        body.append("}");

        String created = mockMvc.perform(post("/api/todos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(created).get("id").asLong();
    }
}
