package edu.course.progress;

import java.math.BigDecimal;
import java.time.Instant;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.FieldStrategy;

@TableName("course_result")
public class CourseResult {
    @TableId(type = IdType.AUTO)
    public Long id;
    public Long studentId;
    public Long termId;
    public Long courseId;
    public Long sectionId;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    public BigDecimal score;
    public String gradeLabel;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    public Boolean passed;
    public ResultStatus status;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    public Long categoryId;
    public BigDecimal catalogCredits;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    public BigDecimal recognizedCredits;
    public RecognitionStatus recognitionStatus;
    public String recognitionRule;
    public String pendingReason;
    public String teacherNote;
    public String reviewNote;
    public Long submittedBy;
    public Instant submittedAt;
    public Long confirmedBy;
    public Instant confirmedAt;
    public Instant updatedAt;
}
