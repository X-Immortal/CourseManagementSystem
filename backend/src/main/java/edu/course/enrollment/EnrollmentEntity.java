package edu.course.enrollment;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import edu.course.academic.EnrollmentSource;

import java.time.OffsetDateTime;

@TableName("enrollment")
public class EnrollmentEntity {
    @TableId(type = IdType.AUTO)
    public Long id;

    public Long studentId;
    public Long sectionId;
    public EnrollmentSource source;
    public Boolean active;
    public OffsetDateTime updatedAt;

    public Long getStudentId() {
        return studentId;
    }

    public Long getSectionId() {
        return sectionId;
    }

    public EnrollmentSource getSource() {
        return source;
    }

    public Boolean getActive() {
        return active;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
