# 寻物记 · 校园失物招领平台

本仓库包含一个可运行的前后端基础框架，以及接口、数据模型和关联完整的 Mock 数据。当前目标是让团队可以立即并行开工，而不是提前完成所有业务。

## 技术栈

- 前端：Vue 3、TypeScript、Vite、Vue Router、Pinia
- 后端：Java 21、Spring Boot 4.0.3、Maven
- 当前数据源：根目录 `mock/db.json`
- API 契约：`docs/前置设计/openapi.yaml`

## 已实现

- 响应式首页、失物广场、组合搜索、公开详情、演示登录。
- 前端统一请求层、类型定义、路由、状态管理和基础视觉规范。
- 后端统一响应、异常处理、CORS、健康检查。
- 分类列表、公开记录列表、公开详情和演示认证接口。
- 公开数据脱敏与隐藏记录防枚举。
- 基于端口的 Mock 数据源，可由数据库实现替换。
- 后端上下文测试、公开列表和隐藏记录接口测试。

发布、认领、审核、举报、通知、相似推荐等模块已在路由、接口契约和代码包结构中预留，由团队后续分工实现。

## 启动后端

要求 Java 21 和 Maven 3.9+：

```powershell
cd backend
mvn spring-boot:run
```

后端默认地址：`http://localhost:8080`。验证：

```text
GET http://localhost:8080/api/v1/health
GET http://localhost:8080/api/v1/categories
GET http://localhost:8080/api/v1/items
```

后端默认从 `../mock/db.json` 读取数据；在其他工作目录启动时可设置：

```powershell
$env:MOCK_DATA_PATH = 'E:\软工1大作业\mock\db.json'
```

## 启动前端

要求 Node.js 20+：

```powershell
cd frontend
npm install
npm run dev
```

访问 `http://localhost:5173`。Vite 会把 `/api` 代理到 `http://localhost:8080`。

演示账号：`demo_chen`、`demo_zhou`、`demo_lin`、`demo_wu`、`admin_demo`；统一演示密码为 `Demo123!`。演示认证没有生产安全性，正式认证开发完成后必须替换。

## 构建与测试

```powershell
cd frontend
npm run build

cd ..\backend
mvn test
```

## 目录

```text
├─ frontend/                 Vue 前端
├─ backend/                  Java 21 后端
├─ mock/                     虚构联调数据与演示场景
├─ docs/前置设计/            OpenAPI、数据模型与联调约定
├─ docs/开发分工与扩展点.md   推荐分工和代码边界
└─ 校园失物招领平台_项目计划书.md
```

## 开发纪律

- 字段、枚举与错误码以 OpenAPI 为准，契约变化必须同步前后端和 Mock。
- 不把 ORM 实体直接返回给前端；公开 DTO 使用白名单。
- 正式鉴权未接入前，不要把演示 token 机制误用于部署环境。
- 一个成员负责一个纵向业务模块，避免多人同时修改全局请求层和公共响应结构。
- 不提交真实账号、手机号、学号、密码或模型密钥。
