package edu.course.catalog;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("section")
public class Section {
    @TableId(type = IdType.AUTO)
    public Long id;
    public Long courseId;
    public Long termId;
    public Long teacherId;
    public String classCode;
    public String campus;
    public Integer capacity;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    public String requiredMajor;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    public Integer requiredYear;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    public Instant addDeadline;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    public Instant dropDeadline;
    public CatalogEnums.TimeKind timeKind;
    public CatalogEnums.SectionStatus status;
    public String syllabus;
    public String assessment;
    public String calendar;
    public Instant contentUpdatedAt;
}
