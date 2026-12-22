# 同标阅卷微服务平台

同标阅卷面向主观题批量阅卷。平台把评分规则、答卷导入、手写识别、可解释初筛、教师复核、统计导出和通知拆分为独立服务，教师保留最终定分权。最终版支持浏览器中文语音输入、AI 评语建议、邮箱任务提醒、Seata 跨服务短事务与 SkyWalking 全链路追踪。前端采用银灰与浅金配色，使用玻璃拟态卡片、金色操作按钮和真实数据仪表盘；强调标签可使用 `#b0c1d3`。

本版本按 2026 年 11 月 12 日作业文档对齐服务名称、接口编号、文件导入、重试与技术组件，并更新金灰配色与原试卷预览。7 个业务服务、28 项功能和 38 项登记接口（原文档 37 项加原件查看）的对应关系见 [contracts.json](docs/contracts.json)，实现边界和验收入口见 [实现与文档对应说明](docs/implementation-alignment.md)。覆盖以下闭环：

```text
登录
  -> 创建阅卷批次
  -> 编辑并冻结评分规则
  -> 导入文本答卷
  -> 异步初筛并返回证据
  -> 教师生成评语草稿并确认最终分
  -> 写入成绩快照与审计记录
  -> 查看漏点统计
  -> 导出 XLSX 或 CSV
```

## 一、服务结构

| 编号 | Maven 模块 | 端口 | 职责 |
|---|---|---:|---|
| S00 | `smartgrade-gateway` | 8080 | 统一入口、JWT 校验、身份头透传、路由 |
| 身份与教师偏好 | `smartgrade-user-service` | 8081 | 教师注册、登录、身份校验、权限、评语偏好与邮箱通知设置 |
| 评分规则 | `smartgrade-rubric-service` | 8082 | 规则编制、要点解析、权重维护与版本冻结 |
| 答卷批次 | `smartgrade-answer-service` | 8083 | 批次、幂等导入、文件校验与处理进度 |
| 智能初筛 | `smartgrade-grading-service` | 8084 | 答卷识别、要点匹配、证据生成与失败重试 |
| 复核与评语 | `smartgrade-review-service` | 8085 | 证据复核、评语建议、最终成绩、快照与审计 |
| 统计与导出 | `smartgrade-report-service` | 8086 | 成绩统计、漏点分析与 CSV/XLSX 导出 |
| 任务通知 | `smartgrade-notification-service` | 8087 | 站内通知、实时提醒与邮件提醒 |
| Common | `smartgrade-common` | - | 统一响应、异常、traceId、JWT、身份上下文 |
| Web | `smartgrade-web` | 5173 | Vue 3 + Vite 教师工作台 |

## 二、快速启动

下载源码交付包后，先阅读根目录的“首次运行与依赖安装.txt”。源码包不包含 JDK、Maven、Node.js、Nacos、Sentinel JAR、node_modules 或 Maven 缓存；依赖由接收者自行安装或在首次构建时联网下载。

### 1. 环境

当前便携环境位于：

| 工具 | 版本 | 路径 |
|---|---|---|
| JDK | Microsoft OpenJDK 17.0.21 LTS | `D:\SmartGradeTools\jdk17` |
| Maven | Apache Maven 3.9.9 | `D:\SmartGradeTools\maven` |
| Node.js | 本机已有版本 | `F:\soft\node.exe` |

启动脚本会通过 `scripts/mvn17.cmd` 自动设置 `JAVA_HOME` 和项目内 Maven 仓库，不修改系统环境变量。

上表是开发者本机路径。其他电脑可设置 `SMARTGRADE_TOOLS`，其下需放置 `jdk17` 和 `maven` 两个目录。Node.js / npm 需加入 PATH。Sentinel 控制台优先读取 `SENTINEL_DASHBOARD_JAR` 指定的绝对路径，其次读取 `SMARTGRADE_TOOLS/sentinel/sentinel-dashboard.jar`；保留原项目上两级的 JAR 路径以兼容开发环境。所有第三方组件均不随源码包分发。

### 2. 一键启动

先启动 Nacos，等待控制台 `http://127.0.0.1:8088` 可访问：

```powershell
.\scripts\start-nacos.ps1
```

`start-nacos.ps1` 在空机上会先启动 Seata 占用 8091 事务端口，再启动 Nacos，避免 Windows 动态端口从 1024 起分配时，Nacos 内部回环连接恰好抢占 Seata 的 8091。

再使用最终演示一键脚本。它会继续启动 MySQL、Seata、SkyWalking、Sentinel 和全部业务服务：

```powershell
.\scripts\start-final-demo.ps1 -NoBrowser
```

也可以双击项目根目录的 `start.cmd`，但该入口只构建并启动应用服务与 Sentinel，仍需先启动 Nacos、Seata 和 SkyWalking。

脚本会执行以下动作：

1. 停止本项目旧服务与 Sentinel，并通过 PID 记录、进程命令行和固定端口二次检查释放 JAR 与端口，避免残留进程占用 8081/8085/8086。
2. 每次都执行完整的 `mvn17.cmd -DskipTests clean package`，清掉旧 `target` 后再构建全部模块，避免增量编译状态损坏；随后把共享动态配置和 Sentinel 规则发布到 Nacos。
3. 启动 Sentinel Dashboard、7 个领域服务、Gateway 和 Vue 前端，所有服务采用原来的并发启动方式，不做分批或跳过构建。
4. 等待 8 个服务的 `/actuator/health` 全部返回 `UP` 且前端可访问；如果某个服务进程在启动途中退出，会立即提示对应日志文件并清理其他进程，不再空等 420 秒。

不必另外手动启动 Sentinel。构建日志保存在 `logs/build.log`。同时重复运行启动脚本会被拦截；启动失败会清理已启动的项目进程。默认 local 模式的数据保存在内存，重新启动后演示数据会清空。

演示账号：

| 账号 | 密码 | 角色 | 绑定邮箱 |
|---|---|---|---|
| `teacher1` | `Teach2026` | 教师（李超） | `3865327010@qq.com` |
| `assistant1` | `Assist2026` | 助教 | `3865327010@qq.com` |

登录页可注册教师或助教账号，当前只开放教师和助教两种用户身份。注册时账号须为 4–32 位字母、数字或下划线，姓名输入会自动移除非汉字字符且须为 2–10 个汉字，邮箱仅支持 QQ 邮箱并需通过邮箱验证码验证，密码须为 8–20 位、同时包含字母和数字且不含空格；输入不符合要求时注册页实时标红。身份用并排按钮选择，未选择身份或漏填信息时不能提交并提示“请完整填写注册信息”。同一账号连续输错密码 3 次后锁定 1 分钟：第 1 次提示“账号或密码错误，还可尝试2次”，第 2 次提示“账号或密码错误，还可尝试1次”，第 3 次锁定；失败次数和锁定时长按账号独立保存。账号不存在时自动切换到注册页并带入账号。登录页提供“忘记密码”，输入账号、绑定 QQ 邮箱和验证码后可重新设置密码并立即解除锁定，新密码和确认新密码均支持点击“显示/隐藏”；验证码 5 分钟有效、单次使用、连续错误 5 次作废。

当前开发阶段暂时允许同一邮箱注册多个账号、向同一邮箱多次发送验证码。正式上线启用“一邮箱一账号”时，需要取消 `AuthApplicationService.register`（注册）和 `NotificationChannelApplicationService.bindVerifiedEmail`（换绑）中已写好的邮箱唯一性校验注释，并同步启用 `V5__teacher_email_and_login_lock.sql` 中注释掉的唯一索引；目前数据库只有普通索引，不强制执行该限制。

停止服务：

```powershell
.\scripts\stop-all.ps1
```

停止脚本会按本项目 JAR、Vite 和 Sentinel 的完整路径补查残留进程，并校验进程名和启动时间，避免 PID 复用后误停其他程序。普通停止保留 Nacos；需要全部关闭时运行 `scripts/stop-all.ps1 -IncludeNacos`，默认 Nacos 目录为当前用户的 `ai-infra/nacos/standalone/nacos-3.3.0`，可用 `-NacosHome` 指定其他目录。

只启动一个 Java 服务时，启动脚本会同时确保教师工作台运行：

```powershell
.\scripts\start-single-service.ps1 -ServiceName user
```

前端地址：

```text
http://127.0.0.1:5173
```

已有前端会自动复用。只启动 Java 服务时增加 `-NoWeb`；也可以单独启动前端：

```powershell
.\scripts\start-web.ps1
```

### 3. 构建和测试

```powershell
.\scripts\mvn17.cmd clean verify
cd .\smartgrade-web
npm install
npm run build
```

测试覆盖：

- 登录约束、教师偏好、规则版本和冻结不可变校验。
- 文件类型、ZIP 路径、导入幂等、失败重试与复核投递恢复。
- 关键词、同义表达匹配与证据偏移，以及人工定分和事件通知。
- Gateway 统一入口边界、内部服务凭据和教师身份头透传。
- Seata 投递协调器的两次成功与两类失败场景。
- 每个服务启动时由 Flyway 执行建表及增量迁移。

完整本地业务流程可运行 `scripts/verify-document-contract.ps1` 验证。
静态答卷尺寸与命中分布可运行 `scripts/verify-samples.ps1` 验证；运行中的真实视觉识别可运行
`scripts/verify-visual-samples.ps1`。

## 三、演示步骤

1. 使用 `teacher1 / Teach2026` 登录。
2. 在“阅卷工作台”中创建阅卷案例，题号填写 `Q1`，基础分默认 `10`；完整题干和参考答案均有预填内容，可按本次题目修改后随案例一起保存。
3. 可点击“语音录入要点”口述评分细则，核对转换后的文字，再点击“创建并解析”。
4. 核对每个要点的权重与分值，点击“保存并冻结”。
5. 上传 `samples/` 中十张 JPG 答卷：2 张四点命中、7 张三点命中、1 张零内容点命中。
6. 等待进度从“处理中”变为“待复核”。
7. 进入“复核定分”，查看原文证据、作答字数、字符区间和置信度。
8. 复核评语有两种路径：不口述时直接点“AI 直接生成”；需要指定语气或重点时先点“语音口述评语”，再点“结合语音生成”。选择或修改草稿后确认最终分。
9. 进入“统计与导出”，查看平均分、得分分布、漏点率，以及当前规则字数线下“达到字数线 / 未达到字数线”的人数与比例，再生成 XLSX 或 CSV。导出文件顶部标明题目、题号和总分值，成绩明细只列学生编号与最终分，不重复展示满分。
10. 在“通知与设置”中维护评语偏好、绑定邮箱、使用滑动开关控制提醒并查看发送记录。

示例答卷位于 `samples/`，文件名会作为学生编号。预期命中结果、字数、字体和答案原文见 `samples/答卷清单.json`。另有基于 `2026100.jpg` 改写的多格式样例：`2026201.txt`、`2026202.jpg`、`2026203.jpeg`、`2026204.png`、`2026205.pdf`，以及包含 `2026207.txt`、`2026208.txt` 两份不同作答的 `2026206.zip`；详细差异见 `samples/多格式样例清单.json`。

## 四、运行模式

### 默认本地演示模式

- 每个服务使用独立的内存 H2 schema。
- 启用 Flyway 建表校验。
- 8 个应用统一注册到 Nacos 公共命名空间。
- Gateway 通过 Nacos 服务发现和 `lb://` 路由访问下游服务。
- 适合课堂演示，重启服务后数据会清空。

Nacos 默认连接信息为 `http://127.0.0.1:8848`、用户名 `nacos`、密码 `1111`。
可通过 `NACOS_ADDR`、`NACOS_USERNAME`、`NACOS_PASSWORD`、`NACOS_NAMESPACE`
和 `NACOS_GROUP` 覆盖。启动后可在 `http://127.0.0.1:8088/` 的“服务管理”中查看
`smartgrade-gateway`、`smartgrade-user-service`、`smartgrade-rubric-service`、
`smartgrade-answer-service`、`smartgrade-grading-service`、
`smartgrade-review-service`、`smartgrade-report-service` 和
`smartgrade-notification-service` 的实例状态。

Vite 开发入口会先通过 Nacos 查询 `smartgrade-gateway` 的健康且启用实例，再把 `/api` 请求代理到选中的 Gateway，不再固定依赖 `127.0.0.1:8080`。在 Nacos 控制台将 Gateway 下线、在列表中将 `enabled` 设为 `false` 或停止 Gateway 进程后，新的 `/api` 请求会直接返回“统一网关当前不可用：Nacos 中没有在线实例”；重新上线后等待约 1 秒即可恢复，无需重启前端。需要固定入口地址时可设置 `SMARTGRADE_API_URL`，或设置 `SMARTGRADE_DISCOVER_GATEWAY=false` 关闭 Nacos 发现。

站内通知和邮件事件默认通过 Nacos 服务名 `smartgrade-notification-service` 负载均衡投递。公共配置将 Spring Cloud LoadBalancer 缓存 TTL 设为 1 秒，使 Gateway、Feign 和内部事件投递在 Nacos 上下线后约 2 至 3 秒内统一生效。在 Nacos 下线该服务并等待缓存刷新后，Gateway 的外部通知接口失败，其他服务在事务提交后发出的事件也无法送达通知服务，因此不会再生成新的站内通知或邮件；阅卷、复核和导出主流程不受影响。事件投递失败只记录日志，不提供离线事件回放，通知服务重新上线后只对后续新事件生效。测试环境如需固定直连，仍可用 `NOTIFICATION_URL` 覆盖默认服务名地址。

手工重新发布 Nacos 配置：

```powershell
.\scripts\publish-nacos-config.ps1
```

共享配置 Data ID 为 `smartgrade-common.yaml`。Spring Boot 3 使用
`spring.config.import` 在应用上下文启动阶段加载配置，`@RefreshScope` 负责动态刷新，
不需要为了修改默认作答字数满分线或 OCR 模型名称而重新打包或重启。基础分在创建案例时单独保存，随后随规则版本传入初筛，不受全局配置变更影响。

## 五、手写识别与阅卷规则

### 真实手写识别

图片不会伪装成文本成功。`smartgrade-grading-service` 会把 JPG、JPEG 或 PNG 答卷交给
OpenAI 兼容的视觉大模型，要求其忠实转录手写正文。模型附带的书写区域估计只作为内部诊断字段保留，不参与评分，也不在页面展示。JPG/PNG 原图不裁剪，完整发送给模型。接口返回
JSON 后，系统按识别文本中的非空白字符数确定作答字数，再执行关键词匹配和字数比例计分。API 未配置、网络失败或返回格式错误时，
答卷会明确进入 `FAILED`，不会生成假分数。

配置方式：

```powershell
$env:VISION_API_BASE_URL = "https://dashscope.aliyuncs.com/compatible-mode/v1"
$env:VISION_MODEL = "qwen3-vl-plus"
$env:VISION_API_KEY = "你的 API Key"
```

也可以使用其他 OpenAI 兼容视觉模型接口。图片会发送给该外部模型服务，正式处理真实学生
答卷前应取得数据使用授权。无需另外安装 OCR 软件；必须准备一个支持图片输入的模型 API Key。

### 五四论述题评分

页面已完整内置“如何争做新时代好青年，早日入党”的五四论述题题干。题号默认为 `Q1`，可填写1–20位字母、数字、下划线或短横线。创建案例时可同时设置满分和基础分，基础分默认10，须在0到满分之间。默认满分20、基础分10时，评分口径为：

```text
有效作答基础分 10
+ 有理想        2.25
+ 敢担当        2.25
+ 能吃苦        2.25
+ 肯奋斗        2.25
+ 作答字数达标 1.00
----------------------
最高分          20
```

没有作答为 0；有效作答从该案例保存的基础分起算，其余分数分配给要点。例如基础分改为8时，要点合计为12分。设计评分规则时，可在字数要点中人工填写“达到多少字得该项满分”，默认示例为 200 字；实际作答字数达到 200 字时获得该项 1.00 分，100 字按 `100 ÷ 200` 获得 0.50 分。字数按识别文本去除空白后的字符数计算，超过满分线不重复加分。各评分要点内部可以按比例保留小数，全部要点相加后再对建议总分四舍五入取整：小数部分大于等于 0.5 就进位，否则舍去。例如要点合计 19.50 分为 20 分，19.49 分为 19 分。教师最终确认分也必须是整数。

### 语音输入与 AI 评语

评分规则和最终评语均提供语音输入。浏览器调用 Windows 系统麦克风和 Web Speech API 完成
`zh-CN` 转写，只把识别后的文字发送到业务服务，不保存原始录音。建议使用最新版 Edge 或
Chrome；首次点击需要允许麦克风权限。

评语支持两条清晰路径：

1. “AI 直接生成”只发送最终分、命中要点、原文证据和教师偏好。
2. “结合语音生成”会额外发送教师确认后的语音转写文本。

评语面向主观题作答，不使用“作文、文章、写作”等措辞。作答字数要点在评语上下文中会先转换为“字数偏少”或“作答内容长度合适”等定性结论，不向模型提供具体字数、目标字数和满分线；模型输出后还会再清理一次，避免照抄数字或评分公式。本地模板同样使用定性表述。

两种结果都只生成可编辑草稿，最终评语仍由教师确认。文本评语默认使用较快的 `qwen-plus`，
不再默认复用视觉模型：

```powershell
$env:AI_COMMENT_ENABLED = "true"
$env:AI_COMMENT_BASE_URL = "https://dashscope.aliyuncs.com/compatible-mode/v1"
$env:AI_COMMENT_MODEL = "qwen-plus"
$env:AI_COMMENT_API_KEY = "你的 API Key"
```

未配置或调用失败时，页面明确显示“当前使用本地模板”，原有教师偏好模板继续可用，不会阻断最终定分。

### 手机/邮箱任务提醒

教师可在“通知与设置”查看本人完整绑定邮箱。注册邮箱即默认通知邮箱，任务提醒默认开启，并可通过滑动开关随时手动关闭或重新开启。更换邮箱时必须先向新邮箱发送验证码，验证通过后替换绑定并重新开启提醒；更换不会改变账号、历史批次或成绩数据。识别开始、识别结束（包括部分失败或失败）以及整批复核完成时，通知服务会读取教师开关并发送邮件提醒。发送记录仍只显示脱敏邮箱，并区分已发送、模拟或失败状态。

默认 `SMS_PROVIDER=mock`，用于课堂演示并产生可核验记录，不会真实发送短信。切换真实发送
需要配置通用 Webhook：

```powershell
$env:SMS_PROVIDER = "webhook"
$env:SMS_WEBHOOK_URL = "https://你的短信网关/webhook"
```

实际短信平台仍需要签名、模板、密钥和审核。网页端实时处理数量继续通过 SSE/轮询展示；短信
只承担“可以开始复核”和“整批已完成”两个里程碑提醒，不适合展示实时百分比。

邮箱方式示例（QQ 邮箱使用授权码，不是 QQ 密码）：

```powershell
$env:SMS_PROVIDER = "smtp"
$env:SMTP_HOST = "smtp.qq.com"
$env:SMTP_PORT = "465"
$env:SMTP_USERNAME = "3865327010@qq.com"
$env:SMTP_PASSWORD = "你的QQ邮箱授权码"
$env:SMTP_FROM = "3865327010@qq.com"
```

## 六、Nacos、Sentinel、Seata、SkyWalking 与 Gateway

- 服务注册：8 个 Spring Boot 应用注册到 `public / DEFAULT_GROUP`。
- Feign 调用：客户端只声明 `@FeignClient(name = "smartgrade-xxx-service")`，由 Spring Cloud LoadBalancer 完成发现与选址。
- 动态配置：`smartgrade-common.yaml` 集中提供评分阈值和 Sentinel 数据源配置，修改后通过 `@RefreshScope` 刷新。
- 流量控制：`answer-import` 资源默认限制为 5 QPS；超限返回 HTTP 429，不会继续写数据库。
- 熔断降级：评分与规则 Feign 客户端提供 `FallbackFactory`，下游不可用时返回明确的服务降级原因。
- 网关：Spring Cloud Gateway 是唯一外部入口，负责 `lb://` 路由、JWT 鉴权和请求身份头透传。网关删除客户端伪造的身份头，并写入内部 `X-Gateway-Token`；业务服务拒绝绕过网关的 `/api/**` 请求。
- Seata：初筛结果投递使用 AT 全局事务，协调 `answer-service` 的答卷状态和 `review-service` 的复核记录。OCR 与模型调用不进入全局事务。
- SkyWalking：启动脚本在检测到 Java Agent 后自动为网关和七个业务服务添加 `-javaagent`，同一请求可串联服务、Feign、JDBC 和消息调用。

一键启动会自动运行 Sentinel 控制台；也可以单独启动：

```powershell
.\scripts\start-sentinel-dashboard.ps1
```

打开 `http://127.0.0.1:8858`，演示用户名和密码均为 `sentinel`。

完整运行态验收（会直接读取 Nacos、Sentinel 和 Gateway 的实时接口）：

```powershell
.\scripts\verify-runtime.ps1
```

课堂演示 Sentinel 网关限流时，先在控制台打开 `smartgrade-gateway` 的“实时监控”或
“网关流控”，再运行：

```powershell
.\scripts\demo-sentinel-limit.ps1
```

脚本会并发请求真实的 `/api/batches` 路由，输出实际通过数量与 HTTP 429 数量；429 响应
来自 Gateway 的 Sentinel 阻断处理器，并非前端模拟数据。Gateway 的所有响应还会携带
`X-SmartGrade-Gateway: smartgrade-gateway`，可在浏览器网络面板中直接核验。

治理基础设施优先使用 `D:\SmartGradeTools\seata-2.1.0` 和
`D:\SmartGradeTools\skywalking-9.7.0` 独立发行包；未安装时使用 Docker Compose 的
`governance` profile：

```powershell
.\scripts\start-governance.ps1
```

脚本会启动 Seata Server、SkyWalking OAP/UI，并下载 Java Agent。独立发行包和 Docker
两种方式都支持。随后重新运行
`start.cmd`，再执行完整业务流程和：

```powershell
.\scripts\verify-observability.ps1
```

Seata 控制台为 `http://127.0.0.1:7091`，SkyWalking UI 为 `http://127.0.0.1:12801`。

现场验证全局回滚：

```powershell
.\scripts\demo-seata-rollback.ps1
```

脚本会开启受控故障、执行真实跨服务投递、核对复核记录回滚，再自动关闭故障开关。

本机同时安装 MySQL 时，可用一条命令启动完整治理演示：

```powershell
.\scripts\start-final-demo.ps1 -NoBrowser
```

脚本使用独立端口 3307 和独立数据目录启动 MySQL，教师账号保存在 `smartgrade_user` 库中，重启服务后仍可登录；再启动 Seata、SkyWalking 和全部应用；
不会读取或修改系统中已有的 3306 MySQL。

### Docker 基础设施模式

`deploy/docker-compose-infra.yml` 提供：

- MySQL 8.4
- Nacos 2.3.2
- Redis 7.4
- Kafka 3.7
- MinIO
- Seata Server 2.1.0（`governance` profile）
- SkyWalking OAP/UI 9.7.0（`governance` profile）

启动实例：

```powershell
docker compose -f .\deploy\docker-compose-infra.yml up -d
```

随后各服务以 `infra` profile 启动。数据库、用户名和 Nacos 地址均通过环境变量配置，示例见 `.env.example`。当前开发机未安装 Docker Desktop，因此该模式保留了完整配置，但本机默认验收使用内存 H2。

## 七、统一约定

- 前端请求统一进入 Gateway。
- 普通接口返回 `ApiResponse<T>`：`code`、`message`、`data`、`traceId`、`timestamp`。
- Controller 只处理 HTTP 契约，不包含 `if`、`switch`、循环或 Repository 调用。
- 请求和响应使用 DTO，并启用 Jakarta Validation。
- Feign Client 配置连接超时、读取超时和 traceId 透传。
- 审计、快照、最终分和评语确认在复核服务的短事务内写入。
- 每个服务只写入自己的 schema。

## 八、当前能力边界

- 文本答卷可完整跑通规则初筛；JPG、JPEG、PNG 图片在配置视觉模型后完成手写转录。上传保留原始字节，复核页可查看原试卷、缩放图片、浏览 PDF / TXT 并下载原文件；ZIP 按解压后的单份答卷查看。历史文件保留当时上传的版本。
- 图片及扫描 PDF 识别需要配置视觉模型 API Key；未配置或识别失败时按重试上限进入人工复核。文字 PDF 通过 PDFBox 提取。ZIP 展开为 TXT、PNG、JPG、JPEG 或 PDF 答卷，展开后仍最多 20 份；禁止嵌套 ZIP。
- 默认演示模式使用内存数据库，适合闭环验证；生产或正式验收应启用 MySQL 基础设施模式。
- `infra` 模式实际使用 Kafka 消息、Redis 幂等/执行互斥和 MinIO 原文件/导出文件；默认本地模式通过 Spring 事件、本地文件及内存适配器运行同一业务链路。
- AI 评语优先使用外部大模型；未配置或失败时回退到教师偏好模板，并明确标识生成方式。

## 九、项目目录

```text
smartgrade-platform/
├── pom.xml
├── smartgrade-common/
├── smartgrade-gateway/
├── smartgrade-user-service/
├── smartgrade-rubric-service/
├── smartgrade-answer-service/
├── smartgrade-grading-service/
├── smartgrade-review-service/
├── smartgrade-report-service/
├── smartgrade-notification-service/
├── smartgrade-web/
├── deploy/
├── samples/
├── scripts/
├── start.cmd
└── stop.cmd
```
