package edu.course.catalog;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("activity")
public class ActivityRecord {
    @TableId(type = IdType.AUTO)
    public Long id;
    public Long actorId;
    public String action;
    public Long sectionId;
    public Long subjectId;
    public String detail;
    public Instant occurredAt;
}
