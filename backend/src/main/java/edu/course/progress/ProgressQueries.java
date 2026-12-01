package edu.course.progress;

import static edu.course.progress.ProgressModels.*;

import edu.course.shared.*;

import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
class ProgressQueries {
    private final ProgressMapper mapper;

    ProgressQueries(ProgressMapper mapper) {
        this.mapper = mapper;
    }

    void requireTerm(long term) {
        if (!mapper.termExists(term)) {
            throw new DomainException(ErrorCode.NOT_FOUND, "学期不存在");
        }
    }

    List<Confirmed> confirmed(long student, long term) {
        return mapper.confirmed(student, term);
    }

    List<Studying> studying(long student, long term) {
        return mapper.studying(student, term);
    }
}
