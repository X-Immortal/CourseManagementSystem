package edu.course.catalog;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.Instant;
import java.time.LocalDate;

@TableName("term")
public class Term {
    @TableId(type = IdType.AUTO)
    public Long id;

    public String name;
    public Integer weekCount;
    public LocalDate startsOn;
    public Instant enrollmentOpens;
    public Instant enrollmentCloses;

    public Long getId() {
        return id;
    }

    public LocalDate getStartsOn() {
        return startsOn;
    }
}
