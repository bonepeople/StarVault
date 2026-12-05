# StarVault

> [!WARNING]
> **内部预览 / Internal Preview** — 0.1.0 不是面向普通用户的稳定版本。1.0.0 之前的版本可能存在功能缺失、不兼容变更或数据风险，请勿将其作为重要凭据的唯一存储位置。
>
> Version 0.1.0 is not a stable release for general users. Releases before 1.0.0 may contain incomplete features, incompatible changes, or data risks. Do not use them as the only storage location for important credentials.

[简体中文](#简体中文) | [English](#english)

## 简体中文

StarVault 是一款面向 Android 的文件式密码与敏感信息管理应用。它使用主密码保护加密密码库，可保存账号、密码、密钥以及其他自定义信息，并在设备上完成密码库的创建、读取和修改。

### 项目定位

本仓库当前主要面向：

- 参与内部预览、了解功能现状并反馈问题的测试者；
- 需要审阅、研究或继续开发 StarVault 的开发者。

如果你只是希望获得可日常使用的密码管理器，建议等待 1.0.0 或后续明确标记为稳定的版本。

### 当前版本

| 项目 | 状态 |
| --- | --- |
| 版本 | **0.1.0** |
| 发布渠道 | 内部预览 |
| 稳定性 | 功能仍在演进，不面向普通用户稳定使用 |
| 系统要求 | Android 8.0（API 26）及以上 |

0.1.0 的代码已经确定。自此之后的改动将计入下一个版本；在 1.0.0 发布前，内部预览版本仍会随着开发进展持续迭代版本号。

### 已实现功能

- **文件式密码库**：创建或打开用户选择位置中的密码库文件，不依赖应用私有数据库保存唯一副本。
- **自定义记录**：创建、修改和删除记录，自定义信息类型、字段内容、字段顺序与标签。
- **搜索与筛选**：按记录名称、信息类型或当前字段值搜索，并支持多标签组合筛选。
- **字段历史**：字段内容发生变化时保留历史快照，便于查看此前的值和修改时间。
- **敏感信息处理**：支持复制字段值，并将剪贴板内容标记为敏感信息。
- **会话保护**：密码库打开期间阻止系统截图；应用进入后台 60 秒后自动关闭当前会话。
- **可靠写入**：密码库保存后执行读回校验，并在写入异常时保留可用于恢复的有效副本。

### 安全设计

- 密码库内容使用 **AES-256-GCM** 加密并进行完整性验证。
- 主密码通过 **Argon2id** 派生文件密钥。
- 应用本身不声明网络访问权限；密码库文件由用户选择保存位置。
- 解锁前，密码库内容不会以明文形式提供给界面。

这些设计不能消除内部预览版本的软件缺陷。使用预览版本时，请为密码库保留独立备份，并妥善保管主密码；主密码遗失后无法恢复加密内容。

### 获取与使用

当前版本仅通过内部渠道发布，不提供面向普通用户的稳定公开安装包。内部预览参与者应使用项目维护者提供的安装包或分发方式。

### 从源码开发

1. 克隆本仓库并使用 Android Studio 打开项目根目录。
2. 使用支持 Android Gradle Plugin 8.2.2 的开发环境，并安装 Android SDK 35。
3. 完成 Gradle 同步后，选择 `app` 配置在 Android 8.0 或更高版本的设备上运行。

主要技术栈：

- Kotlin
- Jetpack Compose（Material 3）与 Fragment
- `ViewModel` 与 `StateFlow`
- Gradle Kotlin DSL 与 Version Catalog

### 反馈问题

请通过 [GitHub Issues](https://github.com/bonepeople/StarVault/issues) 提交可复现的问题，并注明版本、设备系统和复现步骤。不要上传真实密码、主密码、2FA 密钥或包含真实数据的密码库文件。

### 许可证

本仓库当前未附带 LICENSE 文件。在许可证明确之前，请勿假定本仓库代码已经授予使用、修改或分发权限。

## English

StarVault is a file-based password and sensitive information manager for Android. It protects encrypted vaults with a master password, stores accounts, passwords, keys, and other custom information, and creates, reads, and updates vaults on the device.

### Intended Audience

This repository is currently intended primarily for:

- Internal preview testers who evaluate the current functionality and report issues;
- Developers who want to review, study, or continue developing StarVault.

If you are looking for a password manager for everyday use, wait for 1.0.0 or a later release explicitly marked as stable.

### Current Release

| Item | Status |
| --- | --- |
| Version | **0.1.0** |
| Release channel | Internal preview |
| Stability | Evolving and not stable for general users |
| Requirements | Android 8.0 (API 26) or later |

The code for 0.1.0 has been finalized. Changes made after this point belong to the next version. Internal preview version numbers will continue to advance with development until 1.0.0 is released.

### Implemented Features

- **File-based vaults**: Create or open vault files in a user-selected location instead of relying on an app-private database as the only copy.
- **Custom records**: Create, edit, and delete records with custom field definitions, values, field order, and tags.
- **Search and filtering**: Search record titles, field definitions, or current field values, and combine multiple tag filters.
- **Field history**: Retain historical snapshots when field values change, including previous values and modification times.
- **Sensitive data handling**: Copy field values while marking clipboard content as sensitive.
- **Session protection**: Block system screenshots while a vault is open and close the active session after 60 seconds in the background.
- **Verified writes**: Read back and verify a vault after saving, while retaining a valid copy for recovery if a write fails.

### Security Design

- Vault content is encrypted and authenticated with **AES-256-GCM**.
- File keys are derived from the master password using **Argon2id**.
- The app itself does not declare network access permission; users choose where vault files are stored.
- Vault content is not exposed to the interface as plaintext before the vault is unlocked.

These measures cannot eliminate defects in an internal preview. Keep an independent backup of every vault and protect the master password. Encrypted content cannot be recovered if the master password is lost.

### Availability

The current release is distributed through internal channels only. No stable public package is provided for general users. Internal preview participants should use the package or distribution method supplied by the project maintainer.

### Development

1. Clone this repository and open the project root in Android Studio.
2. Use a development environment compatible with Android Gradle Plugin 8.2.2 and install Android SDK 35.
3. After Gradle sync completes, select the `app` configuration and run it on a device with Android 8.0 or later.

Main technologies:

- Kotlin
- Jetpack Compose (Material 3) with Fragments
- `ViewModel` and `StateFlow`
- Gradle Kotlin DSL and Version Catalog

### Reporting Issues

Report reproducible problems through [GitHub Issues](https://github.com/bonepeople/StarVault/issues), including the app version, Android version, device, and reproduction steps. Never upload real passwords, master passwords, 2FA secrets, or vault files containing real data.

### License

This repository currently has no LICENSE file. Until a license is provided, do not assume that permission has been granted to use, modify, or distribute the code.