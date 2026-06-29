package com.lifesaver.model;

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
import java.util.UUID;

@Entity
@Table(
    name = "task_analytics",
    indexes = {
        @Index(name = "idx_task_analytics_user", columnList = "user_id"),
        @Index(name = "idx_task_analytics_user_time", columnList = "user_id, day_of_week, hour_of_day")
    }
)
@EntityListeners(AuditingEntityListener.class)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskAnalytics {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @NotBlank
    @Column(name = "user_id", nullable = false)
    private String userId;

    @Min(1) @Max(7)
    @Column(name = "day_of_week", nullable = false)
    private int dayOfWeek;

    @Min(0) @Max(23)
    @Column(name = "hour_of_day", nullable = false)
    private int hourOfDay;

    @Column(name = "completion_rate", nullable = false)
    private double completionRate;

    @Column(name = "procrastination_score", nullable = false)
    private double procrastinationScore;

    @Column(name = "sample_count", nullable = false)
    private int sampleCount;

    @CreatedDate
    @Column(name = "created_at", updatable = false, nullable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
