package edu.course.program;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("student_program")
public class StudentProgramEntity {
    @TableId(type = IdType.INPUT)
    public Long studentId;

    public Long versionId;

    public Long getStudentId() {
        return studentId;
    }

    public Long getVersionId() {
        return versionId;
    }
}
