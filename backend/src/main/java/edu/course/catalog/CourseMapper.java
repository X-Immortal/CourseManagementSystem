package edu.course.catalog;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
interface CourseMapper extends BaseMapper<Course> {
    default List<Course> listOrderedByCode() {
        return selectList(Wrappers.<Course>lambdaQuery().orderByAsc(Course::getCode));
    }
}
