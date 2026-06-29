package com.lifesaver.repository;

import com.lifesaver.model.DeadlinePrediction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface DeadlinePredictionRepository extends JpaRepository<DeadlinePrediction, UUID> {

    List<DeadlinePrediction> findByTaskId(UUID taskId);

    List<DeadlinePrediction> findByTaskIdOrderByCreatedAtDesc(UUID taskId);
}
