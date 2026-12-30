#!/usr/bin/env python3
"""
阶段二：本地 DAST 动态基线探测脚本（无 OWASP ZAP 时的轻量替代）
覆盖：
1. CORS 越界 Origin 不应被回显在 Access-Control-Allow-Origin 中；
2. 路径参数绕过（/api/v1;/admin/users）探测；
3. 超大请求体（BodySizeLimitFilter）拦截验证；
4. 404/405/400 错误响应不泄露内部框架细节或堆栈；
5. 调试端点（/actuator/health, /swagger-ui.html, /v3/api-docs）应不可访问（404）。
"""
import os
import sys
import urllib.error
import urllib.request

BASE = os.environ.get("BASE_URL", "http://127.0.0.1:8080").rstrip("/")
RESULTS = []


def req(method, path, headers=None, body=None):
    url = BASE + path
    h = dict(headers or {})
    r = urllib.request.Request(url, data=body, headers=h, method=method)
    try:
        with urllib.request.urlopen(r, timeout=10) as resp:
            return resp.status, dict(resp.headers), resp.read().decode("utf-8", errors="replace")
    except urllib.error.HTTPError as e:
        return e.code, dict(e.headers), e.read().decode("utf-8", errors="replace")


def record(name, ok, detail):
    RESULTS.append((name, ok, detail))
    print(f"[{'PASS' if ok else 'FAIL'}] {name} - {detail}")


def main():
    if not BASE.startswith(("http://127.0.0.1", "http://localhost")):
        print("ABORT: BASE_URL must be localhost / 127.0.0.1 only.")
        sys.exit(2)

    # 1. CORS 越界 Origin 检查
    evil_origin = "https://evil.example.invalid"
    st, hdrs, _ = req("OPTIONS", "/api/v1/site/public-config", headers={
        "Origin": evil_origin,
        "Access-Control-Request-Method": "GET",
    })
    acao = hdrs.get("Access-Control-Allow-Origin", "")
    record("CORS rejects untrusted Origin", acao != evil_origin and acao != "*", f"status={st} ACAO={acao!r}")

    # 2. 调试端点不可访问
    for ep in ["/actuator", "/actuator/health", "/actuator/env", "/swagger-ui.html", "/v3/api-docs"]:
        st, _, _ = req("GET", ep)
        record(f"Debug endpoint {ep} disabled", st in (401, 403, 404), f"status={st}")

    # 3. 路径参数绕过探测
    st, _, _ = req("GET", "/api/v1;/admin/users")
    record("Matrix param bypass /api/v1;/admin/users blocked", st in (400, 401, 403, 404), f"status={st}")

    # 4. 超大 JSON Body 拦截（2MB 探测）
    big = b'{"x":"' + (b"a" * (2 * 1024 * 1024)) + b'"}'
    st, _, _ = req("POST", "/api/v1/auth/login", headers={"Content-Type": "application/json"}, body=big)
    record("Oversized JSON body rejected", st in (400, 413), f"status={st}")

    # 5. 错误响应无堆栈泄露
    st, _, body = req("GET", "/api/v1/nonexistent-endpoint-check")
    no_leak = ("Exception" not in body) and ("at com.foresight" not in body)
    record("404 response has no stack trace", no_leak, f"status={st}")

    failed = [r for r in RESULTS if not r[1]]
    print(f"\nSUMMARY: {len(RESULTS) - len(failed)}/{len(RESULTS)} passed, {len(failed)} failed.")
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
