# AirBridge 反馈中转（Node.js）

App 的「期望功能 / 定制 App」反馈先发到这里，再由这里直连 Bark 推到作者 iPhone。

```
App → /feedback（本服务，国内可达）→ api.day.app → iPhone
```

- Node.js 20，无第三方依赖。
- Bark Device Key 只从环境变量 `BARK_DEVICE_KEY` 读取，代码与仓库里都没有。
- 也可以设置 `UPSTREAM_URL`，把请求转发给别的服务（备用路由）。

## 本地运行

```bash
PORT=8000 BARK_DEVICE_KEY=你的Key node server.js
```

测试：

```bash
curl -X POST http://127.0.0.1:8000/feedback \
  -H "Content-Type: application/json" \
  -d '{"kind":"feature","content":"测试一条许愿","version":"0.6.0","versionCode":14,"device":"test","sdk":35}'
```

返回 `{"ok":true}` 就说明 Bark 已收到。

## 部署

这是一个标准的 Node.js 20 Web 服务：

- 构建：`build.sh`（把 `server.js` 和 `run.sh` 复制到 `dist/`）
- 启动：`dist/run.sh`（`exec node server.js`）
- 端口：读取 `PORT`，默认 8000，绑定 `0.0.0.0`

用 Trae FunctionWeb 部署时：

1. 复制 `deploy-config.example.json` 为 `deploy-config.json`（已被 gitignore）；
2. 把 `PASTE_BARK_KEY_HERE` 换成真实 Device Key；
3. 用 `trae-deploy` 创建 FunctionWeb 站点并部署，`runtime.environment` 会带上 `BARK_DEVICE_KEY`；
4. 部署完成后，接口地址是 `https://<你的站点域名>/feedback`；
5. 构建 App 时把这个地址传给 `airbridge.feedbackEndpoint`。

也可以部署到任意支持 Node.js 20 的平台（Docker、云函数、自己的服务器），只要：

- 传入 `BARK_DEVICE_KEY` 环境变量；
- 服务监听 `PORT`；
- 暴露 `POST /feedback`。

## 安全

- 这是公开端点，任何人都能 POST。上线后建议在网关或平台侧加限流
  （例如每 IP 每分钟 3 次），避免 Bark 被刷。
- Device Key 泄露时：换一个 Bark Key，更新部署环境变量并重新部署即可，
  **不需要重新发 App**。
- `deploy-config.json`、`bark.key` 都已加入 `.gitignore`，不要提交。
- 服务只接受 `POST /feedback`，限制 8KB 请求体、1000 字正文，并带蜜罐字段过滤简单机器人。
- **发送限制**：同一安装 ID（没有该请求头时按 IP）每小时最多 2 条、24 小时最多 4 条，
  超出返回 `429` 和 `retry_after_seconds`。计数保存在进程内存里，重启或换实例会清零，
  适合个人反馈量；要严格持久化需要接外部存储。
