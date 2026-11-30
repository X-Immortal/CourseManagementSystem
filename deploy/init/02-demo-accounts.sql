INSERT INTO app_user (id, username, password_hash, display_name, role, major, entry_year)
SELECT id, username, '$2b$12$w2uypPpLnrurB.bjIHvxWef6tgrTNR3cZW0r0QejXLtiojOfg1X1W', display_name, role, major, entry_year
FROM (VALUES
  (1, 'student', '林初', 'STUDENT', '软件工程', 2024),
  (2, 'teacher', '沈清和', 'TEACHER', NULL, NULL),
  (3, 'admin', '教务演示员', 'ADMIN', NULL, NULL),
  (4, 'student2', '何远', 'STUDENT', '软件工程', 2024),
  (5, 'teacher2', '赵以安', 'TEACHER', NULL, NULL)
) AS sample(id, username, display_name, role, major, entry_year);
ALTER TABLE app_user ALTER COLUMN id RESTART WITH 6;
