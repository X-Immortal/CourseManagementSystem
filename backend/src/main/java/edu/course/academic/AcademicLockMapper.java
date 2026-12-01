package edu.course.academic;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
interface AcademicLockMapper {
    @Select("SELECT t.id FROM term t JOIN section s ON s.term_id=t.id WHERE s.id=#{sectionId} FOR UPDATE OF t")
    Long lockTermForSectionExclusive(long sectionId);

    @Select("SELECT t.id FROM term t JOIN section s ON s.term_id=t.id WHERE s.id=#{sectionId} FOR SHARE OF t")
    Long lockTermForSectionShare(long sectionId);

    @Select("SELECT id FROM term WHERE id=#{termId} FOR UPDATE")
    Long lockTerm(long termId);

    @Select("SELECT id FROM app_user WHERE id=#{studentId} AND role='STUDENT' FOR UPDATE")
    Long lockStudent(long studentId);

    @Select("SELECT id FROM section WHERE id=#{sectionId} FOR UPDATE")
    Long lockSection(long sectionId);
}
