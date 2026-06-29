package com.lifesaver.controller;

import com.google.firebase.auth.FirebaseToken;
import com.lifesaver.exception.ResourceNotFoundException;
import com.lifesaver.model.DeadlinePrediction;
import com.lifesaver.model.Task;
import com.lifesaver.repository.TaskRepository;
import com.lifesaver.service.DeadlinePredictorService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/tasks")
public class DeadlinePredictorController {

    @Autowired
    private DeadlinePredictorService deadlinePredictorService;

    @Autowired
    private TaskRepository taskRepository;

    /**
     * REST endpoint to perform risk assessment prediction on a task deadline.
     */
    @PostMapping("/{taskId}/predict")
    public ResponseEntity<DeadlinePrediction> predictTaskDeadline(@PathVariable UUID taskId) {
        log.info("REST request to predict deadline risk for task ID: {}", taskId);

        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found with ID: " + taskId));

        // Ownership enforcement check
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (principal instanceof FirebaseToken) {
            FirebaseToken token = (FirebaseToken) principal;
            if (!task.getUserId().equals(token.getUid())) {
                log.warn("Unauthorized access: User {} tried accessing task ID: {}", token.getUid(), taskId);
                throw new AccessDeniedException("You are not authorized to trigger predictions on this task");
            }
        } else {
            throw new AccessDeniedException("Authentication credentials are invalid");
        }

        DeadlinePrediction prediction = deadlinePredictorService.predictDeadlineRisk(taskId);
        return ResponseEntity.ok(prediction);
    }
}
