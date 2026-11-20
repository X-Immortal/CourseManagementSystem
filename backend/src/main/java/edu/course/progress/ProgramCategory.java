package edu.course.progress;

import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("program_category")
public class ProgramCategory {
    @TableId(type = IdType.AUTO)
    public Long id;
    public Long programId;
    public Long parentId;
    public String name;
    public BigDecimal minCredits;
    public Integer minCourses;
    public Integer sortOrder;
    public String notes;
}
