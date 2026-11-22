#!/usr/bin/env python3
"""
从 npm 的 lxgw-wenkai-webfont 分片里合并出项目需要的标题子集字体。

背景：GitHub Release 与本机网络不通，只有 npm registry 可达；
该包没有完整 ttf，只有 582 个按 unicode-range 切的 woff2 分片。
本脚本按 glyphs.txt 里的字符定位分片 → 合并 → 再子集化，产出单个 ttf。

用法：
    python tools/font/build_subset.py
产物：
    app/src/main/res/font/tingke_serif_medium.ttf
"""
import glob
import os
import sys

from fontTools import subset
from fontTools.merge import Merger
from fontTools.ttLib import TTFont

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
PKG = os.path.join(HERE, "package")
GLYPHS = os.path.join(HERE, "glyphs.txt")
OUT = os.path.join(ROOT, "app", "src", "main", "res", "font", "tingke_serif_medium.ttf")

DROP_TABLES = ["FFTM", "DSIG", "Meta"]


def build_cmap_index():
    """遍历所有分片，返回 codepoint -> 文件路径。比解析 CSS 的 unicode-range 可靠。"""
    index = {}
    files = sorted(glob.glob(os.path.join(PKG, "files", "lxgwwenkai-regular-subset-*.woff2")))
    for path in files:
        try:
            font = TTFont(path, lazy=True, fontNumber=0)
            for cp in font.getBestCmap().keys():
                index.setdefault(cp, path)
            font.close()
        except Exception as exc:  # 个别分片损坏不影响整体
            print(f"跳过 {os.path.basename(path)}: {exc}")
    return index, len(files)


def parse_ranges(css_path):
    css = open(css_path, encoding="utf-8").read()
    blocks = re.findall(r"url\('\./files/([^']+)'\).*?unicode-range:\s*([^;]+);", css, re.S)
    mapping = []
    for filename, ranges in blocks:
        cps = set()
        for part in ranges.split(","):
            part = part.strip().replace("U+", "").replace("u+", "")
            if not part:
                continue
            try:
                if "-" in part:
                    bits = part.split("-")
                    if len(bits) != 2:
                        continue
                    lo, hi = bits
                    cps.update(range(int(lo, 16), int(hi, 16) + 1))
                else:
                    cps.add(int(part, 16))
            except ValueError:
                continue
        mapping.append((os.path.join(PKG, "files", filename), cps))
    return mapping


def main():
    if not os.path.isdir(PKG):
        sys.exit("缺少 package/，请先解包 lxgw-wenkai-webfont 的 tgz")

    index, total = build_cmap_index()
    chars = sorted(set(open(GLYPHS, encoding="utf-8").read()))
    print(f"分片 {total} 个（索引 {len(index)} 个码位），待覆盖字符 {len(chars)} 个")

    needed_files = []
    missing = []
    for ch in chars:
        path = index.get(ord(ch))
        if path is None:
            missing.append(ch)
        elif path not in needed_files:
            needed_files.append(path)

    print(f"命中分片 {len(needed_files)} 个；未覆盖字符 {len(missing)} 个")
    if missing:
        print("未覆盖：", "".join(missing[:40]))

    merged_path = os.path.join(HERE, "_merged.ttf")
    if len(needed_files) == 1:
        merged_path = needed_files[0]
    else:
        merger = Merger()
        font = merger.merge(needed_files)
        for table in DROP_TABLES:
            if table in font:
                del font[table]
        font.save(merged_path)
    print("合并完成：", merged_path)

    opts = subset.Options()
    opts.layout_features = []
    opts.name_IDs = ["*"]
    opts.name_languages = ["*"]
    opts.notdef_outline = True
    opts.desubroutinize = True
    opts.drop_tables += DROP_TABLES

    font = subset.load_font(merged_path, opts)
    sub = subset.Subsetter(options=opts)
    sub.populate(text="".join(chars))
    sub.subset(font)

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    subset.save_font(font, OUT, opts)
    print(f"已输出 {OUT}（{os.path.getsize(OUT) / 1024:.1f} KB）")


if __name__ == "__main__":
    main()
