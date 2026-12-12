# Changelog

## DeX Touch Pro 0.4.4（0.4.4-probe） · 2026-12-12

- 原生直触双指左滑最小化、右滑关闭当前窗口。三指左滑关闭外屏普通应用任务、右滑请求系统息屏。同步了首页速览、完整说明和启动提示。
- 从 0.4.1 升级后，双指轻点返回，静止按住 0.5 秒松开触发右键。三指轻点显示应用列表。外屏触控板保持原有映射。
- 整合 Gemini 界面设计与 Codex 输入后端，增加宽窄窗口布局、分模式手势说明和高级诊断。
- 本地 APK 构建、签名核对、手势分类、触摸帧和鼠标移动队列测试通过。

## DeX Touch Pro 0.4.1（0.4.1-probe） · 2026-12-12

- 原生直触增强把单指长按和拖动交给 DeX，松手时应用停止补发右键。
- 直触增强的附加右键改为双指静止按住约 0.8 秒，全部松开后在两指中点触发一次。外屏触控板继续使用双指轻点右键。
- 自 DeskPad 派生以来，加入 DeX 手机触控区、外屏触控板、原生直触增强、多指导航、拖动、鼠标移动批处理和 uinput / UHID 后端选择。
- 构建、APK 签名、触摸帧模拟和手势分类验证通过。0.4.1 的原生菜单实机复测待完成。

## DeskPad 上游

## 0.1.0-beta - 2026-05-12

- Rebranded the app from AR Touchpad to DeskPad.
- Updated package and application ID to `com.tohyas.deskpad`.
- Documented beta requirements, gestures, privacy posture, limitations, installation, and troubleshooting.
- Added GitHub Actions debug APK build artifact naming for beta distribution.
- Added DeskPad notice and attribution language.
- Verified launcher icon wiring for standard, round, adaptive, and monochrome icon resources.
