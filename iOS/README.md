# 图记单词 · iPhone 1.3.0

适用于 iOS 17 及以上版本。已通过 Xcode 27.3 的 iPhone arm64 构建检查。工程包包含源码和内置学习资料，实际安装需在 Mac 上使用自己的 Apple 账户签名。

## 第一次安装

1. 如果使用压缩包，请完整解压。保留 iOS 与 macOS 两个同级目录，iPhone 与 Mac 共用部分 Swift 代码。
2. 在 Mac 上双击 iOS/PicWords.xcodeproj。将 iPhone 接入 Mac，解锁手机并按提示确认信任。
3. 在 Xcode 点击左侧 PicWords 项目，选择 PicWords 应用目标，在 Signing & Capabilities 勾选 Automatically manage signing，Team 选择自己的 Personal Team。如果列表为空，在 Xcode 设置的 Apple Accounts 登录。打包的源码未附带开发者账号和证书。
4. 将顶部运行目标从 Any iOS Device 改成你的 iPhone，按 ⌘R。若有开发者模式提示，请在手机「设置 → 隐私与安全性 → 开发者模式」按系统引导完成操作，再按 ⌘R。
5. 打开手机上的「图记单词」。以后重新签名请保留原团队和应用标识，避免卸载丢失数据。

Apple 操作说明：[运行到设备](https://developer.apple.com/documentation/xcode/running-your-app-on-simulated-or-physical-devices) · [开发者模式](https://developer.apple.com/documentation/xcode/enabling-developer-mode-on-a-device)

## 日常使用

- **牌组**　选一个牌组，先回忆词义，再显示答案。按重来、困难、良好或简单评分，可撤销上一次评分。
- **听力**　选节目后可做听前与听后练习。点左侧时间回听，点英文查卡片，长按或左滑节目可删除。右下角加号可导入自己的音频和字幕。
- **浏览器**　按词条、释义、牌组或学习状态筛选，可收藏、编辑、添加图片。
- **统计**　查看今天的学习用时、近 14 天复习次数和各牌组进度。
- **设置**　调整每日学习量、朗读、插图和语言。播放时可开启锁屏当前句。iOS 版使用锁屏播放信息显示字幕，没有安卓跨应用悬浮窗。

## 无线同步

Mac 打开 Vocabulary 1.3.0 或以上版本，点击「同步到手机」，勾选节目和词书后生成二维码。iPhone 与 Mac 接入同一局域网，用相机扫码打开「图记单词」，点击「确认接收」，按提示允许访问本地网络。请在五分钟内使用，每个二维码仅限一次。传输完成前保持 Mac 同步窗口和手机应用开启。

相机无法识别时，可在「听力 → 同步」粘贴链接，或导入 Mac 导出的 ZIP。同步按需单向进行，手机保留自己的学习记录和收藏。程序不传输 API 密钥。同步和学习无需密钥。AI 功能使用智谱标准 API，主动生成卡片、插图或翻译会发送相关文字并可能收费。

## 工程验证

从解压后的根目录运行 bash iOS/Tests/run.sh，可验证初始内容、字幕、同步链接、评分和持久化。如需检验 Mac 导出的真实资料包，在命令末尾加本机 ZIP 路径。
