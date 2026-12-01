package edu.course.program;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import org.apache.ibatis.annotations.Mapper;

@Mapper
interface StudentProgramMapper extends BaseMapper<StudentProgramEntity> {
    default Long findVersionId(long studentId) {
        var row = selectById(studentId);
        return row == null ? null : row.versionId;
    }
}
