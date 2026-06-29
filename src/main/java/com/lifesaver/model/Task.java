package com.lifesaver.model;

import com.lifesaver.model.enums.Priority;
import com.lifesaver.model.enums.TaskStatus;
import jakarta.persistence.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Core task entity representing a user's productivity task.
 * Risk score and analytics are updated by the AI scheduling engine.
 */
@Entity
@Table(
    name = "tasks",
    indexes = {
        @Index(name = "idx_tasks_user_id",     columnList = "user_id"),
        @Index(name = "idx_tasks_status",       columnList = "status"),
        @Index(name = "idx_tasks_deadline",     columnList = "deadline"),
        @Index(name = "idx_tasks_user_status",  columnList = "user_id, status")
    }
)
@EntityListeners(AuditingEntityListener.class)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Task {

    // ─────────────────────── Identity ───────────────────────

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    /** Firebase UID of the task owner */
    @NotBlank
    @Column(name = "user_id", nullable = false)
    private String userId;

    // ─────────────────────── Core Fields ────────────────────

    @NotBlank
    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "deadline")
    private LocalDateTime deadline;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false, length = 20)
    private Priority priority;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private TaskStatus status = TaskStatus.PENDING;

    // ─────────────────────── AI / Scheduling ────────────────

    /**
     * AI-computed risk score (0 = safe, 10 = imminent miss).
     * Updated by the Gemini scheduling engine on each analysis run.
     */
    @Min(0) @Max(10)
    @Column(name = "risk_score", nullable = false)
    @Builder.Default
    private int riskScore = 0;

    @Column(name = "estimated_minutes")
    private Integer estimatedMinutes;

    // ─────────────────────── Classification ─────────────────

    @Column(name = "category", length = 100)
    private String category;

    /**
     * Free-form tags stored as a comma-delimited string in a single column.
     * Converted via {@link TagsConverter}.
     */
    @Convert(converter = TagsConverter.class)
    @Column(name = "tags", columnDefinition = "TEXT")
    @Builder.Default
    private List<String> tags = new ArrayList<>();

    // ─────────────────────── Integrations ───────────────────

    /** Google Calendar event ID when this task has been synced */
    @Column(name = "calendar_event_id")
    private String calendarEventId;

    // ─────────────────────── Audit ──────────────────────────

    @CreatedDate
    @Column(name = "created_at", updatable = false, nullable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    // ─────────────────────── Relations ──────────────────────

    @OneToMany(mappedBy = "task", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<SubTask> subTasks = new ArrayList<>();
}
