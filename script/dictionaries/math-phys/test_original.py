# SPDX-License-Identifier: GPL-3.0-or-later
"""Check the two shipped dictionaries without a network connection or a wiki checkout."""
import csv
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
DATA = HERE.parents[2] / 'site/dictionaries'


def index(stem):
    with (DATA / f'{stem}-index.csv').open(encoding='utf-8-sig', newline='') as f:
        return list(csv.DictReader(f))


def codes(row):
    return [row['输入拼音'], *filter(None, row['其他输入码'].split(' / '))]


class OriginalNames(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.regular = index('math-phys')
        cls.original = index('math-phys-original')

    def test_same_concepts_and_readings(self):
        def concepts(rows):
            return sorted((r['来源'], r['英文']) for r in rows if r['类型'] == '主词')

        def readings(rows):
            return {(r['来源'], code) for r in rows for code in codes(r)}

        self.assertEqual(concepts(self.regular), concepts(self.original))
        self.assertFalse(readings(self.regular) - readings(self.original))

    def test_import_matches_index(self):
        expected = {(r['繁体输出'], code) for r in self.original for code in codes(r)}
        with (DATA / 'math-phys-original.txt').open(encoding='utf-8') as f:
            for line in f:
                word, code, weight = line.rstrip('\n').split('\t')
                self.assertIn(int(weight), range(1, 7))
                self.assertIn((word, code), expected)
                expected.remove((word, code))
        self.assertFalse(expected)

    def test_replaced_aliases_do_not_leak_back(self):
        surfaces = {r['简体输出'] for r in self.original}
        for table in ('original-aliases.tsv', 'section-originals.tsv'):
            with (HERE / table).open(encoding='utf-8') as f:
                for old, new in csv.reader(f, delimiter='\t'):
                    self.assertTrue(new in surfaces, new)
                    if old != new:
                        self.assertFalse(old in surfaces, old)

    def test_names_with_similar_sounds_and_special_characters(self):
        actual = {(r['简体输出'], code.replace(' ', '')) for r in self.original for code in codes(r)}
        for pair in [('Yang–Mills理论', 'yangmiersililun'), ('Young表', 'yangbiao'),
                     ('Lorenz吸引子', 'luolunzixiyinzi'), ('Lorentz力', 'luolunzili'),
                     ('Higgs Bose子', 'xigesibosezi'), ('Schrödinger方程', 'xuedingefangcheng'),
                     ('Riemannζ函数', 'limanzetahanshu'), ('Abel群', 'abeierqun'),
                     ('向量', 'xiangliang'), ('Euclid向量', 'oujilidexiangliang')]:
            self.assertTrue(pair in actual, pair)


if __name__ == '__main__':
    unittest.main()
