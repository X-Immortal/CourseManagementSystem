package edu.course.catalog;

import java.time.Instant;
import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TermService {
    private final TermMapper terms;
    private final CatalogSupport support;

    public TermService(TermMapper terms, CatalogSupport support) {
        this.terms = terms;
        this.support = support;
    }

    public List<CatalogDtos.TermSummary> listTerms() {
        List<Term> list = terms.selectList(new QueryWrapper<Term>().orderByDesc("starts_on", "id"));
        return list.stream()
                .map(t -> new CatalogDtos.TermSummary(
                        t.id,
                        t.name,
                        t.weekCount,
                        t.startsOn,
                        t.enrollmentOpens,
                        t.enrollmentCloses
                ))
                .toList();
    }

    public List<CatalogDtos.AdminTermItem> listAdminTerms() {
        Instant now = Instant.now();
        return terms.selectAdminTerms().stream()
                .map(row -> {
                    Term tmp = new Term();
                    tmp.enrollmentOpens = row.enrollmentOpens;
                    tmp.enrollmentCloses = row.enrollmentCloses;
                    return new CatalogDtos.AdminTermItem(
                            row.id,
                            row.name,
                            row.weekCount,
                            row.startsOn,
                            row.enrollmentOpens,
                            row.enrollmentCloses,
                            CatalogSupport.roundStatus(tmp, now),
                            row.sectionCount,
                            row.publishedCount
                    );
                })
                .toList();
    }

    @Transactional
    public CatalogDtos.TermSummary createTerm(long actorId, CatalogDtos.TermUpsertRequest req) {
        String name = req.name().trim();
        validateWindow(req.enrollmentOpens(), req.enrollmentCloses());
        Long existing = terms.selectCount(new QueryWrapper<Term>().eq("name", name));
        if (existing != null && existing > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "学期名称已存在：" + name);
        }

        Term term = new Term();
        term.name = name;
        term.weekCount = req.weekCount();
        term.startsOn = req.startsOn();
        term.enrollmentOpens = req.enrollmentOpens();
        term.enrollmentCloses = req.enrollmentCloses();
        terms.insert(term);

        support.recordActivity(
                actorId,
                "ADMIN_CREATE_TERM",
                null,
                null,
                "新建学期「" + term.name + "」（" + term.weekCount + "周，选课窗口 "
                        + CatalogSupport.formatInstant(term.enrollmentOpens) + " ~ "
                        + CatalogSupport.formatInstant(term.enrollmentCloses) + "）"
        );
        return toSummary(term);
    }

    @Transactional
    public CatalogDtos.TermSummary updateTerm(long actorId, long termId, CatalogDtos.TermUpsertRequest req) {
        Term locked = terms.lockById(termId);
        if (locked == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "学期不存在");
        }
        String name = req.name().trim();
        validateWindow(req.enrollmentOpens(), req.enrollmentCloses());
        Long duplicate = terms.selectCount(new QueryWrapper<Term>().eq("name", name).ne("id", termId));
        if (duplicate != null && duplicate > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "学期名称已被占用：" + name);
        }

        int maxScheduledWeek = terms.selectMaxScheduledWeekInTerm(termId);
        if (req.weekCount() < maxScheduledWeek) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "当前学期已有排课延伸至第 " + maxScheduledWeek + " 周，教学周数不可小于 " + maxScheduledWeek
            );
        }

        locked.name = name;
        locked.weekCount = req.weekCount();
        locked.startsOn = req.startsOn();
        locked.enrollmentOpens = req.enrollmentOpens();
        locked.enrollmentCloses = req.enrollmentCloses();
        terms.updateById(locked);

        support.recordActivity(
                actorId,
                "ADMIN_UPDATE_TERM",
                null,
                null,
                "更新学期「" + locked.name + "」选退窗口与周数（" + locked.weekCount + "周，"
                        + CatalogSupport.formatInstant(locked.enrollmentOpens) + " ~ "
                        + CatalogSupport.formatInstant(locked.enrollmentCloses) + "）"
        );
        return toSummary(locked);
    }

    private static void validateWindow(Instant opens, Instant closes) {
        if (!closes.isAfter(opens)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "选课结束时间必须晚于选课开始时间");
        }
    }

    private static CatalogDtos.TermSummary toSummary(Term t) {
        return new CatalogDtos.TermSummary(
                t.id,
                t.name,
                t.weekCount,
                t.startsOn,
                t.enrollmentOpens,
                t.enrollmentCloses
        );
    }
}
