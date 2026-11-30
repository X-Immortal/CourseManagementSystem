"""用独立的初始演示库验证培养版本、成绩复核与学分追溯。测试会修改演示数据。"""
import argparse
import json
import urllib.error
import urllib.request
from uuid import uuid4


class Client:
    def __init__(self, base_url, role, username):
        self.base_url = base_url.rstrip("/")
        self.token = None
        session = self.request("POST", f"/auth/{role}/login", {
            "username": username, "password": "CourseDemo2026!",
        })
        self.token = session["accessToken"]

    def request(self, method, path, body=None, expected=200):
        headers = {"Content-Type": "application/json", "X-Requested-With": "CourseManagementSystem"}
        if self.token:
            headers["Authorization"] = "Bearer " + self.token
        request = urllib.request.Request(self.base_url + path, method=method, headers=headers,
                                         data=None if body is None else json.dumps(body).encode())
        try:
            response = urllib.request.urlopen(request, timeout=15)
        except urllib.error.HTTPError as e:
            response = e
        with response:
            data = response.read().decode()
            assert response.status == expected, f"{method} {path}: {response.status} {data}"
            return json.loads(data) if data else None


def grade(score=None, label=None, passed=True):
    return {"score": score, "gradeLabel": label, "passed": passed}


def run(base_url):
    student = Client(base_url, "student", "student")
    other = Client(base_url, "student", "student2")
    teacher = Client(base_url, "teacher", "teacher")
    admin = Client(base_url, "admin", "admin")

    def progress(term=2):
        return student.request("GET", f"/student/progress?termId={term}")

    overview = progress()
    spring = progress(1)
    assert overview["version"]["code"] == "SE-2024-V1"
    assert other.request("GET", "/student/progress?termId=2")["version"] is None
    assert spring["counts"]["completedCredits"] == overview["counts"]["completedCredits"] == 1
    assert overview["pendingRecognition"] == overview["pendingConfirmation"] == 1
    pe = spring["confirmed"][0]
    assert (pe["courseCode"], pe["catalogCredits"], pe["recognizedCredits"]) == ("PE105", .75, 1)
    assert {r["recognition"] for r in overview["confirmed"]} == {"COUNTED", "REPEAT"}
    core = next(c for c in overview["categories"] if c["name"] == "专业核心")
    assert [c["courseId"] for c in core["missingRequired"]] == [1]
    assert all("score" not in s and "gradeLabel" not in s for s in overview["studying"])
    print("培养版本绑定、在修、必选缺口和两学期重复认定通过")

    roster_path = "/teacher/results/sections/1/roster"
    teacher_path = "/teacher/results/sections/1/students/1"
    teacher.request("GET", "/teacher/results/sections/2/roster", expected=403)
    teacher.request("PUT", "/teacher/results/sections/1/students/4", grade(85), expected=409)
    teacher.request("PUT", teacher_path, grade(), expected=400)
    draft_id = teacher.request("PUT", teacher_path, grade(74))
    assert all(r["id"] != draft_id for r in progress()["confirmed"])
    assert teacher.request("POST", teacher_path + "/submit", grade(74)) == draft_id
    admin_path = f"/admin/results/{draft_id}"
    teacher.request("PUT", teacher_path, grade(75), expected=409)
    admin.request("POST", admin_path + "/return", {"reason": "核对项目总评"})
    assert teacher.request("GET", roster_path)[0]["reviewNote"] == "核对项目总评"
    assert teacher.request("POST", teacher_path + "/submit", grade(81)) == draft_id
    admin.request("POST", admin_path + "/confirm", {"decision": {"categoryId": 5}}, expected=400)
    assert teacher.request("GET", roster_path)[0]["status"] == "SUBMITTED"
    admin.request("POST", admin_path + "/confirm", {})
    assert progress()["counts"]["completedCredits"] == 4
    print("教师名单归属、草稿隐藏、提交退回和培养类别校验通过")

    direct = {"studentId": 1, "termId": 2, "courseId": 9, "grade": grade(88)}
    previous = teacher.request("GET", "/teacher/results/sections/10/roster")[0]["resultId"]
    assert admin.request("POST", "/admin/results", direct) == previous
    admin.request("POST", "/admin/results", direct, expected=409)
    roster = teacher.request("GET", "/teacher/results/sections/10/roster")
    assert len(roster) == 1 and (roster[0]["status"], roster[0]["score"]) == ("CONFIRMED", 88)
    assert progress()["counts"]["completedCredits"] == 6
    assert sum(r["courseId"] == 9 for r in progress()["confirmed"]) == 1
    admin.request("POST", f"/admin/results/{previous}/correct", {"grade": grade(90), "reason": "复核原始分数"})
    score_change = student.request("GET", f"/student/progress/results/{previous}/history")[0]
    assert (score_change["beforeScore"], score_change["afterScore"]) == (88, 90)

    no_section = admin.request("POST", "/admin/results", {
        "studentId": 4, "termId": 1, "courseId": 8, "grade": grade(label="通过"),
    })
    assert other.request("GET", "/student/progress?termId=1")["confirmed"][0]["recognition"] == "UNASSIGNED"
    student.request("GET", f"/student/progress/results/{no_section}/history", expected=404)
    student.request("GET", "/admin/results?termId=2", expected=403)
    activity = admin.request("GET", "/activity?termId=1&action=REGISTER_RESULT")
    assert any(str(no_section) in event["detail"] for event in activity["entries"])
    print("教务直录共用一次修读、分数更正、待认定和跨角色访问检查通过")

    course_path = "/admin/courses/6"
    original = next(c for c in admin.request("GET", "/admin/courses") if c["id"] == 6)
    catalog = {k: original[k] for k in ("code", "name", "credits", "category", "department", "description")}
    admin.request("PUT", course_path, {**catalog, "name": "修订后的体育课", "code": "PE105-REV", "credits": 2})
    try:
        version = {"code": "SE-VERIFY-" + uuid4().hex[:8], "name": "软件工程修订方案", "major": "软件工程",
                   "entryYear": 2024, "studyType": "本科", "minCredits": 2, "notes": "验证修订版",
                   "categories": [{"name": "体育实践", "minCredits": 2, "minCourses": 1, "notes": "",
                                   "children": [], "courses": [{"courseId": 6, "required": True, "credits": 2,
                                                                "ruleNote": "按修订规则认定"}]}]}
        new_id = admin.request("POST", "/admin/programs", version)
        admin.request("POST", "/admin/programs", version, expected=409)
        assert progress()["version"]["id"] == 1
        admin.request("PUT", "/admin/programs/students/1", {"versionId": new_id})
        rebound = progress(1)
        assert rebound["counts"]["completedCredits"] == 0
        old = rebound["confirmed"][0]
        assert old["recognition"] == "OTHER_VERSION"
        for field in ("courseCode", "courseName", "catalogCredits", "categoryPath", "versionCode", "ruleNote",
                      "confirmedName", "confirmedAt", "recognizedCredits"):
            assert old[field] == pe[field], field
        admin.request("POST", f"/admin/results/{pe['id']}/correct",
                      {"grade": grade(label="优秀"), "reason": "复核原始等级"})
        log = student.request("GET", f"/student/progress/results/{pe['id']}/history")[0]
        assert (log["beforeGrade"], log["afterGrade"], log["beforeCategory"]) == ("良好", "优秀", "公共必修")
        assert log["beforeVersion"] == log["afterVersion"] == pe["versionCode"]
        assert log["beforeRule"] == log["afterRule"] == pe["ruleNote"]
    finally:
        admin.request("PUT", course_path, catalog)
        admin.request("PUT", "/admin/programs/students/1", {"versionId": 1})
    print("版本修订与显式换绑、目录快照以及等级更正历史通过")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default="http://127.0.0.1:8170/api")
    run(parser.parse_args().base_url)
