# DeX Touch Pro 0.4.4

在 Samsung DeX 外接触摸屏上直接点按、拖动和缩放，用两根手指呼出桌面右键菜单。开启「原生直触增强」后，应用可退到后台，无需一直打开触控板窗口。

**[中文安装与使用指南](docs/USER-GUIDE.md) · [完整手势表](docs/USER-GUIDE.md#gestures) · [更新记录](CHANGELOG.md)**

## 快速开始

1. 连接一块支持触摸的有线 DeX 外屏。先确认可以用手指点击桌面图标。
2. 安装本版 APK，启动 [Shizuku](https://shizuku.rikka.app/zh-hans/)，在 DeX Touch Pro 点「连接 Shizuku」并授权。允许通知，方便随时停止。
3. 手指离开外屏，选择「开启原生直触增强」并确认。在桌面空白处用两指静止按住 **0.5 秒**，全部松开。应用在两指中点发送鼠标右键事件，单指长按仍由 DeX 处理。
4. 要停用或切换模式，从应用或通知栏选择「恢复原生触摸」。

## 原生直触手势

| 手势 | 轻点 | 左滑 | 右滑 | 上滑 / 下滑 |
| --- | --- | --- | --- | --- |
| 双指 | 返回 | 最小化当前窗口 | 关闭当前窗口 | 最近应用 / 主屏 |
| 三指 | 应用列表 | 关闭外屏所有普通应用窗口 | 系统息屏 | 最近应用 / 主屏 |
| 四指 | 应用列表 | 前进 | 返回 | 放大 / 缩小 |

**三指左滑前请先保存内容。** 关闭范围包括当前用户在该外屏上已最小化的普通任务。三指右滑可能同时锁定手机。窗口操作、息屏和缩放效果取决于系统与前台应用。

需要光标时可切换到「外屏触控板」。此时外屏暂停直接点按，单指移动光标，双指轻点右键，双指滑动滚动。也可展开高级设置，用手机触控区控制虚拟鼠标或查看设备诊断。

## 适配与协作

- 目标环境为 Galaxy S23 Ultra（SM-S9180）、Android 16、Samsung DeX 和 Wacom TouchScreen Finger（USB `056a:0529`）。其他触摸控制器、旋转方向及固件需另行验证。
- **Codex × Gemini 协同优化**。Syracuse77 提出使用需求并进行实机体验测试。Codex 负责 Android 输入后端、Shizuku 集成、手势识别、窗口控制与构建验证。Gemini 提供前端界面设计方案，Codex 将设计整合到原生 Android 界面并同步手势说明。
- 手势在设备本地处理。应用无需 Root、账号或云端 AI 服务，无广告和数据上传功能。

## 从源码构建

安装 JDK 17。用 Android Studio 的 SDK Manager 安装 Android SDK Platform 35、Build Tools 34.0.0、NDK 27.0.12077973、CMake 3.22.1，并接受 SDK 许可证。设置 `JAVA_HOME` 和 `ANDROID_HOME`。首次构建需联网获取 Gradle 8.11.1 和 Maven 依赖。

Linux 和 macOS

```sh
sh ./gradlew :app:assembleDebug
```

Windows PowerShell

```powershell
& "$env:JAVA_HOME\bin\java.exe" -classpath 'gradle\wrapper\gradle-wrapper.jar' org.gradle.wrapper.GradleWrapperMain :app:assembleDebug
```

APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。应用 ID 为 `com.dextouchpro.mouseprobe`，版本名为 `0.4.4-probe`。如果已安装同一应用 ID 的版本，覆盖安装需要相同签名。

## 许可证与致谢

项目按 [Apache License 2.0](LICENSE) 发布。版权和归属见 [NOTICE](NOTICE)。Shizuku API 依赖使用 [MIT 许可证](Shizuku-API-LICENSE.txt)。

- 感谢 [Paul Gratz](https://github.com/pgratz1) 创建 [AR Touchpad](https://github.com/pgratz1/AR-Touchpad)，提供 Android 外接显示器触控和虚拟鼠标的基础。
- 感谢 [Tohya Sugano](https://github.com/tohyas) 维护 [DeskPad](https://github.com/tohyas/DeskPad) 并完成其发行改进。DeX Touch Pro 的直接上游是 DeskPad 提交 [`d7efab1`](https://github.com/tohyas/DeskPad/commit/d7efab18404428f21f08f224ff054931ca345017)。
- [Syracuse77](https://github.com/Syracuse77) 制作并优化了 DeX Touch Pro。主要改进包括外接触摸屏手势、双模式切换、外屏右键和窗口拖动、鼠标移动批处理，以及 0.4.1 的原生菜单修正。版本记录见 [CHANGELOG](CHANGELOG.md)。
