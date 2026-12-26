<p align="center"><img src="app/src/main/res/drawable-nodpi/verse_calligraphy.png" width="104" alt="诗笺的书法诗字图标"></p>
<h1 align="center">诗笺 · Verse</h1>
<p align="center">一款本地优先的 Android 诗歌阅读器，为手机与墨水屏阅读器设计。</p>
<p align="center">
  <a href="https://github.com/GuZhengSVT/Verse/releases/tag/v0.2.0">0.2.0 正式版</a> ·
  <a href="packs/public/">诗包目录</a> ·
  <a href="fonts/licenses/README.md">字体目录</a> ·
  <a href="docs/POEPACK.md">制作诗包</a>
</p>

每天从诗库读一首，或按一句记得的诗文找到全篇。可以逐行对照原文与译文，把喜欢的诗句收进诗单，再排成一张竖版诗笺。中文、英文界面均可离线阅读，无需账号。

**English** · Verse is an offline poetry reader for Android 8.0 and later. Install the APK, extract the poetry archive, then open **Profile → Poem Packs → Import Poem Pack** and select one or more `.poepack` files. Optional fonts are imported separately in Font Workshop.

## 下载与初次使用

| 文件 | 用途 |
| --- | --- |
| [Verse-0.2.0.apk](https://github.com/GuZhengSVT/Verse/releases/download/v0.2.0/Verse-0.2.0.apk) | Android 8.0 及以上，支持 arm64-v8a、armeabi-v7a、x86_64 和 x86 |
| [诗包合集](https://github.com/GuZhengSVT/Verse/releases/download/v0.2.0/Verse-0.2.0-packs.zip) | 38 个独立诗包，10 种原文语言，21,443 篇原诗和 338 篇中文 AI 试译 |
| [字体合集](https://github.com/GuZhengSVT/Verse/releases/download/v0.2.0/Verse-0.2.0-fonts.zip) | 7 款中文字体、9 款西文字体，附原始许可与校验清单 |
| [SHA256SUMS](https://github.com/GuZhengSVT/Verse/releases/download/v0.2.0/SHA256SUMS) | APK 和两个压缩包的 SHA-256 校验值 |

1. **安装应用**。APK 不内置诗库和字体。若已安装调试签名的开发版，请先阅读下方的签名说明。
2. **选诗包**。解压诗包合集，在「我的 → 诗包管理 → 导入诗包」长按多选文件。也可以只下载[中国古典诗词选](packs/public/zh-core-classics.poepack)和[英美经典诗选](packs/public/en-core-classics.poepack)。想体验对照阅读，可以先试[小仓百人一首](packs/public/ja-waka.poepack)。
3. **选字体**。默认使用系统字体。解压字体合集，在「我的 → 外观与排版 → 字体工坊」点右上角加号，多选 TTF 或 OTF 文件，再分别选择中文和西文字体。

> **从开发版切换**　正式版包名为 `org.verse.app`，签名与调试版不同，不能直接覆盖。卸载会清除本机数据。如需迁移，可先在「我的 → 同步与备份」导出个人快照并确认文件可读。快照只包含收藏、摘录和诗单，不含诗包、字体、凭证或完整应用设置。请保留需要重新导入的原文件。

## 手机上读诗

<p align="center">
  <img src="docs/screenshots/redmi-today.png" width="31%" alt="今日页，陆游《秋思三首·其三》">
  <img src="docs/screenshots/redmi-library.png" width="31%" alt="选择英文原作，浏览莎士比亚十四行诗">
  <img src="docs/screenshots/redmi-card.png" width="31%" alt="诗卡工坊，古籍竖排与朱印">
</p>

**今日、诗库、诗卡工坊**　REDMI K80 Ultra 深色模式。按作者、时代、体裁或选集筛选，支持中英文全文检索和随机抽卡。整首诗或摘录都可排成诗卡，保存无损 PNG 或通过系统分享。

## 在墨水屏上精读

<p align="center">
  <img src="docs/screenshots/hanvon-reader.png" width="46%" alt="汉王精读，戎昱《苦哉行五首·三》">
  <img src="docs/screenshots/hanvon-type.png" width="46%" alt="汉王排版面板，24 sp 中西文试排">
</p>

**精读与排版**　汉王 Clear 6 Pro（PA6）。在「我的 → 外观与排版」打开墨水屏模式，界面改用黑白高对比度，减少动画和透明效果。点左右两侧翻页，点中间显隐工具栏。可调节 12–44 sp 字号、字重、行距、字距、对齐方式和页边距。

以上 5 张为 0.1.9-dev 实机截图。截图中的 30,061 首是设备已导入的个人诗库数量，公开内容以[诗包目录](packs/public/)为准。

## 阅读与数据

- **字体与配色**　诗题、署名、诗句和译文按对应语种使用自定字体，界面控件保留系统字体。提供六套应用配色、浅深模式和独立阅读主题。[桌面小组件示意](docs/widget-samples.png)展示 2×2 每日金句与 4×2 每日短诗。
- **诗库与摘录**　支持启停和替换单个诗包。移除诗包会保留收藏和摘录，重新导入相同作品键后可重新关联。摘录与随感可导出为 Markdown。
- **联网选项**　导入、搜索、阅读和制卡均可离线完成。在线翻译、AI 释义和 WebDAV 同步由用户自行配置。使用在线服务时，请注意所选服务会接收请求中的文本。
- **个人数据**　凭证通过 Android Keystore 加密保存在本机。手动导出的快照和 WebDAV 远端快照为可读 JSON。同步不上传诗包、字体或密钥。

## 构建与校验

使用 JDK 21、Android SDK 37、Build Tools 37.0.0、NDK 28.2.13676358、CMake 3.22.1 和 Python 3.10+。设置 `JAVA_HOME` 和 `ANDROID_HOME`，首次构建需要下载 Gradle 和 Maven 依赖。

```sh
./scripts/check.sh
./gradlew :library:importPublicPacks
python3 -B scripts/package_data.py 0.2.0
(cd packs/public && shasum -a 256 -c SHA256SUMS)
(cd fonts && shasum -a 256 -c licenses/SHA256SUMS)
```

检查脚本会生成演示诗包，运行 Python、JVM、Android 单元测试和 Lint，构建并检查 APK 对齐。依赖已缓存时可加 `--offline`。公开诗包导入验证使用 `build/public-check/verse.db`，不访问设备。

- `./gradlew :app:assembleDebug` 生成可本地安装的调试包。
- `./gradlew :app:assembleRelease` 生成 `app/build/outputs/apk/release/app-release-unsigned.apk`。自行分发需使用自己的签名密钥。官方发布证书的 SHA-256 为 `19277c1a970c3ef961fa1eb2bbf8e9c895126dfcb9b4cd15e990d87358b8cb2f`。
- [Android 应用](app/src/main/) · [Room 与 FTS5 诗库](library/src/commonMain/kotlin/org/verse/library/) · [诗包规范](docs/POEPACK.md) · [SQLite 诗包](docs/SQLITE_SANDBOX.md) · [示例输入](examples/demo/)

## 来源与许可

[各诗包](packs/public/)分别记录底本、署名、适用范围和译文来源。AI 试译仅供参考。字体原件与 [OFL 许可](fonts/licenses/README.md)一起提供。汉字检索表附 [Unicode 许可](app/src/main/assets/licenses/Unicode.txt)。图标是生成的毛体风格「诗」字，未采用手迹原件。第三方许可适用范围以各自文件为准。
