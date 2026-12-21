# 公共 AI Gateway

## 边界与结构

`com.campusmarket.common.ai` 提供 `AiGateway`、`AiRequest`、`AiResponse`、`AiException` 和服务端配置。默认实现使用 Java 17 HTTP 客户端调用 OpenAI Chat Completions 兼容接口。调用方负责身份权限、业务提示词、外发隐私过滤、输出检查及业务降级。网关不保存对话或图片，不记录提示词、密钥和响应正文。

## 配置

在服务端外部 Spring 配置中配置路由及模型。以下为配置示例，环境变量由部署环境安全注入。

~~~yaml
campus:
  ai:
    routes:
      m14: support
      m10: moderation
    models:
      support:
        endpoint: ${AI_SUPPORT_ENDPOINT:}
        model: ${AI_SUPPORT_MODEL:}
        api-key: ${AI_SUPPORT_API_KEY:}
        timeout-ms: 8000
        requests-per-minute: 60
        failure-threshold: 3
        cooldown-ms: 30000
      moderation:
        endpoint: ${AI_MODERATION_ENDPOINT:}
        model: ${AI_MODERATION_MODEL:}
        api-key: ${AI_MODERATION_API_KEY:}
~~~

endpoint 为完整 HTTPS Chat Completions URL。仅本地 Mock 测试可显式设置 allow-loopback-http。未配置或配置无效时返回 UNCONFIGURED，应用仍可启动。不要提交密钥、真实提示词或私信。路由指向同一个模型配置时共享保护状态，独立配置之间相互隔离。

## 调用

注入 AiGateway。先查询 availability，再调用 complete。查询仅反映本机配置、限流和熔断状态，不保证供应商实时可用。

~~~java
var request = new AiRequest(List.of(
    AiRequest.Message.text(AiRequest.Role.SYSTEM, "仅依据已过滤的公开资料回答。"),
    AiRequest.Message.text(AiRequest.Role.USER, "请说明校内面交规则。")
));
AiResponse response = gateway.complete("m14", request);
String answer = response.text();
~~~

图片消息示例，调用方须先验证来源、过滤隐私并确认可外发。

~~~java
var message = new AiRequest.Message(AiRequest.Role.USER, List.of(
    new AiRequest.Text("描述公开图片中的商品。"),
    new AiRequest.Image(approvedHttpsUrl)
));
var response = gateway.complete("m12", new AiRequest(List.of(message)));
~~~

支持 HTTPS 图片 URL 或 PNG/JPEG base64 data URI，仅允许用户消息包含图片。图片 URL 可能由供应商访问，调用方必须使用可信资源并排除凭据与私有地址。

## 运行保护

每次调用默认预算 8000ms，配置须为 1–8000ms，包含编码、连接、请求、响应读取和解析。没有应用层自动重试。5 秒是业务响应目标，实际耗时需在选定供应商后验证。响应体上限 1 MiB。

每个模型配置使用线程安全的本机滑动一分钟限流及连续失败熔断。冷却后仅放行一个探测请求，成功恢复，失败重新冷却。限流、熔断状态不跨进程共享。请求参数错误不计为模型失败。HTTP 429、非成功状态、网络错误、超时、无效响应及异常结束均返回 AiException，调用方按 code() 区分。模型仅接受正常 stop 且有文本内容的响应。

状态包括 AVAILABLE、UNCONFIGURED、RATE_LIMITED、CIRCUIT_OPEN、PROBE_IN_PROGRESS。异常码包括 UNCONFIGURED、INVALID_REQUEST、RATE_LIMITED、CIRCUIT_OPEN、TIMEOUT、NETWORK、PROVIDER_ERROR、INVALID_RESPONSE、MODEL_FINISH_ERROR。日志记录模型配置标识、结果及耗时。

## 业务接入

M10 可在审核调用失败时按需求进入人工队列。M11 可回退基础匹配。M12 可引导手工填写或使用已有推荐。M14 个人限流时保留智能客服入口并提示重试时间，Gateway 全局保护仍然生效。M14 负责会话参与者校验、商品可见性、M13 拉黑限制、隐私过滤和回答溯源免责。

定向测试使用本地 Mock HTTP 服务，执行 `mvn -Dtest=AiGatewayTest test`。不需要真实模型密钥。


### M14 个人限流

默认每用户每分钟 20 次，问答与摘要共享滑动窗口。可通过
`campus.m14.calls-per-minute`（环境变量 `CAMPUS_M14_CALLS_PER_MINUTE`）
配置，范围为 1～1000。状态及限流响应中的 `retryAfterSeconds` 为服务端计算的
剩余等待秒数，无法确定时为空。限流响应不进入多轮问答历史。
Gateway 全局限流及熔断配置保持独立。
