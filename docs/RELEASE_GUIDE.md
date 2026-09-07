# Ne4SpringBoot Maven Central 发布指南

Ne4SpringBoot 使用 Sonatype Central Publisher Portal。旧的 `oss.sonatype.org` OSSRH 发布地址已经停止服务，不得再写入 POM 或 CI 配置。

## 1. 准备 Portal Token

1. 登录 <https://central.sonatype.com/>。
2. 确认账号拥有 `com.tmsps` Namespace 的发布权限。
3. 在 Account 页面生成 User Token。
4. 将 Token 写入 Maven 用户级 `settings.xml`，不要写入项目仓库：

```xml
<settings>
    <servers>
        <server>
            <id>central</id>
            <username>Portal Token Username</username>
            <password>Portal Token Password</password>
        </server>
    </servers>
</settings>
```

`server.id` 必须与 POM 中的 `publishingServerId` 保持为 `central`。旧 OSSRH Token 不可继续使用。

## 2. 准备 GPG

正式发布要求主 JAR、POM、源码包和 Javadoc 包都有有效 GPG 签名。发布机器需要安装 GPG，并保证 Maven 能找到对应私钥。

不要把私钥、密码或 Portal Token 提交到 Git。CI 中应使用密钥管理服务注入。

## 3. 本地验证

先执行完整构建：

```bash
mvn clean verify
```

执行与发布相同的 `deploy` 生命周期，验证编译、测试、源码包、Javadoc 包和 Central 插件加载，但跳过暂存与上传：

```bash
mvn clean deploy -P release -Dgpg.skip=true -Dcentral.skipPublishing=true
```

## 4. 正式发布

默认采用人工确认模式：

```bash
mvn clean deploy -P release
```

命令会上传 Bundle 并等待 Central Portal 校验。校验通过后，进入 <https://central.sonatype.com/publishing/deployments> 检查文件、坐标、签名和校验结果，再点击 **Publish**。

确认需要全自动发布时，显式执行：

```bash
mvn clean deploy -P release -Dcentral.autoPublish=true -Dcentral.waitUntil=published
```

正式版本发布到 Maven Central 后不可覆盖或删除。相同版本不得重复发布；发生问题时应递增 Ne 修订号，例如从 `4.1.1.1` 升为 `4.1.1.2`。

## 5. 常见错误

| 状态码或信息 | 原因 | 处理方式 |
|---|---|---|
| `402 Payment Required`，地址包含 `oss.sonatype.org` | 仍在使用已停止服务的 OSSRH | 更新代码和 CI，使用 Central Publishing Maven Plugin |
| `401 Unauthorized` | Token 无效、使用旧 OSSRH Token，或 `server.id` 不匹配 | 重新生成 Portal Token，核对 `central` 配置 |
| Namespace 校验失败 | 当前账号没有 `com.tmsps` 发布权限 | 在 Central Portal 完成 Namespace 验证或联系组织管理员 |
| Component validation failed | POM 元数据、签名、源码包或 Javadoc 包不完整 | 查看 Deployment 的具体校验项后修复，不能直接重发相同正式版本 |
