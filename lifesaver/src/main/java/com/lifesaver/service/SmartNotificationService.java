package com.lifesaver.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.Notification;
import com.lifesaver.agent.RescueAgentService;
import com.lifesaver.model.Task;
import com.lifesaver.model.TaskAnalytics;
import com.lifesaver.model.enums.TaskStatus;
import com.lifesaver.repository.TaskAnalyticsRepository;
import com.lifesaver.repository.TaskRepository;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class SmartNotificationService {

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private TaskAnalyticsRepository taskAnalyticsRepository;

    @Autowired
    @Lazy
    private RescueAgentService rescueAgentService;

    @Autowired
    @Qualifier("geminiWebClient")
    private WebClient geminiWebClient;

    @Autowired
    private ObjectMapper objectMapper;

    @org.springframework.beans.factory.annotation.Value("${twilio.account.sid:}")
    private String twilioAccountSid;

    @org.springframework.beans.factory.annotation.Value("${twilio.auth.token:}")
    private String twilioAuthToken;

    @org.springframework.beans.factory.annotation.Value("${twilio.whatsapp.from:}")
    private String twilioWhatsappFrom;

    @Scheduled(fixedRate = 900000) // every 15 minutes
    public void checkAndNotify() {
        log.info("Running SmartNotificationService checkAndNotify task...");
        List<Task> pendingTasks = taskRepository.findByStatus(TaskStatus.PENDING);
        if (pendingTasks.isEmpty()) {
            log.info("No pending tasks found. Skipping notifications.");
            return;
        }

        // Group tasks by user
        Map<String, List<Task>> userTasksMap = pendingTasks.stream()
                .collect(Collectors.groupingBy(Task::getUserId));

        for (Map.Entry<String, List<Task>> entry : userTasksMap.entrySet()) {
            String userId = entry.getKey();
            List<Task> tasks = entry.getValue();

            // Find procrastination pattern for user
            String pattern = getProcrastinationPattern(userId);

            for (Task task : tasks) {
                if (task.getDeadline() == null) continue;

                long minutesLeft = Duration.between(LocalDateTime.now(), task.getDeadline()).toMinutes();
                if (minutesLeft <= 0) {
                    log.info("Task {} is already past its deadline. Skipping nudge.", task.getTitle());
                    continue;
                }

                // 3. Build Gemini prompt
                String prompt = String.format(
                        "Given user context, generate a personalized notification nudge.\n" +
                        "Task: %s, due in %d minutes\n" +
                        "User pattern: tends to procrastinate on %s\n" +
                        "Current time: %s\n\n" +
                        "Generate response ONLY as JSON (no markdown wrapper): {\"message\": \"string\", \"urgency\": \"gentle\"|\"firm\"|\"urgent\", \"includeRescueOffer\": boolean}",
                        task.getTitle(), minutesLeft, pattern, LocalDateTime.now().toString()
                );

                try {
                    NudgeResponse nudge = callGeminiForNudge(prompt);
                    if (nudge != null) {
                        log.info("Generated nudge for task '{}': urgency={}, includeRescue={}",
                                task.getTitle(), nudge.getUrgency(), nudge.isIncludeRescueOffer());

                        // 4. Send FCM notification
                        sendFcmNotification(userId, task, nudge);

                        // Send WhatsApp/Email reminders based on stored user preferences
                        processNotificationReminders(userId, nudge.getMessage());

                        // 5. For urgency='urgent': trigger RescueAgentService
                        if ("urgent".equalsIgnoreCase(nudge.getUrgency())) {
                            log.warn("Urgent nudge generated for task '{}'. Launching RescueAgentService.", task.getTitle());
                            rescueAgentService.rescueTask(task.getId(), (int) minutesLeft);
                        }
                    }
                } catch (Exception e) {
                    log.error("Failed to generate/send nudge for task {}: {}", task.getTitle(), e.getMessage(), e);
                }
            }
        }
    }

    public void processNotificationReminders(String userId, String message) {
        log.info("Checking notification preferences for user ID: {}", userId);
        try {
            com.google.firebase.database.DatabaseReference settingsRef = 
                com.google.firebase.database.FirebaseDatabase.getInstance()
                    .getReference("users")
                    .child(userId)
                    .child("settings");

            java.util.concurrent.CompletableFuture<com.google.firebase.database.DataSnapshot> future = new java.util.concurrent.CompletableFuture<>();
            settingsRef.addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                @Override
                public void onDataChange(com.google.firebase.database.DataSnapshot snapshot) {
                    future.complete(snapshot);
                }
                @Override
                public void onCancelled(com.google.firebase.database.DatabaseError error) {
                    future.completeExceptionally(error.toException());
                }
            });

            // Set a 4-second timeout to avoid locking up thread in case Firebase is slow
            com.google.firebase.database.DataSnapshot settingsSnap = future.get(4, java.util.concurrent.TimeUnit.SECONDS);
            if (settingsSnap.exists()) {
                Boolean whatsappEnabled = settingsSnap.child("whatsappEnabled").getValue(Boolean.class);
                Boolean emailEnabled = settingsSnap.child("emailEnabled").getValue(Boolean.class);
                String phone = settingsSnap.child("phone").getValue(String.class);
                String email = settingsSnap.child("email").getValue(String.class);

                log.info("Settings found - whatsappEnabled: {}, emailEnabled: {}, phone: {}, email: {}", 
                        whatsappEnabled, emailEnabled, phone, email);

                if (Boolean.TRUE.equals(whatsappEnabled) && phone != null && !phone.trim().isEmpty()) {
                    log.info("[WHATSAPP REMINDER LOG] Sent WhatsApp to {}: {}", phone, message);
                    sendTwilioWhatsAppMessage(phone, message);
                    com.google.firebase.database.FirebaseDatabase.getInstance()
                        .getReference("users")
                        .child(userId)
                        .child("notifications")
                        .push()
                        .setValueAsync(java.util.Map.of(
                            "type", "WHATSAPP",
                            "recipient", phone,
                            "text", message,
                            "time", java.time.LocalDateTime.now().toString()
                        ));
                }

                if (Boolean.TRUE.equals(emailEnabled) && email != null && !email.trim().isEmpty()) {
                    log.info("[EMAIL REMINDER LOG] Sent Email to {}: {}", email, message);
                    com.google.firebase.database.FirebaseDatabase.getInstance()
                        .getReference("users")
                        .child(userId)
                        .child("notifications")
                        .push()
                        .setValueAsync(java.util.Map.of(
                            "type", "EMAIL",
                            "recipient", email,
                            "text", message,
                            "time", java.time.LocalDateTime.now().toString()
                        ));
                }
            } else {
                log.info("No notification settings found for user: {}. Skipping WhatsApp/Email reminders.", userId);
            }
        } catch (Exception e) {
            log.error("Failed to fetch notification preferences from Firebase: {}", e.getMessage());
        }
    }

    private void sendTwilioWhatsAppMessage(String toPhone, String messageText) {
        String accountSid = System.getenv("TWILIO_ACCOUNT_SID");
        if (accountSid == null || accountSid.trim().isEmpty()) {
            accountSid = this.twilioAccountSid;
        }
        String authToken = System.getenv("TWILIO_AUTH_TOKEN");
        if (authToken == null || authToken.trim().isEmpty()) {
            authToken = this.twilioAuthToken;
        }
        String fromPhone = System.getenv("TWILIO_WHATSAPP_FROM");
        if (fromPhone == null || fromPhone.trim().isEmpty()) {
            fromPhone = this.twilioWhatsappFrom;
        }
        if (fromPhone == null || fromPhone.trim().isEmpty()) {
            fromPhone = "+14155238886"; // default Twilio sandbox number
        }

        if (accountSid == null || accountSid.trim().isEmpty() || authToken == null || authToken.trim().isEmpty()) {
            log.warn("Twilio credentials not fully configured in environment (.env). WhatsApp notification simulation active.");
            return;
        }

        String to = toPhone.startsWith("whatsapp:") ? toPhone : "whatsapp:" + toPhone;
        String from = fromPhone.startsWith("whatsapp:") ? fromPhone : "whatsapp:" + fromPhone;

        log.info("Attempting to send real WhatsApp message via Twilio from {} to {}", from, to);

        try {
            String url = "https://api.twilio.com/2010-04-01/Accounts/" + accountSid + "/Messages.json";
            String formData = "To=" + java.net.URLEncoder.encode(to, "UTF-8") +
                              "&From=" + java.net.URLEncoder.encode(from, "UTF-8") +
                              "&Body=" + java.net.URLEncoder.encode(messageText, "UTF-8");

            java.net.http.HttpClient client = java.net.http.HttpClient.newHttpClient();
            String authHeader = "Basic " + Base64.getEncoder().encodeToString((accountSid + ":" + authToken).getBytes());
            java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create(url))
                    .header("Authorization", authHeader)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(java.net.http.HttpRequest.BodyPublishers.ofString(formData))
                    .build();

            java.net.http.HttpResponse<String> response = client.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                log.info("WhatsApp successfully sent! Twilio Response: {}", response.body());
            } else {
                log.error("Twilio API returned error code {}: {}", response.statusCode(), response.body());
            }
        } catch (Exception e) {
            log.error("Failed to send WhatsApp message via Twilio: {}", e.getMessage(), e);
        }
    }

    private String getProcrastinationPattern(String userId) {
        List<TaskAnalytics> analytics = taskAnalyticsRepository.findByUserId(userId);
        if (analytics.isEmpty()) {
            return "afternoons";
        }

        TaskAnalytics worst = analytics.stream()
                .max(Comparator.comparingDouble(TaskAnalytics::getProcrastinationScore))
                .orElse(null);

        if (worst == null) {
            return "afternoons";
        }

        String day = java.time.DayOfWeek.of(worst.getDayOfWeek())
                .getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH) + "s";
        String timeOfDay = worst.getHourOfDay() < 12 ? "mornings" : (worst.getHourOfDay() < 17 ? "afternoons" : "evenings");
        return day + " " + timeOfDay;
    }

    private NudgeResponse callGeminiForNudge(String prompt) {
        GeminiRequest req = GeminiRequest.builder()
                .contents(List.of(Content.builder()
                        .role("user")
                        .parts(List.of(Part.builder().text(prompt).build()))
                        .build()))
                .generationConfig(GenerationConfig.builder()
                        .responseMimeType("application/json")
                        .build())
                .build();

        try {
            GeminiResponse geminiResponse = geminiWebClient.post()
                    .uri("/models/gemini-2.0-flash:generateContent")
                    .bodyValue(req)
                    .retrieve()
                    .bodyToMono(GeminiResponse.class)
                    .block();

            if (geminiResponse == null || geminiResponse.getCandidates() == null || geminiResponse.getCandidates().isEmpty()) {
                throw new IllegalStateException("Empty response from Gemini");
            }

            String jsonText = geminiResponse.getCandidates().get(0).getContent().getParts().get(0).getText().trim();
            // Remove markdown code blocks if any
            if (jsonText.startsWith("```")) {
                int start = jsonText.indexOf("{");
                int end = jsonText.lastIndexOf("}");
                if (start != -1 && end != -1) {
                    jsonText = jsonText.substring(start, end + 1);
                }
            }
            return objectMapper.readValue(jsonText, NudgeResponse.class);
        } catch (Exception e) {
            log.error("Gemini call for nudge failed: {}", e.getMessage());
            return null;
        }
    }

    private void sendFcmNotification(String userId, Task task, NudgeResponse nudge) {
        try {
            Notification notification = Notification.builder()
                    .setTitle("LifeSaver deadline nudge!")
                    .setBody(nudge.getMessage())
                    .build();

            Message fcmMessage = Message.builder()
                    .setTopic("user-" + userId)
                    .setNotification(notification)
                    .putData("taskId", task.getId().toString())
                    .putData("urgency", nudge.getUrgency())
                    .putData("includeRescueOffer", String.valueOf(nudge.isIncludeRescueOffer()))
                    .build();

            String messageId = FirebaseMessaging.getInstance().send(fcmMessage);
            log.info("Successfully sent FCM notification to user topic: user-{}. Message ID: {}", userId, messageId);
        } catch (Exception e) {
            log.error("Failed to send FCM notification via Firebase Admin SDK: {}", e.getMessage());
        }
    }

    // ─────────────────────── DTOs ───────────────────────────

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NudgeResponse {
        private String message;
        private String urgency; // 'gentle' | 'firm' | 'urgent'
        private boolean includeRescueOffer;
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    static class GeminiRequest {
        private List<Content> contents;
        private GenerationConfig generationConfig;
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    static class Content {
        private String role;
        private List<Part> parts;
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    static class Part {
        private String text;
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    static class GenerationConfig {
        private String responseMimeType;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    static class GeminiResponse {
        private List<Candidate> candidates;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    static class Candidate {
        private Content content;
    }
}
