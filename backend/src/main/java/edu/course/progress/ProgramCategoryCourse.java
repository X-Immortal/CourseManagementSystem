package edu.course.progress;

import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.FieldStrategy;

@TableName("program_category_course")
public class ProgramCategoryCourse {
    @TableId(type = IdType.AUTO)
    public Long id;
    public Long categoryId;
    public Long courseId;
    public Boolean isRequired;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    public BigDecimal recognizedCredits;
    public String recognitionRule;
}
