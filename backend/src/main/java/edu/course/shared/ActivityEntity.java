package edu.course.shared;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.Instant;

@TableName("activity")
public class ActivityEntity {
    @TableId(type = IdType.AUTO)
    public Long id;

    public Long actorId;
    public Long termId;
    public AuditAction action;
    public Long sectionId;
    public Long subjectId;
    public String detail;
    public Instant occurredAt;
}
