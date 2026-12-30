# 「知微札记」阶段二动态测试与安全验证执行手册

> **重要**：所有脚本仅限针对本机测试环境（`http://127.0.0.1:8080`）执行，严禁指向生产或任何外部目标。
> **依赖**：仅使用 Python 3.14 标准库（`C:\Python314\python.exe`），无需额外安装第三方包。

## 1. 阶段二前置条件
1. 所有并行开发（紫微后端/前端/后台、按用户开放内容权限、OCR 规则合入）已收工且电脑负载恢复正常。
2. 本地 MySQL 已启动，数据库 `foresight` 可访问。
3. 以测试配置启动本地后端（端口 `8080`），例如设置强随机 `JWT_SECRET` 与临时 `ADMIN_INIT_PASSWORD`（并确保存在管理员账号，如 `admin`）。
4. 准备或让脚本自动创建 2 个普通测试用户（用户 A、用户 B）及 1 个管理员账号；可通过环境变量传入：
   - `BASE_URL`（默认 `http://127.0.0.1:8080`）
   - `ADMIN_USER` / `ADMIN_PASS`
   - `USER_A_USER` / `USER_A_PASS`（如未提供，脚本可在本地注册临时测试账号）
   - `USER_B_USER` / `USER_B_PASS`

## 2. 执行顺序（PowerShell 5）
```powershell
$env:BASE_URL = "http://127.0.0.1:8080"
$env:ADMIN_USER = "admin"
$env:ADMIN_PASS = "<本地测试管理员密码>"

# 1) 接口与多角色权限交叉验证（含紫微与 /content-switches 4 条核心规则）
C:\Python314\python.exe F:\mingli\docs\security-tests\test_authz_and_content_switches.py

# 2) 模糊与边界测试（公历/农历、闰月、无效日期、超长串、畸形 JSON、超大数组）
C:\Python314\python.exe F:\mingli\docs\security-tests\test_fuzz_and_boundaries.py

# 3) DAST 本地动态基线探测（安全头、CORS、路径参数拦截、超大 Body、错误处理、限流）
C:\Python314\python.exe F:\mingli\docs\security-tests\test_dast_baseline.py
```

## 3. OWASP ZAP 基线扫描方案（可选增强）
当前本机未安装 OWASP ZAP 与 Docker。若阶段二希望补充 ZAP 基线报告，可在安装 ZAP 桌面版或命令行后执行：
```powershell
# 仅针对本地 127.0.0.1:8080 做被动/基线扫描，严禁对外部域名运行
zap.bat -cmd -quickurl http://127.0.0.1:8080/api/v1/site/public-config -quickout F:\mingli\docs\security-tests\zap-baseline-report.html
```
如暂不安装 ZAP，使用本目录 `test_dast_baseline.py` 覆盖核心 HTTP 安全基线探测并在最终报告中如实记录。

## 4. IAST 验证方案（无商业探针如实说明）
本机未部署商业 IAST 探针平台（如 Contrast / 洞态 / 悬镜等）。阶段二采用以下轻量替代闭环：
1. **运行时日志与异常监控**：将后端日志重定向到 `F:\mingli\docs\security-tests\backend-stage2.log`，测试结束后检索 `ERROR`、`Exception`、未脱敏 11 位手机号（`1[3-9]\d{9}`）、`Bearer ` 令牌泄露及 `SecurityAuditLogger` 审计记录。
2. **后端单测与覆盖率**：运行 `mvn -o test`，重点确认 `SecurityHardeningTest`、`SecurityRetestFixesTest`、`ZiweiApiTest` 及权限相关单测全部通过。
3. **真实请求交叉验证**：结合上述 3 套 Python 动态脚本实测结果，汇总更新 `F:\mingli\docs\security-test-report.md`。
