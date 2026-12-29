# Vocabulary for Mac

在 Apple 芯片、macOS 14 或更高版本上直接打开 build/Vocabulary.app。也可将应用拖入「应用程序」。这是本地临时签名版本，未做 Apple 公证。

## 学习

- 按空格显示释义、例句和记忆提示。按 1、2、3、4 分别选择重来、困难、良好和简单。按 ⌘Z 撤销最近一次评分。
- R 朗读，S 收藏，E 编辑。设置中可打开自动朗读并切换口音。
- 默认每天最多 20 个新词、200 张到期复习卡，各书共用额度。学习中和重新学习的卡片按分钟返回。按 Mac 本地时间凌晨 4 点换日。
- ⌘N 添加单词，⌘1 回到今日学习，⌘2 浏览词库，⌘3 打开播客。可在词库顶部输入中英文、例句或提示进行搜索。
- ⌘I 导入 UTF-8 TSV 词书。每行用制表符分隔单词、释义、记忆提示、例句，前两列必填。兼容 Front、Back、MemoryTip、Example 表头，英文例句和译文间用 `<br>`。词库右上角可导出当前筛选结果，不含学习进度。
- 词库右上角的图片按钮用 GLM 为当前列表中没有插图的单词各画一张与内置词卡同风格的插图，需要智谱密钥，详见 [播客与插图说明](PODCASTS.md)。
- 播客播放中切到学习、词库等其他页面不会停止，窗口底部会出现播放条：暂停或继续、拖动进度、停止（回到开头）、回到播客页。

## 本机数据

词库与学习记录保存在 `~/Library/Application Support/com.picwords.vocabulary.mac/collection.json`，与 Android 版分别保存。点击「同步到手机」可将选中的节目和词书单向同步到 Android，详见 [同步说明](PODCASTS.md)。退出应用后可备份整个数据目录。自带音频可直接播放，额外播客导入、转写依赖和可选收费功能见 PODCASTS.md。

## 构建

在原项目的 macOS 目录执行 `bash build.sh`，使用本机架构编译并运行调度、存储和资源检查。需要 Swift、macOS SDK、Python 3，以及上级目录中的 Android 资源、tools/build_vocab.py 和可选的 podcast_notes/Hard-Fork-C1.tsv。测试结果见 worklog。
