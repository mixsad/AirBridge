# AirBridge 反馈中转 Worker

> 备选方案：`*.workers.dev` 在国内会被 DNS 污染和 SNI 阻断，实际部署请优先用
> [feedback-relay/](../feedback-relay/)（Node.js，国内可达）。这个 Worker 适合海外访问或作为备用。

把 App 里的「期望功能 / 定制 App」反馈推到作者的 iPhone（Bark）。

App 里只保存这个 Worker 的公开地址；Bark 的 Device Key 存在 Cloudflare 服务端，
**不会**打进 APK。App 端不需要改动。

## 部署

1. iPhone 装 [Bark](https://apps.apple.com/app/bark-customed-notifications/id1403753865)，
   打开后首页那串字符就是 Device Key。
2. 安装依赖并登录 Cloudflare：

   ```bash
   cd feedback-worker
   npm install
   npx wrangler login
   ```

3. 写入 Device Key：

   ```bash
   npx wrangler secret put BARK_DEVICE_KEY
   ```

4. 部署：

   ```bash
   npm run deploy
   ```

5. 记下输出的地址，形如：

   ```
   https://airbridge-feedback.<你的子域>.workers.dev
   ```

如果用的是自建 Bark 服务，把 `wrangler.toml` 里的 `BARK_SERVER` 改成你的地址再部署。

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
  -d '{"kind":"feature","content":"测试一条许愿","version":"0.6.0","versionCode":14,"device":"test","sdk":35}'
```

返回 `{"ok":true}`，iPhone 上的 Bark 应该立刻弹一条「[AirBridge] 期望功能」。

## 安全模型（重要）

- **Bark Device Key 不在 APK 里。** App 只知道 Worker 地址，解包安装包看不到
  `https://api.day.app/<你的 Key>`。
- Key 只存在 Cloudflare Worker 的 secret 里（`wrangler secret put`），
  控制台保存后不会回显，Cloudflare 侧加密存储。
- Worker 代码和仓库里都没有 Key；日志只记录 Bark 的 HTTP 状态码，不记录 URL 或响应体。
- 如果怀疑泄露，换一个 Bark Device Key 再执行一次
  `npx wrangler secret put BARK_DEVICE_KEY` 并重新部署即可，**不需要重新发 App**。
- 注意区分：App 的发送通道里有 Bark，默认地址 `https://api.day.app` 是公开的默认服务器，
  不是你的 Key；你自己的 Key 只保存在你手机的本地设置里。
- Worker 地址本身会出现在 APK 中（否则 App 无法提交反馈），这是公开端点。
  请务必在 Cloudflare 给这个路由加 Rate Limiting，避免被刷通知。

## 注意事项

- **防滥用**：这个地址是公开的，任何人都能 POST。建议在 Cloudflare 控制台给
  Worker 路由加一条 Rate Limiting 规则（例如每 IP 每分钟 3 次），避免通知被刷。
- **不要**把 Bark Device Key 写进 App 或仓库；它只存在于 Worker 的 secret 里。
- Worker 只接受 `POST`，限制 8KB 请求体和 1000 字正文，带蜜罐字段过滤简单机器人。
- Bark 的 `isArchive` 已打开，历史消息可以在 Bark App 里回看。
