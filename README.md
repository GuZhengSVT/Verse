<p align="center"><img src="app/src/main/res/drawable-nodpi/verse_calligraphy.png" width="104" alt="诗笺的书法诗字图标"></p>
<h1 align="center">诗笺 · Verse</h1>
<p align="center">一款本地优先的 Android 诗歌阅读器，为手机与墨水屏阅读器设计。</p>
<p align="center">
  <a href="https://github.com/GuZhengSVT/Verse/releases/tag/v0.2.0">0.2.0 正式版</a> ·
  <a href="packs/public/">诗包目录</a> ·
  <a href="fonts/licenses/README.md">字体目录</a> ·
  <a href="docs/POEPACK.md">制作诗包</a>
</p>

每日一诗 · 随机抽卡 · 全文检索 · 双语对照 · 收藏摘录 · 竖排诗卡 · 桌面小组件

## 下载

| 文件 | 用途 |
| --- | --- |
| [Verse-0.2.0.apk](https://github.com/GuZhengSVT/Verse/releases/download/v0.2.0/Verse-0.2.0.apk) | Android 8.0 及以上，通用安装包 |
| [诗包合集](https://github.com/GuZhengSVT/Verse/releases/download/v0.2.0/Verse-0.2.0-packs.zip) | 38 个独立诗包，10 种原文语言，21,443 篇原诗和 338 篇中文 AI 试译 |
| [字体合集](https://github.com/GuZhengSVT/Verse/releases/download/v0.2.0/Verse-0.2.0-fonts.zip) | 7 款中文字体、9 款西文字体 |
| [SHA256SUMS](https://github.com/GuZhengSVT/Verse/releases/download/v0.2.0/SHA256SUMS) | APK 和两个压缩包的 SHA-256 校验值 |

安装后解压合集，按需导入。

- **诗包**　我的 → 诗包管理 → 导入诗包，支持多选 `.poepack`。
- **字体**　我的 → 外观与排版 → 字体工坊 → ＋，支持 TTF 和 OTF。

> 正式版无法覆盖调试签名的开发版。卸载会清除本机数据。

## 手机上读诗

<p align="center">
  <img src="docs/screenshots/redmi-today.png" width="31%" alt="今日页，陆游《秋思三首·其三》">
  <img src="docs/screenshots/redmi-library.png" width="31%" alt="选择英文原作，浏览莎士比亚十四行诗">
  <img src="docs/screenshots/redmi-card.png" width="31%" alt="诗卡工坊，古籍竖排与朱印">
</p>

REDMI K80 Ultra · 今日、英文诗库、古籍竖排诗卡

## 在墨水屏上精读

<p align="center">
  <img src="docs/screenshots/hanvon-reader.png" width="46%" alt="汉王精读，戎昱《苦哉行五首·三》">
  <img src="docs/screenshots/hanvon-type.png" width="46%" alt="汉王排版面板，24 sp 中西文试排">
</p>

汉王 Clear 6 Pro · 中文精读、字体与排版

<sub>实机截图来自 0.1.9-dev，诗库数量取决于已导入的诗包。</sub>

## 构建

JDK 21 · Android SDK 37 · Build Tools 37.0.0 · NDK 28.2.13676358 · CMake 3.22.1 · Python 3.10+

```sh
./gradlew :app:assembleRelease
./scripts/check.sh
```

[诗包格式](docs/POEPACK.md) · [SQLite 容器](docs/SQLITE_SANDBOX.md) · [示例](examples/demo/) · [字体来源](fonts/licenses/README.md)
