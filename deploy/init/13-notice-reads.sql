CREATE TABLE change_notice_read (
    change_id bigint NOT NULL REFERENCES teaching_change,
    student_id bigint NOT NULL REFERENCES app_user,
    read_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY(change_id, student_id)
);
