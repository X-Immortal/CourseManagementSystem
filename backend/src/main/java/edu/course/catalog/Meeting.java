package edu.course.catalog;

import java.util.List;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName(value = "meeting", autoResultMap = true)
public class Meeting {
    @TableId(type = IdType.AUTO)
    public Long id;
    public Long sectionId;
    public Integer weekday;
    public Integer firstPeriod;
    public Integer lastPeriod;
    @TableField(typeHandler = IntArrayTypeHandler.class)
    public List<Integer> weeks;
    public String room;
}
