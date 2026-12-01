package edu.course.changes;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import edu.course.catalog.WeekArrayHandler;
import edu.course.changes.ChangeModels.Kind;
import edu.course.changes.ChangeModels.Status;

import java.time.Instant;

@TableName(value = "teaching_change", autoResultMap = true)
public class TeachingChangeEntity {
    @TableId(type = IdType.AUTO)
    public Long id;

    public Long meetingId;

    @TableField(typeHandler = WeekArrayHandler.class)
    public Integer[] weeks;

    public Kind kind;
    public Integer newWeekday;
    public Integer newFirstPeriod;
    public Integer newLastPeriod;
    public String newRoom;
    public String reason;
    public Status status;
    public Long proposedBy;
    public Instant proposedAt;
    public Long decidedBy;
    public Instant decidedAt;
    public String decisionNote;
    public Integer originalWeekday;
    public Integer originalFirstPeriod;
    public Integer originalLastPeriod;
    public String originalRoom;
    public Long publicationOrder;
}
