# xrime 数学物理词库

选择一种写法，在 xrime 的「设置 → 用户词典 → 导入本地词库」中选取对应的 TXT。首次配置时也能导入。全拼和九键共用，支持简繁转换。CSV 供查询拼音、英文和词条出处，无需导入。

| 版本 | 词面 | 输入记录 | 文件 |
| --- | ---: | ---: | --- |
| 人名原文版 | 8,200 | 8,705 | [导入 TXT](../../../site/dictionaries/math-phys-original.txt) · [查词 CSV](../../../site/dictionaries/math-phys-original-index.csv) |
| 常规版 | 8,677 | 8,872 | [导入 TXT](../../../site/dictionaries/math-phys.txt) · [查词 CSV](../../../site/dictionaries/math-phys-index.csv) |

**导入会合并已有词条。** 建议先导出个人词库备份。已经导入常规版时，导入人名原文版会保留原有译名。基础词库和输入历史也会影响候选与排序。

## 输入示例

两个版本都用熟悉的中文读音输入。人名原文版保留常规版的 8,435 种拼音码，另有 74 种输入码。下表列出简体模式下的输出。

| 输入拼音 | 常规版 | 人名原文版 |
| --- | --- | --- |
| `abeierqun` | 阿贝尔群 | Abel群 |
| `liqiqulv` | 里奇曲率 | Ricci曲率 |
| `yangmiersililun` | 杨米尔斯理论 | Yang–Mills理论 |
| `xuedingefangcheng` | 薛定谔方程 | Schrödinger方程 |
| `xigesibosezi` | 希格斯玻色子 | Higgs Bose子 |
| `limanzetahanshu` 或 `limanjietahanshu` | 黎曼ζ函数 | Riemannζ函数 |
| `zhangliangji` | 张量积 | 张量积 |

## 收录范围

以[数理小仓库的数学物理词典](https://math-phys.wiki/dictionary)为准。两版均覆盖 20 个学科的 4,525 个正式概念，另收录 515 个补充术语。查词表只收录名称、拼音与来源链接。待审候选未收录。

- [常规版](https://github.com/X2M7/math-phys/tree/6513318e5c652a266bb6ddd934bb49bf76767568)依据 2026-11-10 采集的 `catalog.json`，含 3,735 个别名。
- [人名原文版](https://github.com/X2M7/math-phys/tree/acbd9038f7c7c0bd87263922e5cf46ceecbdadc7)同步 2026-12-15 的[人名写法](https://github.com/X2M7/math-phys/blob/acbd9038f7c7c0bd87263922e5cf46ceecbdadc7/data/dictionary/eponyms.json)，按概念 ID 读取 1,173 个标题。依照网站的拼法保留重音、空格和联名连接号，中文姓名也沿用网站的罗马字拼写。多种译名合并后有 3,261 个别名。一般术语如「向量」可与「Euclid向量」分别输入。

查词表保留每个词的来源，不同页面可能对应同一个词。导入文件合并相同的词面和拼音。TXT 使用 UTF-8 无 BOM，每行以制表符分隔繁体词面、空格分音节的拼音和初始权重（1 至 6）。简体模式由 OpenCC 转换输出。

## 重新生成

使用 Python 3.10 以上版本、上述新版 Math-Phys 源码和 xrime 的 Luna Pinyin 与 OpenCC 子模块。在 xrime 根目录运行以下命令。最后一个参数为本地 Math-Phys 仓库路径。

```sh
python3 -m venv build/math-phys-venv
build/math-phys-venv/bin/python -m pip install pypinyin==0.55.0
build/math-phys-venv/bin/python script/dictionaries/math-phys/build.py --original-names ../math-phys
build/math-phys-venv/bin/python script/dictionaries/math-phys/build.py ../math-phys
python3 script/dictionaries/math-phys/test_original.py
```

第一条生成命令只写入人名原文版，第二条只写入常规版。用 `--out 目录` 可将文件写入临时目录比较。生成器会校验音节、简繁转换、概念 ID、别名映射和补充术语出处。

更新时核对官网词典和概念页，复查以下校订表。人名按完整词或概念 ID 区分，如 Yang 和 Young、Lorenz 和 Lorentz。

| 文件 | 用途 |
| --- | --- |
| `sections.tsv` | 补充术语和源文件 |
| `section-originals.tsv` | 补充术语在新版页面中的写法 |
| `original-aliases.tsv` | 旧别名与应保留的旧主词对应的输出。两列相同表示保留独立术语 |
| `original-readings.tsv` | 按概念 ID 提供新主词的中文读音提示，只参与生成输入码 |
| `loanwords.tsv`、`exclude.tsv` | 外文读法与应过滤的别名 |

### TXT 的 SHA-256 校验值

```text
5fda718b880da469810278eba827c8c203a5ad151e2d61f4e92dd38e44b4e173  math-phys-original.txt
ab5b2f16e6ff7c963ad07b885835f22d702ebc490cddb7b9f2b1f77a871ce1aa  math-phys.txt
```
