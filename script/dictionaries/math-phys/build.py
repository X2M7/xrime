#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Build the xrime Math-Phys dictionary from a local Math-Phys checkout."""
import argparse
import csv
import hashlib
import json
import re
from collections import defaultdict
from pathlib import Path

from pypinyin import lazy_pinyin

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
OPENCC = ROOT / 'app/src/main/jni/librime/deps/opencc/data/dictionary'
LUNA = ROOT / 'app/data/rime/luna-pinyin/luna_pinyin.dict.yaml'
HAN = re.compile(r'[\u3400-\u9fff]')
DASHES = r'[-‐‑－–—−─]'


def read_pairs(file):
    with file.open(encoding='utf-8') as stream:
        for line in stream:
            if "\t" in line and not line.startswith('#'):
                yield line.rstrip('\n').split('\t', 1)


def overrides(filename):
    table = {}
    for source, value in read_pairs(HERE / filename):
        if source in table or not source or not value or '\t' in value:
            raise ValueError(f'Check {filename}: {source!r}')
        table[source] = value
    return table


def converter(direction):
    # Use the same OpenCC vocabulary as xrime, including multi-character exceptions.
    table = {}
    for kind in ('Characters', 'Phrases'):
        for src, dst in read_pairs(OPENCC / f'{direction}{kind}.txt'):
            table[src] = dst.split()[0]
    limit = max(map(len, table))

    def convert(word):
        parts = []
        while word:
            for n in range(min(limit, len(word)), 0, -1):
                if word[:n] in table:
                    break
            parts.append(table.get(word[:n], word[:n]))
            word = word[n:]
        return ''.join(parts)

    return convert


simplify = converter('TS')
traditional = converter('ST')
SYLLABLES = {s for _, fields in read_pairs(LUNA) for s in fields.split('\t')[0].split()}
SECTIONS = dict(read_pairs(HERE / 'sections.tsv'))
SECTION_ORIGINALS = overrides('section-originals.tsv')
LOANS = dict(read_pairs(HERE / 'loanwords.tsv'))
SKIP = set(dict(read_pairs(HERE / 'exclude.tsv')))

# English letters and Greek symbols must also be entered using legal Luna syllables.
LETTERS = dict(zip('ABCDEFGHIJKLMNOPQRSTUVWXYZ',
                   '诶 比 西 迪 伊 艾弗 吉 艾尺 爱 杰 开 艾勒 艾姆 恩 欧 皮 丘 阿尔 艾丝 提 优 维 达不溜 艾克斯 歪 泽'.split(), strict=True))
SYMBOLS = dict(zip('0123456789', '零一二三四五六七八九', strict=True))
SYMBOLS.update({'*': '星', '+': '加', '=': '等于', '₂': '二', 'ℝ': '阿尔', 'ℵ': '阿列夫'})
GREEK = {'α': '阿尔法', 'β': '贝塔', 'γ': '伽马', 'δ': '德尔塔', 'ε': '艾普西龙',
         'ζ': '泽塔', 'η': '伊塔', 'θ': '西塔', 'λ': '兰姆达', 'μ': '缪',
         'ξ': '克西', 'π': '派', 'ρ': '柔', 'σ': '西格玛', 'φ': '斐',
         'χ': '卡方', 'ω': '欧米伽'}
SYMBOLS.update(GREEK)
SYMBOLS.update({s.upper(): v for s, v in GREEK.items()})
LOANS.update({'Alpha': '阿尔法', 'Beta': '贝塔', 'Gamma': '伽马', 'Delta': '德尔塔',
              'Sigma': '西格玛', 'Zeta': '泽塔', 'zeta': '泽塔', 'Mu': '缪',
              'lambda': '兰姆达', 'Lambda': '兰姆达', 'JordanWigner': '乔丹维格纳', 'IIA': '二诶',
              'IIB': '二比', 'I型': '一型', 'Χ方': '卡方', 'Минковского': '闵可夫斯基',
              '21公分': '二十一公分', '23个': '二十三个', '12面': '十二面', '20面': '二十面',
              '1/N': '恩分之一', '0.999…': '零点九九九', '0.9，9循环': '零点九循环',
              'P/NP': '皮恩皮', 'II型': '二型', '1963': '一九六三'})
TOKEN = re.compile('|'.join(re.escape(s) for s in sorted(LOANS, key=len, reverse=True)) + r'|.')
# Literal programming / mathematical titles are typed via a Chinese mnemonic.
READ_AS = {'Set packing': '集合打包', 'ELEMENTARY': '初等递归函数', 'Static cast': '静态转换',
           'Trait': '特征', 'Void': '空类型', 'LOCC': '局域操作经典通信',
           'E': '自然常数', 'R': '阿尔复杂度', 'CMBFAST': '宇宙微波背景快速计算',
           'CORDIC': '坐标旋转数字计算', 'BQP': '有界错误量子多项式时间'}
# Prefer subject-specific readings. Alternate input codes never outrank the main one.
ALT = {'测度': ('ce du', 'ce duo'), '泊松': ('po song', 'bo song'),
       '同调': ('tong diao', 'tong tiao'), '伽利略': ('jia li lve', 'ga li lve'),
       '伽马': ('ga ma', 'jia ma'), '伽罗瓦': ('jia luo wa', 'ga luo wa'),
       '兰姆达': ('lan mu da', 'la mu da', 'lan bu da'), '泽塔': ('ze ta', 'jie ta'),
       '离壳': ('li ke', 'li qiao'),
       '原子壳': ('yuan zi ke', 'yuan zi qiao'), '电子壳': ('dian zi ke', 'dian zi qiao'),
       '宇称': ('yu cheng', 'yu chen'), '勒贝格': ('le bei ge', 'lei bei ge'),
       '勒让德': ('le rang de', 'lei rang de'), '泰勒': ('tai le', 'tai lei'),
       '朗伯': ('lang bo', 'lang bai'), '贝塞尔': ('bei sai er', 'bei se er')}
READINGS = {'似': 'si', '率': 'lv', '泊': 'po', '度': 'du', '色': 'se', '模': 'mo', '解': 'jie',
            '勒': 'le', '黏': 'nian', '粘': 'nian', '朴': 'pu', '伽': 'ga', '幺': 'yao',
            '维奇': 'wei qi', '里奇': 'li qi', '行星': 'xing xing', '平行': 'ping xing',
            '柏拉图': 'bo la tu', '测量': 'ce liang', '玻色': 'bo se', '奇置换': 'ji zhi huan',
            '行列': 'hang lie', '行向量': 'hang xiang liang', '行空间': 'hang kong jian',
            '行变换': 'hang bian huan', '行梯': 'hang ti', '行简': 'hang jian', '行阶': 'hang jie',
            '对称': 'dui chen', '单调': 'dan diao', '调和': 'tiao he', '调频': 'tiao pin',
            '重整': 'chong zheng', '重正': 'chong zheng', '重构': 'chong gou', '重组': 'chong zu',
            '重言': 'chong yan', '重结': 'chong jie', '重写': 'chong xie', '重叠': 'chong die',
            '重对数': 'chong dui shu', '重图': 'chong tu', '重心重分': 'zhong xin chong fen', '热重': 're zhong',
            '多重': 'duo chong', '二重': 'er chong', '双重': 'shuang chong', '八重': 'ba chong',
            '最长': 'zui chang', '长度': 'chang du', '波长': 'bo chang', '长恰': 'chang qia',
            '长正': 'chang zheng', '长球': 'chang qiu', '长直': 'chang zhi',
            '佯谬': 'yang miu', '劲度': 'jin du', '伽罗': 'jia luo', '拓扑': 'tuo pu',
            '兛': 'qian ke', '缪': 'miu', '缪勒': 'miu le'}
READINGS.update({s: codes[0] for s, codes in ALT.items()})
PHRASES = re.compile('|'.join(sorted(READINGS, key=len, reverse=True)))


def readings(name):
    text = name.replace("'s", '').replace('（ADI）', 'ADI')
    chars = []
    for token in TOKEN.findall(text):
        if token in LOANS:
            chars.append(LOANS[token])
        elif token in SYMBOLS:
            chars.append(SYMBOLS[token])
        elif token.upper() in LETTERS:
            chars.append(LETTERS[token.upper()])
        elif HAN.fullmatch(token):
            chars.append(token)
        elif token not in " /-,、，()（）.·'":
            raise ValueError((name, token))
    spoken = ''.join(chars)
    if name in READ_AS:
        yield ' '.join(lazy_pinyin(READ_AS[name]))
        if name in ('E', 'R', 'Trait', 'ELEMENTARY'):
            return
    codes = lazy_pinyin(spoken)
    if len(codes) != len(spoken):
        raise ValueError((name, spoken, codes))
    alternatives = []
    for part in PHRASES.finditer(spoken):
        keyword = part.group()
        a, b = part.span()
        codes[a:b] = [READINGS[keyword]] + [''] * (b - a - 1)
        if keyword in ALT:
            alternatives.extend((a, other) for other in ALT[keyword][1:])
    for code in [codes] + [codes[:i] + [reading] + codes[i+1:] for i, reading in alternatives]:
        value = ' '.join(filter(None, code))
        yield value


def without_subject(title):
    # Only drop the disambiguation label. Keep spaces in surnames such as De Rham.
    return re.sub(r'(?:[ _]+\([^)]+\)|（(?:范畴论|系统|场论|图论)）)$', '', title)


def clean(title):
    s = simplify(title).replace('\u200e', '').replace('馀', '余').replace('么', '幺').strip()
    s = without_subject(s)
    s = re.sub(DASHES, '-', s)
    s = {'-1的平方根': '负一的平方根', '根号-1': '根号负一',
         'Harr测度': 'Haar测度', 'Linblad方程': 'Lindblad方程'}.get(s, s)
    if HAN.search(s):
        s = s.replace(' ', '')
        s = re.sub(r'(?<=[\u3400-\u9fff])[-·]|[-·](?=[\u3400-\u9fff])', '', s)
    return s


def spelling(word):
    # In mathematical compounds 复 typically means complex rather than restore.
    word = re.sub('复(?=形|数|几何|变|值|合|四元|函数|分析|动力|包络|向量|射影|平面|底数|指数|时空|李群|Lie群|泊松|Poisson|流形|进制|共轭|光束|结构)', '複', word)
    # Keep 坐標 distinct from 座標 and use 里 in transliterations such as 傅里葉.
    result = traditional(word.replace('坐标', '坐標'))
    return (result.replace('裏', '里').replace('羣', '群').replace('僞', '偽')
            .replace('範德', '范德').replace('中心繫', '中心系').replace('聯繫數', '聯係數'))


def build(repo, dest, original_names=False):
    catalog = json.loads((repo / 'data/dictionary/catalog.json').read_text(encoding='utf-8'))
    entries = catalog['entries']
    ids = {e['id'] for e in entries}
    if not entries or len(ids) != len(entries):
        raise ValueError('Empty catalog or duplicate Math-Phys IDs')
    titles, aliases, pronunciations = {}, {}, {}
    stem = 'math-phys'
    if original_names:
        stem += '-original'
        titles = json.loads((repo / 'data/dictionary/eponyms.json').read_text(encoding='utf-8'))
        aliases = overrides('original-aliases.tsv')
        pronunciations = overrides('original-readings.tsv')
        if not titles or titles.keys() - ids or pronunciations.keys() - titles.keys():
            raise ValueError('Check the eponym IDs against the Math-Phys catalog')
    weights, index = {}, {}
    names = defaultdict(set)
    used_aliases = set()

    def add(name, score, kind, path, zh='', en='', *, spoken=None):
        if not name or name.startswith('#') or any(not c.isprintable() for c in name):
            raise ValueError(f'Invalid user dictionary name {name!r}')
        surface = spelling(name)
        if simplify(surface) != name:
            raise ValueError(f'Simplified round trip changed {name} -> {surface} -> {simplify(surface)}')
        codes = list(dict.fromkeys(readings(spoken or name)))
        for i, code in enumerate(codes):
            if not code or set(code.split()) - SYLLABLES:
                raise ValueError((name, code, set(code.split()) - SYLLABLES))
            key = surface, code
            # These counts share a database with the user's actual typing history.
            weight = min(score, 2) if len(name) == 2 else score
            if i or len(name) == 1:
                weight = 1
            weights[key] = max(weight, weights.get(key, 0))
            names[code].add(surface)
        # Merge readings per source, preserving the main term's priority over aliases.
        key = name, path
        if key not in index:
            index[key] = (surface, {}, kind, zh, en)
        index[key][1].update(dict.fromkeys(codes))

    for e in sorted(entries, key=lambda x: x['id']):
        main = clean(e['zh'])
        cid = e['id']
        title = titles.get(cid, e['zh'])
        source = ('concepts/' + cid, title, e['en'])
        # Preserve the wiki's exact spelling, including accent marks, spaces and en dashes.
        target = without_subject(title) if cid in titles else aliases.get(main, main)
        add(target, 6, '主词', *source, spoken=pronunciations.get(cid, main))
        if main in aliases:
            used_aliases.add(main)
        if cid in pronunciations:
            # Keep the old input code. Independent terms such as 向量 stay available
            # alongside the more specific Euclid向量.
            alternate = aliases.get(main, target)
            add(alternate, 4 if alternate != target else 1, '别名', *source, spoken=main)
        variants = set()
        for variant in e['variants']:
            if not HAN.search(variant):
                continue
            name = clean(variant)
            if re.sub(DASHES, '', name) in SKIP or not name:
                continue
            for alias in (name.replace('[', '').replace(']', ''), re.sub(r'\[[^]]*\]', '', name)):
                if alias and alias != main and alias not in variants:
                    score = 4 if all(HAN.fullmatch(ch) for ch in alias) else 1
                    add(aliases.get(alias, alias), score, '别名', *source, spoken=alias)
                    used_aliases.add(alias)
                    variants.add(alias)

    if aliases.keys() - used_aliases:
        raise ValueError(f'Obsolete alias mappings: {sorted(aliases.keys() - used_aliases)}')
    if SECTION_ORIGINALS.keys() - SECTIONS.keys():
        raise ValueError('Obsolete supplemental terms in section-originals.tsv')
    for term, path in SECTIONS.items():
        target = SECTION_ORIGINALS.get(term, term)
        content = (repo / path).read_text(encoding='utf-8')
        if target not in content and (original_names or term not in content):
            raise ValueError(f'Missing section term {term} in {path}')
        slug = path.removeprefix('content/').removesuffix('.md').removesuffix('/index')
        add(target if original_names else term, 3, '补充', slug, spoken=term)
    text = ''.join(f'{name}\t{code}\t{weight}\n' for (name, code), weight in
                   sorted(weights.items(), key=lambda row: (row[0][1], -row[1], row[0][0])))
    dest.mkdir(exist_ok=True, parents=True)
    (dest / f'{stem}.txt').write_bytes(text.encode())
    with (dest / f'{stem}-index.csv').open('w', encoding='utf-8-sig', newline='') as out:
        writer = csv.writer(out, lineterminator='\n')
        writer.writerow(['简体输出', '繁体输出', '输入拼音', '其他输入码', '类型', '原词条', '英文', '来源'])
        rows = []
        for (name, path), (surface, codes, kind, zh, en) in index.items():
            primary, *others = codes
            rows.append([name, surface, primary, ' / '.join(others), kind, zh, en,
                         'https://math-phys.wiki/' + path])
        for row in sorted(rows, key=lambda r: (r[2], r[0], r[4])):
            # Quote possible spreadsheet formulas from source metadata.
            writer.writerow(["'" + s if s.lstrip().startswith(('=', '+', '-', '@')) else s for s in row])
    print(f"{len(entries)} concepts, {len(SECTIONS)} supplemental terms, "
          f"{len({s for s, p in weights})} unique surfaces, {len(weights)} rows, "
          f"{len(names)} distinct codes, {len(text.encode())} bytes")
    print(hashlib.sha256(text.encode()).hexdigest(), f'{stem}.txt')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('wiki', type=Path)
    parser.add_argument('--out', type=Path, default=ROOT / 'site/dictionaries')
    parser.add_argument('--original-names', action='store_true',
                        help='Write math-phys-original files with the wiki’s original surnames')
    args = parser.parse_args()
    build(args.wiki, args.out, args.original_names)
