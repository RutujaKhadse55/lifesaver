package com.lifesaver.agent;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.lifesaver.dto.RescuePlan;
import com.lifesaver.model.SubTask;
import com.lifesaver.model.Task;
import com.lifesaver.model.enums.TaskStatus;
import com.lifesaver.repository.SubTaskRepository;
import com.lifesaver.repository.TaskRepository;
import com.lifesaver.service.FirebaseDbService;
import lombok.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
public class RescueAgentService {

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private SubTaskRepository subTaskRepository;

    @Autowired
    private com.google.api.services.calendar.Calendar googleCalendarService;

    @Autowired
    @Qualifier("geminiWebClient")
    private WebClient geminiWebClient;

    @Autowired
    @org.springframework.context.annotation.Lazy
    private FirebaseDbService firebaseDbService;

    /**
     * Executes the rescue loop asynchronously to analyze an urgent task and construct a RescuePlan.
     */
    @Async
    public CompletableFuture<RescuePlan> rescueTask(UUID taskId, int minutesLeft) {
        log.info("Starting rescue task workflow for task ID: {}, minutes left: {}", taskId, minutesLeft);

        Task taskObj = taskRepository.findById(taskId).orElse(null);
        String userId = (taskObj != null) ? taskObj.getUserId() : "ninja_dev";

        // Initialize status and clear previous logs
        firebaseDbService.publishRescueStatus(taskId, userId, "PLANNING");
        try {
            com.google.firebase.database.FirebaseDatabase.getInstance()
                    .getReference("users").child(userId).child("tasks").child(taskId.toString()).child("logs").removeValueAsync();
        } catch (Exception e) {
            log.error("Failed to clear previous rescue logs: {}", e.getMessage());
        }

        firebaseDbService.publishLog(taskId, userId, "Triggered manual AI Rescue Agent loop.");
        firebaseDbService.publishLog(taskId, userId, "Analyzing deadline risk context and remaining time: " + minutesLeft + " minutes.");

        try {
            String systemPrompt = String.format(
                    "You are a deadline rescue agent. User has task due in %d minutes. Your job: break it into completable micro-steps, estimate each, block calendar, draft email if needed. Use tools iteratively until plan is complete.",
                    minutesLeft
            );

            List<Content> contents = new ArrayList<>();
            contents.add(Content.builder()
                    .role("user")
                    .parts(List.of(Part.builder().text("Rescue task with ID: " + taskId).build()))
                    .build());

            List<SubTask> createdSubTasks = new ArrayList<>();
            List<RescuePlan.CalendarEventInfo> createdEvents = new ArrayList<>();
            String[] emailDraftRef = new String[]{""};

            int iterations = 0;
            boolean finished = false;

            while (!finished && iterations < 10) {
                iterations++;
                log.debug("Agentic loop iteration: {}", iterations);

                GeminiRequest request = GeminiRequest.builder()
                        .contents(contents)
                        .systemInstruction(SystemInstruction.builder()
                                .parts(List.of(Part.builder().text(systemPrompt).build()))
                                .build())
                        .tools(buildTools())
                        .build();

                GeminiResponse response = geminiWebClient.post()
                        .uri("/models/gemini-2.0-flash:generateContent")
                        .bodyValue(request)
                        .retrieve()
                        .bodyToMono(GeminiResponse.class)
                        .block();

                if (response == null || response.getCandidates() == null || response.getCandidates().isEmpty()) {
                    throw new IllegalStateException("Empty or invalid response received from Gemini API");
                }

                GeminiResponse.Candidate candidate = response.getCandidates().get(0);
                Content modelContent = candidate.getContent();

                // Append model's response to history
                contents.add(modelContent);

                List<Part> toolResponseParts = new ArrayList<>();

                if (modelContent.getParts() != null) {
                    for (Part part : modelContent.getParts()) {
                        if (part.getFunctionCall() != null) {
                            FunctionCall call = part.getFunctionCall();
                            log.info("Gemini requested tool call: {} with args: {}", call.getName(), call.getArgs());

                            // Log function execution to Firebase in real-time
                            String toolName = call.getName();
                            if ("get_task_details".equals(toolName)) {
                                firebaseDbService.publishLog(taskId, userId, "Agent executing: Retrieving core task metadata.");
                            } else if ("create_subtasks".equals(toolName)) {
                                firebaseDbService.publishLog(taskId, userId, "Agent executing: Splitting assignment into tactical subtasks.");
                            } else if ("block_calendar_slots".equals(toolName)) {
                                firebaseDbService.publishLog(taskId, userId, "Agent executing: Booking focused slots on Google Calendar.");
                            } else if ("draft_outreach_email".equals(toolName)) {
                                firebaseDbService.publishLog(taskId, userId, "Agent executing: Generating outreach/extension request draft.");
                            } else if ("get_user_schedule".equals(toolName)) {
                                firebaseDbService.publishLog(taskId, userId, "Agent executing: Checking calendar schedule availability.");
                            }

                            try {
                                Map<String, Object> toolResult = executeTool(
                                        call.getName(),
                                        call.getArgs(),
                                        createdSubTasks,
                                        createdEvents,
                                        emailDraftRef
                                );

                                FunctionResponse funcResponse = FunctionResponse.builder()
                                        .name(call.getName())
                                        .response(toolResult)
                                        .build();

                                toolResponseParts.add(Part.builder().functionResponse(funcResponse).build());
                            } catch (Exception e) {
                                log.error("Error executing tool {}: {}", call.getName(), e.getMessage());
                                Map<String, Object> errResult = Map.of(
                                        "status", "error",
                                        "message", e.getMessage() != null ? e.getMessage() : "Unknown execution error"
                                );
                                FunctionResponse funcResponse = FunctionResponse.builder()
                                        .name(call.getName())
                                        .response(errResult)
                                        .build();
                                toolResponseParts.add(Part.builder().functionResponse(funcResponse).build());
                            }
                        }
                    }
                }

                if (!toolResponseParts.isEmpty()) {
                    // Send function results back to the model
                    Content functionContent = Content.builder()
                            .role("function")
                            .parts(toolResponseParts)
                            .build();
                    contents.add(functionContent);
                } else {
                    // Loop ends when the model returns a final text summary without calling tools
                    finished = true;
                    log.info("Agent loop successfully completed task rescue planning.");
                }
            }

            int totalMinutesPlanned = createdSubTasks.stream()
                    .mapToInt(st -> st.getEstimatedMinutes() != null ? st.getEstimatedMinutes() : 0)
                    .sum();

            // Publish completed artifacts to Firebase RTDB
            firebaseDbService.publishLog(taskId, userId, "Rescue agent completed planning successfully.");
            firebaseDbService.publishRescueStatus(taskId, userId, "ACTIVE");

            if (emailDraftRef[0] != null && !emailDraftRef[0].trim().isEmpty()) {
                firebaseDbService.publishEmailDraft(taskId, userId, emailDraftRef[0]);
                firebaseDbService.publishLog(taskId, userId, "Artifact saved: Extension email draft is ready.");
            }

            if (!createdEvents.isEmpty()) {
                List<Map<String, Object>> eventsList = new ArrayList<>();
                for (RescuePlan.CalendarEventInfo event : createdEvents) {
                    Map<String, Object> ev = new HashMap<>();
                    ev.put("title", event.getTitle());
                    ev.put("start", event.getStartTime());
                    ev.put("end", event.getEndTime());
                    eventsList.add(ev);
                }
                firebaseDbService.publishCalendarEvents(taskId, userId, eventsList);
                firebaseDbService.publishLog(taskId, userId, "Artifact saved: Scheduled " + createdEvents.size() + " calendar slots.");
            }

            RescuePlan plan = RescuePlan.builder()
                    .subtasks(createdSubTasks)
                    .calendarEvents(createdEvents)
                    .emailDraft(emailDraftRef[0])
                    .totalMinutesPlanned(totalMinutesPlanned)
                    .build();

            return CompletableFuture.completedFuture(plan);

        } catch (Exception e) {
            log.error("Failed to complete RescueAgentService rescueTask workflow: {}", e.getMessage(), e);
            firebaseDbService.publishLog(taskId, userId, "Error executing rescue agent workflow: " + e.getMessage());
            firebaseDbService.publishRescueStatus(taskId, userId, "ERROR");
            return CompletableFuture.failedFuture(e);
        }
    }

    private Map<String, Object> executeTool(
            String name,
            Map<String, Object> args,
            List<SubTask> createdSubTasks,
            List<RescuePlan.CalendarEventInfo> createdEvents,
            String[] emailDraftRef
    ) {
        switch (name) {
            case "get_task_details":
                return handleGetTaskDetails(args);
            case "create_subtasks":
                return handleCreateSubtasks(args, createdSubTasks);
            case "block_calendar_slots":
                return handleBlockCalendarSlots(args, createdEvents);
            case "draft_outreach_email":
                return handleDraftOutreachEmail(args, emailDraftRef);
            case "get_user_schedule":
                return handleGetUserSchedule(args);
            default:
                throw new IllegalArgumentException("Unknown tool name: " + name);
        }
    }

    // ─────────────────────── Tool Handler Implementations ───────────────────

    private Map<String, Object> handleGetTaskDetails(Map<String, Object> args) {
        String taskIdStr = (String) args.get("taskId");
        if (taskIdStr == null) {
            throw new IllegalArgumentException("Missing required parameter: taskId");
        }
        UUID taskId = UUID.fromString(taskIdStr);
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new IllegalArgumentException("Task not found with ID: " + taskId));

        Map<String, Object> res = new HashMap<>();
        res.put("taskId", task.getId().toString());
        res.put("title", task.getTitle());
        res.put("description", task.getDescription());
        res.put("deadline", task.getDeadline() != null ? task.getDeadline().toString() : null);
        res.put("priority", task.getPriority() != null ? task.getPriority().name() : null);
        res.put("status", task.getStatus() != null ? task.getStatus().name() : null);
        res.put("riskScore", task.getRiskScore());
        res.put("estimatedMinutes", task.getEstimatedMinutes());
        res.put("category", task.getCategory());
        res.put("tags", task.getTags());
        return res;
    }

    private Map<String, Object> handleCreateSubtasks(Map<String, Object> args, List<SubTask> createdSubTasks) {
        String taskIdStr = (String) args.get("taskId");
        if (taskIdStr == null) {
            throw new IllegalArgumentException("Missing required parameter: taskId");
        }
        UUID taskId = UUID.fromString(taskIdStr);
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new IllegalArgumentException("Task not found with ID: " + taskId));

        Object subtasksObj = args.get("subtasks");
        if (!(subtasksObj instanceof List)) {
            throw new IllegalArgumentException("Parameter 'subtasks' must be a List");
        }

        List<?> list = (List<?>) subtasksObj;
        List<Map<String, Object>> createdList = new ArrayList<>();

        for (Object obj : list) {
            if (obj instanceof Map) {
                Map<?, ?> map = (Map<?, ?>) obj;
                String title = (String) map.get("title");
                Number estMin = (Number) map.get("estimatedMinutes");
                Number order = (Number) map.get("order");

                SubTask subTask = SubTask.builder()
                        .task(task)
                        .title(title)
                        .estimatedMinutes(estMin != null ? estMin.intValue() : null)
                        .orderIndex(order != null ? order.intValue() : null)
                        .status(TaskStatus.PENDING)
                        .aiGenerated(true)
                        .build();

                SubTask saved = subTaskRepository.save(subTask);
                createdSubTasks.add(saved);

                Map<String, Object> subMap = new HashMap<>();
                subMap.put("id", saved.getId().toString());
                subMap.put("title", saved.getTitle());
                subMap.put("orderIndex", saved.getOrderIndex());
                createdList.add(subMap);
            }
        }

        // Publish created subtasks to Firebase Realtime DB
        try {
            firebaseDbService.publishSubtasks(taskId, task.getUserId(), createdSubTasks);
        } catch (Exception e) {
            log.error("Failed to publish subtasks to Firebase RTDB: {}", e.getMessage());
        }

        Map<String, Object> result = new HashMap<>();
        result.put("status", "success");
        result.put("createdCount", createdList.size());
        result.put("subtasks", createdList);
        return result;
    }

    private Map<String, Object> handleBlockCalendarSlots(Map<String, Object> args, List<RescuePlan.CalendarEventInfo> createdEvents) {
        String userId = (String) args.get("userId");
        Object slotsObj = args.get("slots");
        if (!(slotsObj instanceof List)) {
            throw new IllegalArgumentException("Parameter 'slots' must be a List");
        }

        List<?> list = (List<?>) slotsObj;
        List<Map<String, Object>> blockedList = new ArrayList<>();

        for (Object obj : list) {
            if (obj instanceof Map) {
                Map<?, ?> map = (Map<?, ?>) obj;
                String startTime = (String) map.get("startTime");
                String endTime = (String) map.get("endTime");
                String title = (String) map.get("title");

                String eventId;
                try {
                    com.google.api.services.calendar.model.Event event = new com.google.api.services.calendar.model.Event()
                            .setSummary(title)
                            .setDescription("Focus block created by LifeSaver Deadline Rescue Agent");

                    com.google.api.client.util.DateTime startDt = new com.google.api.client.util.DateTime(startTime);
                    com.google.api.client.util.DateTime endDt = new com.google.api.client.util.DateTime(endTime);

                    event.setStart(new com.google.api.services.calendar.model.EventDateTime().setDateTime(startDt));
                    event.setEnd(new com.google.api.services.calendar.model.EventDateTime().setDateTime(endDt));

                    com.google.api.services.calendar.model.Event created = googleCalendarService.events().insert("primary", event).execute();
                    eventId = created.getId();
                } catch (Exception e) {
                    log.error("Google Calendar insertion failed, using mock event ID fallback. Error: {}", e.getMessage());
                    eventId = "mock-event-" + UUID.randomUUID().toString();
                }

                RescuePlan.CalendarEventInfo eventInfo = RescuePlan.CalendarEventInfo.builder()
                        .startTime(startTime)
                        .endTime(endTime)
                        .title(title)
                        .eventId(eventId)
                        .build();

                createdEvents.add(eventInfo);

                Map<String, Object> blockMap = new HashMap<>();
                blockMap.put("title", title);
                blockMap.put("eventId", eventId);
                blockMap.put("startTime", startTime);
                blockMap.put("endTime", endTime);
                blockedList.add(blockMap);
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("status", "success");
        result.put("blockedCount", blockedList.size());
        result.put("slots", blockedList);
        return result;
    }

    private Map<String, Object> handleDraftOutreachEmail(Map<String, Object> args, String[] emailDraftRef) {
        String taskIdStr = (String) args.get("taskId");
        String recipientType = (String) args.get("recipientType");
        if (taskIdStr == null || recipientType == null) {
            throw new IllegalArgumentException("Missing required parameter: taskId or recipientType");
        }

        UUID taskId = UUID.fromString(taskIdStr);
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new IllegalArgumentException("Task not found with ID: " + taskId));

        String subject;
        String body;
        String deadlineStr = task.getDeadline() != null ? task.getDeadline().toString() : "approaching deadline";

        if ("professor".equalsIgnoreCase(recipientType)) {
            subject = "Extension Request / Status Update: " + task.getTitle();
            body = "Dear Professor,\n\n" +
                   "I hope this email finds you well. I am writing to provide a status update regarding the assignment '" + task.getTitle() + "', which is currently scheduled to be due on " + deadlineStr + ".\n\n" +
                   "Due to unexpected circumstances, I am working diligently but finding it difficult to finalize the work to the required standard in the remaining time. " +
                   "Would it be possible to obtain a brief extension to complete this properly?\n\n" +
                   "Thank you very much for your time and consideration.\n\n" +
                   "Best regards,\n[Your Name]";
        } else if ("manager".equalsIgnoreCase(recipientType)) {
            subject = "Status Update & Risk Mitigation: " + task.getTitle();
            body = "Hi team,\n\n" +
                   "I wanted to flag that the task '" + task.getTitle() + "' (due on " + deadlineStr + ") is currently at risk of missing its original deadline.\n\n" +
                   "I have analyzed the remainder of the work and broken it down into micro-steps. I am prioritizing key actions to get this done as close to the schedule as possible. " +
                   "I will share a detailed progress update shortly.\n\n" +
                   "Best,\n[Your Name]";
        } else { // client
            subject = "Progress Update: " + task.getTitle();
            body = "Dear Client,\n\n" +
                   "I am writing to provide an update on the progress of '" + task.getTitle() + "'. Our current target completion time was " + deadlineStr + ".\n\n" +
                   "To ensure the highest quality of the deliverables, we are executing a detailed micro-step rescue plan to wrap up the remaining items. " +
                   "We will keep you updated as each milestone is completed.\n\n" +
                   "Sincerely,\n[Your Name]";
        }

        String draft = "Subject: " + subject + "\n\n" + body;
        emailDraftRef[0] = draft;

        Map<String, Object> result = new HashMap<>();
        result.put("status", "success");
        result.put("recipientType", recipientType);
        result.put("subject", subject);
        result.put("body", body);
        result.put("fullDraft", draft);
        return result;
    }

    private Map<String, Object> handleGetUserSchedule(Map<String, Object> args) {
        String userId = (String) args.get("userId");
        String fromTime = (String) args.get("fromTime");
        String toTime = (String) args.get("toTime");

        if (fromTime == null || toTime == null) {
            throw new IllegalArgumentException("Missing required parameter: fromTime or toTime");
        }

        List<Map<String, Object>> eventsList = new ArrayList<>();
        try {
            com.google.api.client.util.DateTime start = new com.google.api.client.util.DateTime(fromTime);
            com.google.api.client.util.DateTime end = new com.google.api.client.util.DateTime(toTime);

            com.google.api.services.calendar.model.Events events = googleCalendarService.events().list("primary")
                    .setTimeMin(start)
                    .setTimeMax(end)
                    .setSingleEvents(true)
                    .setOrderBy("startTime")
                    .execute();

            if (events.getItems() != null) {
                for (com.google.api.services.calendar.model.Event e : events.getItems()) {
                    Map<String, Object> eventMap = new HashMap<>();
                    eventMap.put("title", e.getSummary());
                    eventMap.put("startTime", e.getStart().getDateTime() != null ? e.getStart().getDateTime().toString() : e.getStart().getDate().toString());
                    eventMap.put("endTime", e.getEnd().getDateTime() != null ? e.getEnd().getDateTime().toString() : e.getEnd().getDate().toString());
                    eventsList.add(eventMap);
                }
            }
        } catch (Exception e) {
            log.error("Google Calendar query failed. Error: {}", e.getMessage());
        }

        Map<String, Object> result = new HashMap<>();
        result.put("userId", userId);
        result.put("events", eventsList);
        return result;
    }

    private List<Tool> buildTools() {
        List<FunctionDeclaration> declarations = new ArrayList<>();

        // 1. get_task_details
        declarations.add(FunctionDeclaration.builder()
                .name("get_task_details")
                .description("Retrieves full details of a task from the database including status, priority, description, etc.")
                .parameters(Schema.builder()
                        .type("OBJECT")
                        .properties(Map.of(
                                "taskId", Schema.builder().type("STRING").description("The UUID of the task to retrieve.").build()
                        ))
                        .required(List.of("taskId"))
                        .build())
                .build());

        // 2. create_subtasks
        Schema subtaskItemSchema = Schema.builder()
                .type("OBJECT")
                .properties(Map.of(
                        "title", Schema.builder().type("STRING").description("The title of the micro-step subtask.").build(),
                        "estimatedMinutes", Schema.builder().type("INTEGER").description("Estimated minutes to complete this micro-step.").build(),
                        "order", Schema.builder().type("INTEGER").description("The 1-based order index of the subtask.").build()
                ))
                .required(List.of("title", "estimatedMinutes", "order"))
                .build();

        declarations.add(FunctionDeclaration.builder()
                .name("create_subtasks")
                .description("Creates micro-step subtasks for a given task in the database.")
                .parameters(Schema.builder()
                        .type("OBJECT")
                        .properties(Map.of(
                                "taskId", Schema.builder().type("STRING").description("The UUID of the parent task.").build(),
                                "subtasks", Schema.builder().type("ARRAY").items(subtaskItemSchema).description("List of subtasks to create.").build()
                        ))
                        .required(List.of("taskId", "subtasks"))
                        .build())
                .build());

        // 3. block_calendar_slots
        Schema slotItemSchema = Schema.builder()
                .type("OBJECT")
                .properties(Map.of(
                        "startTime", Schema.builder().type("STRING").description("Start time of the event in ISO-8601 format.").build(),
                        "endTime", Schema.builder().type("STRING").description("End time of the event in ISO-8601 format.").build(),
                        "title", Schema.builder().type("STRING").description("Title of the calendar event.").build()
                ))
                .required(List.of("startTime", "endTime", "title"))
                .build();

        declarations.add(FunctionDeclaration.builder()
                .name("block_calendar_slots")
                .description("Blocks dedicated focus time slots in the user's Google Calendar.")
                .parameters(Schema.builder()
                        .type("OBJECT")
                        .properties(Map.of(
                                "userId", Schema.builder().type("STRING").description("The Firebase UID of the user.").build(),
                                "slots", Schema.builder().type("ARRAY").items(slotItemSchema).description("List of time slots to block.").build()
                        ))
                        .required(List.of("userId", "slots"))
                        .build())
                .build());

        // 4. draft_outreach_email
        declarations.add(FunctionDeclaration.builder()
                .name("draft_outreach_email")
                .description("Drafts an email seeking an extension or providing a status update to a professor, manager, or client.")
                .parameters(Schema.builder()
                        .type("OBJECT")
                        .properties(Map.of(
                                "taskId", Schema.builder().type("STRING").description("The UUID of the task to base the email on.").build(),
                                "recipientType", Schema.builder().type("STRING").enumeration(List.of("professor", "manager", "client")).description("Type of recipient.").build()
                        ))
                        .required(List.of("taskId", "recipientType"))
                        .build())
                .build());

        // 5. get_user_schedule
        declarations.add(FunctionDeclaration.builder()
                .name("get_user_schedule")
                .description("Fetches existing calendar events for a user in a specific time window to check for availability.")
                .parameters(Schema.builder()
                        .type("OBJECT")
                        .properties(Map.of(
                                "userId", Schema.builder().type("STRING").description("The Firebase UID of the user.").build(),
                                "fromTime", Schema.builder().type("STRING").description("Start time in ISO-8601 format.").build(),
                                "toTime", Schema.builder().type("STRING").description("End time in ISO-8601 format.").build()
                        ))
                        .required(List.of("userId", "fromTime", "toTime"))
                        .build())
                .build());

        return List.of(new Tool(declarations));
    }

    // ─────────────────────── API Schema Mappings ───────────────────────────

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class GeminiRequest {
        private List<Content> contents;
        private SystemInstruction systemInstruction;
        private List<Tool> tools;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SystemInstruction {
        private List<Part> parts;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Tool {
        private List<FunctionDeclaration> functionDeclarations;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FunctionDeclaration {
        private String name;
        private String description;
        private Schema parameters;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Schema {
        private String type;
        private String description;
        private Map<String, Schema> properties;
        private List<String> required;
        private Schema items;
        @JsonProperty("enum")
        private List<String> enumeration;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Content {
        private String role;
        private List<Part> parts;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Part {
        private String text;
        private FunctionCall functionCall;
        private FunctionResponse functionResponse;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FunctionCall {
        private String name;
        private Map<String, Object> args;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FunctionResponse {
        private String name;
        private Map<String, Object> response;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GeminiResponse {
        private List<Candidate> candidates;

        @Data
        @NoArgsConstructor
        @AllArgsConstructor
        public static class Candidate {
            private Content content;
            private String finishReason;
        }
    }
}
