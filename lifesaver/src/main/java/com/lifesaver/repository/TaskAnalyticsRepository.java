package com.lifesaver.repository;

import com.lifesaver.model.TaskAnalytics;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TaskAnalyticsRepository extends JpaRepository<TaskAnalytics, UUID> {

    List<TaskAnalytics> findByUserId(String userId);

    Optional<TaskAnalytics> findByUserIdAndDayOfWeekAndHourOfDay(String userId, int dayOfWeek, int hourOfDay);

    List<TaskAnalytics> findByUserIdAndProcrastinationScoreGreaterThan(String userId, double threshold);

    List<TaskAnalytics> findByUserIdAndCompletionRateLessThan(String userId, double threshold);
}
