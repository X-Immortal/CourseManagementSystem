#!/usr/bin/env python3
"""演示环境登录与选课集成验证。

接口来源：
- backend/src/main/java/edu/course/identity/SessionController.java
- backend/src/main/java/edu/course/enrollment/StudentEnrollmentController.java
- backend/src/main/java/edu/course/enrollment/EnrollmentService.java

种子来源：deploy/init/01-accounts.sql、02-demo-accounts.sql、10-academic.sql、11-demo-catalog.sql。

用例依赖的初始状态（脚本开始时逐项断言）：
- 学期 id=2（2026—2027 秋季学期）的补选轮次开放；
- student 已选教学班 1（指选）与 10（自选），student2 已选教学班 4；
- 教学班 5 容量 1、当前 0 人，教学班 3 与指选教学班 1 只在周二第 3—4 节、第 2—18 周重叠。

脚本只通过接口读写，新增的选课在结束时用退课接口撤销，两个学生的初始记录保持不变；
不以数据库直写、清理数据卷或删除文件的方式重置状态，也不启动或停止任何服务。

用法：
    python scripts/test_enrollment.py --base-url http://127.0.0.1:8180/api
"""

import argparse
import json
import sys
import threading
import traceback
from concurrent.futures import ThreadPoolExecutor
from dataclasses import dataclass, field
from http.cookiejar import CookieJar
from urllib.error import HTTPError, URLError
from urllib.request import HTTPCookieProcessor, ProxyHandler, Request, build_opener

DEMO_PASSWORD = 'CourseDemo2026!'  # frontend/packages/shared/src/config/portals.ts
TERM_ID = 2  # 11-demo-catalog.sql：2026—2027 秋季学期
TEST_SECTIONS = (3, 5, 8)  # 本轮可能新增、结束前需要撤销的选课


class CaseFailure(Exception):
    """用例断言失败，消息直接说明场景、期望与实际值。"""


@dataclass
class Reply:
    status: int
    body: object
    headers: dict = field(default_factory=dict)


def decode(payload: bytes):
    text = payload.decode('utf-8', 'replace').strip()
    if not text:
        return None
    try:
        return json.loads(text)
    except json.JSONDecodeError:
        return text


def detail(reply: Reply) -> str:
    """ProblemDetail 的 detail 字段，回退到 message、title 或纯文本响应体。"""
    body = reply.body
    if isinstance(body, dict):
        for key in ('detail', 'message', 'title'):
            value = body.get(key)
            if isinstance(value, str) and value.strip():
                return value.strip()
    if isinstance(body, str):
        return body.strip()
    return ''


def expect(reply: Reply, status: int, action: str) -> Reply:
    if reply.status != status:
        raise CaseFailure(f'{action} 期望 HTTP {status}，实际 {reply.status}：{detail(reply) or "（无提示）"}')
    return reply


def require_text(reply: Reply, text: str, action: str) -> None:
    actual = detail(reply)
    if text not in actual:
        raise CaseFailure(f'{action} 期望提示包含「{text}」，实际为「{actual or "（无提示）"}」')


class Portal:
    """一个登录入口的会话：独立的 Cookie 罐与访问令牌。"""

    def __init__(self, base: str, name: str, timeout: float = 20.0):
        self.base = base.rstrip('/')
        self.name = name
        self.timeout = timeout
        self.access = None
        self.jar = CookieJar()
        self.opener = build_opener(ProxyHandler({}), HTTPCookieProcessor(self.jar))
        self.anon = build_opener(ProxyHandler({}))

    def call(self, method: str, path: str, body=None, cookie=None) -> Reply:
        url = f'{self.base}{path}'
        data = None if body is None else json.dumps(body).encode('utf-8')
        request = Request(url, data=data, method=method)
        request.add_header('Accept', 'application/json, application/problem+json')
        request.add_header('X-Requested-With', 'CourseManagementSystem')
        if data is not None:
            request.add_header('Content-Type', 'application/json')
        if cookie:
            request.add_header('Cookie', cookie)
        elif self.access:
            request.add_header('Authorization', f'Bearer {self.access}')
        opener = self.anon if cookie else self.opener
        try:
            with opener.open(request, timeout=self.timeout) as response:
                return Reply(response.status, decode(response.read()), dict(response.headers))
        except HTTPError as error:
            return Reply(error.code, decode(error.read()), dict(error.headers))
        except URLError as error:
            raise CaseFailure(
                f'无法连接 {url}：{error.reason}；请确认演示 API 已启动，且 --base-url 含 /api 前缀'
            ) from error

    def login(self, username: str, password: str) -> Reply:
        reply = self.call('POST', f'/auth/{self.name}/login', {'username': username, 'password': password})
        if reply.status == 200 and isinstance(reply.body, dict):
            self.username = username
            self.access = reply.body.get('accessToken')
        return reply

    def cookie(self, name: str = 'course_refresh'):
        for item in self.jar:
            if item.name == name:
                return item.value
        return None


def workspace(portal: Portal) -> dict:
    reply = expect(portal.call('GET', f'/student/workspace?termId={TERM_ID}'), 200, f'{portal.name} 读取工作区')
    if not isinstance(reply.body, dict) or 'entries' not in reply.body:
        raise CaseFailure(f'{portal.name} 读取工作区返回体缺少 entries 字段')
    return reply.body


def index(portal: Portal) -> dict:
    return {entry['section']['id']: entry for entry in workspace(portal)['entries']}


def case_login(ctx) -> str:
    checks = (
        ('student', 'STUDENT', '林初', f'/student/workspace?termId={TERM_ID}'),
        ('teacher', 'TEACHER', '沈清和', f'/teacher/sections?termId={TERM_ID}'),
        ('admin', 'ADMIN', '教务演示员', '/admin/terms'),
    )
    for name, role, display_name, probe in checks:
        portal = ctx[name]
        reply = portal.call('GET', probe)
        expect(reply, 200, f'{name} 端角色接口')
        payload = getattr(portal, 'session', None) or {}
        user = payload.get('user') or {}
        if user.get('role') != role:
            raise CaseFailure(f'{name} 端登录角色期望 {role}，实际 {user.get("role")}')
        if user.get('displayName') != display_name:
            raise CaseFailure(f'{name} 端登录显示名期望 {display_name}，实际 {user.get("displayName")}')
        if name == 'teacher' and not any(section.get('id') == 1 for section in reply.body):
            raise CaseFailure('教师端教学班列表应包含教学班 1')
        if name == 'admin' and not any(term.get('id') == TERM_ID for term in reply.body):
            raise CaseFailure(f'管理员端学期列表应包含学期 {TERM_ID}')
    return '学生、教师、管理员均登录成功并访问各自入口'


def case_wrong_entry(ctx) -> str:
    wrong_portal = Portal(ctx['base'], 'teacher', ctx['timeout'])
    reply = wrong_portal.login(ctx['username']['student'], ctx['password'])
    expect(reply, 401, '学生账号在教师入口登录')
    require_text(reply, '登录入口', '学生账号在教师入口登录')

    unknown = Portal(ctx['base'], 'intern', ctx['timeout'])
    reply = unknown.login(ctx['username']['student'], ctx['password'])
    expect(reply, 404, '不存在的登录入口')
    require_text(reply, '登录入口不存在', '不存在的登录入口')

    expect(ctx['student'].call('GET', f'/teacher/sections?termId={TERM_ID}'), 403, '学生令牌访问教师接口')
    expect(ctx['admin'].call('GET', f'/student/workspace?termId={TERM_ID}'), 403, '管理员令牌访问学生接口')
    return '错误入口返回 401 与 404，跨角色令牌访问返回 403'


def case_refresh(ctx) -> str:
    probe = Portal(ctx['base'], 'teacher', ctx['timeout'])
    expect(probe.login(ctx['username']['teacher'], ctx['password']), 200, '刷新用例的教师登录')
    first = probe.cookie()
    if not first:
        raise CaseFailure('教师登录响应未设置 course_refresh Cookie')

    expect(probe.call('POST', '/auth/teacher/refresh'), 200, '使用登录得到的刷新凭证')
    second = probe.cookie()
    if not second or second == first:
        raise CaseFailure('刷新后 course_refresh 应轮换为新值')

    stale = probe.call('POST', '/auth/teacher/refresh', cookie=f'course_refresh={first}')
    expect(stale, 401, '使用轮换前的旧刷新凭证')
    require_text(stale, '会话已失效', '使用轮换前的旧刷新凭证')

    expect(probe.call('POST', '/auth/teacher/refresh'), 200, '使用轮换后的刷新凭证')
    return '旧刷新凭证在轮换后返回 401，新凭证仍可继续刷新'


def case_seed_state(ctx) -> str:
    entries = index(ctx['student'])
    expected = {1, 2, 3, 4, 5, 6, 8, 9, 10, 12, 13}
    if not expected.issubset(entries):
        raise CaseFailure(
            f'学期 {TERM_ID} 已发布教学班期望 {sorted(expected)}，实际 {sorted(entries)}；'
            '请确认演示数据按 deploy/init 初始化且 TERM_ID 对应 2026—2027 秋季学期'
        )
    for section_id in (3, 5, 8):
        if any('补选轮次' in text for text in entries[section_id]['check']['restrictions']):
            raise CaseFailure(
                '学期 2 的补选轮次已关闭（种子写入时间超过 30 天）；'
                '请重新初始化演示数据后再运行，脚本不修改种子'
            )

    first = entries[1]
    if first['section']['source'] != 'ASSIGNED':
        raise CaseFailure(f'教学班 1 期望指选记录，实际 {first["section"]["source"]}')
    if '指选课程不可自助退选' not in first['check']['dropRestrictions']:
        raise CaseFailure(f'指选教学班 1 应禁止自助退选，实际 {first["check"]["dropRestrictions"]}')

    tenth = entries[10]
    if tenth['section']['source'] != 'SELF' or '已过本班退选期限' not in tenth['check']['dropRestrictions']:
        raise CaseFailure('教学班 10 应为已过退选期限的自选记录')

    fourth = entries[4]['section']
    if (fourth['capacity'], fourth['occupied']) != (1, 1):
        raise CaseFailure(f'教学班 4 期望容量 1/1，实际 {fourth["capacity"]}/{fourth["occupied"]}')
    if '教学班名额已满' not in entries[4]['check']['restrictions']:
        raise CaseFailure('教学班 4 应对未选学生提示名额已满')

    fifth = entries[5]['section']
    if (fifth['capacity'], fifth['occupied']) != (1, 0):
        raise CaseFailure(f'教学班 5 期望容量 1、已选 0，实际 {fifth["capacity"]}/{fifth["occupied"]}')
    if '限设计学专业' not in entries[13]['check']['restrictions']:
        raise CaseFailure('教学班 13 应对软件工程学生提示限设计学专业')
    if entries[8]['section']['timeKind'] != 'FLEXIBLE' or entries[9]['section']['timeKind'] != 'UNSCHEDULED':
        raise CaseFailure('教学班 8 应为自由时间、教学班 9 应为时间待确认')
    return f'学期 2 共 {len(entries)} 个可见教学班，初始选课与满额、限专业、自由时间状态与种子一致'


def case_designated_drop(ctx) -> str:
    reply = ctx['student'].call('DELETE', '/student/enrollments/1')
    expect(reply, 409, '退掉指选教学班 1')
    require_text(reply, '指选课程不可自助退选', '退掉指选教学班 1')

    entry = index(ctx['student'])[1]
    if entry['section']['source'] != 'ASSIGNED' or entry['section']['occupied'] != 1:
        raise CaseFailure(
            f'被拒后教学班 1 应保持指选与 1/40，实际 {entry["section"]["source"]}、{entry["section"]["occupied"]}/40'
        )
    return '指选教学班 1 退课被拒（409），记录保持 ASSIGNED、容量仍为 1/40'


def case_odd_even(ctx) -> str:
    student = ctx['student']
    entries = index(student)
    fifth, tenth = entries[5], entries[10]
    if fifth['section']['occupied'] != 0 or fifth['section']['source'] is not None:
        raise CaseFailure('前置：教学班 5 应保持 0/1 且未选入')

    slots_five = {(slot['weekday'], slot['firstPeriod'], slot['lastPeriod']) for slot in fifth['slots']}
    slots_ten = {(slot['weekday'], slot['firstPeriod'], slot['lastPeriod']) for slot in tenth['slots']}
    if slots_five != {(3, 3, 4)} or slots_ten != {(3, 3, 4)}:
        raise CaseFailure(f'前置：教学班 5 与 10 应同为星期三第 3—4 节，实际 {sorted(slots_five)} 与 {sorted(slots_ten)}')
    if any(slot['week'] % 2 for slot in fifth['slots']):
        raise CaseFailure('前置：教学班 5 的周次应为偶数周')
    if not all(slot['week'] % 2 for slot in tenth['slots']):
        raise CaseFailure('前置：教学班 10 的周次应为奇数周')
    if fifth['check']['conflicts']:
        raise CaseFailure(f'前置：偶周教学班 5 与奇周教学班 10 不应判冲突，实际 {fifth["check"]["conflicts"]}')

    expect(student.call('PUT', '/student/enrollments/5'), 204, '选入偶周教学班 5')
    entries = index(student)
    if entries[5]['section']['source'] != 'SELF' or entries[5]['section']['occupied'] != 1:
        raise CaseFailure('选入后教学班 5 应为 SELF 且容量 1/1')
    if entries[5]['check']['conflicts'] or entries[10]['check']['conflicts']:
        raise CaseFailure('选入后教学班 5 与 10 仍应无冲突项')

    expect(student.call('DELETE', '/student/enrollments/5'), 204, '退出偶周教学班 5')
    entries = index(student)
    if entries[5]['section']['source'] is not None or entries[5]['section']['occupied'] != 0:
        raise CaseFailure('退出后教学班 5 应恢复 0/1 且无选课记录')
    return '教学班 5（偶周）与教学班 10（奇周）同为星期三第 3—4 节仍不冲突，选入 1/1、退出 0/1'


def case_specific_weeks(ctx) -> str:
    student = ctx['student']
    occupied = index(student)[3]['section']['occupied']
    reply = student.call('PUT', '/student/enrollments/3')
    expect(reply, 409, '选入与指选课部分周次冲突的教学班 3')
    require_text(reply, '上课时间冲突', '选入教学班 3')

    entries = index(student)
    conflicts = entries[3]['check']['conflicts']
    if len(conflicts) != 1:
        raise CaseFailure(f'教学班 3 期望 1 条冲突记录，实际 {len(conflicts)} 条')
    conflict = conflicts[0]
    if (conflict['sectionId'], conflict['weekday'], conflict['firstPeriod'], conflict['lastPeriod']) != (1, 2, 3, 4):
        raise CaseFailure(
            f'冲突对象期望教学班 1、星期二第 3—4 节，实际教学班 {conflict["sectionId"]}、'
            f'星期 {conflict["weekday"]} 第 {conflict["firstPeriod"]}—{conflict["lastPeriod"]} 节'
        )
    if conflict['weeks'] != list(range(2, 19)):
        raise CaseFailure(f'冲突周次期望第 2—18 周（第 1 周不冲突），实际 {conflict["weeks"]}')
    if conflict['source'] != 'ASSIGNED':
        raise CaseFailure(f'冲突参照的选课来源期望 ASSIGNED，实际 {conflict["source"]}')
    if entries[3]['section']['source'] is not None or entries[3]['section']['occupied'] != occupied:
        raise CaseFailure('被拒后教学班 3 不应产生选课记录或占用名额')
    return '教学班 3 与指选教学班 1 只在第 2—18 周、星期二第 3—4 节重叠，第 1 周不冲突；提交 409 且未占名额'


def case_flexible(ctx) -> str:
    student = ctx['student']
    entries = index(student)
    if not any('自由时间或时间待确认' in text for text in entries[8]['check']['warnings']):
        raise CaseFailure(f'教学班 8 应提示自由时间未自动校验，实际 {entries[8]["check"]["warnings"]}')
    if entries[8]['check']['restrictions']:
        raise CaseFailure(f'教学班 8 不应有禁止选入的限制，实际 {entries[8]["check"]["restrictions"]}')

    expect(student.call('PUT', '/student/enrollments/8'), 204, '选入自由时间教学班 8')
    entries = index(student)
    if entries[8]['section']['source'] != 'SELF':
        raise CaseFailure('选入后教学班 8 应为 SELF')
    if not any('没有固定课时' in text for text in entries[1]['check']['warnings']):
        raise CaseFailure(f'已选自由时间课程后教学班 1 应提示未完成自动校验，实际 {entries[1]["check"]["warnings"]}')

    expect(student.call('DELETE', '/student/enrollments/8'), 204, '退出自由时间教学班 8')
    entries = index(student)
    if entries[8]['section']['source'] is not None:
        raise CaseFailure('退出后教学班 8 不应保留选课记录')
    if any('没有固定课时' in text for text in entries[1]['check']['warnings']):
        raise CaseFailure('退出后教学班 1 不应再提示缺少固定课时')
    return '自由时间教学班 8 带警告可选入，已选列表提示未自动校验，退出后警告消失'


def case_last_seat(ctx) -> str:
    for name in ('student', 'student2'):
        section = index(ctx[name])[5]['section']
        if section['occupied'] != 0 or section['source'] is not None:
            raise CaseFailure(f'前置：{name} 视角下教学班 5 应为 0/1，实际 {section["occupied"]}/1、{section["source"]}')

    barrier = threading.Barrier(2)

    def attempt(portal: Portal) -> Reply:
        barrier.wait(timeout=15)
        return portal.call('PUT', '/student/enrollments/5')

    with ThreadPoolExecutor(max_workers=2) as pool:
        futures = [pool.submit(attempt, ctx[name]) for name in ('student', 'student2')]
        results = [future.result(timeout=60) for future in futures]

    statuses = sorted(reply.status for reply in results)
    if statuses != [204, 409]:
        raise CaseFailure(f'两学生同时提交教学班 5 的最后一个空位，期望恰好一个 204、一个 409，实际 {statuses}')
    require_text(next(reply for reply in results if reply.status == 409), '教学班名额已满', '落败一方的提交')

    ctx['winner'] = ctx['student'] if results[0].status == 204 else ctx['student2']
    ctx['loser'] = ctx['student2'] if ctx['winner'] is ctx['student'] else ctx['student']
    winning = index(ctx['winner'])[5]['section']
    losing = index(ctx['loser'])[5]['section']
    if winning['source'] != 'SELF' or winning['occupied'] != 1:
        raise CaseFailure('获胜方应存在教学班 5 的 SELF 记录且容量为 1/1')
    if losing['source'] is not None:
        raise CaseFailure('落败方不应产生教学班 5 的选课记录')
    return f'{ctx["winner"].username} 得到最后一个空位，{ctx["loser"].username} 收到满额 409，容量为 1/1'


def case_duplicate(ctx) -> str:
    winner = ctx['winner']
    expect(winner.call('PUT', '/student/enrollments/5'), 204, '重复提交已选中的教学班 5')
    if index(winner)[5]['section']['occupied'] != 1:
        raise CaseFailure('重复提交后教学班 5 的有效人数应仍为 1')

    expect(ctx['student'].call('PUT', '/student/enrollments/1'), 204, '重复提交指选教学班 1')
    section = index(ctx['student'])[1]['section']
    if section['source'] != 'ASSIGNED' or section['occupied'] != 1:
        raise CaseFailure(f'重复提交后教学班 1 应保持 ASSIGNED 与 1/40，实际 {section["source"]}、{section["occupied"]}/40')
    return '重复提交不新增占位：教学班 5 仍为 1/1，教学班 1 仍为指选 1/40'


def case_release(ctx) -> str:
    winner, loser = ctx['winner'], ctx['loser']
    expect(winner.call('DELETE', '/student/enrollments/5'), 204, '获胜方退出教学班 5')
    if index(winner)[5]['section']['occupied'] != 0:
        raise CaseFailure('退课后教学班 5 应为 0/1')

    expect(loser.call('PUT', '/student/enrollments/5'), 204, '退课后另一学生选入教学班 5')
    section = index(loser)[5]['section']
    if section['source'] != 'SELF' or section['occupied'] != 1:
        raise CaseFailure('另一学生应成功占位教学班 5（SELF、1/1）')

    expect(loser.call('DELETE', '/student/enrollments/5'), 204, '恢复教学班 5 的空位')
    if index(loser)[5]['section']['occupied'] != 0:
        raise CaseFailure('恢复后教学班 5 应为 0/1')
    return '退课后空位被另一学生选入，再次退课后恢复 0/1'


def case_final_state(ctx) -> str:
    def sources(name: str) -> dict:
        return {
            section_id: entry['section']['source']
            for section_id, entry in index(ctx[name]).items()
            if entry['section']['source']
        }

    student_sources = sources('student')
    student2_sources = sources('student2')
    if student_sources != {1: 'ASSIGNED', 10: 'SELF'}:
        raise CaseFailure(f'student 的初始选课应保持为教学班 1（指选）与 10（自选），实际 {student_sources}')
    if student2_sources != {4: 'SELF'}:
        raise CaseFailure(f'student2 的初始选课应保持为教学班 4，实际 {student2_sources}')

    entries = index(ctx['student'])
    occupied = {section_id: entries[section_id]['section']['occupied'] for section_id in TEST_SECTIONS + (1,)}
    if occupied != {3: 0, 5: 0, 8: 0, 1: 1}:
        raise CaseFailure(f'本轮新增选课应已撤销（教学班 3/5/8 为 0 人、教学班 1 为 1 人），实际 {occupied}')
    return 'student 仍只有教学班 1（指选）与 10（自选），student2 仍只有教学班 4，新增选课均已撤销'


CASES = (
    ('三角色登录', case_login),
    ('错误入口', case_wrong_entry),
    ('刷新凭证轮换', case_refresh),
    ('种子前置状态', case_seed_state),
    ('指选禁退', case_designated_drop),
    ('单双周不冲突', case_odd_even),
    ('指定周次冲突', case_specific_weeks),
    ('自由时间警告', case_flexible),
    ('最后一席竞争', case_last_seat),
    ('重复选入', case_duplicate),
    ('退课后空位释放', case_release),
    ('初始选课保持', case_final_state),
)


def restore(ctx) -> list:
    dropped = []
    for name in ('student', 'student2'):
        portal = ctx[name]
        entries = index(portal)
        for section_id in TEST_SECTIONS:
            entry = entries.get(section_id)
            if entry and entry['section']['source'] == 'SELF':
                expect(portal.call('DELETE', f'/student/enrollments/{section_id}'), 204,
                       f'撤销 {name} 新增的教学班 {section_id}')
                dropped.append(f'{name}/教学班 {section_id}')
    return dropped


def parse_args(argv):
    parser = argparse.ArgumentParser(description='演示环境登录与选课集成验证（结束时撤销本轮新增的选课）')
    parser.add_argument('--base-url', default='http://127.0.0.1:8180/api',
                        help='演示 API 根地址，含 /api 前缀，默认 http://127.0.0.1:8180/api')
    parser.add_argument('--password', default=DEMO_PASSWORD, help='演示账号密码')
    parser.add_argument('--student', default='student', help='学生账号')
    parser.add_argument('--student2', default='student2', help='第二个学生账号，用于名额竞争与退课后选入')
    parser.add_argument('--teacher', default='teacher', help='教师账号')
    parser.add_argument('--admin', default='admin', help='管理员账号')
    parser.add_argument('--timeout', type=float, default=20.0, help='单个请求超时秒数')
    return parser.parse_args(argv)


def main(argv) -> int:
    args = parse_args(argv)
    base = args.base_url.rstrip('/')
    print(f'目标 API：{base}')
    print(f'学期 id={TERM_ID}；账号 {args.student}/{args.student2}/{args.teacher}/{args.admin}')

    ctx = {
        'base': base,
        'timeout': args.timeout,
        'password': args.password,
        'username': {'student': args.student, 'student2': args.student2,
                     'teacher': args.teacher, 'admin': args.admin},
    }
    try:
        for key, portal_name, username in (
            ('student', 'student', args.student),
            ('student2', 'student', args.student2),
            ('teacher', 'teacher', args.teacher),
            ('admin', 'admin', args.admin),
        ):
            portal = Portal(base, portal_name, args.timeout)
            reply = portal.login(username, args.password)
            if reply.status != 200:
                raise CaseFailure(
                    f'{portal_name} 入口登录账号 {username} 期望 200，实际 {reply.status}：'
                    f'{detail(reply) or "（无提示）"}；请确认演示数据已按 deploy/init 初始化'
                )
            portal.session = reply.body
            ctx[key] = portal
    except CaseFailure as failure:
        print(f'准备失败：{failure}')
        return 2

    try:
        for name in ('student','student2'):
            entries=index(ctx[name])
            for section_id in TEST_SECTIONS:
                if section_id not in entries or entries[section_id]['section']['source'] is not None:
                    raise CaseFailure(f'{name} 的教学班 {section_id} 不符合测试前置状态')
        case_seed_state(ctx)
        case_final_state(ctx)
    except CaseFailure as failure:
        print(f'准备失败：{failure}')
        return 2

    failures = 0
    for name, case in CASES:
        try:
            print(f'通过 {name}：{case(ctx)}')
        except CaseFailure as failure:
            failures += 1
            print(f'失败 {name}：{failure}')
        except Exception as error:  # 未知异常继续汇总，便于一次看到全部问题
            failures += 1
            print(f'失败 {name}：未预期的 {type(error).__name__}：{error}')
            traceback.print_exc()

    try:
        dropped = restore(ctx)
    except CaseFailure as failure:
        failures += 1
        print(f'失败 恢复初始选课：{failure}')
        dropped = []
    if dropped:
        print('已撤销本轮新增的选课：' + '、'.join(dropped))

    if failures:
        print(f'共 {len(CASES)} 项用例，{failures} 项失败')
        return 1
    print(f'共 {len(CASES)} 项用例，全部通过')
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
