package com.lifesaver.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(
    name = "deadline_predictions",
    indexes = {
        @Index(name = "idx_predictions_task_id", columnList = "task_id")
    }
)
@EntityListeners(AuditingEntityListener.class)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeadlinePrediction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @NotNull
    @Column(name = "task_id", nullable = false)
    private UUID taskId;

    @Column(name = "will_make_it", nullable = false)
    private boolean willMakeIt;

    @Column(name = "confidence_percent", nullable = false)
    private double confidencePercent;

    @NotNull
    @Column(name = "risk_level", nullable = false, length = 20)
    private String riskLevel;

    @Convert(converter = TagsConverter.class)
    @Column(name = "main_blockers", columnDefinition = "TEXT")
    @Builder.Default
    private List<String> mainBlockers = new ArrayList<>();

    @Column(name = "recommendation", columnDefinition = "TEXT")
    private String recommendation;

    @Column(name = "rescue_needed", nullable = false)
    private boolean rescueNeeded;

    @CreatedDate
    @Column(name = "created_at", updatable = false, nullable = false)
    private LocalDateTime createdAt;
}
