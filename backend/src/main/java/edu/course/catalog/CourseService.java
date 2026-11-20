package edu.course.catalog;

import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CourseService {
    private final CourseMapper courses;
    private final CatalogSupport support;

    public CourseService(CourseMapper courses, CatalogSupport support) {
        this.courses = courses;
        this.support = support;
    }

    public List<CatalogDtos.CourseItem> listCourses(String keyword, String department, String category) {
        return courses.searchCourses(
                        CatalogSupport.normalizeBlankToNull(keyword),
                        CatalogSupport.normalizeBlankToNull(department),
                        CatalogSupport.normalizeBlankToNull(category)
                )
                .stream()
                .map(r -> new CatalogDtos.CourseItem(
                        r.id,
                        r.code,
                        r.name,
                        r.credits,
                        r.department,
                        r.category,
                        r.description == null ? "" : r.description,
                        r.sectionCount
                ))
                .toList();
    }

    @Transactional
    public CatalogDtos.CourseItem createCourse(long actorId, CatalogDtos.CourseUpsertRequest req) {
        String code = req.code().trim();
        Long duplicate = courses.selectCount(new QueryWrapper<Course>().eq("code", code));
        if (duplicate != null && duplicate > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "课程号已存在：" + code);
        }

        Course course = new Course();
        course.code = code;
        course.name = req.name().trim();
        course.credits = req.credits();
        course.department = req.department().trim();
        course.category = req.category().trim();
        course.description = CatalogSupport.safeTrim(req.description());
        courses.insert(course);

        support.recordActivity(
                actorId,
                "ADMIN_CREATE_COURSE",
                null,
                null,
                "新建课程目录：" + course.code + " " + course.name + "（" + course.credits + " 学分，" + course.department + "）"
        );
        return new CatalogDtos.CourseItem(
                course.id,
                course.code,
                course.name,
                course.credits,
                course.department,
                course.category,
                course.description,
                0
        );
    }

    @Transactional
    public CatalogDtos.CourseItem updateCourse(long actorId, long courseId, CatalogDtos.CourseUpsertRequest req) {
        Course existing = courses.selectById(courseId);
        if (existing == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "课程不存在");
        }
        String code = req.code().trim();
        Long duplicate = courses.selectCount(new QueryWrapper<Course>().eq("code", code).ne("id", courseId));
        if (duplicate != null && duplicate > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "课程号已被占用：" + code);
        }

        existing.code = code;
        existing.name = req.name().trim();
        existing.credits = req.credits();
        existing.department = req.department().trim();
        existing.category = req.category().trim();
        existing.description = CatalogSupport.safeTrim(req.description());
        courses.updateById(existing);

        support.recordActivity(
                actorId,
                "ADMIN_UPDATE_COURSE",
                null,
                null,
                "更新课程目录：" + existing.code + " " + existing.name + "（" + existing.credits + " 学分）"
        );
        List<CatalogDtos.CourseItem> refreshed = listCourses(existing.code, null, null);
        return refreshed.stream()
                .filter(c -> c.id() == existing.id)
                .findFirst()
                .orElse(new CatalogDtos.CourseItem(
                        existing.id,
                        existing.code,
                        existing.name,
                        existing.credits,
                        existing.department,
                        existing.category,
                        existing.description,
                        0
                ));
    }
}
