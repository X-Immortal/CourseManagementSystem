package edu.course.results;

import static edu.course.results.ResultModels.*;

import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ResultQueries {
    private final CourseResultMapper mapper;

    ResultQueries(CourseResultMapper mapper) {
        this.mapper = mapper;
    }

    public List<Section> sections(long teacher, long term) {
        return mapper.sections(teacher, term);
    }

    void requireTeacher(long teacher, long section) {
        if (!mapper.isTeacherForSection(teacher, section)) {
            throw new DomainException(ErrorCode.FORBIDDEN, "只能录入本人任课且有效的教学班");
        }
    }

    public List<Roster> roster(long teacher, long section) {
        requireTeacher(teacher, section);
        return mapper.roster(teacher, section);
    }

    public List<Entry> entries(long term) {
        return mapper.entries(term);
    }

    public List<Change> history(long result, Long student) {
        if (student != null && !mapper.existsConfirmedForStudent(result, student)) {
            throw new DomainException(ErrorCode.NOT_FOUND, "未找到本人的已确认修读记录");
        }
        return mapper.history(result);
    }
}
