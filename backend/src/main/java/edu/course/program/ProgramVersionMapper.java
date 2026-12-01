package edu.course.program;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
interface ProgramVersionMapper extends BaseMapper<ProgramVersionEntity> {
    default List<ProgramVersionEntity> listDesc() {
        return selectList(
                Wrappers.<ProgramVersionEntity>lambdaQuery()
                        .orderByDesc(ProgramVersionEntity::getId));
    }
}
