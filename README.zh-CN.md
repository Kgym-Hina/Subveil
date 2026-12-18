<p align="center"><img src="docs/icon.png" width="128" alt="Subveil 图标"></p>

<h1 align="center">Subveil</h1>

<p align="center">
在任意 HDMI 输入上叠加外挂字幕——独立运行，也可选配 Home Assistant 同步播放进度。<br>
<a href="README.md">English</a>
</p>

Subveil 可以在 Android TV 显示的任意画面上叠加同步字幕，包括 Apple TV、游戏机、机顶盒等 HDMI 输入。现在已合并为**单一独立版本**（`io.github.kgymhina.subveil`）：电视上的 App 自带悬浮窗和手机端网页控制面板（`http://<电视IP>:8765`），既可以直接配对 Apple TV 或通过手机麦克风实时同步字幕，也依然兼容已有的 Home Assistant 集成（可选）来同步播放进度。

```
Apple TV 局域网直连（可选）      ──┐
iPhone 麦克风实时收音同步（网页） ──┼──> Subveil 电视 App（HTTP :8765 / HTTPS :8766）──> 电视悬浮窗
Home Assistant 集成（可选）      ──┘          │
                                              └──> OpenSubtitles.com
```

## 功能特性

- **统一独立版本**：只需安装一个 APK（`subveil-x.y.z.apk`，包名 `io.github.kgymhina.subveil`），开箱即用，同时完整保留对 Home Assistant 集成的兼容。
- **任意 HDMI 输入叠加字幕**：支持 Android TV / Google TV 上的 HDMI 画面和任意应用。
- **字幕位置自由调节**：支持垂直位置（距底部 `0%–90%`，自动限制在电视可视画面范围内）、水平偏移与最大宽度调节，并带 16:9 实时预览。
- **外观高度自定义**：支持切换字体（含上传自定义 `.ttf` / `.otf` 字体）、加粗、文字阴影、字号、文字颜色与不透明度、背景颜色与不透明度（支持全透明无底色）。
- **iPhone 麦克风实时自动同步字幕**：在网页面板中开启麦克风收音，实时分析每段对话长度和停顿空隙，自动校准偏移（`±60秒` / `±5分钟`）或全片扫描定位当前进度。
- **多种播放同步方式**：支持局域网直接配对 Apple TV 自动跟播、手动计时，或选配 Home Assistant 集成跟随任意媒体播放器并使用 Assist 语音控制。
- **OpenSubtitles 搜索与本地上传**：支持自动/手动搜索电影剧集，以及上传 SRT、WebVTT、ASS/SSA 字幕（支持 UTF-8、UTF-16、GBK）。

## 快速上手

### 1. 安装电视 App 并授予悬浮窗权限（每台电视只需一次）

Android TV 没有「显示在其他应用上层」的设置界面，安装后需通过 ADB 授权一次：

1. 在电视上开启 **开发者选项**（设置 → 设备偏好设置 → 关于 → 连按 **版本号** 7 次），打开 **USB 调试** / **网络调试**。
2. 在电脑上连接电视、安装 `subveil-0.6.0.apk`、授予悬浮窗权限并启动服务：

   ```sh
   adb connect <电视IP>:5555        # 首次连接需在电视上确认
   adb install -r subveil-0.6.0.apk
   adb shell appops set io.github.kgymhina.subveil SYSTEM_ALERT_WINDOW allow
   adb shell am start-foreground-service -n io.github.kgymhina.subveil/.OverlayService
   ```

3. 确认权限生效（输出包含 `allow`）：

   ```sh
   adb shell appops get io.github.kgymhina.subveil SYSTEM_ALERT_WINDOW
   ```

4. 在手机或电脑上打开 `http://<电视IP>:8765`（或在电视上打开一次 Subveil 扫描二维码），点击 **测试悬浮窗**，电视上会显示 5 秒测试文字。

权限在更新 App 和重启电视后依然有效。已在小米电视（HyperOS，Android 14）和索尼 BRAVIA（Android 9）测试通过。

> **小米电视提示：** 系统会在离开界面时结束带悬浮窗的 App。Subveil 会在自身界面打开时暂时隐藏悬浮窗，离开 3 秒后自动恢复；通过上面的 `adb` 命令直接启动服务可完全避免该问题。

### 2. 配置与使用

1. 在 **设置** 中填入免费的 [OpenSubtitles.com API Key](https://www.opensubtitles.com/en/consumers) 和语言顺序（例如 `zh-cn,en`；中文代码：`zh-cn` 简体、`zh-tw` 繁体、`ze` 中英双语、`zh-ca` 粤语）。
2. **Apple TV 用户**：在 **Apple TV 与 Home Assistant 同步** 区域点击 **查找 Apple TV** → **配对** → 输入 Apple TV 屏幕上的 PIN，之后会自动搜索字幕并跟随播放进度。
3. **其它 HDMI 信号源**：在网页中搜索片名或上传本地字幕，然后可使用 **麦克风自动同步字幕**，或手动点击 **开始** 计时。
4. **调整位置和外观**：在 **字幕位置与外观** 中拖动滑块即可在手机 16:9 预览框和电视上同步看到效果。

### 3. 使用 iPhone 麦克风自动同步字幕

1. 先在电视上加载好对应影片的字幕。
2. 在网页面板找到 **麦克风自动同步字幕** 卡片。
3. 由于 iOS Safari 要求在 HTTPS 页面下才能调用麦克风，首次在 HTTP 页面打开时请点击 **切换到 HTTPS 以使用麦克风**（跳转至 `https://<电视IP>:8766`，并在 Safari 提示自签名证书时点一次「显示详细信息 → 访问此网站」）。
4. 选择模式：
   - **校准偏移（±60 秒 / ±5 分钟）**：适合已连接 Apple TV / Home Assistant 或已开始计时、但字幕提前/延后的情况。
   - **定位进度（扫描整部影片）**：适合未同步播放进度的任意信号源，直接找出当前播放到电影的第几分第几秒。
5. 在有对白的片段将 iPhone 面向电视点击 **开始收音匹配**，等待 10～25 秒即可在双轨节奏图上看到收音对话与字幕空隙对齐；置信度达标时会自动应用（也可随时点击候选结果的 **应用** 按钮）。

## 可选：接入 Home Assistant 集成

如果你希望通过 Home Assistant（2026.3+）跟随播放器进度或使用 Assist 语音控制，可以直接将现有的 Home Assistant 集成连接到这台电视的 HTTP `8765` 端口（无需更换其它 APK）。使用 Home Assistant 同步时，建议在电视网页中保持 Apple TV 未配对或取消勾选 Apple TV 自动跟随，避免两边同时写入进度。

### 安装集成

- **HACS**：[![在 HACS 中打开此仓库](https://my.home-assistant.io/badges/hacs_repository.svg)](https://my.home-assistant.io/redirect/hacs_repository/?owner=Kgym-Hina&repository=Subveil&category=integration)，或在 HACS 添加自定义仓库 `https://github.com/Kgym-Hina/Subveil`（类型选 **Integration**），下载后重启 Home Assistant。
- **手动安装**：将 `custom_components/subveil` 复制到 `config/custom_components/` 并重启。

### 配置与动作

在 **设置 → 设备与服务 → 添加集成 → Subveil** 中填入电视 IP 和端口 `8765` 即可。

支持动作：
- `subveil.upload_subtitle`：通过 `path` 或 `content` 上传字幕。
- `subveil.search`：搜索 OpenSubtitles。
- `subveil.set_text_size`：设置字号。
- `subveil.set_style`：设置字幕位置、字体、字号、文字/背景颜色与不透明度。

同时支持 Home Assistant Assist 中英文语音指令及 Android TV 广播命令（包名统一为 `io.github.kgymhina.subveil`）。

## 从源码构建

```sh
# 需要 JDK 17、Android SDK 以及 Python 3.11
cd android
./build.sh              # 生成 build/subveil-0.6.0.apk
./install.sh            # 安装到 adb 连接的电视
```

设置 `SUBVEIL_KEYSTORE`、`SUBVEIL_KEYSTORE_PASS`、`SUBVEIL_KEY_ALIAS` 可使用自己的签名密钥。

运行 Home Assistant 集成测试：

```sh
pip install -r requirements_test.txt
pytest
```

## 许可证

[MIT](LICENSE)。字幕由 [OpenSubtitles.com](https://www.opensubtitles.com) 提供；Subveil 与 OpenSubtitles 无关联。
