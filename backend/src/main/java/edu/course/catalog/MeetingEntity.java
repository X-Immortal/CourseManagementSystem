package edu.course.catalog;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName(value = "meeting", autoResultMap = true)
public class MeetingEntity {
    @TableId(type = IdType.AUTO)
    public Long id;

    public Long sectionId;
    public Integer weekday;
    public Integer firstPeriod;
    public Integer lastPeriod;

    @TableField(typeHandler = WeekArrayHandler.class)
    public Integer[] weeks;

    public String room;

    public Long getSectionId() {
        return sectionId;
    }
}
