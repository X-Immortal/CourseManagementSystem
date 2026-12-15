package edu.course.schoolsync;

import static org.assertj.core.api.Assertions.assertThat;

import edu.course.support.IntegrationSupport;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

@TestPropertySource(properties = "app.school-sync.mode=fixture")
class SchoolSyncIntegrationTests extends IntegrationSupport {

    @Test
    void syncsFixtureDataIntoExistingViewsAndClearsCleanlyWithoutAffectingOtherStudents() throws Exception {
        JsonNode otherBefore = call(student2, "GET", "/student/enrollments?termId=3", null, 200);
        int otherBeforeCount = otherBefore.size();

        // 1) student 发起同步（fixture 模式直接落库）
        JsonNode started = call(student, "POST", "/student/school-sync/start", null, 200);
        long runId = started.get("runId").asLong();
        assertThat(started.get("status").asString()).isEqualTo("APPLIED");
        assertThat(started.get("sourceMode").asString()).isEqualTo("FIXTURE");

        // 2) 查询同步状态与运行摘要
        JsonNode run = call(student, "GET", "/student/school-sync/runs/" + runId, null, 200);
        assertThat(run.get("status").asString()).isEqualTo("APPLIED");
        assertThat(run.get("sources").size()).isGreaterThanOrEqualTo(3);

        JsonNode status = call(student, "GET", "/student/school-sync/status", null, 200);
        assertThat(status.get("dataMode").asString()).isEqualTo("SCHOOL_SNAPSHOT");
        long currentTermId = status.get("currentTermId").asLong();

        // 3) 我的课表直接读取同步后的在修教学班与真实教师名
        JsonNode official = call(student, "GET", "/student/enrollments?termId=" + currentTermId, null, 200);
        assertThat(official.size()).isEqualTo(3);
        boolean foundRealTeacher = false;
        for (JsonNode entry : official) {
            if ("25000310".equals(entry.path("section").path("code").asString())) {
                assertThat(entry.path("section").path("teacher").asString()).isEqualTo("刘钦,丁二玉");
                foundRealTeacher = true;
            }
        }
        assertThat(foundRealTeacher).isTrue();

        // 4) 可解释推荐接口正常工作，且不推荐已在修课程
        JsonNode rec = call(student, "GET", "/student/recommendations?termId=" + currentTermId, null, 200);
        assertThat(rec.has("items")).isTrue();
        for (JsonNode item : rec.get("items")) {
            assertThat(item.path("entry").path("section").path("code").asString()).isNotEqualTo("25000310");
            assertThat(item.path("reason").asString()).isNotBlank();
        }

        // 5) 另一学生账号数据完全隔离不受影响
        JsonNode otherAfter = call(student2, "GET", "/student/enrollments?termId=3", null, 200);
        assertThat(otherAfter.size()).isEqualTo(otherBeforeCount);

        // 6) 清除本人快照后恢复 LOCAL_DEMO
        call(student, "DELETE", "/student/school-sync/snapshot", null, 204);
        JsonNode statusAfter = call(student, "GET", "/student/school-sync/status", null, 200);
        assertThat(statusAfter.get("dataMode").asString()).isEqualTo("LOCAL_DEMO");
    }
}
