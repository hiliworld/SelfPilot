package com.selfpilot.server;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SelfPilotApiFlowTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void v1ApiFlowWorks() throws Exception {
        String username = "pilot" + System.currentTimeMillis();

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", username,
                                "password", "secret123",
                                "displayName", "Pilot"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(username));

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", username,
                                "password", "secret123"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andReturn();
        String token = read(loginResult, "/data/token").asText();

        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.displayName").value("Pilot"));

        MvcResult taskResult = mockMvc.perform(post("/api/daily-tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "title", "Plan SelfPilot V1",
                                "priority", "HIGH",
                                "dueDate", "2026-07-10",
                                "dueAt", "2026-07-10T21:30:00",
                                "description", "Write down the first stable task flow",
                                "documentLink", "https://example.com/selfpilot",
                                "taskSize", "LARGE"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("TODO"))
                .andExpect(jsonPath("$.data.priority").value("HIGH"))
                .andExpect(jsonPath("$.data.dueDate").value("2026-07-10"))
                .andExpect(jsonPath("$.data.dueAt").isNotEmpty())
                .andExpect(jsonPath("$.data.description").value("Write down the first stable task flow"))
                .andExpect(jsonPath("$.data.documentLink").value("https://example.com/selfpilot"))
                .andExpect(jsonPath("$.data.taskSize").value("LARGE"))
                .andReturn();
        long taskId = read(taskResult, "/data/id").asLong();

        mockMvc.perform(put("/api/daily-tasks/{id}", taskId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "title", "Plan SelfPilot V1 dashboard",
                                "priority", "MEDIUM",
                                "dueDate", "2026-07-11",
                                "dueAt", "2026-07-11T09:15:00",
                                "description", "Update task details from the dashboard timeline",
                                "documentLink", "https://example.com/selfpilot-dashboard",
                                "taskSize", "MEDIUM"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Plan SelfPilot V1 dashboard"))
                .andExpect(jsonPath("$.data.priority").value("MEDIUM"))
                .andExpect(jsonPath("$.data.dueDate").value("2026-07-11"))
                .andExpect(jsonPath("$.data.dueAt").isNotEmpty())
                .andExpect(jsonPath("$.data.description").value("Update task details from the dashboard timeline"))
                .andExpect(jsonPath("$.data.documentLink").value("https://example.com/selfpilot-dashboard"))
                .andExpect(jsonPath("$.data.taskSize").value("MEDIUM"));

        mockMvc.perform(put("/api/daily-tasks/{id}/status", taskId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "DONE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DONE"));

        mockMvc.perform(get("/api/daily-tasks/today").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].title").value("Plan SelfPilot V1 dashboard"));

        mockMvc.perform(post("/api/daily-records")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recordType", "EXPENSE",
                                "value", new BigDecimal("19.90"),
                                "unit", "CNY",
                                "note", "lunch"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recordType").value("EXPENSE"));

        mockMvc.perform(get("/api/daily-records/today").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].note").value("lunch"));

        mockMvc.perform(post("/api/improvement-records")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "activityType", "READING",
                                "title", "architecture-notes",
                                "quantity", 12,
                                "unit", "pages"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activityType").value("READING"));

        mockMvc.perform(get("/api/improvement-records/today").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].title").value("architecture-notes"));

        mockMvc.perform(delete("/api/daily-tasks/{id}", taskId).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
    }

    @Test
    void taskDecompositionPersistsLayoutAndRejectsDependencyCycles() throws Exception {
        String username = "decomposer" + System.currentTimeMillis();

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", username,
                                "password", "secret123",
                                "displayName", "Decomposer"
                        ))))
                .andExpect(status().isOk());

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", username,
                                "password", "secret123"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        String token = read(loginResult, "/data/token").asText();

        long parentId = createTask(token, "Prepare thesis demo", "LARGE", "HIGH");
        long childOneId = createTask(token, "Collect screenshots", "SMALL", "MEDIUM");
        long childTwoId = createTask(token, "Write demo script", "SMALL", "HIGH");

        mockMvc.perform(put("/api/daily-tasks/{id}/decomposition", parentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "childTaskIds", List.of(childOneId, childTwoId),
                                "dependencies", List.of(Map.of(
                                        "predecessorTaskId", childOneId,
                                        "successorTaskId", childTwoId
                                )),
                                "layouts", List.of(
                                        Map.of("taskId", parentId, "positionX", 40, "positionY", 60),
                                        Map.of("taskId", childOneId, "positionX", 360, "positionY", 60),
                                        Map.of("taskId", childTwoId, "positionX", 640, "positionY", 180)
                                )
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.childTaskIds.length()").value(2))
                .andExpect(jsonPath("$.data.dependencies[0].predecessorTaskId").value(childOneId))
                .andExpect(jsonPath("$.data.dependencies[0].successorTaskId").value(childTwoId))
                .andExpect(jsonPath("$.data.layouts.length()").value(3));

        mockMvc.perform(put("/api/daily-tasks/{id}/decomposition", parentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "childTaskIds", List.of(childOneId, childTwoId),
                                "dependencies", List.of(
                                        Map.of("predecessorTaskId", childOneId, "successorTaskId", childTwoId),
                                        Map.of("predecessorTaskId", childTwoId, "successorTaskId", childOneId)
                                ),
                                "layouts", List.of(
                                        Map.of("taskId", parentId, "positionX", 40, "positionY", 60),
                                        Map.of("taskId", childOneId, "positionX", 360, "positionY", 60),
                                        Map.of("taskId", childTwoId, "positionX", 640, "positionY", 180)
                                )
                        ))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/daily-tasks/{id}/decomposition", parentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dependencies.length()").value(1))
                .andExpect(jsonPath("$.data.layouts[0].taskId").isNumber());
    }

    @Test
    void intelligentDecompositionUsesTemplateFallbackAndCreatesSubtasksAfterConfirmation() throws Exception {
        String username = "smart" + System.currentTimeMillis();

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", username,
                                "password", "secret123",
                                "displayName", "Smart"
                        ))))
                .andExpect(status().isOk());

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", username,
                                "password", "secret123"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        String token = read(loginResult, "/data/token").asText();

        MvcResult parentResult = mockMvc.perform(post("/api/daily-tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "title", "准备面试",
                                "priority", "HIGH",
                                "taskSize", "LARGE",
                                "description", "准备一次后端技术面试"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long parentId = read(parentResult, "/data/id").asLong();

        MvcResult suggestionResult = mockMvc.perform(post("/api/daily-tasks/{id}/decomposition/suggestions", parentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "source", "AI",
                                "instruction", "控制在 5 个步骤左右"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.source").value("TEMPLATE"))
                .andExpect(jsonPath("$.data.suggestions[0].title").isNotEmpty())
                .andExpect(jsonPath("$.data.suggestions[0].dueAt").isNotEmpty())
                .andReturn();

        String firstTitle = read(suggestionResult, "/data/suggestions/0/title").asText();
        String secondTitle = read(suggestionResult, "/data/suggestions/1/title").asText();
        String firstDueAt = read(suggestionResult, "/data/suggestions/0/dueAt").asText();
        String secondDueAt = read(suggestionResult, "/data/suggestions/1/dueAt").asText();
        org.assertj.core.api.Assertions.assertThat(firstDueAt).doesNotContain("T00:00");

        MvcResult batchResult = mockMvc.perform(post("/api/daily-tasks/{id}/subtasks/batch", parentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("subtasks", List.of(
                                Map.of(
                                        "title", firstTitle,
                                        "description", "模板确认后的第一个子任务",
                                        "priority", "HIGH",
                                        "size", "SMALL",
                                        "estimatedMinutes", 45,
                                        "dueDate", firstDueAt.substring(0, 10),
                                        "dueAt", firstDueAt,
                                        "sortOrder", 1
                                ),
                                Map.of(
                                        "title", secondTitle,
                                        "description", "模板确认后的第二个子任务",
                                        "priority", "MEDIUM",
                                        "size", "SMALL",
                                        "estimatedMinutes", 60,
                                        "dueDate", secondDueAt.substring(0, 10),
                                        "dueAt", secondDueAt,
                                        "sortOrder", 2
                                )
                        )))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.createdCount").value(2))
                .andExpect(jsonPath("$.data.parentTaskId").value(parentId))
                .andExpect(jsonPath("$.data.subtasks[0].parentTaskId").value(parentId))
                .andExpect(jsonPath("$.data.subtasks[0].dueAt").value(firstDueAt))
                .andReturn();
        long childId = read(batchResult, "/data/subtasks/0/id").asLong();
        long secondChildId = read(batchResult, "/data/subtasks/1/id").asLong();

        mockMvc.perform(post("/api/daily-tasks/{id}/decomposition/suggestions", childId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("source", "TEMPLATE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.source").value("TEMPLATE"))
                .andExpect(jsonPath("$.data.suggestions[0].checked").value(false));

        MvcResult grandchildResult = mockMvc.perform(post("/api/daily-tasks/{id}/subtasks/batch", childId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("subtasks", List.of(Map.of(
                                "title", "Confirm interview scope",
                                "description", "Created from a decomposed child task",
                                "priority", "MEDIUM",
                                "size", "SMALL",
                                "estimatedMinutes", 30,
                                "sortOrder", 1
                        ))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.createdCount").value(1))
                .andExpect(jsonPath("$.data.parentTaskId").value(childId))
                .andExpect(jsonPath("$.data.subtasks[0].parentTaskId").value(childId))
                .andReturn();
        long grandchildId = read(grandchildResult, "/data/subtasks/0/id").asLong();

        MvcResult todayResult = mockMvc.perform(get("/api/daily-tasks/today").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode todayTasks = read(todayResult, "/data");
        org.assertj.core.api.Assertions.assertThat(containsTaskId(todayTasks, parentId)).isTrue();
        org.assertj.core.api.Assertions.assertThat(containsTaskId(todayTasks, childId)).isTrue();
        org.assertj.core.api.Assertions.assertThat(containsTaskId(todayTasks, grandchildId)).isTrue();
        org.assertj.core.api.Assertions.assertThat(taskById(todayTasks, parentId).at("/subtaskProgress/total").asInt()).isEqualTo(2);
        org.assertj.core.api.Assertions.assertThat(taskById(todayTasks, parentId).at("/subtasks").size()).isEqualTo(2);
        org.assertj.core.api.Assertions.assertThat(taskById(todayTasks, childId).at("/subtaskProgress/total").asInt()).isEqualTo(1);

        mockMvc.perform(get("/api/daily-tasks/{id}/completion-check", parentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.canCompleteDirectly").value(false))
                .andExpect(jsonPath("$.data.unfinishedCount").value(3))
                .andExpect(jsonPath("$.data.unfinishedTasks[1].id").value(grandchildId))
                .andExpect(jsonPath("$.data.unfinishedTasks[1].level").value(2));

        // 旧状态接口也必须经过后代校验，不能绕过原子完成流程。
        mockMvc.perform(put("/api/daily-tasks/{id}/status", parentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "DONE"))))
                .andExpect(status().isConflict());

        // 严格一致性：漏选任何一个未完成后代都拒绝提交，数据库状态保持不变。
        mockMvc.perform(post("/api/daily-tasks/{id}/complete-with-descendants", parentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("taskIdsToComplete", List.of(childId, grandchildId)))))
                .andExpect(status().isConflict());

        MvcResult completionResult = mockMvc.perform(post("/api/daily-tasks/{id}/complete-with-descendants", parentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("taskIdsToComplete", List.of(childId, secondChildId, grandchildId)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.parentCompleted").value(true))
                .andExpect(jsonPath("$.data.completedDescendantCount").value(3))
                .andExpect(jsonPath("$.data.completedAt").isNotEmpty())
                .andReturn();
        String completedAt = read(completionResult, "/data/completedAt").asText();

        MvcResult completedTodayResult = mockMvc.perform(get("/api/daily-tasks/today")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode completedTodayTasks = read(completedTodayResult, "/data");
        for (long completedId : List.of(parentId, childId, secondChildId, grandchildId)) {
            org.assertj.core.api.Assertions.assertThat(taskById(completedTodayTasks, completedId).at("/status").asText()).isEqualTo("DONE");
            org.assertj.core.api.Assertions.assertThat(taskById(completedTodayTasks, completedId).at("/completedAt").asText()).isNotBlank();
        }

        // 已完成父任务重复提交保持幂等，不再次更新或重复计算后代。
        MvcResult repeatedCompletionResult = mockMvc.perform(post("/api/daily-tasks/{id}/complete-with-descendants", parentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("taskIdsToComplete", List.of()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.completedDescendantCount").value(0))
                .andExpect(jsonPath("$.data.completedAt").isNotEmpty())
                .andReturn();
        String repeatedCompletedAt = read(repeatedCompletionResult, "/data/completedAt").asText();
        org.assertj.core.api.Assertions.assertThat(LocalDateTime.parse(repeatedCompletedAt).truncatedTo(ChronoUnit.MILLIS))
                .isEqualTo(LocalDateTime.parse(completedAt).truncatedTo(ChronoUnit.MILLIS));
    }

    @Test
    void cookingFallbackIsRelevantAndFutureTimelineCanBeLoaded() throws Exception {
        String username = "cooking" + System.currentTimeMillis();
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", username,
                                "password", "secret123",
                                "displayName", "Cooking tester"
                        ))))
                .andExpect(status().isOk());

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", username,
                                "password", "secret123"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        String token = read(loginResult, "/data/token").asText();
        LocalDate today = LocalDate.now();
        LocalDate tomorrow = today.plusDays(1);

        MvcResult parentResult = mockMvc.perform(post("/api/daily-tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "title", "做红烧鸡翅",
                                "priority", "HIGH",
                                "taskSize", "LARGE",
                                "taskDate", today.toString(),
                                "dueDate", tomorrow.toString(),
                                "dueAt", tomorrow + "T20:00:00",
                                "description", "第一次做，希望按容易开始的步骤准备"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long parentId = read(parentResult, "/data/id").asLong();

        mockMvc.perform(post("/api/daily-tasks/{id}/decomposition/suggestions", parentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("source", "AI"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.source").value("TEMPLATE"))
                .andExpect(jsonPath("$.data.diagnostics.model").value("deepseek-ai/DeepSeek-V4-Flash"))
                .andExpect(jsonPath("$.data.diagnostics.fallbackReason").value("AI_API_KEY_MISSING"))
                .andExpect(jsonPath("$.data.suggestions[0].title").value("查找并确认合适的做法教程"))
                .andExpect(jsonPath("$.data.suggestions[1].title").value("列出并购买鸡翅与所需调料"))
                .andExpect(jsonPath("$.data.suggestions[2].title").value("清洗鸡翅并准备葱姜等配料"))
                .andExpect(jsonPath("$.data.suggestions[0].checked").value(false));

        mockMvc.perform(get("/api/daily-tasks/timeline")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .param("from", today.toString())
                        .param("to", tomorrow.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(parentId))
                .andExpect(jsonPath("$.data[0].title").value("做红烧鸡翅"));

        LocalDateTime overdueAt = LocalDateTime.now().minusMinutes(5).truncatedTo(ChronoUnit.MINUTES);
        MvcResult overdueParentResult = mockMvc.perform(post("/api/daily-tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "title", "Overdue task",
                                "priority", "MEDIUM",
                                "taskSize", "LARGE",
                                "taskDate", today.toString(),
                                "dueDate", today.toString(),
                                "dueAt", overdueAt.toString()
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long overdueParentId = read(overdueParentResult, "/data/id").asLong();

        MvcResult overdueSuggestions = mockMvc.perform(post(
                                "/api/daily-tasks/{id}/decomposition/suggestions",
                                overdueParentId
                        )
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("source", "AI"))))
                .andExpect(status().isOk())
                .andReturn();
        LocalDateTime firstActionableDueAt = LocalDateTime.parse(
                read(overdueSuggestions, "/data/suggestions/0/dueAt").asText()
        );
        org.assertj.core.api.Assertions.assertThat(firstActionableDueAt)
                .isAfter(LocalDateTime.now().minusSeconds(5));
        org.assertj.core.api.Assertions.assertThat(firstActionableDueAt.toLocalTime())
                .isBetween(java.time.LocalTime.of(8, 0), java.time.LocalTime.of(22, 0));
    }

    private boolean containsTaskId(JsonNode tasks, long taskId) {
        return taskById(tasks, taskId) != null;
    }

    private JsonNode taskById(JsonNode tasks, long taskId) {
        for (JsonNode task : tasks) {
            if (task.at("/id").asLong() == taskId) {
                return task;
            }
        }
        return null;
    }

    private long createTask(String token, String title, String size, String priority) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/daily-tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "title", title,
                                "priority", priority,
                                "taskDate", "2026-07-11",
                                "taskSize", size
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return read(result, "/data/id").asLong();
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode read(MvcResult result, String pointer) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString()).at(pointer);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
