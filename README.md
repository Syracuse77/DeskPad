# DeX Touch Pro

DeX Touch Pro 专为三星 Galaxy 手机连接外屏后的 Samsung DeX 桌面设计。它可以将外接触摸屏切换为鼠标触控板，或在保留外屏原生触摸的同时增加右键和多指快捷操作。也可以用应用里的手机触控区控制 DeX 光标。

**[详细使用说明](docs/USER-GUIDE.md)** 包含设备与接线、Shizuku 首次配对、模式选择、完整手势表、恢复触摸和常见问题。

## 你的外屏可以怎样用

| 模式 | 手势与行为 |
| --- | --- |
| 原生直触增强（实验） | 点按、拖动、长按图标和原生捏合由 DeX 或当前应用处理。双指静止按住约 0.8 秒后全部松开，在两指中点发送右键。 |
| 外屏触控板 | 单指滑动移动光标，轻点左键，长按再移动可拖动。双指轻点右键，同向滑动滚动，捏合或张开放缩，静止按住约 0.8 秒后松开可重置缩放。运行期间外屏原生直触暂停。 |

两种外屏模式都提供三指和四指快捷操作。三指轻点返回，上滑打开最近应用，下滑回到主屏，左右滑切换应用。四指轻点打开应用列表，右滑返回、左滑前进，上下滑放大或缩小一级。快捷键实际效果取决于 DeX 和前台应用。

## 安装与使用

1. 从源码构建调试 APK，或使用你信任的同版本 APK。在 Android 14 或更高版本的 ARM64 设备上安装。
2. 连接外屏并启动 Samsung DeX。启动 [Shizuku](https://shizuku.rikka.app/zh-hans/)，打开 DeX Touch Pro，点「连接 Shizuku」并授权。按提示打开通知权限，以便从通知栏停止外屏模式。
3. 手指离开外屏，在手机上选择「开启原生直触增强（实验）」或「开启外屏触控板」并确认。
4. 从应用或通知栏点「恢复原生触摸」，即可停止附加手势并恢复外屏的常规操作。

外屏模式识别 Wacom TouchScreen Finger（USB `056a:0529`），应只连接一块 DeX 外屏。原生直触增强的右键坐标针对 Galaxy S23 Ultra（SM-S9180）、Android 16、横屏逻辑分辨率 1920 × 1200 的配置。固件、屏幕型号和旋转会影响兼容性。0.4.1 的构建和手势模拟已验证，修复后的图标菜单仍待该设备复测。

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

APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。应用 ID 为 `com.dextouchpro.mouseprobe`，版本名为 `0.4.1-probe`。如果已安装同一应用 ID 的版本，覆盖安装需要相同签名。

## 许可证与致谢

项目按 [Apache License 2.0](LICENSE) 发布。版权和归属见 [NOTICE](NOTICE)。Shizuku API 依赖使用 [MIT 许可证](Shizuku-API-LICENSE.txt)。

- 感谢 [Paul Gratz](https://github.com/pgratz1) 创建 [AR Touchpad](https://github.com/pgratz1/AR-Touchpad)，提供 Android 外接显示器触控和虚拟鼠标的基础。
- 感谢 [Tohya Sugano](https://github.com/tohyas) 维护 [DeskPad](https://github.com/tohyas/DeskPad) 并完成其发行改进。DeX Touch Pro 的直接上游是 DeskPad 提交 [`d7efab1`](https://github.com/tohyas/DeskPad/commit/d7efab18404428f21f08f224ff054931ca345017)。
- [Syracuse77](https://github.com/Syracuse77) 制作并优化了 DeX Touch Pro。主要改进包括外接触摸屏手势、双模式切换、外屏右键和窗口拖动、鼠标移动批处理，以及 0.4.1 的原生菜单修正。版本记录见 [CHANGELOG](CHANGELOG.md)。
