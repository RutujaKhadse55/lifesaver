package com.lifesaver.service;

import com.google.api.client.auth.oauth2.TokenResponseException;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.lifesaver.exception.GoogleReauthRequiredException;
import com.lifesaver.model.AesEncryptor;
import com.lifesaver.model.GoogleOAuthToken;
import com.lifesaver.model.Task;
import com.lifesaver.model.TaskAnalytics;
import com.lifesaver.model.enums.TaskStatus;
import com.lifesaver.repository.GoogleOAuthTokenRepository;
import com.lifesaver.repository.TaskAnalyticsRepository;
import com.lifesaver.repository.TaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.IOException;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class GoogleCalendarServiceTest {

    private GoogleOAuthTokenRepository tokenRepository;
    private TaskRepository taskRepository;
    private TaskAnalyticsRepository analyticsRepository;
    private GoogleCalendarService service;

    @BeforeEach
    void setUp() {
        tokenRepository = mock(GoogleOAuthTokenRepository.class);
        taskRepository = mock(TaskRepository.class);
        analyticsRepository = mock(TaskAnalyticsRepository.class);

        service = new GoogleCalendarService(
                "dummy-client-id",
                "dummy-client-secret",
                "LifeSaver",
                tokenRepository,
                taskRepository,
                analyticsRepository
        );
    }

    // ─────────────────────── 1. Encryption Tests ───────────────────────

    @Test
    void testAesEncryptionDecryption() {
        AesEncryptor encryptor = new AesEncryptor();
        encryptor.setSecretKey("LifeSaverSecKey1"); // 16-character key

        String original = "ya29.a0AfH6SMDI...";
        String encrypted = encryptor.convertToDatabaseColumn(original);
        
        assertNotNull(encrypted);
        assertNotEquals(original, encrypted);

        String decrypted = encryptor.convertToEntityAttribute(encrypted);
        assertEquals(original, decrypted);
    }

    @Test
    void testAesEncryptionDecryptionWithNull() {
        AesEncryptor encryptor = new AesEncryptor();
        encryptor.setSecretKey("LifeSaverSecKey1");

        assertNull(encryptor.convertToDatabaseColumn(null));
        assertNull(encryptor.convertToEntityAttribute(null));
    }

    // ─────────────────────── 2. Slot Finding Tests ───────────────────────

    @Test
    void testFindOptimalSlots_NoBusyEvents() {
        String userId = "user123";
        // Round baseline to current hour to make test slot alignment deterministic
        LocalDateTime now = LocalDateTime.now().withMinute(0).withSecond(0).withNano(0);
        LocalDateTime deadline = now.plusHours(4); // 4 hours window
        int duration = 60; // 1 hour focus task

        GoogleCalendarService spyService = spy(service);
        doReturn(Collections.emptyList()).when(spyService).getEventsForDateRange(eq(userId), any(), any());

        // Dynamic hours based on current time
        int currentDayOfWeek = now.getDayOfWeek().getValue();
        int nextHour = now.plusHours(1).getHour();
        int nextNextHour = now.plusHours(2).getHour();

        // Mock analytics: high completion rate in the next hour
        List<TaskAnalytics> mockAnalytics = new ArrayList<>();
        mockAnalytics.add(TaskAnalytics.builder()
                .dayOfWeek(currentDayOfWeek)
                .hourOfDay(nextHour)
                .completionRate(0.9)
                .procrastinationScore(0.1)
                .build());
        mockAnalytics.add(TaskAnalytics.builder()
                .dayOfWeek(currentDayOfWeek)
                .hourOfDay(nextNextHour)
                .completionRate(0.4)
                .procrastinationScore(0.8)
                .build());

        when(analyticsRepository.findByUserId(userId)).thenReturn(mockAnalytics);

        List<GoogleCalendarService.SlotOption> slots = spyService.findOptimalSlots(userId, duration, deadline);
        
        assertNotNull(slots);
        assertFalse(slots.isEmpty());
        assertTrue(slots.size() <= 3); // Max 3 slots

        // Slot with highest score should be first (now + 1 hour)
        assertEquals(now.plusHours(1), slots.get(0).getStart());
        assertEquals(now.plusHours(2), slots.get(0).getEnd());
        assertTrue(slots.get(0).getScore() > slots.get(1).getScore());
    }

    @Test
    void testFindOptimalSlots_WithBusyEvents() {
        String userId = "user123";
        LocalDateTime now = LocalDateTime.now().withMinute(0).withSecond(0).withNano(0);
        LocalDateTime deadline = now.plusHours(4);
        int duration = 60;

        // Mock busy event in the next hour (now + 1 hour to now + 2 hours)
        List<GoogleCalendarService.CalendarEvent> busyEvents = List.of(
                GoogleCalendarService.CalendarEvent.builder()
                        .id("event1")
                        .summary("Meeting")
                        .start(now.plusHours(1))
                        .end(now.plusHours(2))
                        .build()
        );

        GoogleCalendarService spyService = spy(service);
        doReturn(busyEvents).when(spyService).getEventsForDateRange(eq(userId), any(), any());
        when(analyticsRepository.findByUserId(userId)).thenReturn(Collections.emptyList()); // Neutral analytics

        List<GoogleCalendarService.SlotOption> slots = spyService.findOptimalSlots(userId, duration, deadline);

        // Gaps should be: 
        // Gap 1: 10:00 - 11:00 (fits 1 hour slot: 10:00 - 11:00)
        // Gap 2: 12:00 - 14:00 (fits 1 hour slots: 12:00 - 13:00, 12:30 - 13:30, 13:00 - 14:00)
        // No slots should overlap with 11:00 - 12:00!
        assertNotNull(slots);
        for (GoogleCalendarService.SlotOption slot : slots) {
            // Assert no slot overlaps with the busy period [11:00, 12:00]
            assertFalse(slot.getStart().isBefore(now.plusHours(2)) && slot.getEnd().isAfter(now.plusHours(1)));
        }
    }
}
