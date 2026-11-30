package edu.course.changes;

import edu.course.academic.SectionStatus;

import jakarta.validation.constraints.*;

import java.time.Instant;
import java.util.List;

final class ChangeModels {
    private ChangeModels() {}

    enum Kind {
        CANCEL,
        MOVE,
        ROOM
    }

    enum Status {
        PENDING,
        PUBLISHED,
        REJECTED
    }

    record Lesson(
            long sectionId,
            long meetingId,
            String courseName,
            String classCode,
            String teacher,
            String campus,
            int weekday,
            int firstPeriod,
            int lastPeriod,
            String room,
            Integer[] weeks,
            int students) {}

    record Request(
            @Positive long meetingId,
            @NotEmpty List<@NotNull @Min(1) @Max(32) Integer> weeks,
            @NotNull Kind kind,
            Integer weekday,
            Integer firstPeriod,
            Integer lastPeriod,
            String room,
            @NotBlank String reason) {}

    record Decision(@NotNull Boolean approve, String note) {}

    record Item(
            long id,
            long meetingId,
            long sectionId,
            String courseName,
            String classCode,
            String teacher,
            Integer[] weeks,
            Kind kind,
            Status status,
            int originalWeekday,
            int originalFirstPeriod,
            int originalLastPeriod,
            String originalRoom,
            Integer newWeekday,
            Integer newFirstPeriod,
            Integer newLastPeriod,
            String newRoom,
            String reason,
            String decisionNote,
            Instant proposedAt,
            int students) {}

    record Notice(
            long id,
            long sectionId,
            long meetingId,
            String name,
            Kind kind,
            Integer[] weeks,
            int weekday,
            int firstPeriod,
            int lastPeriod,
            String room,
            Integer newWeekday,
            Integer newFirstPeriod,
            Integer newLastPeriod,
            String newRoom,
            String reason,
            Instant decidedAt,
            boolean unread) {}

    record Board(List<Lesson> lessons, List<Item> changes) {}

    record Context(
            long termId, long sectionId, long teacherId, SectionStatus status, String campus) {}

    record Slot(int weekday, int firstPeriod, int lastPeriod, String room) {}
}
