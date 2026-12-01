package edu.course.program;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.Instant;

@TableName("program_version")
public class ProgramVersionEntity {
    @TableId(type = IdType.AUTO)
    public Long id;

    public String code;
    public String name;
    public String major;
    public Integer entryYear;
    public String studyType;
    public BigDecimal minCredits;
    public String notes;
    public Instant publishedAt;

    public Long getId() {
        return id;
    }
}
