# 二进制资源与离线预编译

结构、方块预定义、研究基础内容、研究翻译和研究分页都允许将 .json 换成同名 .bin，目录、命名空间和 ID 规则保持一致。同一来源、同一目录内同时存在同名 JSON 和 BIN 时优先使用 JSON。分发预编译版本时，必须移除对应 JSON，否则仍然读取 JSON。

结构 BIN 包含版本标识、共享格子规格表及坐标索引表。重复格子的方块、NBT、属性、谓词参数和显示声明只保存一份，坐标单独保存。加载时按共享表解析声明，再绑定方块和谓词注册表。方块预定义和研究 BIN 使用带版本标识的类型编码和字符串字典，保存对象、数组、字符串、布尔值、空值和精确数值，加载时跳过 JSON 文本解析。

结构 BIN 保留 ref 引用，加载时按当前预定义解析。修改方块组只需替换对应的预定义文件。结构和预定义可以分别使用 JSON 或 BIN。

BIN 不包含可执行的 Java 或 ZenScript 回调。自定义谓词参数原样保存，工厂仍按实际注册结果调用。研究的等级、前置和奖励行为仍通过研究注册 API 声明，研究内容文件不创建研究逻辑。

版本不支持、截断、无效索引和重复坐标会报错，禁止在 BIN 损坏时自动改读另一份文件。预编译格式有独立版本号，更换不兼容格式后必须重新编译。

## 游戏内导出

管理员执行 /pe resources compile。命令读取已声明模组的结构、方块预定义、研究资源，以及 config/prototype_eng/structures、config/prototype_eng/structure_variables、config/prototype_eng/research_content，将结果输出到游戏目录的 pe-precompiled/export-<唯一标识>/。导出保留 assets/<命名空间>/prototype_eng/... 和 config/prototype_eng/... 层级。

将需要的 BIN 放回模组资源、资源包或配置目录，并移除对应 JSON。每次命令生成独立目录，失败信息会提示日志，失败目录可能含有未完成的导出结果。导出不修改输入文件，也不导出 Java 或 ZS 动态注册的机器与研究定义。该命令同步执行，适合在维护时使用。

## 离线工具

resource-compiler 是独立的 Java 25 子模块，不依赖 Minecraft、Forge 或游戏注册表。从仓库根目录执行以下命令构建工具，首次构建需要获取 Gradle 和依赖。

~~~powershell
./gradlew.bat -p resource-compiler installDist
~~~

工具位于 resource-compiler/build/install/pe-resource-compiler/。完整复制该目录即可在安装 Java 25 的环境中离线运行，必须保留 bin 和 lib。

~~~powershell
./resource-compiler/build/install/pe-resource-compiler/bin/pe-resource-compiler.bat src/main/resources build/compiled-resources
~~~

批量模式保留输入目录内的相对路径，将 JSON 换成 BIN。输出目录必须位于输入目录之外，以免将生成结果再次作为输入遍历。输入路径含 structures/，或文档包含结构的 id、type、pattern 时，自动使用结构编码。路径含 structure_variables/ 时自动校验预定义格式。单独编译其他路径中的预定义可以显式指定模式。

~~~powershell
pe-resource-compiler.bat --structures core.json core.bin
pe-resource-compiler.bat --variables hatches.json hatches.bin
pe-resource-compiler.bat --documents research-data.json research-data.bin
pe-resource-compiler.bat --auto assets compiled-assets
~~~

工具只编译 JSON，不复制纹理、语言文件及其他资源。单个文件失败时返回非零退出码并输出错误，已经生成的其他文件会保留。结构语法、坐标、重复位置和共享表在离线阶段处理，自定义工厂、方块注册结果及游戏专用数据仍在加载时校验。

## 翻译覆盖与编辑

研究翻译资源包内的 BIN 按资源包顺序合并，然后叠加 JSON 翻译。JSON 翻译优先于 BIN 翻译，便于资源包以文本覆盖已编译内容。研究编辑器保存 JSON，之后该 JSON 覆盖同名 BIN；删除编辑产生的 JSON 后，重新使用 BIN。

Java 可通过 BinaryDocuments.read(...)、BinaryDocuments.write(...) 读写普通研究资源。结构使用 StructureJsonLoader.compileDocument(...) 导出，方块预定义使用 StructureJsonLoader.compileVariables(...) 导出，通过 readDirectory(...) 或已声明模组资源加载。ModResources.visitStreams(...) 提供原始资源流，visitDocuments(...) 提供研究类资源的已解码对象，回调返回后资源流关闭。

[API 目录](../../api.md) · [模组资源约定](mod-resources.md)
