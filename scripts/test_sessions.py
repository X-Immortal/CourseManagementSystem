#!/usr/bin/env python3
"""在运行中的演示环境验证三个角色的会话边界及轮换。"""
import argparse
import json
from http.cookiejar import CookieJar
from urllib.error import HTTPError
from urllib.request import HTTPCookieProcessor, ProxyHandler, Request, build_opener


def request(opener, url, *, body=None, headers=None, expected=200):
    payload = None if body is None else json.dumps(body).encode()
    req = Request(url, data=payload, headers={"Content-Type": "application/json", **(headers or {})})
    try:
        response = opener.open(req, timeout=10)
    except HTTPError as error:
        response = error
    with response:
        raw = response.read()
        assert response.status == expected, (url, expected, response.status, raw[:300])
        return json.loads(raw) if raw else None


def run(base):
    base = base.rstrip("/")
    headers = {"X-Requested-With": "CourseManagementSystem"}
    jar = CookieJar()
    client = build_opener(ProxyHandler({}), HTTPCookieProcessor(jar))
    anonymous = build_opener(ProxyHandler({}))
    request(anonymous, base + "/terms", expected=401)
    for role in ("student", "teacher", "admin"):
        url = base + "/auth/" + role
        body = {"username": role, "password": "CourseDemo2026!"}
        request(client, url + "/login", body=body, expected=404)
        wrong_portal = "admin" if role != "admin" else "teacher"
        request(client, base + "/auth/" + wrong_portal + "/login", headers=headers, body=body, expected=401)
        session = request(client, url + "/login", headers=headers, body=body)
        assert session["user"]["role"] == role.upper(), session["user"]
        cookie = next(c for c in jar if c.path == "/api/auth/" + role)
        assert cookie.has_nonstandard_attr("HttpOnly") and cookie.get_nonstandard_attr("SameSite") == "Strict"
        old_cookie = "course_refresh=" + cookie.value
        session = request(client, url + "/refresh", headers=headers, body={})
        request(anonymous, url + "/refresh", headers={**headers, "Cookie": old_cookie}, body={}, expected=401)
        token = {"Authorization": "Bearer " + session["accessToken"]}
        denied = "/admin/sections?termId=2" if role != "admin" else "/teacher/sections?termId=2"
        request(client, base + denied, headers=token, expected=403)
        print(role + " 登录、角色隔离与单次刷新凭证通过")
    assert len(list(jar)) == 3
    request(client, base + "/auth/student/logout", headers=headers, body={}, expected=204)
    request(client, base + "/auth/student/refresh", headers=headers, body={}, expected=401)
    for role in ("teacher", "admin"):
        request(client, base + "/auth/" + role + "/refresh", headers=headers, body={})
        request(client, base + "/auth/" + role + "/logout", headers=headers, body={}, expected=204)
    assert not list(jar)
    print("三端同时登录及单端退出隔离通过")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default="http://localhost:8170/api")
    run(parser.parse_args().base_url)
