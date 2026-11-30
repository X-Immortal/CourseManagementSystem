#!/usr/bin/env python3
"""经 HTTP 在演示实例新增独立测试学期，验证开课、变更、名单与通知。"""
import argparse
import json
import uuid
from concurrent.futures import ThreadPoolExecutor
from urllib.error import HTTPError
from urllib.request import ProxyHandler, Request, build_opener


def run(base):
    tokens = {}

    def call(user, method, path, body=None, expected=(200, 201, 204)):
        headers = {"Content-Type": "application/json", "X-Requested-With": "CourseManagementSystem"}
        if user in tokens:
            headers["Authorization"] = "Bearer " + tokens[user]
        req = Request(base.rstrip("/") + path, method=method, headers=headers,
                      data=json.dumps(body).encode() if body is not None else None)
        try:
            response = build_opener(ProxyHandler({})).open(req, timeout=15)
        except HTTPError as error:
            response = error
        with response:
            raw = response.read()
            assert response.status in expected, (method, path, response.status, raw[:500])
            return json.loads(raw) if raw else None

    for user in ("admin", "teacher", "teacher2", "student", "student2"):
        session = call(None, "POST", "/auth/" + user.rstrip("2") + "/login",
                       {"username": user, "password": "CourseDemo2026!"})
        tokens[user] = session["accessToken"]

    suffix = uuid.uuid4().hex[:10]
    term_form = dict(name="开课验证 " + suffix, startsOn="2020-01-06", weekCount=18,
                     enrollmentOpens="2020-01-01T00:00:00Z", enrollmentCloses="2099-01-01T00:00:00Z")
    term = call("admin", "POST", "/admin/terms", term_form)
    terms = call("student", "GET", "/terms")
    assert terms == sorted(terms, key=lambda t: (t["startsOn"], t["id"]), reverse=True)
    course = call("admin", "POST", "/admin/courses", dict(code=suffix, name="排课验证", credits=2,
                  department="验证学院", category="选修", description="课堂与研讨"))
    rules = dict(capacity=3, requiredMajor=None, requiredYear=None, addDeadline=None, dropDeadline=None)
    lesson = dict(weekday=2, firstPeriod=3, lastPeriod=4, room="教室 A", weeks=[12, 13, 14])
    draft = dict(termId=term, courseId=course, teacherId=2, classCode="01", campus="校区 A",
                 timeKind="FIXED", rules=rules, meetings=[lesson])
    section = call("admin", "POST", "/admin/sections", draft)
    path = "/admin/sections/" + str(section)
    teacher_path = "/teacher/sections/" + str(section)
    preview = call("admin", "GET", path + "/preview")
    assert preview["details"]["section"]["name"] == "排课验证" and not preview["conflicts"]
    assert preview["details"]["effective"][0]["weeks"] == [12, 13, 14]
    call("admin", "POST", path + "/publish")
    call("teacher2", "GET", teacher_path + "/roster", expected=(403,))
    call("admin", "PUT", "/admin/terms/" + str(term), dict(term_form, weekCount=11), expected=(409,))
    content = dict(syllabus="课堂观察", assessment="项目评估", calendar="第 12 周研讨")
    with ThreadPoolExecutor(2) as pool:
        a = pool.submit(call, "teacher", "PUT", teacher_path + "/content", content)
        b = pool.submit(call, "admin", "PUT", path + "/rules", dict(rules, capacity=4))
        a.result()
        b.result()
    edited = call("admin", "GET", path)["section"]
    assert edited["capacity"] == 4 and edited["syllabus"] == content["syllabus"]

    enrollment = "/student/enrollments/" + str(section)
    call("student", "PUT", enrollment)
    call("student2", "PUT", enrollment)
    call("admin", "PUT", path + "/rules", dict(rules, capacity=1), expected=(409,))
    call("student2", "DELETE", enrollment)
    meeting = preview["details"]["meetings"][0]["id"]
    cancel = dict(meetingId=meeting, weeks=[12], kind="CANCEL", reason="课程停讲")
    cid = call("teacher", "POST", "/teacher/changes", cancel)
    call("teacher2", "POST", "/teacher/changes", cancel, expected=(403,))
    assert call("teacher", "GET", teacher_path)["effective"][0]["weeks"] == [12, 13, 14]
    call("admin", "POST", f"/admin/changes/{cid}/decision", {"approve": True})
    move = dict(meetingId=meeting, weeks=[13], kind="MOVE", weekday=4,
                firstPeriod=7, lastPeriod=8, room="教室 B", reason="课堂讨论")
    move_id = call("admin", "POST", "/admin/changes", move)
    effective = call("teacher", "GET", teacher_path)["effective"]
    assert {(tuple(x["weeks"]), x["weekday"], x["room"]) for x in effective} == {
        ((13,), 4, "教室 B"), ((14,), 2, "教室 A")}
    room = dict(meetingId=meeting, weeks=[13], kind="ROOM", room="教室 C", reason="更换教室")
    pending = call("teacher", "POST", "/teacher/changes", room)
    call("admin", "POST", "/admin/changes", dict(room, room="教室 D"))
    call("admin", "POST", f"/admin/changes/{pending}/decision", {"approve": True}, expected=(409,))
    call("admin", "POST", f"/admin/changes/{pending}/decision", {"approve": False, "note": "已另行安排"})

    notices = f"/student/notices?termId={term}"
    first = next(n for n in call("student", "GET", notices) if n["id"] == move_id)
    assert first["unread"] and first["weeks"] == [13] and first["room"] == "教室 A"
    assert first["newRoom"] == "教室 B" and first["decidedAt"]
    call("student2", "PUT", enrollment)
    assert call("student2", "GET", notices) == []
    call("student2", "PUT", f"/student/notices/{move_id}/read", expected=(404,))
    call("student", "DELETE", enrollment)
    call("student", "PUT", f"/student/notices/{move_id}/read")
    assert not next(n for n in call("student", "GET", notices) if n["id"] == move_id)["unread"]
    call("admin", "POST", path + "/close")
    overlap = call("admin", "POST", "/admin/sections", dict(draft, classCode="02", teacherId=5))
    other = f"/admin/sections/{overlap}"
    clashes = call("admin", "GET", other + "/preview")["conflicts"]
    assert {c["week"] for c in clashes} == {14} and all(c["roomConflict"] for c in clashes)
    call("admin", "POST", other + "/publish", expected=(409,))
    call("admin", "PUT", other, dict(draft, classCode="02", meetings=[dict(lesson, weeks=[12])]))
    call("admin", "POST", other + "/publish")
    with ThreadPoolExecutor(2) as pool:
        a = pool.submit(call, "admin", "POST", other + "/close", None, (204, 409))
        b = pool.submit(call, "admin", "POST", other + "/cancel", {"reason": "合班"})
        a.result()
        b.result()
    assert call("admin", "GET", other)["section"]["status"] == "CANCELLED"
    call("admin", "POST", path + "/cancel", {"reason": "测试结束"})
    assert not call("teacher", "GET", teacher_path + "/roster")
    print("开课发布、教师权限、并发内容与容量、逐周变更、审批复核、收件人快照、结选占用和停开验证通过")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--base-url", "--base", dest="base", default="http://127.0.0.1:8170/api")
    run(parser.parse_args().base)
