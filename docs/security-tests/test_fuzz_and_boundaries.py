#!/usr/bin/env python3
"""
阶段二：模糊与边界测试脚本（Fuzzing & Boundary Validation）
向排盘（紫微/八字）、历法、搜索与登录表单发送边界与畸形输入，验证：
1. 不返回 5xx（服务器内部崩溃）；
2. 单请求响应时间不超过阈值（无 ReDoS/死循环）；
3. 响应体不泄露 Java 异常类名或堆栈（Exception / at com.foresight / java.lang）。
"""
import json
import os
import sys
import time
import urllib.error
import urllib.request

BASE = os.environ.get("BASE_URL", "http://127.0.0.1:8080").rstrip("/")
TIMEOUT = 10
LEAK_MARKERS = ("java.lang.", "at com.foresight.", "org.springframework.", "NullPointerException", "StackOverflowError")

RESULTS = []


def send_raw(method, path, raw_bytes=None, content_type="application/json"):
    url = BASE + path
    headers = {"Accept": "application/json"}
    if raw_bytes is not None:
        headers["Content-Type"] = content_type
    r = urllib.request.Request(url, data=raw_bytes, headers=headers, method=method)
    t0 = time.monotonic()
    try:
        with urllib.request.urlopen(r, timeout=TIMEOUT) as resp:
            body = resp.read().decode("utf-8", errors="replace")
            return resp.status, body, time.monotonic() - t0
    except urllib.error.HTTPError as e:
        body = e.read().decode("utf-8", errors="replace")
        return e.code, body, time.monotonic() - t0


def check(name, method, path, payload, raw=False):
    raw_bytes = payload.encode("utf-8") if raw else json.dumps(payload).encode("utf-8")
    try:
        st, body, dt = send_raw(method, path, raw_bytes)
        leaked = [m for m in LEAK_MARKERS if m in body]
        ok = (st < 500) and (not leaked) and (dt < 5.0)
        detail = f"status={st} time={dt:.2f}s" + (f" LEAK={leaked}" if leaked else "")
        RESULTS.append((name, ok, detail))
        print(f"[{'PASS' if ok else 'FAIL'}] {name} - {detail}")
    except Exception as e:
        RESULTS.append((name, False, str(e)))
        print(f"[FAIL] {name} - EXC: {e}")


def main():
    if not BASE.startswith(("http://127.0.0.1", "http://localhost")):
        print("ABORT: BASE_URL must be localhost / 127.0.0.1 only.")
        sys.exit(2)

    # 1. 紫微公历/农历边界、闰月、无效日期
    ziwei_cases = [
        ("ziwei solar min year 1900-01-01", {"birth": {"calendarType": "SOLAR", "year": 1900, "month": 1, "day": 1, "hour": 0, "minute": 0, "gender": "MALE"}}),
        ("ziwei solar out-of-range 1899", {"birth": {"calendarType": "SOLAR", "year": 1899, "month": 12, "day": 31, "hour": 0, "gender": "MALE"}}),
        ("ziwei solar out-of-range 2101", {"birth": {"calendarType": "SOLAR", "year": 2101, "month": 1, "day": 1, "hour": 0, "gender": "FEMALE"}}),
        ("ziwei invalid feb 29 non-leap 2023", {"birth": {"calendarType": "SOLAR", "year": 2023, "month": 2, "day": 29, "hour": 12, "gender": "MALE"}}),
        ("ziwei invalid feb 30", {"birth": {"calendarType": "SOLAR", "year": 2024, "month": 2, "day": 30, "hour": 12, "gender": "MALE"}}),
        ("ziwei invalid month 13", {"birth": {"calendarType": "SOLAR", "year": 2024, "month": 13, "day": 1, "hour": 12, "gender": "MALE"}}),
        ("ziwei lunar leap month on non-leap", {"birth": {"calendarType": "LUNAR", "year": 2024, "month": 4, "day": 15, "hour": 12, "leapMonth": True, "gender": "FEMALE"}}),
        ("ziwei lunar real leap month 2023-02", {"birth": {"calendarType": "LUNAR", "year": 2023, "month": 2, "day": 15, "hour": 23, "leapMonth": True, "gender": "MALE"}}),
        ("ziwei huge hourBranch string", {"birth": {"calendarType": "SOLAR", "year": 1995, "month": 6, "day": 15, "hourBranch": "子" * 5000, "gender": "MALE"}}),
    ]
    for name, body in ziwei_cases:
        check(name, "POST", "/api/v1/ziwei/chart", body)

    # 2. 紫微 reading 超大 topics 数组（验证 SEC-06）
    check("ziwei reading 5000 topics array", "POST", "/api/v1/ziwei/reading", {
        "birth": {"calendarType": "SOLAR", "year": 1995, "month": 6, "day": 15, "hour": 10, "gender": "MALE"},
        "topics": ["CAREER"] * 5000,
    })

    # 3. 畸形 JSON / 特殊字符 / 控制字符
    check("malformed JSON truncated", "POST", "/api/v1/ziwei/chart", '{"birth": {"year": 1995', raw=True)
    check("malformed JSON wrong types", "POST", "/api/v1/ziwei/chart", '{"birth": {"year": "abc", "month": [], "day": {}, "gender": 123}}', raw=True)
    check("login null byte & control chars", "POST", "/api/v1/auth/login", {"username": "test\u0000\u200b<script>", "password": "A" * 200})

    # 4. 历法 / 公开接口查询参数边界
    check("announcements huge page", "GET", "/api/v1/announcements?page=999999999&size=999999", "", raw=True)
    check("announcements negative page", "GET", "/api/v1/announcements?page=-1&size=-5", "", raw=True)

    failed = [r for r in RESULTS if not r[1]]
    print(f"\nSUMMARY: {len(RESULTS) - len(failed)}/{len(RESULTS)} passed, {len(failed)} failed.")
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
