package edu.course.progress;

import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("program")
public class Program {
    @TableId(type = IdType.AUTO)
    public Long id;
    public String code;
    public String name;
    public String major;
    public Integer entryYear;
    public String studyType;
    public BigDecimal totalCredits;
    public String description;
    public Boolean isActive;
}
