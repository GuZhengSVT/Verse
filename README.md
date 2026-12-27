<p align="center"><img src="app/src/main/res/drawable-nodpi/verse_calligraphy.png" width="104" alt="诗笺的书法诗字图标"></p>
<h1 align="center">诗笺 · Verse</h1>
<p align="center">一款本地优先的 Android 诗歌阅读器，为手机与墨水屏阅读器设计。</p>
<p align="center">
  <a href="https://github.com/GuZhengSVT/Verse/releases/tag/v0.2.1">0.2.1 正式版</a> ·
  <a href="packs/public/">诗包目录</a> ·
  <a href="fonts/licenses/README.md">字体目录</a> ·
  <a href="docs/POEPACK.md">制作诗包</a>
</p>

每日一诗 · 随机抽卡 · 全文检索 · 双语对照 · 收藏摘录 · 竖排诗卡 · 桌面小组件

## 下载

| 文件 | 用途 |
| --- | --- |
| [Verse-0.2.1.apk](https://github.com/GuZhengSVT/Verse/releases/download/v0.2.1/Verse-0.2.1.apk) | Android 8.0 及以上，通用安装包 |
| [诗包合集](https://github.com/GuZhengSVT/Verse/releases/download/v0.2.1/Verse-0.2.1-packs.zip) | 38 个独立诗包，10 种原文语言，21,443 篇原诗和 338 篇中文 AI 试译 |
| [字体合集](https://github.com/GuZhengSVT/Verse/releases/download/v0.2.1/Verse-0.2.1-fonts.zip) | 7 款中文字体、9 款西文字体 |
| [SHA256SUMS](https://github.com/GuZhengSVT/Verse/releases/download/v0.2.1/SHA256SUMS) | APK 和两个压缩包的 SHA-256 校验值 |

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

## 许可

诗笺的原创源码（包括 Android 应用、诗库引擎、测试、构建脚本和诗包工具）采用 [CC BY-NC-SA 4.0](LICENSE)（[署名—非商业性使用—相同方式共享 4.0 国际版](https://creativecommons.org/licenses/by-nc-sa/4.0/deed.zh-hans)）。

仅限非商业性使用。分享时请注明作者 GuZhengSVT 和项目出处，附上许可文本或链接，并标明所做的修改。分享修改版时，须按协议的「相同方式共享」条款授权。鼓励同时公开对应版本的完整源码。

源码许可不涵盖诗文、译文、字体、图标或截图。诗文和译文的来源、许可及核对范围见[公开诗包目录](packs/public/README.md)和各包的 `manifest.json`。[示例诗包](examples/demo/manifest.json)仅供本地测试。[字体](fonts/licenses/README.md)按各自的许可使用。

繁简映射表 `HanTable.kt` 采用 [Unicode-3.0](app/src/main/assets/licenses/Unicode.txt)。Gradle Wrapper、SQLite 等第三方组件沿用各自的许可或公有领域声明。

Copyright © 2026 GuZhengSVT
