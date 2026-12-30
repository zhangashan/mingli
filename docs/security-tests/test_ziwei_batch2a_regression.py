#!/usr/bin/env python3
"""第二批 A 合入后：紫微定向回归（仅 127.0.0.1）。"""
import json
import os
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

BASE = os.environ.get("BASE_URL", "http://127.0.0.1:8080").rstrip("/")
ADMIN_USER = os.environ.get("ADMIN_USER", "siteadmin")
ADMIN_PASS = os.environ.get("ADMIN_PASS", "")
USER_A = os.environ.get("USER_A_USER", "")
USER_A_PASS = os.environ.get("USER_A_PASS", "")
USER_B = os.environ.get("USER_B_USER", "")
USER_B_PASS = os.environ.get("USER_B_PASS", "")

B2A_CONTROLLED = [
    "ZW-B2A-017", "ZW-B2A-032", "ZW-B2A-073", "ZW-B2A-074", "ZW-B2A-080",
    "ZW-B2A-094", "ZW-B2A-099", "ZW-B2A-100", "ZW-B2A-103", "ZW-B2A-105",
    "ZW-B2A-109", "ZW-B2A-128", "ZW-B2A-130", "ZW-B2A-160", "ZW-B2A-167",
    "ZW-B2A-168", "ZW-B2A-175", "ZW-B2A-186",
]
CATS_OF = {
    "ZW-B2A-017": ["DISASTER"],
    "ZW-B2A-032": ["SHENSHA"],
    "ZW-B2A-073": ["SHENSHA"],
    "ZW-B2A-074": ["DISASTER"],
    "ZW-B2A-080": ["HEALTH", "DISASTER"],
    "ZW-B2A-094": ["FEMALE_NEGATIVE"],
    "ZW-B2A-099": ["SHENSHA"],
    "ZW-B2A-100": ["SHENSHA"],
    "ZW-B2A-103": ["DEATH_DATE", "DISASTER"],
    "ZW-B2A-105": ["DISASTER"],
    "ZW-B2A-109": ["HEALTH"],
    "ZW-B2A-128": ["SHENSHA"],
    "ZW-B2A-130": ["SHENSHA"],
    "ZW-B2A-160": ["HEALTH"],
    "ZW-B2A-167": ["SHENSHA"],
    "ZW-B2A-168": ["HEALTH"],
    "ZW-B2A-175": ["SHENSHA"],
    "ZW-B2A-186": ["DISASTER", "HEALTH"],
}
ALL_CATS = sorted({c for cs in CATS_OF.values() for c in cs})

LEAK_PATTERNS = [
    ("sourceId_key", re.compile(r'"sourceId"\s*:')),
    ("meta_sourceId", re.compile(r"meta\.sourceId")),
    ("ZW-batch-source", re.compile(r"ZW-B\d+[A-Z]?[-_]?M\d+", re.I)),
    ("batch-source-code", re.compile(r"\bB2A-M\d+\b|\bB2B-M\d+\b|\bB3-M\d+\b", re.I)),
]
STACK = ("java.lang.", "at com.foresight.", "org.springframework.", "NullPointerException", "StackOverflowError")

RESULTS = []
BODIES = []


def record(name, passed, detail=""):
    RESULTS.append((name, passed, detail))
    print(f"[{'PASS' if passed else 'FAIL'}] {name} {('- ' + detail) if detail else ''}")


def req(method, path, token=None, body=None, raw=None):
    url = BASE + path
    headers = {"Accept": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    data = None
    if raw is not None:
        headers["Content-Type"] = "application/json"
        data = raw if isinstance(raw, bytes) else raw.encode("utf-8")
    elif body is not None:
        headers["Content-Type"] = "application/json"
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
    r = urllib.request.Request(url, data=data, headers=headers, method=method)
    t0 = time.monotonic()
    try:
        with urllib.request.urlopen(r, timeout=25) as resp:
            text = resp.read().decode("utf-8", errors="replace")
            try:
                parsed = json.loads(text)
            except Exception:
                parsed = text
            return resp.status, parsed, text, time.monotonic() - t0
    except urllib.error.HTTPError as e:
        text = e.read().decode("utf-8", errors="replace")
        try:
            parsed = json.loads(text)
        except Exception:
            parsed = text
        return e.code, parsed, text, time.monotonic() - t0


def login(u, p):
    st, data, _, _ = req("POST", "/api/v1/auth/login", body={"username": u, "password": p})
    if st == 200 and isinstance(data, dict) and data.get("data", {}).get("accessToken"):
        return data["data"]["accessToken"], data["data"]["user"]["id"]
    raise RuntimeError(f"login failed {u}: {st} {data}")


def collect_ids(obj, out):
    if isinstance(obj, dict):
        rid = obj.get("ruleId")
        if isinstance(rid, str):
            out.add(rid)
        for v in obj.values():
            collect_ids(v, out)
    elif isinstance(obj, list):
        for v in obj:
            collect_ids(v, out)


def scan_leaks(label, text):
    hits = []
    for name, pat in LEAK_PATTERNS:
        found = pat.findall(text or "")
        if found:
            hits.append((name, found[:5]))
    BODIES.append((label, hits))
    return hits


def births():
    out = []
    years = [1960, 1972, 1984, 1988, 1990, 1995, 2000, 2003, 2010, 2016]
    months_days = [(1, 8), (2, 14), (3, 21), (5, 6), (6, 15), (8, 8), (9, 23), (11, 11), (12, 28)]
    hours = [0, 1, 3, 5, 7, 9, 11, 13, 15, 17, 19, 21, 23]
    genders = ["MALE", "FEMALE"]
    for y in years:
        for m, d in months_days:
            for h in hours:
                for g in genders:
                    out.append({"calendarType": "SOLAR", "year": y, "month": m, "day": d, "hour": h, "gender": g})
    return out


def reading(token, birth):
    return req("POST", "/api/v1/ziwei/reading", token=token, body={"birth": birth})


def ids_of(text):
    ids = set()
    try:
        collect_ids(json.loads(text), ids)
    except Exception:
        pass
    return ids


def main():
    if not BASE.startswith(("http://127.0.0.1", "http://localhost")):
        print("ABORT: local only")
        sys.exit(2)
    if not (ADMIN_PASS and USER_A and USER_A_PASS and USER_B and USER_B_PASS):
        print("ABORT: missing credentials")
        sys.exit(2)

    admin_tok, _ = login(ADMIN_USER, ADMIN_PASS)
    tok_a, uid_a = login(USER_A, USER_A_PASS)
    tok_b, uid_b = login(USER_B, USER_B_PASS)

    st, sw, _, _ = req("GET", "/api/v1/admin/content-switches", token=admin_tok)
    switches = sw.get("data") if isinstance(sw, dict) else []
    if isinstance(switches, dict):
        switches = switches.get("items") or switches.get("list") or switches.get("content") or []
    orig_hidden = {s["key"]: bool(s.get("hidden")) for s in switches}
    print("SWITCHES", json.dumps(orig_hidden, ensure_ascii=False))

    st, ga, _, _ = req("GET", f"/api/v1/admin/users/{uid_a}/content-grants", token=admin_tok)
    st, gb, _, _ = req("GET", f"/api/v1/admin/users/{uid_b}/content-grants", token=admin_tok)
    orig_ga = ((ga.get("data") or {}).get("categories") or []) if isinstance(ga, dict) else []
    orig_gb = ((gb.get("data") or {}).get("categories") or []) if isinstance(gb, dict) else []

    st, mods, _, _ = req("GET", "/api/v1/admin/modules", token=admin_tok)
    ziwei_orig = True
    if st == 200 and isinstance(mods, dict):
        for m in mods.get("data") or []:
            if m.get("key") == "ZIWEI":
                ziwei_orig = bool(m.get("enabled", True))

    def set_hidden(cat, hidden):
        return req("PUT", f"/api/v1/admin/content-switches/{cat}", token=admin_tok, body={"hidden": hidden})

    def set_grants(uid, cats):
        return req("PUT", f"/api/v1/admin/users/{uid}/content-grants", token=admin_tok, body={"categories": cats})

    found = {rid: None for rid in B2A_CONTROLLED}
    try:
        for c in ALL_CATS:
            set_hidden(c, False)
        set_grants(uid_a, [])
        set_grants(uid_b, [])

        st, meta, text, _ = req("GET", "/api/v1/ziwei/meta")
        rc = (meta.get("data") or {}).get("ruleCount") if isinstance(meta, dict) else None
        record("ziwei meta 200 and ruleCount==564", st == 200 and rc == 564, f"status={st} ruleCount={rc}")
        scan_leaks("meta-anon", text)

        set_grants(uid_a, ALL_CATS)
        checked = 0
        leak_reading = 0
        for birth in births():
            if all(v is not None for v in found.values()):
                break
            st, data, text, dt = reading(tok_a, birth)
            checked += 1
            if st != 200:
                continue
            ids = set()
            collect_ids(data, ids)
            if scan_leaks("reading-granted-scan", text):
                leak_reading += 1
            for rid in B2A_CONTROLLED:
                if found[rid] is None and rid in ids:
                    found[rid] = birth
        missing = [rid for rid, b in found.items() if b is None]
        record(
            "locate charts hitting the 18 controlled B2A rules (granted USER_A)",
            len(missing) == 0,
            f"checked={checked} found={18 - len(missing)}/18 missing={missing}",
        )
        print("FOUND_CHARTS", json.dumps({k: v for k, v in found.items()}, ensure_ascii=False))
        record("granted reading scan has no source-id leak", leak_reading == 0, f"leak_responses={leak_reading}")

        anon_leaks = []
        unauth_leaks = []
        granted_seen = []
        chart_rule_hits = []
        chart_source_hits = 0
        for rid, birth in found.items():
            if birth is None:
                continue
            st_c, _, text_c, _ = req("POST", "/api/v1/ziwei/chart", body={"birth": birth})
            if scan_leaks(f"chart-{rid}", text_c):
                chart_source_hits += 1
            if rid in text_c:
                chart_rule_hits.append(rid)

            _, _, text_anon, _ = reading(None, birth)
            ids_anon = ids_of(text_anon)
            if rid in ids_anon or rid in text_anon:
                anon_leaks.append(rid)
            scan_leaks(f"reading-anon-{rid}", text_anon)

            _, _, text_b, _ = reading(tok_b, birth)
            ids_b = ids_of(text_b)
            if rid in ids_b or rid in text_b:
                unauth_leaks.append(rid)
            scan_leaks(f"reading-ungranted-{rid}", text_b)

            _, _, text_a, _ = reading(tok_a, birth)
            ids_a = ids_of(text_a)
            if rid in ids_a:
                granted_seen.append(rid)
            scan_leaks(f"reading-granted-{rid}", text_a)

        record("anonymous cannot see the 18 controlled B2A rules", len(anon_leaks) == 0 and len(missing) == 0, f"leaked={anon_leaks}")
        record("ungranted USER_B cannot see the 18 controlled B2A rules", len(unauth_leaks) == 0 and len(missing) == 0, f"leaked={unauth_leaks}")
        record("granted USER_A can see the 18 controlled B2A rules", len(granted_seen) == 18,
               f"seen={len(granted_seen)} missing={[r for r in B2A_CONTROLLED if r not in granted_seen]}")
        record("chart responses do not expose controlled rule ids", len(chart_rule_hits) == 0, f"hits={chart_rule_hits}")
        record("chart responses do not expose source ids", chart_source_hits == 0, f"hits={chart_source_hits}")

        for c in ALL_CATS:
            set_hidden(c, True)
        hidden_leaks = []
        for rid, birth in found.items():
            if birth is None:
                continue
            _, _, text_a, _ = reading(tok_a, birth)
            ids_a = ids_of(text_a)
            if rid in ids_a or rid in text_a:
                hidden_leaks.append(rid)
        record("global hidden overrides grant for the 18 controlled B2A rules",
               len(hidden_leaks) == 0 and len(missing) == 0, f"leaked={hidden_leaks}")

        pages = [
            "/books/yuanhaiziping/",
            "/books/ziwei/",
            "/books/ziwei/stars/",
            "/books/ziwei/palaces/",
            "/books/ziwei/sihua/",
        ]
        seo_bad = []
        for page in pages:
            q = urllib.parse.urlencode({"page": page})
            for label, tok in [("anon", None), ("A", tok_a), ("admin", admin_tok)]:
                st, _, text, _ = req("GET", f"/api/v1/site/seo-excerpts?{q}", token=tok)
                hits = scan_leaks(f"seo-{label}-{page}", text)
                if hits:
                    seo_bad.append((label, page, st, hits))
        record("seo-excerpts responses have no sourceId / source code", len(seo_bad) == 0, f"bad={seo_bad[:4]}")

        st_off, _, _, _ = req("PUT", "/api/v1/admin/modules/ZIWEI", token=admin_tok, body={"enabled": False})
        birth = {"calendarType": "SOLAR", "year": 1995, "month": 6, "day": 15, "hour": 10, "gender": "MALE"}
        st_m, body_m, _, _ = req("GET", "/api/v1/ziwei/meta")
        st_c, _, _, _ = req("POST", "/api/v1/ziwei/chart", body={"birth": birth})
        st_r, _, _, _ = req("POST", "/api/v1/ziwei/reading", body={"birth": birth})
        record("ZIWEI off returns 403", st_off == 200 and st_m == 403 and st_c == 403 and st_r == 403,
               f"put={st_off} meta={st_m} chart={st_c} reading={st_r} body={str(body_m)[:140]}")
        req("PUT", "/api/v1/admin/modules/ZIWEI", token=admin_tok, body={"enabled": True})
        st_on, _, _, _ = req("GET", "/api/v1/ziwei/meta")
        record("ZIWEI on restores meta 200", st_on == 200, f"status={st_on}")

        cases = []
        cases.append(("hourBranch huge", {"birth": {"calendarType": "SOLAR", "year": 1995, "month": 6, "day": 15, "hourBranch": "子" * 4000, "gender": "MALE"}}))
        cases.append(("hourBranch special", {"birth": {"calendarType": "SOLAR", "year": 1995, "month": 6, "day": 15, "hourBranch": "<script>x<\/script>", "gender": "FEMALE"}}))
        cases.append(("sihuaSchool bad enum", {"birth": {"calendarType": "SOLAR", "year": 1990, "month": 5, "day": 6, "hour": 3, "gender": "MALE"}, "options": {"sihuaSchool": "NOT_A_SCHOOL"}}))
        cases.append(("sihuaSchool object", {"birth": {"calendarType": "SOLAR", "year": 1990, "month": 5, "day": 6, "hour": 3, "gender": "MALE"}, "options": {"sihuaSchool": {"x": 1}}}))
        cases.append(("sihuaSchool array", {"birth": {"calendarType": "SOLAR", "year": 1990, "month": 5, "day": 6, "hour": 3, "gender": "FEMALE"}, "options": {"sihuaSchool": ["QUANSHU"]}}))
        cases.append(("leap lunar invalid day", {"birth": {"calendarType": "LUNAR", "year": 2023, "month": 2, "day": 30, "hour": 23, "leapMonth": True, "gender": "FEMALE"}}))
        cases.append(("topics path", {"birth": {"calendarType": "SOLAR", "year": 1988, "month": 8, "day": 8, "hour": 11, "gender": "MALE"}, "topics": ["CAREER", "../../../etc"]}))
        bad = []
        for name, body in cases:
            st, _, text, dt = req("POST", "/api/v1/ziwei/reading", body=body)
            leaked = [m for m in STACK if m in text]
            ok = st < 500 and not leaked and dt < 5
            print(f"  malformed {name}: status={st} time={dt:.2f}s leak={leaked}")
            if not ok:
                bad.append((name, st, leaked, round(dt, 2)))
        st, _, text, dt = req("POST", "/api/v1/ziwei/reading", raw='{"birth":{"calendarType":"SOLAR","year":"1990","month":5,"day":6,"hour":3,"gender":"MALE"}}')
        leaked = [m for m in STACK if m in text]
        print(f"  malformed year string: status={st} time={dt:.2f}s leak={leaked}")
        if not (st < 500 and not leaked and dt < 5):
            bad.append(("year string", st, leaked, round(dt, 2)))
        st, _, text, dt = req("POST", "/api/v1/ziwei/reading", raw='{"birth":{"calendarType":"SOLAR","year":1990,"month":5,"day":6,"hour":3,"gender":"FEMALE"},"options":{"sihuaSchool":')
        leaked = [m for m in STACK if m in text]
        print(f"  malformed truncated: status={st} time={dt:.2f}s leak={leaked}")
        if not (st < 500 and not leaked and dt < 5):
            bad.append(("truncated", st, leaked, round(dt, 2)))
        record("malformed sihua/feature inputs: no 5xx, no stack, no timeout", len(bad) == 0, f"bad={bad}")

        leak_labels = [(lab, hits) for lab, hits in BODIES if hits]
        record("all collected public ziwei/seo bodies free of sourceId leaks", len(leak_labels) == 0,
               f"leak_bodies={len(leak_labels)} sample={leak_labels[:4]}")
    finally:
        for c, h in orig_hidden.items():
            set_hidden(c, h)
        set_grants(uid_a, orig_ga)
        set_grants(uid_b, orig_gb)
        req("PUT", "/api/v1/admin/modules/ZIWEI", token=admin_tok, body={"enabled": ziwei_orig})

    failed = [r for r in RESULTS if not r[1]]
    print(f"\nSUMMARY: {len(RESULTS) - len(failed)}/{len(RESULTS)} passed, {len(failed)} failed.")
    for n, _, d in failed:
        print("  FAIL", n, d)
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()

