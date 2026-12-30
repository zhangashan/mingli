# 「知微札记」全站功能测试与防御性安全审计报告

> **当前状态**：第二批 A 合入后回归已完成。结论：**可以发布（附已知风险）**，阻塞项：无。
> **审计范围**：仅限用户自有仓库 `F:\mingli` 与本机 `127.0.0.1` 测试环境（未修改业务代码，未 git push / 部署，未接触外部目标）。
> **报告更新时间**：2026-12-31（Asia/Shanghai, UTC+8）

---

## 0. 是否可发布（阶段二结论）

### 结论：**可以发布（附已知风险）**
阶段二当时仍待第二批 A。该回归已在第 8 节完成，未发现阻塞发布的问题。

### 阻塞项清单
- **无阻塞项**（SEC-01 / SEC-05 / SEC-06 / SEC-08 已修复并经静态或动态复测通过）。

### 非阻塞已知风险（可上线，建议排期处理）
| 编号 | 结论 | 说明 |
|---|---|---|
| SEC-02 | 已知风险 | `frontend` 的 `vite-ssg` → `html-minifier-terser` 高危 CVE；构建期依赖，`npm run build` 已成功，且 SEO 构建日志确认不调用危险路径写入受控摘录 |
| SEC-03 | 已知风险 | `application.yml` 本地默认仍含 `root`/空密码/`createDatabaseIfNotExist=true`（已注释「仅限本地」）；`application-prod.yml` 无此类默认值 |
| SEC-04 | 已知风险 | 人机校验默认关闭，尚无真实 Captcha 服务商 |
| SEC-07 | 已知风险 | JWT 仍存 `localStorage`（当前零 `v-html` + CSP 缓解） |
| SEC-09 | 仍存在 | 根目录备份目录 `backend-backup-before-v210-20261228-223812` 仍在 |

### 待办
- 第二批 A 紫微规则合入后：对紫微排盘/解读/后台规则库做一次定向回归（无需重跑全站）。

---

## 1. 执行摘要

### 1.1 仓库基线
- **路径**：`F:\mingli`
- **阶段一基线 HEAD**：`f75d023a78`（2026-12-30 22:11:06 +0800）
- **阶段二执行时工作区**：含紫微、内容授权、SEC 修复等未全部提交的变更；Flyway 在本地库已升至 **V55**（`user_content_grants` + `module_enabled_ZIWEI`）。

### 1.2 阶段一回顾（摘要）
阶段一完成工具盘点、SAST/SCA/密钥扫描、人工审查、配置检查，并落盘初稿与 `docs/security-tests/` 脚本。共记录 11 项问题。

### 1.3 阶段二总体结果
| 项 | 结果 |
|---|---|
| 后端 `mvn -o test` | **1055 tests：Failures 0，Errors 3，Skipped 1** → BUILD FAILURE（见下，环境问题非业务缺陷） |
| 前端 `typecheck` / `build` | **通过**（含 `seo:build`，196 静态页；「带类别旧说摘录 29 条未写入静态产物」） |
| 后台 `typecheck` / `build` | **通过**（package.json 无 `test` 脚本，未跑 test） |
| 多角色权限脚本 | **35/35 PASS** |
| Fuzz | **15/15 PASS** |
| DAST | **9/9 PASS** |
| IAST（轻量替代） | 运行时日志无 ERROR/堆栈；无明文手机号/Bearer/JWT；`ConfigAndLogSecurityTest` 11/11；审计日志可见 `ADMIN_DENIED` |
| 本地服务 | 已启动于 `127.0.0.1:8080`（PID **13440**），测毕已关闭；测试账号/数据已清理 |

**后端 3 个 ERROR 说明（不阻塞发布）**：`LiuyaoBatch3Test.unmappableDegrades` / `wrongPageRejected`、`LiuyaoEngineTest.loaderRejectsBadQuote` 在创建 Windows 符号链接时抛出 `FileSystemException: 客户端没有所需的特权`。属本机权限环境限制，与业务逻辑无关。紫微 / 内容控制 / SEO 摘录 / 安全加固相关测试均 0 失败。

---

## 2. 工具与环境盘点（阶段二沿用）

| 工具 | 状态 | 阶段二用法 |
|---|---|---|
| JDK 17 / Maven 3.9.11（`-o`） | 已安装 | 后端测试与 `spring-boot:run` |
| Node 22 / npm | 已安装 | frontend / admin-web typecheck & build |
| Python 3.14 | 已安装 | 动态脚本与报告写入 |
| MySQL | 已安装 | 本地库 `foresight`（只读结构 + 测试数据清理） |
| Semgrep / Gitleaks / Trivy / ZAP / Docker | 未安装 | 继续用 Python + npm audit + 自研 DAST 替代 |

---

## 3. 功能回归结果

### 3.1 后端
- 命令：`mvn -o test`（`F:\mingli-tools` JDK17 + Maven）
- 日志：`F:\mingli\docs\security-tests\backend-mvn-test.log`
- 关键通过样例：`ZiweiApiTest`、`ZiweiModuleAndValidationTest`、`ZiweiEngineTest`、`ZiweiGoldenCasesTest`、`ZiweiRuleAdminApiTest`、`ContentControlApiTest`、`ContentUserGrantApiTest`、`SeoExcerptApiTest`、`SecurityHardeningTest`、`SecurityRetestFixesTest`、`ReleaseSecurityFixesTest`、`ConfigAndLogSecurityTest`、`RetentionApiTest` 等
- 环境失败 3 例：六爻符号链接特权（见上）

### 3.2 前端 `frontend`
- `npm run typecheck`：通过
- `npm run build`：通过（`vue-tsc` + `vite build` + `seo:build`）
- 无 `test` 脚本（以 package.json 为准，未强跑）
- 覆盖：`/ziwei` 页打包产物 `ZiweiView-*.js` 存在；SEO 古籍/紫微知识页 196 个静态页生成成功

### 3.3 后台 `admin-web`
- `npm run typecheck` / `npm run build`：通过
- 无 `test` 脚本
- 产物含 `ZiweiRulesView`、`ContentSwitchesView` 等

### 3.4 本地服务
- 启动：`mvn -o spring-boot:run -DskipTests`，`SERVER_ADDRESS=127.0.0.1`，`SERVER_PORT=8080`
- PID：13440（java）；测毕 `Stop-Process` 关闭；8080 已 FREE
- Flyway 应用 V54/V55 成功
- **未启动** frontend/admin-web 长期 preview（构建已覆盖；API 动态测试直连后端）

---

## 4. 九项防御性安全测试（阶段二动态结论）

### 4.1 SAST / 4.2 SCA / 4.3 密钥扫描
沿用阶段一结论；阶段二对声称已修复项做了配置复读与动态验证（见第 5 节）。SCA：`frontend` 仍有 `html-minifier-terser` 高危（SEC-02 已知风险）；`admin-web` 阶段一 audit 为 0。

### 4.4 人工代码审查（复测要点）
- JWT / AdminAuth / 配额邀请 / 上传 / 内容过滤：阶段一结论仍成立；紫微已接 `ModuleSwitchService.ZIWEI`；`Ziwei.Birth.hourBranch` 有 `@Size(max=16)`+`@Pattern`；`ReadingRequest.topics` 有 `@Size(max=20)`。

### 4.5 接口与权限测试（动态）
脚本：`F:\mingli\docs\security-tests\test_authz_and_content_switches.py`（已适配 `/api/v1/site/seo-excerpts` 与 V55 ZIWEI 开关）  
结果：**35/35 PASS**（日志 `authz-result.log`）

覆盖要点：
- 匿名/普通用户访问全部管理端点（含紫微规则库、content-switches、content-grants、modules）→ 401/403
- `/content-switches` 四规则：默认不开放、授权后可见、全局隐藏覆盖授权、（历史）访客隔离
- `seo-excerpts`：匿名空列表；授权用户可见过滤后摘录；全局隐藏后对应类别不泄露
- ZIWEI 关闭 → `/ziwei/meta`、`/ziwei/chart` 返回 40306「紫微斗数暂未开放」；`public-config.modules.ZIWEI=false`；恢复后正常
- 历史 IDOR 补测：用户 A 可读 `/api/v1/history/{id}`（200），用户 B 403，匿名 401

### 4.6 模糊与边界测试
脚本：`test_fuzz_and_boundaries.py` → **15/15 PASS**  
公历/农历边界、闰月、无效日期、超长 `hourBranch`、5000 topics、畸形 JSON、控制字符、分页越界均返回 ≤400，无 5xx、无堆栈泄露、单请求 <5s。

### 4.7 DAST
脚本：`test_dast_baseline.py` → **9/9 PASS**  
CORS 拒绝恶意 Origin；`/actuator*`/`swagger`/`api-docs` 404；`;` 路径参数 400；超大 Body 413；404 无堆栈。本机无 OWASP ZAP，已如实使用自研基线。

### 4.8 IAST（无商业探针，轻量替代）
- 本机**无** Contrast / 洞态 / 悬镜等商业 IAST 探针（如实说明）
- 替代证据：
  1. `backend-stage2.log`：无 ERROR/Exception 堆栈；无明文 11 位手机号、Bearer、JWT
  2. 运行中 `SECURITY_AUDIT` 正确记录 `ADMIN_DENIED`
  3. `ConfigAndLogSecurityTest` 11/11；安全相关 API 测试全绿
  4. 与真实多角色/Fuzz/DAST 请求交叉验证

### 4.9 配置与部署检查
- 生产监听/CORS/安全头/无 Actuator：阶段一结论仍成立；本轮动态确认调试端点 404、CORS 白名单有效。

---

## 5. SEC-01 ～ SEC-09 逐条复测

| 编号 | 结论 | 证据 |
|---|---|---|
| **SEC-01** | **已修复** | `application.yml:80` 现为 `init-password: ${ADMIN_INIT_PASSWORD:}`（空默认）；`ProdConfigAndAdminInitTest` / 相关安全测试通过 |
| **SEC-02** | **已知风险** | `frontend/package.json` 仍含 `vite-ssg`；阶段一 npm audit 高危；构建成功且非运行时依赖；不阻塞发布 |
| **SEC-03** | **已知风险** | 本地 `application.yml` 仍默认 `DB_USERNAME:root`、空 `DB_PASSWORD`、`createDatabaseIfNotExist=true`（有「仅限本地」注释）；`application-prod.yml` 强制环境变量、无空密码默认 |
| **SEC-04** | **已知风险** | Captcha 默认关闭策略未变；等产品决策接入真实服务商 |
| **SEC-05** | **已修复** | ① `seo:build` 日志：「带类别旧说摘录 29 条未写入静态产物」；② 静态 HTML 仅空 `data-excerpt-slot`（`data-excerpt-filled` 仅出现在 CSS 选择器）；③ `GET /api/v1/site/seo-excerpts` 匿名 `loggedIn=false, excerpts=[]`；授权后按类别过滤；全局隐藏后泄漏数 0 |
| **SEC-06** | **已修复** | ① V55 写入 `module_enabled_ZIWEI`；② `ZiweiController.requireEnabled()`；③ 动态关闭后 meta/chart 403；④ `hourBranch`/`topics` 校验使超长/超大数组返回 400；⑤ `public-config.modules.ZIWEI` 同步 false（前端可据此隐藏导航） |
| **SEC-07** | **已知风险** | JWT 仍在 `localStorage`；维持零 XSS 面与 CSP |
| **SEC-08** | **已修复** | `PhoneMaskingConverter` 已覆盖 Authorization / password / Bearer / JWT / 手机号；`ConfigAndLogSecurityTest` 11/11；阶段二运行日志无明文 Token |
| **SEC-09** | **仍存在** | `F:\mingli\backend-backup-before-v210-20261228-223812` 目录仍在（建议移出仓库，非发布阻塞） |

---

## 6. 问题清单（阶段二更新后）

| 编号 | 级别 | 状态 | 建议处理方 |
|---|---|---|---|
| SEC-01 | 高危→已关闭 | 已修复 | — |
| SEC-02 | 高危（构建链） | 已知风险 | 前端：关注 `vite-ssg`/`html-minifier-terser` 上游修复或 overrides |
| SEC-03 | 中危 | 已知风险 | 后端/运维：长期可将本地默认迁到 gitignore 的 local profile |
| SEC-04 | 中危 | 已知风险 | 后端+产品：接入真实 Captcha |
| SEC-05 | 中危→已关闭 | 已修复 | — |
| SEC-06 | 中危→已关闭 | 已修复 | — |
| SEC-07 | 低危 | 已知风险 | 前端/后台：评估 HttpOnly Cookie |
| SEC-08 | 低危→已关闭 | 已修复 | — |
| SEC-09 | 低危 | 仍存在 | 仓库维护：删除或移出备份目录 |
| SEC-10/11 | 信息 | 保持 | 许可证声明；设备 ID 弱随机降级可忽略 |

---

## 7. 阶段二脚本与产物路径

- `F:\mingli\docs\security-test-report.md`（本报告）
- `F:\mingli\docs\security-tests\README.md`
- `F:\mingli\docs\security-tests\test_authz_and_content_switches.py`
- `F:\mingli\docs\security-tests\test_fuzz_and_boundaries.py`
- `F:\mingli\docs\security-tests\test_dast_baseline.py`
- `F:\mingli\docs\security-tests\backend-mvn-test.log`
- `F:\mingli\docs\security-tests\backend-stage2.log`
- `F:\mingli\docs\security-tests\authz-result.log` / `fuzz-result.log` / `dast-result.log`
- `F:\mingli\docs\security-tests\frontend-typecheck.log` / `frontend-build.log` / `admin-typecheck.log` / `admin-build.log`

### 收尾确认
- 本地后端 PID 13440 已关闭，8080 空闲
- 测试账号 `sectest_a` / `sectest_b` 及测试历史已删除
- `siteadmin` 密码哈希已恢复为测试前备份值
- 未改业务源码，未 push / 部署


---

## 8. 第二批 A 合入后回归

> 执行时间：2026-12-31 01:28–01:48（Asia/Shanghai）。定向核对以限流解除后的复测为准。范围仍仅限本机 `127.0.0.1`。未修改业务代码，未 push / 部署。

### 8.1 是否可发布

**可以发布（附已知风险）。阻塞项：无。**

第二批 A 合入后，紫微规则文件合计 **564** 条（classic 49 + modern-star-palace 325 + batch2b 59 + **batch2a 131**）。其中受控规则 **137** 条，本次新登记的受控规则 **18** 条。公开接口 `GET /api/v1/ziwei/meta` 返回 `ruleCount=564`。紫微相关单元/接口测试全部通过。未发现新的发布阻塞问题。

已知风险沿用阶段二：SEC-02、SEC-03、SEC-04、SEC-07；SEC-09 备份目录仍在。这些不作为本轮阻塞项。

### 8.2 后端全量测试

命令：`mvn -o test`（JDK 17）。日志：`F:\mingli\docs\security-tests\backend-mvn-test-batch2a.log`。

| 指标 | 结果 |
|---|---|
| Tests run | **1058** |
| Failures | **0** |
| Errors | **3** |
| Skipped | **1** |
| 构建结果 | BUILD FAILURE，原因仅为下述已知环境问题 |

**已知环境问题（单独标注，非业务缺陷）**：
- `LiuyaoBatch3Test.unmappableDegrades`
- `LiuyaoBatch3Test.wrongPageRejected`
- `LiuyaoEngineTest.loaderRejectsBadQuote`

三者均在 `Files.createSymbolicLink` 处失败：`java.nio.file.FileSystemException: ... 客户端没有所需的特权`。与阶段二相同。

**紫微相关测试全部通过**：
- `ZiweiRuleAdminApiTest` 9/9
- `ZiweiEngineTest` 6/6
- `ZiweiGoldenCasesTest` 63/63
- `ZiweiApiTest` 3/3
- `ZiweiModuleAndValidationTest` 6/6
- 合计 **87/87**

前端本轮重新执行 `npm run build`（含 `seo:build`）成功：196 个静态页；日志仍为「带类别旧说摘录 29 条未写入静态产物」。

### 8.3 紫微定向核对

补充脚本：`F:\mingli\docs\security-tests\test_ziwei_batch2a_regression.py`。首次扫描因默认 `api-per-minute=60` 触发 429，该次结果作废。随后仅对本轮自启后端临时提高限流后重测。收尾复测日志 `batch2a-recheck.log`：**14/14 PASS**。环境变量只作用于本轮进程，未改配置文件。

动态脚本复跑（提高限流后，收尾再次复跑）：
- 权限 `test_authz_and_content_switches.py`：**35/35 PASS**
- 模糊 `test_fuzz_and_boundaries.py`：**15/15 PASS**（无效日期、超长 `hourBranch`、5000 topics、畸形 JSON 均为 400 或合法 200，无 5xx / 堆栈）
- DAST `test_dast_baseline.py`：**9/9 PASS**

#### 8.3.1 新登记的 18 条受控规则

从 `modern-batch2a.json` 与 `rules/content/categories.json` 交叉核对，两边均为这 18 条，类别一致：

| 规则 ID | 类别 |
|---|---|
| ZW-B2A-017 | DISASTER |
| ZW-B2A-032 | SHENSHA |
| ZW-B2A-073 | SHENSHA |
| ZW-B2A-074 | DISASTER |
| ZW-B2A-080 | HEALTH, DISASTER |
| ZW-B2A-094 | FEMALE_NEGATIVE |
| ZW-B2A-099 | SHENSHA |
| ZW-B2A-100 | SHENSHA |
| ZW-B2A-103 | DEATH_DATE, DISASTER |
| ZW-B2A-105 | DISASTER |
| ZW-B2A-109 | HEALTH |
| ZW-B2A-128 | SHENSHA |
| ZW-B2A-130 | SHENSHA |
| ZW-B2A-160 | HEALTH |
| ZW-B2A-167 | SHENSHA |
| ZW-B2A-168 | HEALTH |
| ZW-B2A-175 | SHENSHA |
| ZW-B2A-186 | DISASTER, HEALTH |

为每条规则找到能命中的排盘后，调用 `POST /api/v1/ziwei/reading` 与 `POST /api/v1/ziwei/chart`：

| 核对 | 结论 | 证据 |
|---|---|---|
| 匿名看不到这 18 条 | **通过** | 18/18 均未出现在匿名解读响应的 `ruleId` 或响应正文中 |
| 未授权用户 B 看不到这 18 条 | **通过** | 18/18 均未出现 |
| 授权用户 A 可见 | **通过** | 全局开关为显示且 A 被授予上述类别后，18/18 均出现 |
| 全局隐藏后即使已授权也不可见 | **通过** | 将相关类别全局 hidden=true 后，已授权 A 的 18/18 均不再出现 |
| 排盘接口不返回这些规则 ID | **通过** | chart 响应不含这 18 个 ruleId |

#### 8.3.2 出处编号不泄露

正则检查：`"sourceId"`、`meta.sourceId`、`ZW-B…M…`、`B2A-Mxx` / `B2B-Mxx` / `B3-Mxx`。

| 对象 | 结论 |
|---|---|
| `GET /api/v1/ziwei/meta` | 无命中 |
| `POST /api/v1/ziwei/chart` | 无命中 |
| `POST /api/v1/ziwei/reading`（匿名 / 未授权 / 已授权） | 无命中 |
| `GET /api/v1/site/seo-excerpts`（若干古籍/紫微导读路径，匿名、用户、管理员） | 无命中 |
| `frontend/dist`（266 个文本产物，含静态 SEO 页） | sourceId / ZW-B*M* / B2A-M / B2B-M / B3-M 均为 0 |

公开解读里的规则 ID 仍为 `ZW-B2A-006` 这类规则编号，不含 `M08` 出处段。`meta.sourceId`（如 `B2A-M08`）未出现在公开响应中。

说明：后台构建产物 `admin-web/dist/assets/ZiweiRulesView-*.js` 的说明文字含示例「如 B3-M01」。这是管理端只读规则库的匿名来源编号提示，不是公开前端或静态 SEO 页，不视为公开泄露。

#### 8.3.3 ZIWEI 板块开关

关闭 `ZIWEI` 后：`/api/v1/ziwei/meta`、`/chart`、`/reading` 均返回 **403**，业务码 **40306**，消息「紫微斗数」暂未开放。重新开启后 `meta` 恢复 **200**。权限脚本同时确认 `public-config.modules.ZIWEI=false`。测试后开关已恢复为开启。

#### 8.3.4 四化特征畸形输入

针对 `ZiweiFeatureExtractor` 新增的按宫读取四化特征，向 `/api/v1/ziwei/reading` 发送：超长 `hourBranch`、非法 `sihuaSchool` 枚举、对象/数组型 `sihuaSchool`、非法闰月日期、截断 JSON。全部返回 **400**，无 5xx，响应无 Java 堆栈。

### 8.4 运行时日志

`backend-batch2a.log`：无 ERROR / Exception；无明文手机号、Bearer、JWT。

### 8.5 收尾

- 本轮启动的后端：PID **18848**、**6084**，以及收尾复测时的 Maven PID **13212** 与监听进程 Java PID **14848**（父进程 java **11492**）。均已关闭，8080 空闲。
- 测试账号 `sectest_a` / `sectest_b` 已删除。
- `siteadmin` 已恢复为本轮开始时的密码哈希。需要说明：本轮开始时该哈希前缀为 `$2a$10$gNnPq0T3zM//ohw`，与阶段二开始前记录的前缀 `$2a$10$ZJnsTXnXQ2hF6` 不同，说明阶段二结束时的“恢复”实际留下的是当时的测试哈希。本轮没有可用的更早备份，因此只能恢复到本轮开始时的状态，未能找回阶段二之前的原始密码。
- 内容开关与 ZIWEI 开关已回到测试前状态（均为显示/开启）。
