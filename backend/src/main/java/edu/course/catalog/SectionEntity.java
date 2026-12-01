package edu.course.catalog;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import edu.course.academic.SectionStatus;
import edu.course.academic.TimeKind;

import java.time.Instant;

@TableName("section")
public class SectionEntity {
    @TableId(type = IdType.AUTO)
    public Long id;

    public Long courseId;
    public Long termId;
    public Long teacherId;
    public String classCode;
    public String campus;
    public Integer capacity;
    public String requiredMajor;
    public Integer requiredYear;
    public Instant addDeadline;
    public Instant dropDeadline;
    public TimeKind timeKind;
    public SectionStatus status;
    public String syllabus;
    public String assessment;
    public String calendar;
    public Instant contentUpdatedAt;

    public Long getId() {
        return id;
    }

    public SectionStatus getStatus() {
        return status;
    }
}
