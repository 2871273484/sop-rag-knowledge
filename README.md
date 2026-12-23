# SOP 智能问答系统

当前完成初始化：后端用户中心，前端先复用 usercenter。SOP RAG 业务还没做。

- `backend`：Spring Boot 3.5.16 + Java 21
- `frontend`：Vue 3 + Vite

## 配置

仓库里的 `backend/src/main/resources/application.yml` 只保留基础配置。数据库、Redis、模型服务等具体值写成 `XXX`，不提交真实信息。

本机实际连接信息放在下面两个文件里，它们已被 `.gitignore` 忽略：

- `application-dev.yml`：本地开发配置
- `application-prod.yml`：生产环境配置，从环境变量读取

启动前先在 `backend/src/main/resources/` 准备好对应的 profile 文件。默认激活 `dev`。

## 本机 Docker

```bash
docker compose up -d
```

先确认 Postgres 和 Redis 已启动，再启动后端。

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

本地模型服务未启动时，聊天和向量能力保持关闭，不影响用户中心启动。
