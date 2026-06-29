package com.lifesaver.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.cloud.speech.v1.*;
import com.google.protobuf.ByteString;
import com.lifesaver.model.Task;
import com.lifesaver.model.enums.Priority;
import com.lifesaver.model.enums.TaskStatus;
import com.lifesaver.repository.TaskRepository;
import lombok.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * VoiceService – handles two modes:
 * <ol>
 *   <li><b>Text transcript</b>: received directly from the browser Web Speech API.</li>
 *   <li><b>Audio bytes</b>: transcribed via Google Cloud Speech-to-Text, then parsed.</li>
 * </ol>
 * Both paths funnel the resulting text into Gemini to extract structured task data.
 */
@Slf4j
@Service
public class VoiceService {

    // ─── Gemini prompt template ───────────────────────────────────────────────
    private static final String GEMINI_EXTRACTION_PROMPT =
            "Extract all tasks from this voice note. For each task identify: title, deadline (absolute or relative like 'tomorrow 5pm'), estimated duration, priority keywords.\n"
            + "Voice note: \"%s\"\n"
            + "Respond ONLY in JSON array: [{\"title\", \"deadline\", \"estimatedMinutes\", \"priority\", \"category\"}].\n"
            + "Note: Resolve any relative deadlines to absolute ISO-8601 local date-time format (e.g. YYYY-MM-DDTHH:mm:ss) using the current reference time %s.";

    @Autowired
    @Qualifier("geminiWebClient")
    private WebClient geminiWebClient;

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private ObjectMapper objectMapper;

    // ─────────────────────────────────────────────────────────────────────────
    // Public API
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Parse tasks from a plain-text transcript (e.g. from browser Web Speech API).
     *
     * @param transcript raw text
     * @return list of parsed (unsaved) tasks
     */
    public List<ParsedTask> parseTranscript(String transcript) {
        log.info("Parsing voice transcript ({} chars) via Gemini", transcript.length());
        return callGeminiExtractor(transcript);
    }

    /**
     * Transcribe raw audio bytes via Google Cloud Speech-to-Text, then parse tasks.
     *
     * @param audioBytes  raw audio content (LINEAR16 or FLAC)
     * @param sampleRateHz audio sample rate in Hz (typically 16000)
     * @return list of parsed (unsaved) tasks
     */
    public List<ParsedTask> transcribeAndParse(byte[] audioBytes, int sampleRateHz) throws IOException {
        String transcript = transcribeWithGcs(audioBytes, sampleRateHz);
        log.info("GCS Speech-to-Text produced transcript: {}", transcript);
        return callGeminiExtractor(transcript);
    }

    /**
     * Persist confirmed tasks to the database for a given user.
     *
     * @param parsedTasks tasks confirmed by the user
     * @param userId      Firebase UID of the owner
     * @return saved {@link Task} entities
     */
    public List<Task> confirmAndSave(List<ParsedTask> parsedTasks, String userId) {
        List<Task> saved = new ArrayList<>();
        for (ParsedTask pt : parsedTasks) {
            Task task = Task.builder()
                    .userId(userId)
                    .title(pt.getTitle())
                    .deadline(parseDeadline(pt.getDeadline()))
                    .estimatedMinutes(pt.getEstimatedMinutes())
                    .priority(resolvePriority(pt.getPriority()))
                    .category(pt.getCategory())
                    .status(TaskStatus.PENDING)
                    .riskScore(0)
                    .build();
            saved.add(taskRepository.save(task));
        }
        log.info("Saved {} tasks from voice dump for user {}", saved.size(), userId);
        return saved;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Private helpers
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Call Google Cloud Speech-to-Text synchronously.
     */
    private String transcribeWithGcs(byte[] audioBytes, int sampleRateHz) throws IOException {
        try (SpeechClient speechClient = SpeechClient.create()) {
            RecognitionConfig config = RecognitionConfig.newBuilder()
                    .setEncoding(RecognitionConfig.AudioEncoding.LINEAR16)
                    .setSampleRateHertz(sampleRateHz > 0 ? sampleRateHz : 16000)
                    .setLanguageCode("en-US")
                    .setEnableAutomaticPunctuation(true)
                    .setModel("latest_long")
                    .build();

            RecognitionAudio audio = RecognitionAudio.newBuilder()
                    .setContent(ByteString.copyFrom(audioBytes))
                    .build();

            RecognizeResponse response = speechClient.recognize(config, audio);
            StringBuilder sb = new StringBuilder();
            for (SpeechRecognitionResult result : response.getResultsList()) {
                sb.append(result.getAlternativesList().get(0).getTranscript()).append(' ');
            }
            String transcript = sb.toString().trim();
            if (transcript.isBlank()) {
                throw new IllegalStateException("Speech-to-Text returned an empty transcript");
            }
            return transcript;
        }
    }

    /**
     * Send a transcript to Gemini and extract a {@link ParsedTask} list.
     */
    @SuppressWarnings("unchecked")
    private List<ParsedTask> callGeminiExtractor(String transcript) {
        String today = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        String prompt = String.format(GEMINI_EXTRACTION_PROMPT, transcript, today);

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

            if (geminiResponse == null
                    || geminiResponse.getCandidates() == null
                    || geminiResponse.getCandidates().isEmpty()) {
                throw new IllegalStateException("Empty response from Gemini");
            }

            String jsonText = geminiResponse.getCandidates()
                    .get(0).getContent().getParts().get(0).getText().trim();

            // Strip markdown code fences if Gemini adds them despite instruction
            jsonText = stripMarkdownFences(jsonText);
            log.debug("Gemini task extraction JSON: {}", jsonText);

            return objectMapper.readValue(jsonText, new TypeReference<List<ParsedTask>>() {});
        } catch (Exception e) {
            log.error("Gemini task extraction failed: {}", e.getMessage(), e);
            throw new RuntimeException("Gemini extraction failed: " + e.getMessage(), e);
        }
    }

    /** Remove ```json ... ``` wrappers that Gemini sometimes adds. */
    private String stripMarkdownFences(String text) {
        Pattern fence = Pattern.compile("```(?:json)?\\s*([\\s\\S]*?)```", Pattern.DOTALL);
        Matcher m = fence.matcher(text);
        if (m.find()) {
            return m.group(1).trim();
        }
        return text;
    }

    private LocalDateTime parseDeadline(String deadline) {
        if (deadline == null || deadline.isBlank()) return null;
        try {
            return LocalDateTime.parse(deadline, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        } catch (DateTimeParseException e) {
            log.warn("Could not parse deadline '{}', using null", deadline);
            return null;
        }
    }

    private Priority resolvePriority(String raw) {
        if (raw == null) return Priority.MEDIUM;
        return switch (raw.toUpperCase()) {
            case "HIGH"   -> Priority.HIGH;
            case "LOW"    -> Priority.LOW;
            default       -> Priority.MEDIUM;
        };
    }

    // ─────────────────────────────────────────────────────────────────────────
    // DTOs / schema classes
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Represents a single task as parsed from the voice dump by Gemini.
     * Returned to the frontend for user confirmation before persisting.
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ParsedTask {
        private String title;
        private String deadline;
        private Integer estimatedMinutes;
        private String priority;
        private String category;
    }

    // ─────────── Gemini API schema wrappers ──────────────────────────────────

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

        @Data @NoArgsConstructor @AllArgsConstructor
        static class Candidate {
            private Content content;
        }
    }
}
