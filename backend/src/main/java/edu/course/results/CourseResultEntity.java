package edu.course.results;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import edu.course.results.ResultModels.Status;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@TableName("course_result")
public class CourseResultEntity {
    @TableId(type = IdType.AUTO)
    public Long id;

    public Long studentId;
    public Long termId;
    public Long courseId;
    public Long sectionId;
    public Status status;
    public BigDecimal score;
    public String gradeLabel;
    public Boolean passed;
    public String reviewNote;
    public String courseCode;
    public String courseName;
    public String termName;
    public String classCode;
    public BigDecimal catalogCredits;
    public Long versionId;
    public String versionCode;
    public Long categoryId;
    public String categoryPath;
    public BigDecimal recognizedCredits;
    public String ruleNote;
    public String pendingReason;
    public Long manualCategoryId;
    public BigDecimal manualCredits;
    public String manualRuleNote;
    public Long confirmedBy;
    public String confirmedName;
    public OffsetDateTime confirmedAt;

    public Long getId() {
        return id;
    }

    public Long getStudentId() {
        return studentId;
    }

    public Status getStatus() {
        return status;
    }

    public BigDecimal getScore() {
        return score;
    }

    public String getGradeLabel() {
        return gradeLabel;
    }

    public Boolean getPassed() {
        return passed;
    }

    public String getReviewNote() {
        return reviewNote;
    }

    public Long getVersionId() {
        return versionId;
    }

    public String getVersionCode() {
        return versionCode;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public String getCategoryPath() {
        return categoryPath;
    }

    public BigDecimal getRecognizedCredits() {
        return recognizedCredits;
    }

    public String getRuleNote() {
        return ruleNote;
    }

    public String getPendingReason() {
        return pendingReason;
    }

    public Long getManualCategoryId() {
        return manualCategoryId;
    }

    public BigDecimal getManualCredits() {
        return manualCredits;
    }

    public String getManualRuleNote() {
        return manualRuleNote;
    }
}
