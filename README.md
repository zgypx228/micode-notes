# 小米便签（MiCode Notes）泛读、标注与维护实践

软件工程课程实践作业：以小米开源便签应用 **MiCode / Notes** 为对象，完成「泛读 → 标注 → 质量分析 → 维护 → 质量检查与单元测试」的完整闭环。

- 原始项目：MiCode（小米开源）Notes，Eclipse / ADT 时代的 Android 原生工程，零第三方依赖
- 本次实践：原始代码 **39 个类 / 10040 行**；维护后 **60 个类 / 13750 行**（有效代码 9291 行）
- 维护项：**5 项**（新增功能 3 + 改进功能 1 + 缺陷修复 1），作业要求 ≥ ⌈5/2⌉ = 3 项
- 单元测试：**8 个测试类、107 个用例，全部通过**（纯 JVM，约 0.2 s）
- 小组：**马轩（组长）、陈然、郭鹏、代嘉恒、刘洋**（5 人）

---

## 一、目录结构

```
.
├── src/net/micode/notes/            源代码（维护后版本）
│   ├── ui/                          UI 层：列表、编辑、闹钟提醒、选择态
│   ├── data/                        数据层：NotesProvider、NotesDatabaseHelper、Note
│   ├── model/                       模型层：WorkingNote、NoteItem 等
│   ├── gtask/                       同步子系统：remote(与 Google Tasks 通信) / data / exception
│   ├── tool/                        工具：DataUtils、BackupUtils、ResourceParser、SearchUtils
│   ├── widget/                      桌面小部件（2 种尺寸）
│   ├── ai/                          【新增】大模型摘要与标签（13 个类）
│   ├── markdown/                    【新增】Markdown 解析 / 渲染 / 预览（4 个类）
│   └── voice/                       【新增】语音转文字（2 个类）
├── test/net/micode/notes/           单元测试（8 个类，107 个用例）
├── lib/                             测试依赖：JUnit 4.13.2、Hamcrest 1.3、org.json
├── doc/                             四件成果文档 + UML 图源
├── run-tests.sh                     一键编译并运行全部单元测试
└── .gitignore
```

## 二、分支模型

| 分支 | 用途 |
|---|---|
| `master` | **原始代码基线**，`729c2cb` 为唯一提交，可随时对照维护前状态 |
| `develop` | 集成分支，所有维护项经 `--no-ff` 合并到此，也是仓库默认分支 |
| `feature/maxuan` | 马轩：代码标注（39 个类补 Javadoc） |
| `feature/chenran` | 陈然：M4 搜索高亮增强 + 正则元字符崩溃修复 |
| `feature/liuyang` | 刘洋：M5 批量多选误删缺陷修复 |
| `feature/guopeng` | 郭鹏：M1 基于大模型的智能摘要与标签 |
| `feature/daijiaheng` | 代嘉恒：M2 Markdown 预览与导出、M3 语音转文字笔记 |

合并历史（`git log --graph`）：

```
master 729c2cb  导入原始代码（维护前基线）
  └─ 3c1dc3c  merge: 代码标注             ← feature/maxuan（马轩）
      └─ e075fc7  merge: 搜索增强 M4       ← feature/chenran（陈然）
          └─ 1b72c97  merge: 多选缺陷修复 M5 ← feature/liuyang（刘洋）
              └─ 68bc0e3  merge: AI 摘要与标签 M1 ← feature/guopeng（郭鹏）
                  └─ 7734100  merge: Markdown M2   ← feature/daijiaheng（代嘉恒）
                      └─ 455c7fe  merge: 语音笔记 M3 ← feature/daijiaheng（代嘉恒）
```

共 6 个 merge 节点、8 次非合并提交；每个 feature 分支均以 `--no-ff` 合并，保留完整分支拓扑，便于逐项回溯与评阅。

## 三、5 项维护内容

| 编号 | 类别 | 名称 | 新增类 | 说明 |
|---|---|---|---|---|
| M1 | 新增功能 | AI 智能摘要与标签 | 13 | 调用 OpenAI 兼容接口，生成摘要 + 3 个标签；`LlmTransport` 接口隔离传输层，`AiCacheStore` 按内容哈希做 LRU 缓存，离线可用 |
| M2 | 新增功能 | Markdown 预览与导出 | 4 | 自研块级解析器（标题/列表/代码块/引用/表格），渲染为 `Spanned`；导出 `.md` 走 Storage Access Framework |
| M3 | 新增功能 | 语音转文字笔记 | 2 | 边说话边实时插入识别结果，`TranscriptMerger` 用最长后缀重叠算法消除重复片段 |
| M4 | 改进功能 | 搜索高亮增强 | 1 | 高亮全部命中的关键词，并用 `Pattern.quote` 修复「输入 `[` 即崩溃」的注入缺陷 |
| M5 | 修复缺陷 | 批量多选误删 | 1 | 原实现以 `position` 作为选中键，滚动或删除后位置漂移导致删错；改为以 `_id` 为键的 `SelectionState` |

代码量口径（逐类可复核的物理行数）：

- 21 个新增类合计 **2904 行**（ai 13 个 1341、markdown 4 个 759、voice 2 个 394、SearchUtils 233、SelectionState 177）
- 6 个既有类扩充 **+462 / −86**（NoteEditActivity +224、NotesListAdapter +94、NotesDatabaseHelper +53、NotesListActivity +49、NotesListItem +39、NotesProvider +3）
- 源代码合计新增 **3366** 行、删除 86 行、净增 **3280** 行；另有单元测试 8 个类 **1111 行**

## 四、代码质量

| 指标 | 维护前 | 维护后 |
|---|---|---|
| 类数 / 总行数 | 39 / 10040 | 60 / 13750 |
| 有效代码行 | 7395 | 9291 |
| 注释率 | 12.0% | 19.4% |
| 方法数 / 平均方法长度 | 412 / 11.9 行 | 562 / 11.0 行 |
| Checkstyle 告警（同一 48 条规则集） | 462 条 | 497 条 |
| 告警密度 | 62.5 处/KLOC | **53.5 处/KLOC（−14.4%）** |
| 单元测试 | 0 个 | 8 个类 / 107 用例 |

人工分析共记录 11 项问题（Q1~Q11），其中两项严重级已修复：选中态以 `position` 为键（M5）、用户输入直接 `Pattern.compile`（M4）。

## 五、运行单元测试

无需 Android SDK、模拟器或 Gradle，JDK 8+ 即可（脚本在 JDK 21 上验证）：

```bash
./run-tests.sh          # Windows 下： bash run-tests.sh
```

预期输出：

```
test classes: 8
JUnit version 4.13.2
...........................................................................................................
Time: 0.209

OK (107 tests)
```

测试策略是「把可测逻辑从 Android 组件里剥出来」：新增的算法类（`MarkdownParser`、`MarkdownHtmlRenderer`、`LlmResponseParser`、`AiTagParser`、`SearchUtils`、`SelectionState`、`TranscriptMerger`、`NotePromptFactory`）不依赖 `android.*`，因此可纯 JVM 运行，既快又能在 CI 中稳定执行。

| 测试类 | 用例 | 覆盖要点 |
|---|---|---|
| SearchUtilsTest | 16 | 元字符不崩溃、大小写与高亮区间 |
| SelectionStateTest | 11 | 按 `_id` 键控、增删与全选 |
| AiTagParserTest | 13 | 12 种模型输出偏差的容错解析 |
| LlmJsonTest | 14 | JSON 转义、嵌套与截断 |
| NotePromptFactoryTest | 12 | 正文截断与提示词拼装 |
| MarkdownParserTest | 12 | 未闭合代码围栏、嵌套列表 |
| MarkdownHtmlRendererTest | 16 | XSS 用例（`<script>`、`onerror` 等）全部转义 |
| TranscriptMergerTest | 13 | 最长重叠后缀消除 |

## 六、成果文档（`doc/`）

| 文件 | 内容 |
|---|---|
| `开源软件泛读、标注和维护报告.docx` | 17 页，5 图 5 表；3.3 节含代码量、静态检查与单元测试 |
| `开源软件质量分析报告.docx` | 16 页，1 图 13 表；人工分析 11 项 + Checkstyle 实测 |
| `开源软件泛读标注维护汇报.pptx` | 11 页，8 分钟汇报，重点讲团队贡献 |
| `实践考评-阅读维护开源软件的团队自评报告.xlsx` | 3 页，10 个描述要素 + 5 人贡献度 |
| `figs/` | UML / 原型图源（用例图、包图、类图、原型图、统计图） |

## 七、许可与致谢

- 原始代码版权归 **The MiCode Open Source Community**（`src/NOTICE`），采用 **Apache License 2.0** 授权；本仓库作为其衍生作品，同样以 Apache-2.0 发布，许可证全文见 [`LICENSE`](LICENSE)。
- 新增的 `ai/`、`markdown/`、`voice/`、`ui/selection/`、`tool/SearchUtils` 等模块由本组编写，同样置于 Apache-2.0 之下。

## 八、说明


- 本工程为 ADT（Eclipse）时代的 Android 工程结构，原始代码不含 Gradle 构建脚本；`src` 为源码级导入，便于逐行标注与对照。
- 大模型仅用于辅助生成注释草稿、审查静态告警与润色文档，所有代码改动均经人工审阅并在 `develop` 上逐项验证。
- 小组分工与贡献度：马轩 1.00（标注、集成、PPT 统筹）、陈然 0.90（标注复核、M4、UML）、郭鹏 1.10（M1）、代嘉恒 1.05（M2+M3）、刘洋 0.95（M5、单元测试、质量报告），平均 1.00。
