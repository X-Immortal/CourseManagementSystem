#!/usr/bin/env python3
"""使用初始演示学期验证学生检索、课表、选退和并发名额；结束时退回本次新增关系。"""

import argparse
from concurrent.futures import ThreadPoolExecutor
import json
from threading import Barrier
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import Request, urlopen


class Student:
    def __init__(self, base, username, password):
        self.base = base.rstrip('/')
        self.token = ''
        reply = self.call('POST', '/auth/student/login', {'username': username, 'password': password})
        self.token = reply['accessToken']

    def call(self, method, path, body=None, expect=200):
        headers = {'X-Requested-With': 'CourseManagementSystem'}
        if self.token:
            headers['Authorization'] = 'Bearer ' + self.token
        if body is not None:
            headers['Content-Type'] = 'application/json'
        request = Request(self.base + path, headers=headers, method=method,
                          data=None if body is None else json.dumps(body).encode())
        try:
            with urlopen(request, timeout=20) as response:
                status, data = response.status, response.read()
        except HTTPError as exc:
            status, data = exc.code, exc.read()
        assert status in (expect if isinstance(expect, tuple) else (expect,)), (method, path, status, data.decode())
        return json.loads(data) if data else None

    def search(self, **params):
        return self.call('GET', '/student/sections?' + urlencode({'termId': 2, 'size': 100, **params}))

    def detail(self, section):
        return self.call('GET', f'/student/sections/{section}')

    def change(self, section, *, add=True, expect=204):
        return self.call('PUT' if add else 'DELETE', f'/student/enrollments/{section}', expect=expect)

    def receipt(self, section):
        return self.call('GET', f'/student/enrollments/{section}')

    def history(self):
        return self.call('GET', '/student/enrollment-history?termId=2')


def ids(page):
    return {row['section']['id'] for row in page['items']}


def kinds(reasons):
    return {r['kind'] for r in reasons}


def check_filters(student):
    assert ids(student.search(keyword='人机交互系统')) == {1, 2}
    assert ids(student.search(name='人机交互', code='250003', campus='鼓楼', teacher='沈清和',
                              department='软件学院', category='专业核心', weekday=2, period=3)) == {1}
    assert not ids(student.search(name='美育与审美', hideFull='true'))
    assert ids(student.search(name='美育与审美')) == {4}
    assert not ids(student.search(courseId=3, hideConflict='true'))
    assert {8, 9}.issubset(ids(student.search(hideConflict='true')))
    assert not ids(student.search(campus='仙林', weekday=4, period=8))
    gaps = student.call('GET', '/student/enrollment-gaps?termId=2')
    assert gaps and all(g['name'] for g in gaps)
    assert any(ids(student.search(categoryId=g['id'])) for g in gaps)
    assert not ids(student.search(categoryId=999999))
    assert student.search(size=1, page=2)['total'] == student.search(size=1, page=1)['total']
    assert ids(student.search(size=1, page=1)).isdisjoint(ids(student.search(size=1, page=2)))
    student.call('GET', '/student/sections/11', expect=404)


def check_rules(student, other):
    before = student.detail(3)
    alert, = before['check']['schedule']
    assert (alert['kind'], alert['source'], alert['sectionId']) == ('CONFLICT', 'ASSIGNED', 1)
    assert (alert['weekday'], alert['firstPeriod'], alert['lastPeriod'], alert['weeks']) == (2, 3, 4, list(range(2, 19)))
    assert 'CONFLICT' in kinds(student.change(3, expect=409)['reasons'])
    assert before['section']['occupied'] == student.detail(3)['section']['occupied']
    assert 'CAMPUS_TRANSFER' in kinds(student.detail(2)['check']['schedule'])
    assert 'CAMPUS_TRANSFER' not in kinds(student.detail(2)['check']['addBlocks'])
    assert 'MAJOR' in kinds(student.change(13, expect=409)['reasons'])
    for actor, section, reason in [(student, 1, 'ASSIGNED'), (other, 12, 'REQUIRED'), (student, 10, 'DROP_DEADLINE')]:
        assert reason in kinds(actor.change(section, add=False, expect=409)['reasons'])
    assert 'WINDOW_ENDED' in kinds(student.change(7, add=False, expect=409)['reasons'])
    assert 7 not in student.detail(10)['meetings'][0]['weeks']
    official = student.call('GET', '/student/enrollments?termId=1')
    assert [row['section']['id'] for row in official] == [7]


def check_selection(student):
    for section in (8, 9):
        assert 'UNKNOWN_TIME' in kinds(student.detail(section)['check']['warnings'])
        student.change(section)
        assert student.receipt(section) == {'sectionId': section, 'active': True, 'source': 'SELF'}
        rows = student.call('GET', '/student/enrollments?termId=2')
        assert any(r['section']['id'] == section and not r['meetings'] for r in rows)
        student.change(section, add=False)
    student.change(5)
    assert 'SAME_COURSE' in kinds(student.change(6, expect=409)['reasons'])
    student.change(5, add=False)
    student.change(6)
    assert student.receipt(6)['active'] and not student.receipt(5)['active']
    student.change(6, add=False)


def check_last_seat(students):
    barrier = Barrier(2)

    def compete(actor):
        barrier.wait(timeout=10)
        response = actor.change(5, expect=(204, 409))
        if response is None:
            return True
        assert 'FULL' in kinds(response['reasons'])
        return False

    with ThreadPoolExecutor(max_workers=2) as pool:
        results = list(pool.map(compete, students))
    assert sorted(results) == [False, True], results
    winner, loser = students[results.index(True)], students[results.index(False)]
    history = winner.history()
    winner.change(5)
    assert winner.history() == history
    assert winner.detail(5)['section']['occupied'] == 1
    winner.change(5, add=False)
    loser.change(5)
    assert loser.receipt(5)['active']
    loser.change(5, add=False)
    assert loser.detail(5)['section']['occupied'] == 0


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--base-url', default='http://127.0.0.1:8180/api')
    parser.add_argument('--password', default='CourseDemo2026!')
    args = parser.parse_args()
    students = [Student(args.base_url, name, args.password) for name in ('student', 'student2')]
    student, other = students
    touched = {student: (5, 6, 8, 9), other: (5,)}
    for actor, sections in touched.items():
        assert all(not actor.receipt(s)['active'] for s in sections), '测试班级已有正式关系，请使用初始演示数据'
    try:
        check_filters(student)
        check_rules(student, other)
        check_selection(student)
        check_last_seat(students)
    finally:
        for actor, sections in touched.items():
            for section in sections:
                if actor.receipt(section)['active']:
                    actor.change(section, add=False)
    print('已验证教学班检索、培养缺口、逐周冲突、选退资格、重复请求、换班、核对与末席并发。')


if __name__ == '__main__':
    main()
