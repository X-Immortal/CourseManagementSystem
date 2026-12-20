package edu.course.workspace;

import edu.course.shared.AuditAction;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.OffsetDateTime;
import java.util.List;

@Mapper
interface WorkspaceMapper {
    record Context(long termId, String termName, String program, int changes, int results) {}

    record Entry(
            long id,
            OffsetDateTime occurredAt,
            AuditAction action,
            String actorName,
            String studentName,
            String courseCode,
            String courseName,
            String classCode,
            String detail) {}

    record Page(List<Entry> entries, boolean hasMore) {}

    record OverviewStats(
            long studentCount,
            long adminCount,
            long activeAccountCount,
            long disabledAccountCount,
            long termCount,
            long courseCount,
            long programVersionCount,
            long courseGroupCount,
            long confirmedResultCount,
            long termSectionCount,
            long publishedSectionCount,
            long termEnrollmentCount) {}

    record AdminOverview(OverviewStats stats, List<Entry> recentActivities) {}

    Context context(
            @Param("actor") long userId, @Param("role") String role, @Param("term") long termId);

    OverviewStats overviewStats(@Param("term") Long termId);

    List<Entry> activity(
            @Param("user") long userId,
            @Param("role") String role,
            @Param("term") Long termId,
            @Param("search") String search,
            @Param("action") String action,
            @Param("offset") int offset);
}
