package com.lifesaver.controller;

import com.lifesaver.model.Task;
import com.lifesaver.service.VoiceService;
import com.lifesaver.service.VoiceService.ParsedTask;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import com.lifesaver.agent.RescueAgentService;
import java.util.UUID;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * REST controller for the Voice Task Dump feature.
 *
 * <ul>
 *   <li>{@code POST /voice/transcribe}   – accept a plain-text transcript from the browser
 *       Web Speech API, run Gemini extraction, return parsed tasks for user confirmation.</li>
 *   <li>{@code POST /voice/upload}       – accept a raw audio file, transcribe via
 *       Google Cloud Speech-to-Text, then run Gemini extraction.</li>
 *   <li>{@code POST /voice/confirm}      – persist confirmed tasks for a user.</li>
 * </ul>
 */
@Slf4j
@Validated
@RestController
@RequestMapping("/voice")
public class VoiceController {

    @Autowired
    private VoiceService voiceService;

    @Autowired
    private RescueAgentService rescueAgentService;

    @Autowired
    private com.lifesaver.service.SmartNotificationService smartNotificationService;

    // ─────────────────────────────────────────────────────────────────────────
    // Request/Response DTOs
    // ─────────────────────────────────────────────────────────────────────────

    /** Body for POST /voice/transcribe */
    @Data
    public static class TranscriptRequest {
        @NotBlank(message = "transcript must not be blank")
        private String transcript;
    }

    /** Body for POST /voice/confirm */
    @Data
    public static class ConfirmRequest {
        @NotBlank(message = "userId must not be blank")
        private String userId;
        private List<ParsedTask> tasks;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Endpoints
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Accepts a text transcript from the browser (Web Speech API).
     * Returns a list of AI-extracted tasks for the user to review before saving.
     *
     * @param body  {@link TranscriptRequest} containing the transcript string
     * @return 200 OK with list of {@link ParsedTask}
     */
    @PostMapping(value = "/transcribe", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<List<ParsedTask>> transcribeText(@RequestBody @Validated TranscriptRequest body) {
        log.info("POST /voice/transcribe – transcript length: {}", body.getTranscript().length());
        List<ParsedTask> parsed = voiceService.parseTranscript(body.getTranscript());
        return ResponseEntity.ok(parsed);
    }

    /**
     * Accepts a multipart audio file (WAV / FLAC / LINEAR16).
     * Transcribes via Google Cloud Speech-to-Text, then extracts tasks via Gemini.
     *
     * @param file         uploaded audio file
     * @param sampleRateHz sample rate (default 16000 Hz)
     * @return 200 OK with list of {@link ParsedTask}
     */
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<List<ParsedTask>> uploadAudio(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "sampleRateHz", defaultValue = "16000") int sampleRateHz
    ) throws IOException {
        log.info("POST /voice/upload – file: {}, size: {} bytes, sampleRate: {} Hz",
                file.getOriginalFilename(), file.getSize(), sampleRateHz);

        if (file.isEmpty()) {
            return ResponseEntity.badRequest().build();
        }

        List<ParsedTask> parsed = voiceService.transcribeAndParse(file.getBytes(), sampleRateHz);
        return ResponseEntity.ok(parsed);
    }

    /**
     * Confirms and persists the user-approved task list to the database.
     *
     * @param body {@link ConfirmRequest} with userId and confirmed task list
     * @return 200 OK with saved task IDs and summary
     */
    @PostMapping(value = "/confirm", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> confirm(@RequestBody @Validated ConfirmRequest body) {
        log.info("POST /voice/confirm – userId: {}, tasks: {}", body.getUserId(),
                body.getTasks() != null ? body.getTasks().size() : 0);

        if (body.getTasks() == null || body.getTasks().isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "No tasks provided for confirmation"));
        }

        List<Task> saved = voiceService.confirmAndSave(body.getTasks(), body.getUserId());

        return ResponseEntity.ok(Map.of(
                "savedCount", saved.size(),
                "taskIds", saved.stream().map(t -> t.getId().toString()).toList(),
                "message", saved.size() + " task(s) saved from voice dump"
        ));
    }

    /**
     * Triggers manual rescue workflow for a critical task using the RescueAgentService.
     */
    @PostMapping("/rescue/{taskId}")
    public ResponseEntity<Map<String, Object>> manualRescue(@PathVariable UUID taskId) {
        log.info("POST /voice/rescue/{} – triggering manual AI rescue agent workflow", taskId);
        // Start the async rescueTask planning workflow (45 minutes countdown)
        rescueAgentService.rescueTask(taskId, 45);
        return ResponseEntity.ok(Map.of(
                "status", "initiated",
                "message", "AI rescue planning workflow started successfully in the background"
        ));
    }

    /**
     * Triggers a mock test notification via WhatsApp/Email based on stored settings.
     */
    @PostMapping("/notification/test")
    public ResponseEntity<Map<String, Object>> testNotification(@RequestParam String userId, @RequestParam String message) {
        log.info("POST /voice/notification/test – triggering test WhatsApp/Email notification for user: {}", userId);
        smartNotificationService.processNotificationReminders(userId, message);
        return ResponseEntity.ok(Map.of(
                "status", "success",
                "message", "Test notification triggered successfully. Check logs or notification history!"
        ));
    }
}
