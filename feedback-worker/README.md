# AirBridge 反馈中转 Worker

把 App 里的「期望功能 / 定制 App」反馈转成邮件，发到 `2980792623@qq.com`。

App 里只保存这个 Worker 的公开地址；Resend 的 API Key 存在 Cloudflare 服务端，
**不会**打进 APK。

## 部署

1. 注册 [Resend](https://resend.com)，创建一个 API Key（只需要发送权限）。
2. 安装依赖并登录 Cloudflare：

   ```bash
   cd feedback-worker
   npm install
   npx wrangler login
   ```

3. 写入密钥：

   ```bash
   npx wrangler secret put RESEND_API_KEY
   ```

4. 部署：

   ```bash
   npm run deploy
   ```

5. 记下输出的地址，形如：

   ```
   https://airbridge-feedback.<你的子域>.workers.dev
   ```

## 接到 App 里

构建时把地址传进去（不会入库）：

```bash
./gradlew assembleDebug -Pairbridge.feedbackEndpoint=https://airbridge-feedback.xxx.workers.dev
```

或者写进本机的 `~/.gradle/gradle.properties`：

```properties
airbridge.feedbackEndpoint=https://airbridge-feedback.xxx.workers.dev
```

没配置端点时，App 的反馈页会自动回退到「用邮件发送」，不影响其他功能。

## 自测

```bash
curl -X POST "https://airbridge-feedback.xxx.workers.dev" \
  -H "Content-Type: application/json" \
  -d '{"kind":"feature","content":"测试一条反馈","version":"0.6.0","versionCode":14,"device":"test","sdk":35}'
```

返回 `{"ok":true}` 就说明邮件已交给 Resend。

## 注意事项

- **发件地址**：默认 `onboarding@resend.dev`，Resend 只允许它发到注册账号自己的邮箱。
  如果 Resend 账号不是 `2980792623@qq.com`，需要先验证一个域名，再把 `wrangler.toml`
  里的 `FROM` 改成 `AirBridge <feedback@你的域名>`。
- **防滥用**：这个地址是公开的，任何人都能 POST。建议在 Cloudflare 控制台给
  Worker 路由加一条 Rate Limiting 规则（例如每 IP 每分钟 3 次），并关注 Resend 的每日额度。
- **不要**把 Resend Key、邮箱 SMTP 授权码写进 App 或仓库。
- Worker 只接受 `POST`，限制 8KB 请求体和 1000 字正文，带蜜罐字段过滤简单机器人。
