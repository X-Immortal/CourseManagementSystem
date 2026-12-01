package edu.course.catalog;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;

@TableName("course")
public class Course {
    @TableId(type = IdType.AUTO)
    public Long id;

    public String code;
    public String name;
    public BigDecimal credits;
    public String department;
    public String category;
    public String description;

    public String getCode() {
        return code;
    }
}
