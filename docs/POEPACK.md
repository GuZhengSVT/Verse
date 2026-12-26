# 诗笺 .poepack 格式 · schema 1

## 先造一个能导入的包

在工程根目录用 Python 3.10+ 标准库运行，无需联网。

```sh
python3 tools/build_pack.py examples/demo build/demo.poepack
python3 -B -m unittest discover -s tools -p 'test_*.py'
```

[示例输入](../examples/demo/)含两首为测试编写的短诗和一份英译。导入后可用「明月」找《夜渡》，用 `wandered` 找 *The Quiet Station*。两首均有空行和缩进。此包标为 `USER-PRIVATE`，仅供本地测试，未收录第三方语料。

## 容器与校验

使用无加密、单卷的普通 ZIP，支持 STORED 和 DEFLATE。条目顺序任意，只能在根目录放以下文件，各一份。不要添加目录、系统隐藏文件、SQLite、ZIP64 或其他资源。

| 文件 | 要求 |
| --- | --- |
| [manifest.json](../examples/demo/manifest.json) | 必须。一个 JSON 对象，最多 64 KiB。示例为建包输入，成品会多出 `sha256`。 |
| [poems.jsonl](../examples/demo/poems.jsonl) | 必须。每行一首原作。 |
| [translations.jsonl](../examples/demo/translations.jsonl) | 可选。每行一个预置译本，没有译本就省略此文件。 |

- 整包最多 128 MiB，所有文件解压后合计最多 512 MiB。每个文件解压后字节数不得超过压缩后字节数的 200 倍。
- 全部使用严格 UTF-8，无 BOM。每个 JSONL 文件包含 1 至 500,000 条记录，每条最多 1 MiB，不计 LF 或 CRLF。末条可无换行。记录之间不得有空白行。
- 对象字段不得重复，不接受未知字段。下表字符串上限按 Unicode 码点计，禁止 NUL 和孤立代理码点。除特别说明外，字符串须包含非空白字符。可选字符串允许省略或为 `null`。
- 成品清单的 `sha256` 是文件名到 64 位小写十六进制摘要的映射。键须精确覆盖包中所有 JSONL 文件。每个值取对应文件**解压后的原始字节**计算 SHA-256，包括换行符，不能先重新序列化。清单自身不参与计算。校验可发现内容与清单不一致，无法验证发布者身份或授权。

## 数据字段

字段定义对应 [PackModels.kt](../library/src/commonMain/kotlin/org/verse/library/pack/PackModels.kt)。从 Android 0.1.3-dev 起，原诗与预置译文语种独立于界面语言。使用 BCP 47 的常用子集，依次为两到三位小写字母语言码、可选的首字母大写四位文字码、可选的两位大写字母或三位数字地区码，以连字符连接。例 `zh-Hans`、`zh-Hant`、`en`、`es`、`fr`、`ja`、`pt-BR`、`es-419`。仅校验格式，不查询注册表。旧版仅接受 `zh-Hans`、`zh-Hant` 和 `en`。

### manifest.json

| 字段 | 类型与要求 |
| --- | --- |
| `pack_id` | 字符串，最多 255。反向域名，至少两段，每段匹配 `[a-z0-9](?:[a-z0-9-]*[a-z0-9])?`，以点分隔。更新同一诗包时保持不变。 |
| `schema_version` | 整数 1。 |
| `content_version` | 字符串，最多 64。内容版本由制作者维护。 |
| `name`、`license` | 字符串，各最多 256。 |
| `jurisdiction_tier` | 字符串，最多 64。标明适用范围。 |
| `attribution` | 字符串，最多 16,384。保留来源、署名及必要的许可说明。 |
| `languages` | 非空、不重复的语种字符串数组，覆盖包内原作使用的语言。 |
| `sha256` | 成品必填的摘要映射。用本工具建包时，输入清单须省略该字段。 |
| `source_url` | 可选字符串，最多 2,048。 |

### poems.jsonl

| 字段 | 类型与要求 |
| --- | --- |
| `canonical_key` | 字符串，最多 256，禁止空白和控制字符。包内唯一。同一作品更新、跨包引用时沿用同一键。 |
| `lang` | 字符串，须出现在清单 `languages` 中。 |
| `title`、`author` | 字符串，标题最多 1,024，作者最多 256。 |
| `lines` | 1 至 8,192 个字符串，各最多 8,192。每项代表一行，不能嵌入 CR 或 LF。用空串分节，保留缩进，至少有一行包含非空白字符。 |
| `subtitle` | 可选字符串，最多 1,024。 |
| `author_en`、`era`、`form` | 可选字符串，各最多 256。 |
| `themes`、`anthologies` | 可选字符串数组，默认空。各最多 128 项，数组内不重复，每项最多 256。 |
| `notes` | 可选字符串数组，默认空。最多 4,096 项，每项最多 8,192，可为空字符串。 |
| `quality_score` | 可选有限数值，0 至 100，默认 50。 |
| `source_url` | 可选字符串，最多 2,048。 |

### translations.jsonl

| 字段 | 类型与要求 |
| --- | --- |
| `canonical_key` | 引用本包内已有原作。 |
| `target_lang` | 支持的语种之一，可以不在原作语种列表里。 |
| `provider` | 字符串，最多 256，以 `preset:` 开头且后缀非空，禁止空白和控制字符。与上述两字段组成包内唯一键。 |
| `translator_credit` | 字符串，最多 1,024，写明译者及出处。 |
| `translated_lines` | 字符串数组，约束同原作 `lines`。 |
| `translated_title`、`style`、`source_url` | 可选字符串，分别最多 1,024、256、2,048。 |

## 建包工具与分发审核

[build_pack.py](../tools/build_pack.py) 只处理已经整理成上述格式的输入。工具逐条读取，检查重复作品、重复译本和失效引用，按对象键排序，输出紧凑 UTF-8 和 LF，保持记录顺序及诗行内容。ZIP 时间和权限固定，相同输入在相同 Python 和 zlib 环境下可生成逐字节相同的文件。仅在全部检查通过后替换目标文件。

工具对建包者另有以下检查。第三方包的读取端不会据此推断分发许可。

- 本地稿使用 `USER-PRIVATE` 搭配 `Private`，无需审核文件。该标记不加密文件，也不阻止复制。
- 分发候选稿中，每条原作和译本都要有独立的 `source_url` 字段，使用无账号密码的 HTTPS 地址。当前工具接受 `PD-GLOBAL` 或 `PD-CN-US-ONLY` 搭配 `Public Domain`，以及 `LICENSED` 搭配 `CC0-1.0`、`CC BY 4.0`、`CC BY-SA 4.0` 或 `MIT`。其余组合拒绝建包。适用范围不同的材料应分包审核。
- 分发候选稿还需在输入目录提供 `review.json`，最多 64 KiB，**不会打进诗包**。由审核人核对原作、译本、转录与注释的出处、分发范围、许可及署名要求后填写。字段如下。

| review.json 字段 | 要求 |
| --- | --- |
| `reviewed_by` | 审核人或审核记录标识，非空字符串，最多 256。 |
| `basis` | 说明逐项核对依据或指向审核记录，非空字符串，最多 16,384。 |
| `redistribution_approved` | 必须为布尔值 `true`，表示已明确批准在所列范围分发。 |
| `inputs_sha256` | 文件名到 SHA-256 小写十六进制摘要的映射。必须覆盖**输入** `manifest.json`、`poems.jsonl` 和实际存在的 `translations.jsonl`。按未经工具整理的原始字节计算，包含输入清单，排除审核记录。 |

可在输入目录运行 `shasum -a 256 manifest.json *.jsonl` 核对审核记录。任何输入改动，包括署名、换行或增删译本，均需重新核对。工具只验证声明、格式和审核记录与输入是否匹配，无法替代人工授权判断或核实来源内容。

## 独立 SQLite 诗包

Android 0.1.2-dev 起可通过同一导入入口读取[诗笺 SQLite 容器](SQLITE_SANDBOX.md)。其清单和 JSONL 字节仍遵循以上契约。ZIP 内仍禁止放置数据库。
