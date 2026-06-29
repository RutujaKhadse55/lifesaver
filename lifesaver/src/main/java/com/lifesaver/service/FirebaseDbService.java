package com.lifesaver.service;

import com.google.firebase.database.*;
import com.lifesaver.model.SubTask;
import com.lifesaver.model.enums.TaskStatus;
import com.lifesaver.repository.SubTaskRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
public class FirebaseDbService {

    @Autowired
    private SubTaskRepository subTaskRepository;

    @Autowired
    @Lazy
    private DeadlinePredictorService deadlinePredictorService;

    /**
     * Publishes a list of subtasks for a task to Firebase Realtime DB.
     */
    public void publishSubtasks(UUID taskId, String userId, List<SubTask> subtasks) {
        log.info("Publishing subtasks to Firebase RTDB for task ID: {}, user ID: {}", taskId, userId);
        try {
            DatabaseReference ref = FirebaseDatabase.getInstance()
                    .getReference("users")
                    .child(userId)
                    .child("tasks")
                    .child(taskId.toString())
                    .child("subtasks");

            Map<String, Object> subtasksMap = new HashMap<>();
            for (SubTask st : subtasks) {
                Map<String, Object> item = new HashMap<>();
                item.put("id", st.getId().toString());
                item.put("title", st.getTitle());
                item.put("estimatedMinutes", st.getEstimatedMinutes());
                item.put("orderIndex", st.getOrderIndex());
                item.put("status", st.getStatus().name());
                item.put("done", st.getStatus() == TaskStatus.COMPLETED);
                subtasksMap.put(st.getId().toString(), item);
            }

            ref.setValue(subtasksMap, (error, dbRef) -> {
                if (error != null) {
                    log.error("Failed to write subtasks to Firebase: {}", error.getMessage());
                } else {
                    log.info("Successfully synchronized subtasks to Firebase RTDB.");
                }
            });
        } catch (Exception e) {
            log.error("Error setting up subtasks in Firebase: {}", e.getMessage(), e);
        }
    }

    /**
     * Publishes a log entry to the task's log list in Firebase.
     */
    public void publishLog(UUID taskId, String userId, String text) {
        try {
            DatabaseReference ref = FirebaseDatabase.getInstance()
                    .getReference("users")
                    .child(userId)
                    .child("tasks")
                    .child(taskId.toString())
                    .child("logs");

            String logId = ref.push().getKey();
            if (logId != null) {
                Map<String, Object> logEntry = new HashMap<>();
                logEntry.put("id", logId);
                logEntry.put("time", LocalDateTime.now().toString().substring(11, 19)); // HH:mm:ss
                logEntry.put("text", text);
                ref.child(logId).setValueAsync(logEntry);
            }
        } catch (Exception e) {
            log.error("Failed to publish log to Firebase: {}", e.getMessage());
        }
    }

    /**
     * Publishes the email draft to Firebase.
     */
    public void publishEmailDraft(UUID taskId, String userId, String emailDraft) {
        try {
            DatabaseReference ref = FirebaseDatabase.getInstance()
                    .getReference("users")
                    .child(userId)
                    .child("tasks")
                    .child(taskId.toString())
                    .child("emailDraft");
            ref.setValueAsync(emailDraft);
        } catch (Exception e) {
            log.error("Failed to publish email draft to Firebase: {}", e.getMessage());
        }
    }

    /**
     * Publishes the blocked calendar events to Firebase.
     */
    public void publishCalendarEvents(UUID taskId, String userId, List<Map<String, Object>> events) {
        try {
            DatabaseReference ref = FirebaseDatabase.getInstance()
                    .getReference("users")
                    .child(userId)
                    .child("tasks")
                    .child(taskId.toString())
                    .child("calendarEvents");
            ref.setValueAsync(events);
        } catch (Exception e) {
            log.error("Failed to publish calendar events to Firebase: {}", e.getMessage());
        }
    }

    /**
     * Sets the status of the rescue operation (e.g. PLANNING, ACTIVE, COMPLETED).
     */
    public void publishRescueStatus(UUID taskId, String userId, String status) {
        try {
            DatabaseReference ref = FirebaseDatabase.getInstance()
                    .getReference("users")
                    .child(userId)
                    .child("tasks")
                    .child(taskId.toString())
                    .child("status");
            ref.setValueAsync(status);
        } catch (Exception e) {
            log.error("Failed to publish rescue status to Firebase: {}", e.getMessage());
        }
    }

    /**
     * Publishes a real-time notification (WhatsApp/Email) to Firebase RTDB.
     */
    public void publishNotification(String userId, String type, String text, String recipient) {
        try {
            DatabaseReference ref = FirebaseDatabase.getInstance()
                    .getReference("users")
                    .child(userId)
                    .child("notifications");

            String notifId = ref.push().getKey();
            if (notifId != null) {
                Map<String, Object> notifEntry = new HashMap<>();
                notifEntry.put("id", notifId);
                notifEntry.put("time", LocalDateTime.now().toString());
                notifEntry.put("type", type);
                notifEntry.put("text", text);
                notifEntry.put("recipient", recipient);
                ref.child(notifId).setValueAsync(notifEntry);
            }
        } catch (Exception e) {
            log.error("Failed to publish notification log to Firebase: {}", e.getMessage());
        }
    }

    /**
     * Sets up the global real-time child listener on startup.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void initListener() {
        log.info("Initializing Firebase Realtime DB sync listener at path /users");
        try {
            DatabaseReference usersRef = FirebaseDatabase.getInstance().getReference("users");
            usersRef.addChildEventListener(new ChildEventListener() {
                @Override
                public void onChildAdded(DataSnapshot snapshot, String previousChildName) {
                    handleUserChange(snapshot);
                }

                @Override
                public void onChildChanged(DataSnapshot snapshot, String previousChildName) {
                    handleUserChange(snapshot);
                }

                @Override
                public void onChildRemoved(DataSnapshot snapshot) {}

                @Override
                public void onChildMoved(DataSnapshot snapshot, String previousChildName) {}

                @Override
                public void onCancelled(DatabaseError error) {
                    log.error("Firebase child listener was cancelled: {}", error.getMessage());
                }
            });
        } catch (Exception e) {
            log.error("Failed to initialize Firebase RTDB listener: {}", e.getMessage(), e);
        }
    }

    private void handleUserChange(DataSnapshot userSnapshot) {
        String uid = userSnapshot.getKey();
        DataSnapshot tasksSnapshot = userSnapshot.child("tasks");
        if (tasksSnapshot.exists()) {
            for (DataSnapshot taskSnap : tasksSnapshot.getChildren()) {
                String taskId = taskSnap.getKey();
                DataSnapshot subtasksSnap = taskSnap.child("subtasks");
                if (subtasksSnap.exists()) {
                    for (DataSnapshot subtaskSnap : subtasksSnap.getChildren()) {
                        String subtaskId = subtaskSnap.getKey();
                        Boolean done = subtaskSnap.child("done").getValue(Boolean.class);
                        String status = subtaskSnap.child("status").getValue(String.class);

                        syncSubtaskState(uid, taskId, subtaskId, done, status);
                    }
                }
            }
        }
    }

    private void syncSubtaskState(String uid, String taskId, String subtaskId, Boolean done, String status) {
        UUID subtaskUuid;
        try {
            subtaskUuid = UUID.fromString(subtaskId);
        } catch (IllegalArgumentException e) {
            return;
        }

        Optional<SubTask> optSub = subTaskRepository.findById(subtaskUuid);
        if (optSub.isPresent()) {
            SubTask subtask = optSub.get();
            TaskStatus expectedStatus = (done != null && done) || "COMPLETED".equalsIgnoreCase(status)
                    ? TaskStatus.COMPLETED
                    : TaskStatus.PENDING;

            if (subtask.getStatus() != expectedStatus) {
                log.info("Firebase DB Sync – Subtask {} status updated to {} in Firebase. Syncing to PostgreSQL.", subtaskId, expectedStatus);
                subtask.setStatus(expectedStatus);
                subtask.setCompletedAt(expectedStatus == TaskStatus.COMPLETED ? LocalDateTime.now() : null);
                subTaskRepository.save(subtask);

                // Trigger replan check
                UUID taskUuid = UUID.fromString(taskId);
                log.info("Firebase DB Sync – Triggering risk assessment and replan check for parent task {}", taskUuid);
                deadlinePredictorService.predictDeadlineRisk(taskUuid);
            }
        }
    }
}
