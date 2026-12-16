# Mock 场景说明

`db.json` 内所有内容均为虚构信息，只服务于页面开发、接口联调和课程演示。

## 1. 演示账号

Mock 登录层统一使用密码：`Demo123!`。该密码仅用于本地演示，不应作为正式环境配置。

| 账号 | 显示名 | 角色 | 适合演示 |
|---|---|---|---|
| `admin_demo` | 平台管理员 | ADMIN | 审核、举报、隐藏记录 |
| `demo_chen` | 陈同学 | USER | 拾获者处理黑伞申请、查看新通知 |
| `demo_zhou` | 周同学 | USER | 黑伞遗失者、已有待处理申请 |
| `demo_lin` | 林同学 | USER | 待审核校园卡发布者、已归还历史 |
| `demo_wu` | 吴同学 | USER | 补充证明、钥匙认领、审核驳回记录 |

Mock 登录建议返回对应用户和 `mock.<account>.token`，有效期 7200 秒。正式实现必须使用密码摘要和真实签名令牌。

## 2. 数据覆盖矩阵

| 场景 | 主记录/申请 | 已覆盖状态 |
|---|---|---|
| 黑色折叠伞高相似匹配 | item 001/002，claim 001/002 | OPEN、MATCHING、PENDING、NEED_MORE_INFO |
| 校园卡等待管理员审核 | item 003 | PENDING_REVIEW |
| 无线耳机审核驳回后修改 | item 004 | REJECTED |
| 高数笔记被举报隐藏 | item 005，report 001 | HIDDEN、RESOLVED |
| 保温杯成功认领归还 | item 006，claim 003 | RETURNED、APPROVED |
| 钥匙匹配与 AI 降级 | item 007/008，claim 004 | OPEN、PENDING、degraded |
| 待处理举报 | report 002 | PENDING |

## 3. 推荐演示脚本

### 场景 A：完整认领流程

1. 使用 `demo_zhou` 登录，查看“寻找一把黑色折叠雨伞”。
2. 点击相似推荐，展示 0.89 分的拾获黑伞和四类匹配因素。
3. 打开拾获黑伞，展示已提交申请状态（不要把另一申请人的证明展示给周同学）。
4. 切换 `demo_chen`，在收到的申请中批准周同学申请。
5. 验证记录变为已归还，吴同学的活跃申请被系统结束并收到通知。

### 场景 B：审核与隐私

1. 使用 `demo_lin` 查看本人待审核校园卡记录，可看到 `privateHints`。
2. 退出后从公开列表确认该记录不可见。
3. 切换 `admin_demo` 审核通过。
4. 再次查看公开详情，只显示“为保护隐私不展示姓名和编号”，不显示私密线索。

### 场景 C：举报和可见性

1. 管理员打开已处理举报 001，查看隐藏动作与处理说明。
2. 普通用户搜索“高数笔记”应无结果。
3. 陈同学在“我的记录”仍能看到该记录并看见“已隐藏”标识。

### 场景 D：推荐降级

1. 使用吴同学打开遗失钥匙记录 007。
2. 请求相似推荐，展示拾获钥匙记录 008。
3. 页面显示“外部 AI 未配置，当前使用本地规则匹配”，但搜索和申请按钮可正常使用。

## 4. 前端组装提示

`db.json` 为规范化数据：`items.categoryId`、`items.ownerId`、`claims.itemId` 等是外键。正式 API 响应要求嵌套摘要，所以 Mock Handler 应：

1. 用 `categoryId` 找分类并生成 `category`。
2. 用 `ownerId` 找用户，但只选择 `id/displayName/avatarUrl`。
3. 用 `itemImages.itemId` 组装 `images` 和 `coverImageUrl`。
4. 公开响应删除 `privateHints/reviewNote/reviewedBy/closedReason`。
5. 认领详情只对申请人、物品发布者或管理员返回。

## 5. 预期公开列表

默认 `GET /items?page=1&size=20&sort=createdAt,desc` 应只返回：

- 001 黑色折叠伞（MATCHING）
- 002 寻找黑色折叠雨伞（OPEN）
- 007 寻找银色宿舍钥匙串（OPEN）
- 008 一食堂北门钥匙串（OPEN）

003 待审核、004 驳回、005 隐藏、006 已归还，不进入默认活跃公开列表。若产品决定提供“成功归还故事”入口，可用独立参数或接口展示 006，不应改变默认搜索口径。
