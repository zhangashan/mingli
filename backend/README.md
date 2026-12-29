# Foresight 后端

Spring Boot 3.5 + JDK 17 + MySQL 8 + Flyway。

## 本地运行（Windows）

```bat
call G:\lppeptideAdmin\env.cmd
cd /d G:\Foresight\backend
set DB_USERNAME=root
set DB_PASSWORD=你的MySQL密码
mvn spring-boot:run
```

默认端口 8080，接口前缀 `/api/v1`。数据库 `foresight` 不存在时会自动创建，Flyway 自动建表并写入出生地数据。

可先手动建库：

```sql
CREATE DATABASE IF NOT EXISTS foresight DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
```

## 常用环境变量

| 变量 | 默认 |
|---|---|
| SERVER_PORT | 8080 |
| DB_HOST / DB_PORT / DB_NAME | 127.0.0.1 / 3306 / foresight |
| DB_USERNAME / DB_PASSWORD | root / 空 |
| JWT_SECRET | 开发用默认值，部署时必须替换（至少 32 字节） |
| CORS_ALLOWED_ORIGINS | http://localhost:*,http://127.0.0.1:* |
| RULES_LOAD_DRAFT | true（第二阶段 407 条规则均为 reviewed） |
| BAZI_LATE_ZI_CHANGES_DAY | false |
| QUOTA_ENABLED | true（测算扣次开关） |
| QUOTA_PASS_TTL | 24h |
| INVITE_BASE_URL | 空；prod 为 https://zhiweizj.site |
| RATE_LIMIT_INVITE_CHECK_PER_MIN | 10 |

## 测试

`mvn clean test` 使用 H2（MySQL 模式），不需要启动 MySQL。

## 规则库与特征引擎

`src/main/resources/rules/` 为第二阶段规则库（2.0.0，407 条规则、637 条引文，四部典籍）。特征引擎 v2 见 `com.foresight.engine.feature`，规格为 `docs/phase2/feature-engine-v2-spec.md`。

## 八字深度报告 PDF 导出

接口与计费见 `docs/api-contract.md` 第 7 节。代码在 `com.foresight.report`，样式在 `src/main/resources/report/deep-report.css`，迁移为 `V20__report_pdf.sql`。

### 依赖与许可证

| 组件 | 许可证 | 说明 |
|---|---|---|
| OpenHTMLToPDF `io.github.openhtmltopdf:openhtmltopdf-pdfbox` 1.1.100 | LGPL-2.1-or-later | 以未修改的独立 jar 动态依赖，可商用 |
| Apache PDFBox 3.0.8 | Apache-2.0 | OpenHTMLToPDF 的底层 |
| Noto Serif SC（思源宋体的同源版本） | SIL OFL 1.1 | 许可证全文 `src/main/resources/fonts/OFL.txt` |

### 字体

`src/main/resources/fonts/ZhiweiSerifSC-Regular.ttf`：3,187,260 字节（约 3.0 MiB，jar 内压缩后约 1.8 MiB），7,912 个字符，由 25 MB 的可变字体固定为 400 字重后用 fonttools 子集化。覆盖 GB2312 全部字符，以及八字规则库、出生地和后端源码用字。生成 PDF 时再按实际用字嵌入子集，单份 PDF 约 200–300 KB。

子集外的生僻字（可能出现在姓名中）显示为「□」。规则库新增用字后运行 `python3 tools/build_report_font.py NotoSerifSC.ttf` 重新生成，`ReportUnitTest` 会检查覆盖。

### 板块开关 BAZI 接入点

`com.foresight.report.BaziModuleHook.require()` 是预留调用点，`DeepReportService` 的预览、报价、导出三个入口都会在计算和扣次前调用它。目前为空实现。与板块开关分支合并后，在该类注入开关服务，把方法体换成 `modules.require("BAZI")`（常量 `BaziModuleHook.MODULE`）。

### 运维

- 限流与超时参数见 `application.yml` 的 `app.report-pdf`，计数在单实例内存中。Nginx `proxy_read_timeout` 应大于 `REPORT_PDF_TIMEOUT`。
- 免扣记录存 MySQL，每天 03:45 清理过期行。
- 迁移号为 V20。若并行分支的 V8–V19 晚于本迁移上线，Flyway 会因乱序拒绝启动，需先合并这些迁移再发布，或临时开启 `spring.flyway.out-of-order`。


## 八字合盘

接口 `POST /api/v1/readings/hepan`，契约见 `docs/api-contract.md` 第 3.9 节。结果不落库，无新增数据库迁移。

- 引擎：`com.foresight.engine.hepan.HepanEngine`
- 扣次：`ReadingGate.hepan`，每次新提交扣 1 次，同一组合盘凭 `X-Reading-Pass` 免扣。
- **BAZI 板块开关调用点**：`src/main/java/com/foresight/controller/HepanController.java` 的 `compare` 方法第一行 `modules.require(ModuleSwitch.BAZI)`，在扣次之前执行。开关目前尚未实现，预留在 `src/main/java/com/foresight/service/ModuleSwitch.java` 的 `enabled(String module)`（现固定返回 true）。接入全站开关时改这个方法即可。
- 模板与引文映射：`src/main/resources/rules/hepan/hepan-rules.json`。引文按现有规则 id 从已加载的规则库读取，`excerpt` 必须是原引文的连续片段；找不到、属于限定性别的规则或命中红线词时，该条降级为仅列事实。调候引文直接取穷通调候总表。
- 红线词表：`src/main/resources/rules/hepan/redline.json`。
- 仅列事实的项：婚姻宫（日支）全部、十神中的劫财与偏印、用神喜忌中的「不在喜忌之列」和「无喜忌结果」。
