<p align="center">
  <img src="docs/images/logo.svg" width="72" alt="Positive" />
</p>

# SOP 智能问答系统

封装一厂 SOP 知识库。上传 Word/PDF 后解析、父子切块，写入 BGE-M3 稠密和稀疏向量。提问先走 FAQ，未命中再做混合检索、精排、评估、改写和生成。

![首页](docs/images/home.png)

- `backend`：Spring Boot 3.5.16 + Java 21
- `frontend`：Vue 3 + Vite
- 开发地址：`http://localhost:5173`

## 界面

登录页用海边插画。登录后从首页直接提问，也能进问答、检索和文档列表。

![登录](docs/images/login.png)

FAQ 命中会直接给出标准答案，并标出来源编号。

![SOP 问答](docs/images/chat.png)

混合检索会跑稠密、稀疏、RRF 和精排，页面展示 Top5 原文。

![混合检索](docs/images/retrieve.png)

文档列表只显示当前岗位能看的 SOP。

![文档列表](docs/images/documents.png)

## 问答链路

```mermaid
flowchart LR
  Q[提问] --> FAQ{FAQ 相似度 ≥ 0.95}
  FAQ -->|命中| A[直出标准答案]
  FAQ -->|未命中| M[对话记忆补全]
  M --> R[稠密 + 稀疏检索]
  R --> F[RRF 融合]
  F --> K[Reranker 精排]
  K --> E{Top5 至少 3 条相关}
  E -->|通过| G[生成并核对引用]
  E -->|不足| W[改写，最多 2 轮]
  W --> R
  E -->|仍不足| X[拒答并返回摘要]
```

SOP 改完后放到 `docs/sop-inbox`，由文档更新接口扫描；夜间 2 点也会自动跑。更新时先删旧 chunk 和向量，再重新解析入库。

## 配置

仓库里的 `backend/src/main/resources/application.yml` 只保留基础配置。数据库、Redis、模型服务等具体值写成 `XXX`，不提交真实信息。

本机实际连接信息放在下面两个文件里，它们已被 `.gitignore` 忽略：

- `application-dev.yml`：本地开发配置
- `application-prod.yml`：生产环境配置，从环境变量读取

启动前先在 `backend/src/main/resources/` 准备好对应的 profile 文件。默认激活 `dev`。

## 本机 Docker

```bash
copy .env.example .env
# 把 .env 里的 XXX 改成本机值后
docker compose up -d
```

先确认 Postgres、Redis、Langfuse 和 ELK 已启动，再启动后端。

Langfuse 登录地址：`http://localhost:3000`。本地项目、API Key 和登录账号写在已被忽略的 `.env` 里，对应 `LANGFUSE_INIT_*`。仓库里的 `.env.example` 只留占位。

管理员问答后，回答下方会出现 Trace 条，点进去能看 FAQ、检索、评估、改写、生成各节点的输入输出和耗时。Langfuse 挂了不影响问答。

![Langfuse Trace](docs/images/langfuse.png)

ELK 用来查后端日志和堆栈。Kibana 地址：`http://localhost:5601`。本机开发关闭了 Elasticsearch 登录，只绑定 `127.0.0.1`。后端会把日志写到 `backend/logs/backend.log`，同时用 TCP 送到 Logstash `localhost:5044`。Logstash 或 Kibana 挂了不影响问答。第一次起来后执行：

```bash
# Git Bash
sh elk/setup-kibana.sh
```

这个脚本会把日志索引副本数设为 0，并创建数据视图 `SOP RAG logs`。然后在 Kibana Discover 里就能按 `level`、`logger_name`、`message` 搜日志。报错事件会带 `stack_trace`。

## 本地模型

BGE-M3 和 bge-reranker-v2-m3 跑在本机 8081，不进 Docker。

```bash
# Git Bash
export HF_ENDPOINT="https://hf-mirror.com"
export HF_HOME="/d/Project/sop-rag-knowledge/.cache/huggingface"
export HUGGINGFACE_HUB_CACHE="/d/Project/sop-rag-knowledge/.cache/huggingface"
"D:/Project/sop-rag-knowledge/.venv-bge/Scripts/python.exe" scripts/bge_m3_server.py
```

精排默认上 GPU，并用 fp16 加载，避免 6GB 显存被 fp32 权重占满。没有 CUDA 时回退 CPU。

## 启动

后端：

```bash
cd backend
# Git Bash
export JAVA_HOME="/c/Program Files/Java/jdk-21"
./mvnw spring-boot:run
```

Windows CMD：

```bash
cd backend
set JAVA_HOME=C:\Program Files\Java\jdk-21
mvnw.cmd spring-boot:run
```

接口前缀：`http://localhost:8080/api`

前端：

```bash
cd frontend
npm install
npm run dev
```

开发地址默认 `http://localhost:5173`。5173 被占用时，Vite 会改用下一个端口。

对话模型走 DeepSeek 官方接口，模型名 `deepseek-flash`。密钥和地址写在本地 `application-dev.yml`，不要提交。评估、改写、生成都用这个模型，并关闭 thinking，方便结构化输出和 SSE。

问答接口按用户限流：60 秒最多 10 次。超限时 SSE 返回 `business-error`，页面提示「AI 对话请求过于频繁，请稍后再试」。

提问先走 FAQ 前置：`FaqTools.matchFaq` 做向量检索，相似度 ≥ 0.95 就直出标准答案，不走大模型。FAQ 问答可以在管理页手工录入。未命中后，ChatClient 会挂上检索、评估、改写三个 `@Tool`，由模型按需调用。后端仍卡住三条约束：Top5 至少 3 条相关才通过，改写最多 2 轮，答案引用必须能对上本次召回片段。大模型不可用时，FAQ 和检索仍可用；评估改走精排分数，至少 3 条相关才通过。回答回退为 SOP 原文摘录。评估不通过会改写重试，最多 2 轮，仍不足则拒答并返回已获取摘要。

评测集默认 50 条，来源分工程师日常和场景构造，并按流程咨询、精确标识、口语表述三类标注。每条绑定目标 SOP 片段。管理页可手工增改题目，跑一轮后给出整体和分类 recall@5，并对照纯向量 Top5。recall@5 只看正确片段有没有进 Top5，不看生成答案对不对。

密码用 bcrypt 存储，cost=12。注册、登录、改密都由后端哈希，前端只传原文。旧账号如果还是 MD5，下次登录成功后会自动换成 bcrypt。登录仍用 Session，存在 Redis。

对话记忆用 Spring AI 的 `MessageWindowChatMemory`，按消息条数保留最近 10 轮。活跃窗口放 Redis，TTL 30 分钟，超时未操作就清掉。完整问答异步写入 PostgreSQL，页面可以按会话查历史。追问会先结合最近对话补全指代，再检索。
