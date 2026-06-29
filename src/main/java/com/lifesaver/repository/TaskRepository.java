package com.lifesaver.repository;

import com.lifesaver.model.Task;
import com.lifesaver.model.enums.Priority;
import com.lifesaver.model.enums.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TaskRepository extends JpaRepository<Task, UUID> {

    List<Task> findByUserId(String userId);

    List<Task> findByStatus(TaskStatus status);

    List<Task> findByUserIdAndStatus(String userId, TaskStatus status);

    List<Task> findByUserIdAndPriority(String userId, Priority priority);

    List<Task> findByUserIdAndCategory(String userId, String category);

    Optional<Task> findByCalendarEventId(String calendarEventId);

    List<Task> findByUserIdAndDeadlineBetween(String userId, LocalDateTime start, LocalDateTime end);

    @Query("SELECT t FROM Task t WHERE t.userId = :userId AND t.status != 'COMPLETED' AND t.deadline < :now")
    List<Task> findOverdueTasks(@Param("userId") String userId, @Param("now") LocalDateTime now);

    @Query("SELECT t FROM Task t WHERE t.userId = :userId AND t.riskScore >= :minRiskScore")
    List<Task> findHighRiskTasks(@Param("userId") String userId, @Param("minRiskScore") int minRiskScore);
}
