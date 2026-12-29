# 播客精听 · C1 / C2

本期可直接读 Hard-Fork-C1.md，或在 Safari 中打开 Hard-Fork-C1.html。先看章节，再选「表达」和「遮住释义」。听一遍例句，说出意思，然后用自己的场景再说一遍。朗读使用浏览器的英语语音。复习时可将本期 .apkg 导入 Anki。TSV 使用 Front、Back、MemoryTip、Example 四列，含表头和 HTML，导入时跳过表头。两种卡片格式任选一种。

## 下一期

在同一个对话里说「整理当前播客，按 C1+ 模板」，或附上逐字稿。也可以用下面的工具独立处理。工具支持英文 TXT、Markdown、SRT、VTT、PicWords 单集 JSON。它不监控播放器，不转写音频，不会自动读取 Apple Podcasts 私有数据。分析前请准备好逐字稿。

### 本地生成

需要 Python 3.9 或以上版本。进入解压后的 tools/podcast_notes 目录。以下命令用本期样例生成 .html、.md 和 .tsv，默认不访问网络。

```sh
python3 notes.py hard-fork.lesson -o output/sample
python3 test_notes.py
```

### 使用自己的模型

只在确认可以把整份逐字稿交给该模型时使用。先在终端环境里设置 NOTES_ENDPOINT 为兼容 Chat Completions 的完整接口地址，NOTES_MODEL 为模型名，按需设置 NOTES_API_KEY。仅允许 HTTPS 或本机 HTTP。选择上下文足以容纳整期及输出的模型。长节目可按章节分文件，给每份指定不同的输出名。

```sh
python3 notes.py episode.srt --analyze -o output/episode-01
```

该命令将全文一次性发送给所配置的模型，可能产生费用。输出包括可编辑的 .lesson、网页、纯文字笔记及复习卡 TSV。生成新一期的 Anki 卡片时导入 TSV，本期附带的 .apkg 是单独制作的。程序过滤非 C1/C2 标签、重复词条和不匹配的原词形。原词形匹配忽略大小写及部分标点，不验证词义、等级和摘要的准确性。模型可能漏词。修改后可重新生成。

```sh
python3 notes.py output/episode-01.lesson --source episode.srt -o output/revised
```

没有配置模型时可用下方命令在本地准备提示和正文，交给你选择的助手，保存返回的纯文本为 next.lesson，再运行第二行。

```sh
python3 notes.py episode.srt --prompt > request.txt
python3 notes.py next.lesson --source episode.srt -o output/next
```

输出前缀不加扩展名。同名文件默认不覆盖。只有确定要替换旧输出时才加 --force。不要将密钥写进笔记或分享给他人。

## 本期来源

Apple Podcasts 播放页的 Hard Fork《The Chips at the Center of Everything》，2026 年 12 月 11 日。英文词形来自自动逐字稿，例句和中英复述为教学改写。等级按本次用法估计，部分义项可对照 Cambridge Dictionary 的 [ample](https://dictionary.cambridge.org/dictionary/english/ample)、[in light of](https://dictionary.cambridge.org/dictionary/english/in-light-of) 和 [by virtue of](https://dictionary.cambridge.org/dictionary/english/by-virtue-of)。不将专业性本身等同于 C2。
