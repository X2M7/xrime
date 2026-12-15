# xrime 数学物理词库

在 xrime 的「设置 → 用户词典 → 导入本地词库」选择 [math-phys.txt](../../../site/dictionaries/math-phys.txt)。首次配置时也可以选择「导入本地词库」。导入一次即可在全拼、九键和简繁模式下使用。已有个人词库时建议先导出备份。

[中英查词表](../../../site/dictionaries/math-phys-index.csv) 可用简体、繁体、英文或拼音查找词条及原始页面。导入时只选 TXT。输入拼音时不需要键入音节间的空格。

| 目标词 | 全拼示例 |
| --- | --- |
| 张量积 | `zhangliangji` |
| 里奇曲率 | `liqiqulv` |
| 黎曼ζ函数 | `limanzetahanshu` 或 `limanjietahanshu` |
| 狄拉克δ函数 | `dilakedeertahanshu` |

## 收录范围

以[数理小仓库的数学物理词典](https://math-phys.wiki/dictionary)为准。使用 [Math-Phys 源码快照](https://github.com/X2M7/math-phys/tree/6513318e5c652a266bb6ddd934bb49bf76767568) 中的 `data/dictionary/catalog.json`，并对照已发布的概念页核验。词典采集于 2026-11-10。保留原页链接，不转载定义和正文。

| 查词表中的类型 | 数量 | 处理方式 |
| --- | ---: | --- |
| 主词 | 4,525 | 覆盖 20 个学科的全部正式概念。去掉标题中的学科消歧后缀，在查词表保留原名和英文 |
| 别名 | 3,735 | 保留中文译名和中外文混排别名。合并简繁差异，过滤页面跳转、乱码及明显误链 |
| 补充 | 515 | 来自中文学科目录、导语和其他已发布页面，逐项记录出处 |

同一输入词可以对应多个源页面。导入文件合并相同的词面和拼音，得到 8,677 个不同词面、8,866 条输入记录。部分词支持多个输入码。外文人名、希腊字母和纯外文标题使用中文读音或助记码，查词表列出实际拼法。英文检索别名和网站尚待审阅的候选没有批量加入输入法。

TXT 使用 UTF-8 无 BOM，每行以制表符分隔繁体词面、空格分音节的拼音和初始权重。xrime 的简体模式通过 OpenCC 转换输出。权重为 1 至 6，方便常用中文名称排在混排别名之前。实际排序也受已有词库和输入历史影响。

## 重新生成

需要 Python 3.10 以上版本、上述 Math-Phys 仓库，以及 xrime 的 Luna Pinyin 和 OpenCC 子模块。在 xrime 根目录运行以下命令。最后一个参数为本地 Math-Phys 仓库路径。

```sh
python3 -m venv build/math-phys-venv
build/math-phys-venv/bin/python -m pip install pypinyin==0.55.0
build/math-phys-venv/bin/python script/dictionaries/math-phys/build.py ../math-phys
```

生成器读取 xrime 自带的拼音音节表与简繁映射，并校验每条输入码、简体转换结果和补充术语出处。用 `--out 目录` 可以先生成到其他位置进行比较。

更新词典时应核对正式目录与已发布的概念页是否同步，并复查三个校订表。`sections.tsv` 记录补充词和源文件，`loanwords.tsv` 记录外文读法，`exclude.tsv` 记录需要过滤的别名和理由。多音字、符号及个别拼写修正在 `build.py` 中维护。

本版 TXT 的 SHA-256 为 `853e65f80400ec2a4e77e6bb79ae7e9e54174948bedbcd9523305530d13d4983`。
