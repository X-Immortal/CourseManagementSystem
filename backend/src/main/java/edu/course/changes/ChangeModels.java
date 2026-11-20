package edu.course.changes;

import java.time.Instant;
import java.util.List;

public final class ChangeModels {
    private ChangeModels() {}
    public enum Kind { CANCEL, MOVE, ROOM }
    public enum Status { PENDING, PUBLISHED, REJECTED }
    public record Lesson(long sectionId,long meetingId,String courseName,String classCode,
            String teacher,String campus,int weekday,int firstPeriod,int lastPeriod,String room,String weeks,int students) {}
    public record Request(long meetingId,List<Integer> weeks,Kind kind,Integer weekday,Integer firstPeriod,
            Integer lastPeriod,String room,String reason) {}
    public record Decision(boolean approve,String note) {}
    public record Item(long id,long meetingId,long sectionId,String courseName,String classCode,String teacher,String weeks,
            Kind kind,Status status,int originalWeekday,int originalFirstPeriod,int originalLastPeriod,
            String originalRoom,Integer newWeekday,Integer newFirstPeriod,Integer newLastPeriod,String newRoom,
            String reason,String decisionNote,Instant proposedAt,int students) {}
    public record Board(List<Lesson> lessons,List<Item> changes) {}
    public record Context(long termId,long sectionId,long teacherId,int weekCount,String status,String campus) {}
    public record Occurrence(int week,int weekday,int firstPeriod,int lastPeriod,String room) {}
}
