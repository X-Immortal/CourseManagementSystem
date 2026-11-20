package edu.course.catalog;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/terms")
class TermController {
    private final TermService terms;

    TermController(TermService terms) {
        this.terms = terms;
    }

    @GetMapping
    List<CatalogDtos.TermSummary> listTerms() {
        return terms.listTerms();
    }
}
