# 商铺单点登录与授权核验接口协议

## 1. 范围与身份

首批支持商城员工从商城后台的具体店铺免登录进入团一团，建立店铺关联，并查询本店活动、组队和拼团订单。商城维护员工登录、单店权限和店铺拼团资格，团一团负责跳转凭证、单店会话、首次关联和业务查询。

- 首次成功进入时，团一团为店铺分配 `merchantId`，按 `mallId + externalShopId` 建立唯一关联并记录首次接入时间。查看档员工首次进入也计入。同店多人或重复进入沿用同一个 `merchantId`，只计一次。
- `externalShopId` 由商城决定，用于商城授权核验及定位对应的店铺关联。`merchantId` 由团一团分配和维护，核心活动查询沿用 `mallId + merchantId` 隔离。会话由服务端绑定两个编号，工作区请求沿用会话中的店铺归属。
- 同一员工分别从两家店进入时，可以同时保留两个标签页。每个标签页单独持有单店会话，页面标题和查询范围始终对应本次进入的店铺。
- `VIEW` 为查看权限，`MANAGE` 为管理权限。首批两档都只提供已交付的业务查询。活动创建和发布等商城 SKU 选品接通后再开放。
- 本文中的路由、字段和新增错误码为首批协议设计。商城调用团一团沿用现有商城 Bearer 凭证和 `/open/v1/group-buy/**` 的鉴权口径。

### 公共约定

- 接口使用 HTTPS 和 JSON。响应结构为 `code`、`info`、`data`，成功码为 `0000`，错误响应的 `data` 为 `null`。客户端依据 HTTP 状态和 `code` 处理结果。
- `mallId` 为团一团分配的商城编号。商城调用入站接口时，团一团按凭证解析商城归属。
- `externalShopId`、`operatorId`、`mallSessionId` 均为商城分配的字符串。前两者分别稳定标识商城内的店铺、员工。`mallSessionId` 标识员工的一次商城登录，重新登录生成新标识。它专用于关联和核验，商城登录 Cookie 或访问令牌始终由商城持有。三个标识均为 1 至 128 个 Unicode 字符，首尾不含空白，值内不含控制字符。
- `permissionVersion` 标识该员工对该店的授权版本。授予、撤销、重新授予或切换档位时更新。`shopEligibilityVersion` 标识该店拼团资格版本，暂停和恢复时更新。两个字段均为同一作用域内不可复用的非空字符串，最多 128 个 Unicode 字符，首尾不含空白，团一团按字符串相等比较。即使权限或资格变化后恢复原值，旧会话仍可识别变化。

## 2. 商城申请跳转

**商城服务端 → 团一团**　`POST /open/v1/group-buy/shop-sso/launches`

商城后台从当前登录取得员工、登录标识和选中的店铺，先检查员工能否进入该店，再调用本接口。请求使用 `Authorization: Bearer <商城接入凭证>`。

| 请求字段 | 类型 | 必填 | 含义 |
| --- | --- | --- | --- |
| `operatorId` | 字符串 | 是 | 商城当前登录的员工编号 |
| `mallSessionId` | 字符串 | 是 | 本次商城登录标识 |
| `externalShopId` | 字符串 | 是 | 商城当前选中的店铺编号 |

团一团调用第 4 节接口取得员工授权、店名和店铺资格。员工有权访问且店铺正常可用时可以签发；已暂停店铺只在已建立关联且员工仍有访问权限时签发，对应只读工作区。未关联且已暂停的店铺返回 `403 SHOP_ONBOARDING_SUSPENDED`。

成功响应为 HTTP `201`，`data` 包含以下字段。

| 响应字段 | 类型 | 含义 |
| --- | --- | --- |
| `launchUrl` | 字符串 | 团一团的完整跳转地址。一次性 `launchCode` 放在 URL 片段中 |
| `expiresInSeconds` | 整数 | 自签发起可用于兑换的时间，首版固定为 `60` |

商城用新标签页打开 `launchUrl`。每次重新进入均重新申请跳转，已签发的凭证绑定商城、员工、本次登录和店铺，并记录签发时的权限和资格版本。签发本身不计为店铺接入。

## 3. 浏览器换取单店会话

**团一团工作区浏览器 → 团一团**　`POST /workspace/api/v1/shop-sso/exchanges`

| 请求字段 | 类型 | 必填 | 含义 |
| --- | --- | --- | --- |
| `launchCode` | 字符串 | 是 | 从 `launchUrl` 片段取得的一次性凭证 |

浏览器读取凭证后清除地址栏中的凭证。团一团重新向商城核验登录、单店权限和店铺资格，对比签发时记录的两个版本。核验通过后一次性消费凭证，建立或复用店铺关联，再签发绑定本店的会话。并发兑换最多一次成功。未成功建立会话的兑换不应新增接入统计；若请求已成功提交而浏览器未收到响应，可以回商城重新发起，同店沿用原关联。

成功响应为 HTTP `200`，`data` 包含以下字段。

| 响应字段 | 类型 | 含义 |
| --- | --- | --- |
| `workspaceToken` | 字符串 | 本标签页的单店会话凭证，后续使用 `Authorization: Bearer <workspaceToken>` |
| `mallId`、`mallName` | 字符串 | 所属商城编号及展示名称 |
| `merchantId`、`shopName` | 字符串 | 团一团的店铺编号及店铺展示名称 |
| `permission` | 枚举 | 当前有效权限 `VIEW` 或 `MANAGE`。店铺暂停时有效权限为 `VIEW` |
| `shopEligibility` | 枚举 | `ACTIVE` 或 `SUSPENDED` |
| `idleTimeoutSeconds` | 整数 | 会话空闲期限，首版固定为 `1800` |

浏览器的会话存储按标签页隔离且支持刷新，两个店铺的标签页分别使用自己的凭证。成功的用户主动操作续期，后台轮询不续期。工作区前端通过 `X-Workspace-Activity: interactive` 标记由用户操作触发的请求，服务端只对成功且属于约定交互范围的请求续期。商城撤权与会话空闲期限分别处理。

## 4. 团一团向商城核验授权

**团一团服务端 → 商城服务端**　`POST <该商城登记的授权核验地址>`

有接入配置权限的商城开发者在「我的商城」维护本商城的 HTTPS 核验地址和独立的服务认证凭证。建议使用 `Authorization: Bearer <授权核验服务凭证>`，商城验证调用方身份及该接入的商城绑定。团一团按会话所属商城选择已登记的地址和凭证。

| 请求字段 | 类型 | 必填 | 含义 |
| --- | --- | --- | --- |
| `mallId` | 字符串 | 是 | 团一团识别的商城编号 |
| `operatorId` | 字符串 | 是 | 商城侧员工编号 |
| `mallSessionId` | 字符串 | 是 | 需确认仍有效的商城登录，须属于该员工 |
| `externalShopId` | 字符串 | 是 | 需确认仍有权访问的单家店铺 |

核验成功完成时，商城返回 HTTP `200` 和 `code=0000`。员工已退出或已无店铺权限也属于可正常返回的判断结果。

| 响应字段 | 类型 | 返回条件 | 含义 |
| --- | --- | --- | --- |
| `decision` | 枚举 | 始终 | `ALLOWED`、`LOGIN_INVALID`、`SHOP_ACCESS_DENIED`。已退出使用 `LOGIN_INVALID`；员工无权访问或店铺不存在使用 `SHOP_ACCESS_DENIED` |
| `permission` | 枚举 | `ALLOWED` | 商城授予的 `VIEW` 或 `MANAGE`。店铺暂停时团一团将有效权限收敛到 `VIEW` |
| `permissionVersion` | 字符串 | `ALLOWED` | 当前员工对该店的授权版本 |
| `shopEligibility` | 枚举 | `ALLOWED` | `ACTIVE` 或 `SUSPENDED` |
| `shopEligibilityVersion` | 字符串 | `ALLOWED` | 当前店铺资格版本 |
| `shopName` | 字符串 | `ALLOWED` | 商城当前使用的店铺名称，最多 128 个 Unicode 字符 |

团一团在签发跳转、兑换会话及**每次工作区业务请求**时实时核验。会话保存兑换通过时的权限档位、店铺资格及两个版本，后续请求始终与创建时的值比较。业务查询先验证会话，然后核验商城授权，再用会话绑定的店铺归属限制查询范围。查询核心活动时使用该店对应的 `mallId + merchantId`。暂停或恢复资格、撤销或改变该员工的权限，都使对应旧版本会话在下一次请求失效。退出只使对应 `mallSessionId` 发起的会话失效，其他独立登录继续按各自授权核验。

## 5. 失败处理

| 场景 | 团一团返回 | 调用方或页面行为 |
| --- | --- | --- |
| 请求缺少必填字段或字段格式错误 | `400 SHOP_SSO_INVALID_REQUEST` | 修正请求参数后重试 |
| 商城接入鉴权失败 | `401 E0043` | 商城检查接入凭证和商城启用状态 |
| 对应商城登录失效 | `401 MALL_LOGIN_INVALID` | 提示回商城登录并从店铺入口重新进入 |
| 员工无目标店铺权限 | `403 SHOP_ACCESS_DENIED` | 提示无权访问该店。旧会话失效 |
| 未关联店铺已暂停资格 | `403 SHOP_ONBOARDING_SUSPENDED` | 提示店铺已暂停拼团资格，等待商城恢复 |
| 跳转凭证无效、已使用或过期 | `401 SHOP_LAUNCH_INVALID` | 提示回商城重新进入。每次进入重新申请凭证 |
| 工作区会话缺失、无效或过期 | `401 SHOP_SESSION_INVALID` | 提示回商城后台重新进入拼团管理 |
| 权限档位、授权版本或店铺资格版本已变化 | `403 SHOP_AUTHORIZATION_CHANGED` | 旧会话失效，提示回商城重新进入。已关联店铺暂停后仍可重新进入只读 |
| 业务记录不存在或不属于当前单店范围 | `404 SHOP_RESOURCE_NOT_FOUND` | 提示记录不存在 |
| 商城核验超时、连接失败、HTTP 非 `200` 或响应不符合契约 | `503 SHOP_AUTHORIZATION_UNAVAILABLE` | 暂停本次业务读取或提交，保留页面和已有输入，提示稍后重试。会话仍有效时可以重试原请求；跳转凭证到期后重新进入 |
| 团一团内部暂时不可用 | `503 SHOP_WORKSPACE_UNAVAILABLE` | 提示稍后重试。首次进入统计以成功提交的关联和会话为准 |

凭证、授权响应及携带凭证的跳转响应使用 `Cache-Control: no-store`。日志记录必要的请求标识、商城、店铺和失败原因，避免记录凭证、跳转完整地址及商城登录凭据。因单店资格暂停，已发布排期、在售活动和已有订单继续按原规则执行。

## 6. 开发者配置和工作区查询

有接入配置权限的商城开发者通过 `GET /merchant/api/v1/developer-malls/{mallId}/shop-authorization` 读取本商城的配置。响应 `data` 包含 `verificationUrl`（未配置时为 `null`）和 `credentialConfigured`（布尔值）。同路径的 `PUT` 接收 `verificationUrl` 和可选的 `credential`；首次配置或变更地址需要同时提交新凭证。保存后返回与 GET 相同的字段。

工作区查询均使用本标签页的 `Authorization: Bearer <workspaceToken>`。分页参数 `page` 从 1 开始，`size` 默认 20、最大 100。每个分页结果包含 `items`、`page`、`size` 和 `hasMore`。活动编号作为字符串返回。

| 查询路径 | 返回内容 |
| --- | --- |
| `GET /workspace/api/v1/shop/activities` | 本店活动列表，包含活动编号、名称、商品名、时间和状态 |
| `GET /workspace/api/v1/shop/activities/{activityId}` | 本店活动详情以及分页的组队编号、状态、目标人数和已结算人数 |
| `GET /workspace/api/v1/shop/activities/{activityId}/teams/{teamId}` | 本店组队详情以及分页的商城单号和拼团订单状态 |
