package edu.course.academic;

public enum SectionStatus {
    DRAFT,
    PUBLISHED,
    CLOSED,
    CANCELLED;

    public boolean isTeaching() {
        return this == PUBLISHED || this == CLOSED;
    }
}
