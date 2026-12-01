package edu.course.results;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

class GradeTest {
    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private static final Validator VALIDATOR = FACTORY.getValidator();

    @AfterAll
    static void closeValidator() { FACTORY.close(); }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\n"})
    void missingScoreAndBlankGradeAreRejected(String label) {
        var grade = new ResultModels.Grade(null, label, true);
        assertNull(grade.gradeLabel());
        assertFalse(grade.isProvided());
        assertFalse(VALIDATOR.validate(grade).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "59.99", "60", "100", "100.00"})
    void scoresIncludeBothEndpoints(String value) {
        assertTrue(VALIDATOR.validate(new ResultModels.Grade(new BigDecimal(value), null, false)).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "100.01", "60.001"})
    void outOfRangeOrOverpreciseScoresAreRejected(String value) {
        assertFalse(VALIDATOR.validate(new ResultModels.Grade(new BigDecimal(value), null, true)).isEmpty());
    }

    @Test
    void labelIsTrimmedAndPassDecisionIsRequired() {
        var grade = new ResultModels.Grade(null, "  优秀  ", true);
        assertEquals("优秀", grade.gradeLabel());
        assertTrue(VALIDATOR.validate(grade).isEmpty());
        assertFalse(VALIDATOR.validate(new ResultModels.Grade(BigDecimal.TEN, null, null)).isEmpty());
    }
}
