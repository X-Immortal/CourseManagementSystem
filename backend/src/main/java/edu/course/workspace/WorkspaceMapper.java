package edu.course.workspace;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
interface WorkspaceMapper {
    WorkspaceQueries.Context context(
            @Param("actor") long userId, @Param("role") String role, @Param("term") long termId);

    List<WorkspaceQueries.Entry> activity(
            @Param("user") long userId,
            @Param("role") String role,
            @Param("term") Long termId,
            @Param("search") String search,
            @Param("action") String action,
            @Param("offset") int offset);
}
