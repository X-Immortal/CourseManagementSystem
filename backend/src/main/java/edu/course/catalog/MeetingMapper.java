package edu.course.catalog;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;

import org.apache.ibatis.annotations.Mapper;

@Mapper
interface MeetingMapper extends BaseMapper<MeetingEntity> {
    default void deleteBySectionId(long sectionId) {
        delete(Wrappers.<MeetingEntity>lambdaQuery().eq(MeetingEntity::getSectionId, sectionId));
    }
}
