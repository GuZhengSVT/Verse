# 诗笺 SQLite 诗包

从 0.1.2-dev 起，日常版和 SQLite Lab 共用[隔离服务](../app/src/main/kotlin/org/verse/app/SqlitePackService.kt)、[原生读取器](../app/src/main/cpp/extract.c)和 [schema 1 数据契约](POEPACK.md)。Lab 通过单独包名 `org.verse.app.sandbox` 隔离测试数据。日常版不含实机测试入口。

## 构建与数据

使用 JDK 21、Android SDK 37、NDK 28.2.13676358 和 CMake 3.22.1。[CMake](../app/src/main/cpp/CMakeLists.txt)在解压前校验随项目保存的 [SQLite 3.55.0 源档](../third_party/sqlite/sqlite-amalgamation-3550000.zip) SHA-256。升级时同时更新源档、目录名与固定摘要，重新验证隔离行为。

```sh
./gradlew --offline --console=plain :app:assembleRelease
./gradlew --offline --console=plain --project-cache-dir .gradle/sqliteSandbox -PverseSqliteSandbox=true :app:assembleDebug
python3 -B tools/build_sqlite_packs.py
```

- 开发包位于 `app/build/sqliteSandbox/outputs/apk/debug/app-debug.apk`。不加属性的普通构建仍写入 `app/build/outputs/`。
- [转换工具](../tools/build_sqlite_packs.py)只读取本项目 packs/public 中的两个核心包，先核对 SHA256SUMS，再把原始字节写入 build/sqlite-packs。转换不改变分发权限，也不读取用户主库。
- 两版共用「导入诗包」入口。文件头决定是否走 SQLite 路径。普通 ZIP 仍直接进入 PackReader。

## 允许的容器

单文件 SQLite 3，最多 64 MiB，使用回滚日志格式，数据已提交且无需外部日志。表名和建表语句严格匹配以下定义，包含列顺序和空格。无其他表、索引、触发器、视图或虚拟表。不支持第三方任意结构数据库，也不支持把数据库放进 ZIP。

```sql
CREATE TABLE manifest(seq INTEGER PRIMARY KEY, data BLOB NOT NULL);
CREATE TABLE poems(seq INTEGER PRIMARY KEY, data BLOB NOT NULL);
CREATE TABLE translations(seq INTEGER PRIMARY KEY, data BLOB NOT NULL);
```

三张表依次保存 manifest.json、poems.jsonl 和 translations.jsonl 的原始字节。每张表从 1 开始连续编号，每块 65,536 字节，末块可更短。清单仅一块，原作至少一块，无译文时保留空译文表。分块可以跨越 UTF-8 字符或 JSONL 换行。重组完成后按原清单核对摘要。

## 进程边界与失败处理

1. [主进程](../app/src/main/kotlin/org/verse/app/ExternalPack.kt)流式暂存，打开只读文件描述符后解除文件名关联。通过单向 Binder 只传入该描述符和管道写端。
2. 未导出的 isolatedProcess 服务将字节读入私有内存，用 SQLITE_DESERIALIZE_READONLY 打开。专用 SQLite 编译时禁用加载扩展和 mmap，临时表只用内存。启用防御模式和单元格检查，关闭可信 schema、视图和触发器。完整性检查须只返回一行 ok，随后检查表结构，只授权三个固定查询所需的列。
3. SQLite 堆上限为 96 MiB，另设指令预算和 30 秒进程看门狗。主进程转换等待上限为 35 秒。管道帧由一个网络字节序的 32 位头和数据组成，高 8 位为表编号，低 24 位为长度。主进程重新限制顺序、块长与累计字节，要求零结束帧和 EOF。子进程不能指定输出路径。
4. 主进程自行生成固定条目的 ZIP，再经 PackReader 做摘要、类型、字段和行数校验。沿用原子替换、二次确认和事务回滚。转换临时文件在正常返回、异常与取消时清理；若进程被强制终止，主进程下次启动时由 `VerseApplication.onCreate()` 清理 `cacheDir/import_sandbox` 中遗留的 `converted-*`、`external-*` 与 `verse-*` 临时文件。

SQLite 堆预算不等于整个进程的内存上限。包内摘要不能证明来源可信。

## 在专用测试库复验

设备解锁并连接 ADB 后，执行 `./scripts/sqlite-device.sh 设备序列号`。脚本会安装 Lab 和独立测试 APK，在 Lab 内创建真实诗包、收藏与异常输入，保留结果以便检查。使用仅含这两个核心包或空白的 Lab 库。运行时保持 Lab 在前台，避免系统冻结进程。脚本只对开发版运行，不操作日常主库。

[实机用例](../app/src/sqliteDeviceTest/kotlin/org/verse/app/SqliteDeviceRun.kt)经同一输入流接口导入，校验异常前后的清单、作品、收藏、两组 FTS 结果和临时目录。末尾故意不消费管道，约 30 秒后子进程应被看门狗结束。随后重新读取英文包，须能进入替换确认。结果见 build/sqlite-device-cases/result.txt。另用 `adb shell ps -AZ` 核对不同 UID 和 isolated_app 域。
