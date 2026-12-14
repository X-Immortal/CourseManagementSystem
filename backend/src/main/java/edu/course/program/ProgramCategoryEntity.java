package edu.course.program;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;

@TableName("program_category")
public class ProgramCategoryEntity {
    @TableId(type = IdType.AUTO)
    public Long id;

    public Long versionId;
    public Long parentId;
    public String name;
    public BigDecimal minCredits;
    public Integer minCourses;
    public String notes;
    public String choiceMode;
    public Integer minSubgroups;
    public String requirementLevel;
}
