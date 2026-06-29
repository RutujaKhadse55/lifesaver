package com.lifesaver.repository;

import com.lifesaver.model.SubTask;
import com.lifesaver.model.enums.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface SubTaskRepository extends JpaRepository<SubTask, UUID> {

    List<SubTask> findByTaskId(UUID taskId);

    List<SubTask> findByTaskIdOrderByOrderIndexAsc(UUID taskId);

    List<SubTask> findByTaskIdAndStatus(UUID taskId, TaskStatus status);

    List<SubTask> findByTaskIdAndAiGenerated(UUID taskId, boolean aiGenerated);

    List<SubTask> findByTaskUserId(String userId);
}
