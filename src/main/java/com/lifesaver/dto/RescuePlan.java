package com.lifesaver.dto;

import com.lifesaver.model.SubTask;
import lombok.*;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RescuePlan {
    private List<SubTask> subtasks;
    private List<CalendarEventInfo> calendarEvents;
    private String emailDraft;
    private int totalMinutesPlanned;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CalendarEventInfo {
        private String startTime;
        private String endTime;
        private String title;
        private String eventId;
    }
}
