> 🌐 **语言 / Language**: **[English (README.md)](./README.md)** | **简体中文**

# PixelBoard (`zh-mod` 个人定制版)

本项目是基于 [Akshayykadam/PixelBoard](https://github.com/Akshayykadam/PixelBoard)（**GPLv3** 协议）的**个人非盈利分支**，基于官方 **PixelBoard v1.4.0**（Gboard `18.8.3.1022711984`，`arm64-v8a`，免 Root）叠加了面向中文输入与高频效率操作的核心自定义功能。

- **最新版本下载**：[PixelBoard-1.4.0-zh-mod.apk (GitHub Release)](https://github.com/sezhiyanhua/PixelBoard/releases/tag/1.4.0-zh-mod)
- **APK SHA-256**：`36CD6C434CC533EB913CD4861D1073BB59B50A78589695138E7B25B517AA2F1D`
- **完整保留 PixelBoard 1.4.0 原生特性**：Rambler 语音听写、AI 写作工具、无限撤销（Unlimited Undo）、常用表情排序恢复、内置翻译无字数限制、跟随键盘主题色、移除按键回弹、非英语候选栏顶部间距与圆角边缘修复等。

---

## 核心自定义修改（在官方 1.4.0 基础上新增）

### 1. 空格光标滑动模式二选一（100% 走 Gboard 原生实现）
- **位置**：`PixelBoard 设置 → 空格键增强 → 空格光标滑动模式`
- **说明**：官方 PixelBoard 默认强制开启 `free_cursor`（二维触控板模式）。本分支改为可自由单选切换（切换后自动重启键盘生效）：
  - **原生左右滑光标（默认）**：关闭 `free_cursor`，直接调用 Gboard 原生 `ScrubMoveMotionEventHandler`，保持原汁原味的左右滑动移动光标手感；
  - **触控板模式（Free Cursor）**：开启 `free_cursor`，使用 Gboard 原生二维触控板光标。

### 2. 长按空格键「按住说话，松手停止语音识别」
- **位置**：`PixelBoard 设置 → 空格键增强 → 长按空格按住说话`（默认开启，即时生效）
- **说明**：
  - **按住空格不动约 0.32 秒**：震动反馈并直接触发与**键盘右上角麦克风完全相同**的语音入口（`LAUNCH_VOICE_IME`，自动跟随你当前设置的 Rambler / Advanced / Standard 语音引擎）；
  - **松开手指**：立即发送停止识别事件（`STOP_VOICE_IME`）并提交识别文字，同时屏蔽本次抬手的空格输入；
  - **防冲突设计**：短按正常打空格；左右滑动空格时立即取消长按计时，**不影响原生左右滑光标或触控板**；长按期间自动抑制原生空格长按语言切换弹窗。

### 3. 中文键盘删除键左滑连续删除（Scrub Delete）
- 为中文拼音等默认缺少 `ScrubDeleteMotionEventHandler` 的键盘布局自动注入原生左滑删词手势，复用 Gboard 原生删词逻辑。

### 4. 删除键上滑「删除整段」+ 下滑「撤销」+ 统一两级撤销
- **删除键上滑**：弹出原生风格「删除整段」气泡，松手清空当前段落（若有选中文本则仅删除选区）；
- **删除键下滑 / 点击工具栏撤销**：优先恢复刚刚的整段删除或滑删内容，随后无缝衔接 PixelBoard 1.4.0 原生的「无限撤销」历史栈。

### 5. 设置预设导出与导入（`PB1:...` 分享码）
- **位置**：`PixelBoard 设置 → 预设备份与分享`
- 一键将语言布局、主题、键盘高度、Expressive Look、Rambler 语音、空格键增强等全部配置导出为可复制的 `PB1:...` 字符串，换机或重装后粘贴即可一键恢复并重启生效。

### 6. `onPreDraw` 视图查找零 JNI 缓存优化
- 通过 `GboardHeaderLookupCache` 缓存资源 ID，消除 `GboardExpressiveLookRuntime` 每帧（60–120fps）重复调用 `getResourceEntryName` 的 JNI 与临时字符串分配开销。

---

## 安装与覆盖升级说明

- **从本仓库旧版定制 APK 升级**：使用同一签名证书，可直接覆盖安装，所有设置与词库保留。
- **从官方 `Akshayykadam/PixelBoard` 切换过来**：因签名证书不同，无法直接覆盖；建议先记录/导出配置，卸载官方版后再安装本版本。
- **自定义选项入口**：打开输入法设置 → 进入 **PixelBoard 补丁设置页**（包含 `Writing Tools` / `Rambler & Voice` / `UI & Keyboard` 的页面），滑到 `UI & Keyboard` 下方即可看到 **「空格键增强」** 与 **「预设备份与分享」**。

---

## 非盈利与免责声明（Non-Commercial & Disclaimer）

1. **严格非盈利**：本分支代码及发布的 APK **完全免费**，仅用于个人学习、技术研究与同好交流，不包含任何商业用途、付费解锁、广告或盈利行为。
2. **开源协议与致谢**：所有补丁代码遵循 **GNU GPLv3** 协议开源，核心框架与上游功能归功于原作者 [Akshayykadam/PixelBoard](https://github.com/Akshayykadam/PixelBoard)。
3. **商标与版权说明**：Gboard、Google 与 Android 均为 Google LLC 的注册商标。本项目与 Google LLC 无任何隶属、合作或背书关系。如相关权利方对预编译 APK 分发有任何异议，请通过 Issue 联系，我们将第一时间移除对应二进制文件。
