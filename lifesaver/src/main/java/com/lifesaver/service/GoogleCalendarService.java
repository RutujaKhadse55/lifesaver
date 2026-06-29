package com.lifesaver.service;

import com.google.api.client.auth.oauth2.Credential;
import com.google.api.client.auth.oauth2.TokenResponse;
import com.google.api.client.auth.oauth2.TokenResponseException;
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeFlow;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.HttpTransport;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.util.DateTime;
import com.google.api.client.util.store.AbstractDataStoreFactory;
import com.google.api.client.util.store.DataStore;
import com.google.api.client.auth.oauth2.StoredCredential;
import com.google.api.services.calendar.Calendar;
import com.google.api.services.calendar.CalendarScopes;
import com.google.api.services.calendar.model.Event;
import com.google.api.services.calendar.model.EventDateTime;
import com.google.api.services.calendar.model.EventReminder;
import com.google.api.services.calendar.model.Events;
import com.lifesaver.exception.GoogleReauthRequiredException;
import com.lifesaver.model.GoogleOAuthToken;
import com.lifesaver.model.Task;
import com.lifesaver.model.TaskAnalytics;
import com.lifesaver.model.enums.TaskStatus;
import com.lifesaver.repository.GoogleOAuthTokenRepository;
import com.lifesaver.repository.TaskAnalyticsRepository;
import com.lifesaver.repository.TaskRepository;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service("userGoogleCalendarService")
public class GoogleCalendarService {

    private final HttpTransport httpTransport;
    private final JsonFactory jsonFactory;
    private final GoogleAuthorizationCodeFlow flow;
    private final String applicationName;

    private final GoogleOAuthTokenRepository tokenRepository;
    private final TaskRepository taskRepository;
    private final TaskAnalyticsRepository analyticsRepository;

    public GoogleCalendarService(
            @Value("${google.calendar.client-id:your-client-id}") String clientId,
            @Value("${google.calendar.client-secret:your-client-secret}") String clientSecret,
            @Value("${google.calendar.application-name:LifeSaver}") String applicationName,
            GoogleOAuthTokenRepository tokenRepository,
            TaskRepository taskRepository,
            TaskAnalyticsRepository analyticsRepository) {

        this.applicationName = applicationName;
        this.tokenRepository = tokenRepository;
        this.taskRepository = taskRepository;
        this.analyticsRepository = analyticsRepository;
        this.jsonFactory = GsonFactory.getDefaultInstance();

        try {
            this.httpTransport = GoogleNetHttpTransport.newTrustedTransport();
            this.flow = new GoogleAuthorizationCodeFlow.Builder(
                    httpTransport,
                    jsonFactory,
                    clientId,
                    clientSecret,
                    List.of(CalendarScopes.CALENDAR_READONLY, CalendarScopes.CALENDAR_EVENTS)
            )
            .setDataStoreFactory(new DbDataStoreFactory(tokenRepository))
            .setAccessType("offline")
            .setApprovalPrompt("force")
            .build();
            log.info("GoogleAuthorizationCodeFlow successfully initialized with custom DB DataStore.");
        } catch (Exception e) {
            log.error("Failed to initialize Google Calendar transport or flow", e);
            throw new RuntimeException("Google Calendar Service initialization failed", e);
        }
    }

    // ─────────────────────── OAuth2 Flow Actions ───────────────────────

    public String getAuthorizationUrl(String userId, String redirectUri) {
        return flow.newAuthorizationUrl()
                .setRedirectUri(redirectUri)
                .setState(userId)
                .build();
    }

    public void handleCallback(String userId, String code, String redirectUri) throws IOException {
        try {
            TokenResponse response = flow.newTokenRequest(code)
                    .setRedirectUri(redirectUri)
                    .execute();
            flow.createAndStoreCredential(response, userId);
            log.info("OAuth2 credential successfully stored for user: {}", userId);
        } catch (TokenResponseException e) {
            log.error("Token exchange failed: {}", e.getMessage());
            throw new GoogleReauthRequiredException("Failed to exchange authorization code: " + e.getMessage(), e);
        }
    }

    // ─────────────────────── Calendar Operations ───────────────────────

    @Cacheable(value = "calendarEvents", key = "#userId + '_' + #startDate.toString() + '_' + #endDate.toString()")
    public List<CalendarEvent> getEventsForDateRange(String userId, LocalDateTime startDate, LocalDateTime endDate) {
        log.info("Fetching calendar events for user: {} from {} to {} (Cache Miss)", userId, startDate, endDate);
        
        return executeCalendarCall(userId, () -> {
            Calendar client = getCalendarClient(userId);
            DateTime min = new DateTime(startDate.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
            DateTime max = new DateTime(endDate.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());

            Events events = client.events().list("primary")
                    .setTimeMin(min)
                    .setTimeMax(max)
                    .setSingleEvents(true)
                    .setOrderBy("startTime")
                    .execute();

            List<CalendarEvent> result = new ArrayList<>();
            if (events.getItems() != null) {
                for (Event event : events.getItems()) {
                    result.add(CalendarEvent.builder()
                            .id(event.getId())
                            .summary(event.getSummary())
                            .start(toLocalDateTime(event.getStart()))
                            .end(toLocalDateTime(event.getEnd()))
                            .build());
                }
            }
            return result;
        });
    }

    public String blockFocusTime(String userId, String taskTitle, LocalDateTime startDateTime, LocalDateTime endDateTime) {
        log.info("Blocking focus time for user: {}, task: {} from {} to {}", userId, taskTitle, startDateTime, endDateTime);

        return executeCalendarCall(userId, () -> {
            Calendar client = getCalendarClient(userId);
            
            Event event = new Event()
                    .setSummary("🎯 Focus: " + taskTitle)
                    .setDescription("Dedicated focus block created by LifeSaver");

            DateTime start = new DateTime(startDateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
            DateTime end = new DateTime(endDateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());

            event.setStart(new EventDateTime().setDateTime(start));
            event.setEnd(new EventDateTime().setDateTime(end));
            event.setColorId("6"); // tangerine

            EventReminder reminder = new EventReminder()
                    .setMethod("popup")
                    .setMinutes(15);
            event.setReminders(new Event.Reminders()
                    .setUseDefault(false)
                    .setOverrides(List.of(reminder)));

            Event created = client.events().insert("primary", event).execute();
            String eventId = created.getId();

            // Link event ID to matching Task
            try {
                List<Task> userTasks = taskRepository.findByUserId(userId);
                userTasks.stream()
                        .filter(t -> t.getTitle().equalsIgnoreCase(taskTitle))
                        .filter(t -> t.getStatus() != TaskStatus.COMPLETED)
                        .findFirst()
                        .or(() -> userTasks.stream().filter(t -> t.getTitle().equalsIgnoreCase(taskTitle)).findFirst())
                        .ifPresent(task -> {
                            task.setCalendarEventId(eventId);
                            taskRepository.save(task);
                            log.info("Successfully associated event ID {} with task ID {}", eventId, task.getId());
                        });
            } catch (Exception e) {
                log.warn("Failed to associate calendar event with task in database", e);
            }

            return eventId;
        });
    }

    public List<SlotOption> findOptimalSlots(String userId, int durationMinutes, LocalDateTime beforeDeadline) {
        LocalDateTime now = LocalDateTime.now();
        log.info("Finding optimal focus slots for user: {} (duration: {} mins, before deadline: {})", userId, durationMinutes, beforeDeadline);

        if (beforeDeadline.isBefore(now)) {
            return Collections.emptyList();
        }

        // 1. Fetch busy intervals (events) in the window
        List<CalendarEvent> events = getEventsForDateRange(userId, now, beforeDeadline);

        // 2. Merge overlapping busy intervals
        List<Interval> busy = new ArrayList<>();
        for (CalendarEvent e : events) {
            LocalDateTime start = e.getStart();
            LocalDateTime end = e.getEnd();
            if (start == null || end == null) continue;
            
            // Adjust bounds to search window
            if (start.isBefore(now)) start = now;
            if (end.isAfter(beforeDeadline)) end = beforeDeadline;
            
            if (start.isBefore(end)) {
                busy.add(new Interval(start, end));
            }
        }
        
        List<Interval> mergedBusy = new ArrayList<>();
        if (!busy.isEmpty()) {
            busy.sort(Comparator.comparing(Interval::getStart));
            Interval current = busy.get(0);
            for (int i = 1; i < busy.size(); i++) {
                Interval next = busy.get(i);
                if (!next.getStart().isAfter(current.getEnd())) {
                    if (next.getEnd().isAfter(current.getEnd())) {
                        current = new Interval(current.getStart(), next.getEnd());
                    }
                } else {
                    mergedBusy.add(current);
                    current = next;
                }
            }
            mergedBusy.add(current);
        }

        // 3. Find gaps (free intervals) between busy intervals
        List<Interval> gaps = new ArrayList<>();
        LocalDateTime tempStart = now;
        for (Interval b : mergedBusy) {
            if (tempStart.plusMinutes(durationMinutes).isBefore(b.getStart()) || tempStart.plusMinutes(durationMinutes).isEqual(b.getStart())) {
                gaps.add(new Interval(tempStart, b.getStart()));
            }
            if (b.getEnd().isAfter(tempStart)) {
                tempStart = b.getEnd();
            }
        }
        if (tempStart.plusMinutes(durationMinutes).isBefore(beforeDeadline) || tempStart.plusMinutes(durationMinutes).isEqual(beforeDeadline)) {
            gaps.add(new Interval(tempStart, beforeDeadline));
        }

        // 4. Generate candidate slots of durationMinutes starting on 30-minute marks
        List<Interval> candidates = new ArrayList<>();
        for (Interval gap : gaps) {
            LocalDateTime slotStart = gap.getStart();
            int minute = slotStart.getMinute();
            if (minute > 0 && minute < 30) {
                slotStart = slotStart.withMinute(30).withSecond(0).withNano(0);
            } else if (minute > 30) {
                slotStart = slotStart.plusHours(1).withMinute(0).withSecond(0).withNano(0);
            } else {
                slotStart = slotStart.withSecond(0).withNano(0);
            }

            while (slotStart.plusMinutes(durationMinutes).isBefore(gap.getEnd()) || slotStart.plusMinutes(durationMinutes).isEqual(gap.getEnd())) {
                candidates.add(new Interval(slotStart, slotStart.plusMinutes(durationMinutes)));
                slotStart = slotStart.plusMinutes(30);
            }
        }

        if (candidates.isEmpty()) {
            return Collections.emptyList();
        }

        // 5. Fetch user productivity analytics
        List<TaskAnalytics> analyticsList = analyticsRepository.findByUserId(userId);
        Map<String, TaskAnalytics> analyticsMap = analyticsList.stream()
                .collect(Collectors.toMap(
                        a -> a.getDayOfWeek() + "-" + a.getHourOfDay(),
                        a -> a,
                        (a1, a2) -> a1
                ));

        // 6. Score candidate slots based on analytics
        List<SlotOption> scoredSlots = new ArrayList<>();
        for (Interval candidate : candidates) {
            double totalCompletion = 0.0;
            double totalProcrastination = 0.0;
            int hoursCount = 0;

            LocalDateTime currentHourTime = candidate.getStart();
            LocalDateTime slotEnd = candidate.getEnd();
            LocalDateTime hourCursor = currentHourTime.withMinute(0).withSecond(0).withNano(0);
            while (hourCursor.isBefore(slotEnd)) {
                int day = hourCursor.getDayOfWeek().getValue(); // 1 = Monday, 7 = Sunday
                int hour = hourCursor.getHour();
                String key = day + "-" + hour;
                
                TaskAnalytics a = analyticsMap.get(key);
                if (a != null) {
                    totalCompletion += a.getCompletionRate();
                    totalProcrastination += a.getProcrastinationScore();
                } else {
                    totalCompletion += 0.5; // Default neutral completion rate
                    totalProcrastination += 0.5; // Default neutral procrastination score
                }
                hoursCount++;
                hourCursor = hourCursor.plusHours(1);
            }

            double avgCompletion = hoursCount > 0 ? totalCompletion / hoursCount : 0.5;
            double avgProcrastination = hoursCount > 0 ? totalProcrastination / hoursCount : 0.5;
            double score = avgCompletion - 0.5 * avgProcrastination;

            scoredSlots.add(SlotOption.builder()
                    .start(candidate.getStart())
                    .end(candidate.getEnd())
                    .score(score)
                    .build());
        }

        // 7. Sort by score (descending) and start time (ascending), returning top 3
        return scoredSlots.stream()
                .sorted(Comparator.comparing(SlotOption::getScore).reversed()
                        .thenComparing(SlotOption::getStart))
                .limit(3)
                .collect(Collectors.toList());
    }

    // ─────────────────────── Internal Helpers ───────────────────────────

    private Calendar getCalendarClient(String userId) throws IOException {
        Credential credential = flow.loadCredential(userId);
        if (credential == null) {
            throw new GoogleReauthRequiredException("No credentials found for user: " + userId);
        }
        return new Calendar.Builder(httpTransport, jsonFactory, credential)
                .setApplicationName(applicationName)
                .build();
    }

    private LocalDateTime toLocalDateTime(EventDateTime edt) {
        if (edt == null) return null;
        DateTime dt = edt.getDateTime();
        if (dt == null) {
            dt = edt.getDate(); // All-day events
        }
        if (dt == null) return null;
        return LocalDateTime.ofInstant(
                Instant.ofEpochMilli(dt.getValue()),
                ZoneId.systemDefault()
        );
    }

    @FunctionalInterface
    private interface CalendarCallable<T> {
        T call() throws IOException;
    }

    private <T> T executeCalendarCall(String userId, CalendarCallable<T> callable) {
        try {
            return callable.call();
        } catch (TokenResponseException e) {
            log.warn("Token refresh failed (TokenResponseException) for user {}: {}", userId, e.getMessage());
            tokenRepository.deleteById(userId);
            throw new GoogleReauthRequiredException("Google Calendar re-authorization required: " + e.getMessage(), e);
        } catch (GoogleJsonResponseException e) {
            if (e.getStatusCode() == 401 || e.getStatusCode() == 403) {
                log.warn("Google API returned unauthorized/forbidden ({}) for user {}: {}", e.getStatusCode(), userId, e.getMessage());
                tokenRepository.deleteById(userId);
                throw new GoogleReauthRequiredException("Google Calendar re-authorization required: " + e.getMessage(), e);
            }
            log.error("Google Calendar API returned error for user {}: {}", userId, e.getMessage());
            throw new RuntimeException("Google Calendar API error: " + e.getMessage(), e);
        } catch (IOException e) {
            if (e.getMessage() != null && (e.getMessage().contains("invalid_grant") || e.getMessage().contains("token expired"))) {
                log.warn("Token refresh failed (IOException) for user {}: {}", userId, e.getMessage());
                tokenRepository.deleteById(userId);
                throw new GoogleReauthRequiredException("Google Calendar re-authorization required: " + e.getMessage(), e);
            }
            log.error("Google Calendar API connection failed for user {}: {}", userId, e.getMessage());
            throw new RuntimeException("Google Calendar API connection failed", e);
        }
    }

    // ─────────────────────── Inner Helper Models ───────────────────────────

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CalendarEvent implements Serializable {
        private static final long serialVersionUID = 1L;
        private String id;
        private String summary;
        private LocalDateTime start;
        private LocalDateTime end;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SlotOption implements Serializable {
        private static final long serialVersionUID = 1L;
        private LocalDateTime start;
        private LocalDateTime end;
        private double score;
    }

    @Data
    @AllArgsConstructor
    private static class Interval {
        private LocalDateTime start;
        private LocalDateTime end;
    }

    // ─────────────────────── DB DataStore Implementations ──────────────────

    private static class DbDataStoreFactory extends AbstractDataStoreFactory {
        private final GoogleOAuthTokenRepository tokenRepository;

        public DbDataStoreFactory(GoogleOAuthTokenRepository tokenRepository) {
            this.tokenRepository = tokenRepository;
        }

        @SuppressWarnings("unchecked")
        @Override
        protected <V extends Serializable> DataStore<V> createDataStore(String id) throws IOException {
            if (StoredCredential.DEFAULT_DATA_STORE_ID.equals(id)) {
                return (DataStore<V>) new DbCredentialDataStore(this, id, tokenRepository);
            }
            throw new IllegalArgumentException("Unsupported data store ID: " + id);
        }
    }

    private static class DbCredentialDataStore implements DataStore<StoredCredential> {
        private final DbDataStoreFactory factory;
        private final String id;
        private final GoogleOAuthTokenRepository tokenRepository;

        public DbCredentialDataStore(DbDataStoreFactory factory, String id, GoogleOAuthTokenRepository tokenRepository) {
            this.factory = factory;
            this.id = id;
            this.tokenRepository = tokenRepository;
        }

        @Override
        public DbDataStoreFactory getDataStoreFactory() {
            return factory;
        }

        @Override
        public String getId() {
            return id;
        }

        @Override
        public int size() throws IOException {
            return (int) tokenRepository.count();
        }

        @Override
        public boolean isEmpty() throws IOException {
            return tokenRepository.count() == 0;
        }

        @Override
        public boolean containsKey(String key) throws IOException {
            return key != null && tokenRepository.existsById(key);
        }

        @Override
        public boolean containsValue(StoredCredential value) throws IOException {
            if (value == null) return false;
            return tokenRepository.findAll().stream()
                    .anyMatch(t -> Objects.equals(t.getAccessToken(), value.getAccessToken()));
        }

        @Override
        public Set<String> keySet() throws IOException {
            return tokenRepository.findAll().stream()
                    .map(GoogleOAuthToken::getUserId)
                    .collect(Collectors.toSet());
        }

        @Override
        public Collection<StoredCredential> values() throws IOException {
            return tokenRepository.findAll().stream()
                    .map(this::toStoredCredential)
                    .collect(Collectors.toList());
        }

        @Override
        public StoredCredential get(String key) throws IOException {
            if (key == null) return null;
            return tokenRepository.findById(key)
                    .map(this::toStoredCredential)
                    .orElse(null);
        }

        @Override
        public DataStore<StoredCredential> set(String key, StoredCredential value) throws IOException {
            if (key == null || value == null) return this;
            GoogleOAuthToken token = tokenRepository.findById(key)
                    .orElse(new GoogleOAuthToken());
            token.setUserId(key);
            token.setAccessToken(value.getAccessToken());
            token.setRefreshToken(value.getRefreshToken());
            token.setExpirationTimeMilliseconds(value.getExpirationTimeMilliseconds());
            token.setUpdatedAt(LocalDateTime.now());
            tokenRepository.save(token);
            return this;
        }

        @Override
        public DataStore<StoredCredential> clear() throws IOException {
            tokenRepository.deleteAll();
            return this;
        }

        @Override
        public DataStore<StoredCredential> delete(String key) throws IOException {
            if (key != null) {
                tokenRepository.deleteById(key);
            }
            return this;
        }

        private StoredCredential toStoredCredential(GoogleOAuthToken token) {
            StoredCredential sc = new StoredCredential();
            sc.setAccessToken(token.getAccessToken());
            sc.setRefreshToken(token.getRefreshToken());
            sc.setExpirationTimeMilliseconds(token.getExpirationTimeMilliseconds());
            return sc;
        }
    }
}
