package com.lifesaver.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifesaver.agent.RescueAgentService;
import com.lifesaver.model.DeadlinePrediction;
import com.lifesaver.model.SubTask;
import com.lifesaver.model.Task;
import com.lifesaver.model.TaskAnalytics;
import com.lifesaver.model.enums.TaskStatus;
import com.lifesaver.repository.DeadlinePredictionRepository;
import com.lifesaver.repository.SubTaskRepository;
import com.lifesaver.repository.TaskAnalyticsRepository;
import com.lifesaver.repository.TaskRepository;
import lombok.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class DeadlinePredictorService {

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private SubTaskRepository subTaskRepository;

    @Autowired
    private TaskAnalyticsRepository taskAnalyticsRepository;

    @Autowired
    private DeadlinePredictionRepository deadlinePredictionRepository;

    @Autowired
    private RescueAgentService rescueAgentService;

    @Autowired
    private com.google.api.services.calendar.Calendar googleCalendarService;

    @Autowired
    @Qualifier("geminiWebClient")
    private WebClient geminiWebClient;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * Assesses the risk of missing a task's deadline, saves the result,
     * and triggers the rescue agent automatically if needed.
     */
    public DeadlinePrediction predictDeadlineRisk(UUID taskId) {
        log.info("Assessing deadline risk for task ID: {}", taskId);

        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new IllegalArgumentException("Task not found with ID: " + taskId));

        // Calculate time remaining
        long minutesLeft = 0;
        if (task.getDeadline() != null) {
            minutesLeft = Duration.between(LocalDateTime.now(), task.getDeadline()).toMinutes();
            if (minutesLeft < 0) {
                minutesLeft = 0;
            }
        }

        // Subtasks progress
        List<SubTask> subtasks = subTaskRepository.findByTaskId(taskId);
        long totalSubtasks = subtasks.size();
        long completedSubtasks = subtasks.stream()
                .filter(st -> st.getStatus() == TaskStatus.COMPLETED)
                .count();

        // Historical completion rate and procrastination pattern
        double historicalRate = 75.0;
        String worstDay = "Sunday";
        List<TaskAnalytics> analyticsList = taskAnalyticsRepository.findByUserId(task.getUserId());

        if (!analyticsList.isEmpty()) {
            historicalRate = analyticsList.stream()
                    .mapToDouble(a -> a.getCompletionRate() * 100.0)
                    .average()
                    .orElse(75.0);

            // Group by day to find peak procrastination score
            Map<Integer, List<TaskAnalytics>> groupedByDay = analyticsList.stream()
                    .collect(Collectors.groupingBy(TaskAnalytics::getDayOfWeek));

            int worstDayNum = 1;
            double maxScore = -1.0;

            for (Map.Entry<Integer, List<TaskAnalytics>> entry : groupedByDay.entrySet()) {
                double avgScore = entry.getValue().stream()
                        .mapToDouble(TaskAnalytics::getProcrastinationScore)
                        .average()
                        .orElse(0.0);
                if (avgScore > maxScore) {
                    maxScore = avgScore;
                    worstDayNum = entry.getKey();
                }
            }

            try {
                worstDay = java.time.DayOfWeek.of(worstDayNum).getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH);
            } catch (Exception e) {
                worstDay = "Sunday";
            }
        } else {
            // Fallback: use database tasks completion rate
            List<Task> userTasks = taskRepository.findByUserId(task.getUserId());
            long total = userTasks.size();
            if (total > 0) {
                long completed = userTasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
                historicalRate = ((double) completed / total) * 100.0;
            }
        }

        // Current calendar load
        int calendarEvents = 0;
        try {
            LocalDateTime startOfDay = LocalDateTime.now().with(java.time.LocalTime.MIN);
            LocalDateTime endOfDay = LocalDateTime.now().with(java.time.LocalTime.MAX);

            com.google.api.client.util.DateTime start = new com.google.api.client.util.DateTime(startOfDay.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli());
            com.google.api.client.util.DateTime end = new com.google.api.client.util.DateTime(endOfDay.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli());

            com.google.api.services.calendar.model.Events events = googleCalendarService.events().list("primary")
                    .setTimeMin(start)
                    .setTimeMax(end)
                    .setSingleEvents(true)
                    .execute();

            if (events.getItems() != null) {
                calendarEvents = events.getItems().size();
            }
        } catch (Exception e) {
            log.error("Google Calendar API call failed during deadline risk assessment. Error: {}", e.getMessage());
            calendarEvents = 2; // Default fallback mock value
        }

        // Compose prompt dynamically
        String prompt = String.format(
                "You are a productivity analyst. Given this data, predict if the user will complete the task on time.\n\n" +
                "Task: %s\n" +
                "Deadline: %s (%d minutes remaining)\n" +
                "Estimated effort: %d minutes\n" +
                "Current progress: %d/%d subtasks done\n" +
                "User's historical on-time rate for similar tasks: %.1f%%\n" +
                "User's procrastination pattern: tends to delay on %s afternoons\n" +
                "Current calendar load: %d meetings today\n\n" +
                "Respond ONLY in JSON: {\n" +
                "  \"willMakeIt\": boolean,\n" +
                "  \"confidencePercent\": number,\n" +
                "  \"riskLevel\": \"CRITICAL\"|\"HIGH\"|\"MEDIUM\"|\"LOW\",\n" +
                "  \"mainBlockers\": string[],\n" +
                "  \"recommendation\": string,\n" +
                "  \"rescueNeeded\": boolean\n" +
                "}",
                task.getTitle(),
                task.getDeadline() != null ? task.getDeadline().toString() : "No deadline",
                minutesLeft,
                task.getEstimatedMinutes() != null ? task.getEstimatedMinutes() : 0,
                completedSubtasks,
                totalSubtasks,
                historicalRate,
                worstDay,
                calendarEvents
        );

        log.debug("Compiled Gemini prompt for task prediction: {}", prompt);

        try {
            GeminiRequest req = GeminiRequest.builder()
                    .contents(List.of(Content.builder()
                            .role("user")
                            .parts(List.of(Part.builder().text(prompt).build()))
                            .build()))
                    .generationConfig(GenerationConfig.builder()
                            .responseMimeType("application/json")
                            .build())
                    .build();

            GeminiResponse geminiResponse = geminiWebClient.post()
                    .uri("/models/gemini-2.0-flash:generateContent")
                    .bodyValue(req)
                    .retrieve()
                    .bodyToMono(GeminiResponse.class)
                    .block();

            if (geminiResponse == null || geminiResponse.getCandidates() == null || geminiResponse.getCandidates().isEmpty()) {
                throw new IllegalStateException("Empty or invalid response received from Gemini API");
            }

            String jsonText = geminiResponse.getCandidates().get(0).getContent().getParts().get(0).getText();
            log.info("Received JSON response from Gemini API: {}", jsonText);

            PredictionResult result = objectMapper.readValue(jsonText, PredictionResult.class);

            DeadlinePrediction prediction = DeadlinePrediction.builder()
                    .taskId(taskId)
                    .willMakeIt(result.isWillMakeIt())
                    .confidencePercent(result.getConfidencePercent())
                    .riskLevel(result.getRiskLevel())
                    .mainBlockers(result.getMainBlockers() != null ? result.getMainBlockers() : new ArrayList<>())
                    .recommendation(result.getRecommendation())
                    .rescueNeeded(result.isRescueNeeded())
                    .build();

            DeadlinePrediction saved = deadlinePredictionRepository.save(prediction);

            if (saved.isRescueNeeded()) {
                log.info("Risk assessment concluded rescueNeeded = true for task ID: {}. Launching RescueAgentService asynchronously.", taskId);
                rescueAgentService.rescueTask(taskId, (int) minutesLeft);
            }

            return saved;

        } catch (Exception e) {
            log.error("Failed to execute risk predictor for task ID: {}. Error: {}", taskId, e.getMessage(), e);
            throw new RuntimeException("Risk assessment failed: " + e.getMessage(), e);
        }
    }

    // ─────────────────────── API Schema Mappings ───────────────────────────

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GeminiRequest {
        private List<Content> contents;
        private GenerationConfig generationConfig;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Content {
        private String role;
        private List<Part> parts;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Part {
        private String text;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GenerationConfig {
        private String responseMimeType;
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
        }
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PredictionResult {
        private boolean willMakeIt;
        private double confidencePercent;
        private String riskLevel;
        private List<String> mainBlockers;
        private String recommendation;
        private boolean rescueNeeded;
    }
}
