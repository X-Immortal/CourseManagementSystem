package edu.course.catalog;

public final class CatalogEnums {
    private CatalogEnums() {}

    public enum TimeKind {
        FIXED,
        FLEXIBLE,
        UNSCHEDULED
    }

    public enum SectionStatus {
        DRAFT,
        PUBLISHED,
        CLOSED,
        CANCELLED
    }

    public enum EnrollmentSource {
        SELF,
        ASSIGNED
    }
}
