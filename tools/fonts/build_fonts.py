#!/usr/bin/env python3
"""Prépare les polices de l'interface de Kira.

Usage : python3 build_fonts.py <dossier du paquet Inter> <dossier du paquet Phosphor> <dossier de sortie>

    npm pack @expo-google-fonts/inter@0.4.3 @phosphor-icons/core@2.1.1   # puis décompresser chaque archive
    pip install fonttools

- Inter (licence OFL) est réduite aux caractères utiles, avec des chiffres de même largeur et le
  crénage dans une simple table « kern ».
- Les icônes Phosphor (licence MIT) deviennent les caractères d'une seconde police.

Le mod n'a ainsi qu'un seul format à lire : des contours simples, une table cmap 4 et une table kern.
"""
import sys
from pathlib import Path

from fontTools.fontBuilder import FontBuilder
from fontTools.pens.cu2quPen import Cu2QuPen
from fontTools.pens.recordingPen import DecomposingRecordingPen
from fontTools.pens.transformPen import TransformPen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.subset import Options, Subsetter
from fontTools.svgLib.path import SVGPath
from fontTools.ttLib import TTFont, newTable
from fontTools.ttLib.tables._k_e_r_n import KernTable_format_0

WEIGHTS = {"regular": "400Regular", "medium": "500Medium", "semibold": "600SemiBold"}

CHARACTERS = (
    "".join(map(chr, range(0x20, 0x7F)))
    + "".join(chr(c) for c in range(0xA0, 0x100) if c != 0xAD)
    + "ŒœŸ‘’“”‹›–—…•·−×÷≤≥≈←→↑↓✓\u202f"
)

# Écarts plus petits que ça, en millièmes de cadratin : invisibles à la taille d'un menu
SMALLEST_KERNING = 12

# Le numéro de chaque icône est repris dans Icon.kt
ICONS = {
    0xE000: "fill/house-simple",
    0xE001: "fill/crosshair",
    0xE002: "bold/repeat",
    0xE003: "fill/monitor",
    0xE004: "fill/chart-bar",
    0xE005: "fill/brain",
    0xE006: "bold/pulse",
    0xE007: "bold/magnifying-glass",
    0xE008: "bold/x",
    0xE009: "bold/check",
    0xE00A: "bold/caret-down",
    0xE00B: "bold/caret-right",
    0xE00C: "bold/arrow-counter-clockwise",
    0xE00D: "bold/arrow-right",
    0xE00E: "bold/plus",
    0xE00F: "bold/minus",
    0xE010: "fill/play",
    0xE011: "fill/stop",
    0xE012: "fill/copy",
    0xE013: "fill/folder-open",
    0xE014: "fill/trash",
    0xE015: "fill/warning",
    0xE016: "fill/check-circle",
    0xE017: "fill/x-circle",
    0xE018: "fill/info",
    0xE019: "bold/dots-six-vertical",
    0xE01A: "fill/clock",
    0xE01B: "fill/trophy",
    0xE01C: "fill/user",
    0xE01D: "fill/robot",
    0xE01E: "bold/arrows-out-cardinal",
    0xE01F: "fill/keyboard",
    0xE020: "fill/fire",
    0xE021: "fill/skull",
    0xE022: "fill/chat-text",
    0xE023: "fill/power",
    0xE024: "fill/hourglass-medium",
    0xE025: "fill/video-camera",
    0xE026: "fill/cursor-click",
    0xE027: "fill/shield-chevron",
    0xE028: "fill/sliders-horizontal",
    0xE029: "fill/plugs-connected",
    # Un symbole par mode
    0xE030: "fill/sword",
    0xE031: "fill/strategy",
    0xE032: "fill/lightning",
    0xE033: "fill/fire-simple",
    0xE034: "fill/hand-fist",
    0xE035: "fill/boxing-glove",
    0xE036: "fill/target",
    0xE037: "fill/flask",
}


def kerning(font, glyphs):
    """Crénage de la police (table GPOS), à plat : {(gauche, droite): écart}."""
    gpos = font["GPOS"].table
    lookups = sorted({
        index for record in gpos.FeatureList.FeatureRecord if record.FeatureTag == "kern"
        for index in record.Feature.LookupListIndex
    })
    pairs = {}
    for index in lookups:
        for subtable in gpos.LookupList.Lookup[index].SubTable:
            subtable = getattr(subtable, "ExtSubTable", subtable)
            if subtable.LookupType != 2:
                continue
            covered = [g for g in subtable.Coverage.glyphs if g in glyphs]
            if subtable.Format == 1:
                for glyph in covered:
                    records = subtable.PairSet[subtable.Coverage.glyphs.index(glyph)].PairValueRecord
                    for record in records:
                        if record.SecondGlyph in glyphs and record.Value1:
                            pairs.setdefault((glyph, record.SecondGlyph), record.Value1.XAdvance or 0)
            else:
                first, second = subtable.ClassDef1.classDefs, subtable.ClassDef2.classDefs
                for left in covered:
                    row = subtable.Class1Record[first.get(left, 0)].Class2Record
                    for right in glyphs:
                        value = row[second.get(right, 0)].Value1
                        pairs.setdefault((left, right), (value.XAdvance or 0) if value else 0)
    limit = font["head"].unitsPerEm * SMALLEST_KERNING / 1000
    return {pair: value for pair, value in pairs.items() if abs(value) >= limit}


def build_text_font(source, target):
    font = TTFont(source)
    cmap = font.getBestCmap()
    tabular = {digit: cmap[ord(digit)] + ".tf" for digit in "0123456789"}
    glyphs = {tabular.get(c, cmap[ord(c)]) for c in CHARACTERS if ord(c) in cmap}
    missing = [c for c in CHARACTERS if ord(c) not in cmap]
    if missing:
        print(f"  absents de {Path(source).name} : {missing}")
    pairs = kerning(font, sorted(glyphs))

    for table in font["cmap"].tables:
        for digit, name in tabular.items():
            table.cmap[ord(digit)] = name

    options = Options()
    options.layout_features = []
    options.hinting = False
    options.name_IDs = [0, 1, 2, 13, 14]
    options.notdef_outline = True
    options.glyph_names = False
    options.drop_tables += ["GPOS", "GSUB", "GDEF", "STAT", "DSIG", "gasp", "prep", "meta"]
    subsetter = Subsetter(options)
    subsetter.populate(text=CHARACTERS)
    subsetter.subset(font)

    # Les lettres accentuées sont faites de deux glyphes : autant les réunir ici
    glyph_set = font.getGlyphSet()
    glyf = font["glyf"]
    for name in font.getGlyphOrder():
        if glyf[name].isComposite():
            recording = DecomposingRecordingPen(glyph_set)
            glyph_set[name].draw(recording)
            pen = TTGlyphPen(None)
            recording.replay(pen)
            glyf[name] = pen.glyph()

    kern = newTable("kern")
    kern.version = 0
    table = KernTable_format_0()
    table.coverage, table.version, table.format, table.tupleIndex, table.apple = 1, 0, 0, None, False
    table.kernTable = pairs
    kern.kernTables = [table]
    font["kern"] = kern
    font["cmap"].tables = [t for t in font["cmap"].tables if t.format == 4 and t.platformID == 3]
    font.save(target)
    print(f"  {target.name} : {target.stat().st_size // 1024} Ko, {len(font.getGlyphOrder())} glyphes, {len(pairs)} paires")


def build_icon_font(source, target):
    size, scale = 256, 4  # les icônes Phosphor sont dessinées dans un carré de 256
    glyphs, cmap = {".notdef": TTGlyphPen(None).glyph()}, {}
    for code, name in ICONS.items():
        weight, icon = name.split("/")
        pen = TTGlyphPen(None)
        # Le sens des contours est gardé : c'est lui qui creuse les trous
        quadratic = Cu2QuPen(pen, max_err=0.6, reverse_direction=False)
        SVGPath(source / "assets" / weight / f"{icon}-{weight}.svg").draw(
            TransformPen(quadratic, (scale, 0, 0, -scale, 0, size * scale))
        )
        glyphs[icon], cmap[code] = pen.glyph(), icon

    builder = FontBuilder(size * scale, isTTF=True)
    builder.setupGlyphOrder(list(glyphs))
    builder.setupCharacterMap(cmap)
    builder.setupGlyf(glyphs)
    builder.setupHorizontalMetrics({
        name: (size * scale, glyph.xMin if glyph.numberOfContours else 0) for name, glyph in glyphs.items()
    })
    builder.setupHorizontalHeader(ascent=size * scale, descent=0)
    builder.setupNameTable({"familyName": "Kira Icons", "styleName": "Regular",
                            "copyright": "Phosphor Icons, Copyright (c) 2023 Phosphor Icons, licence MIT"})
    builder.setupPost(keepGlyphNames=False)
    builder.font["cmap"].tables = [t for t in builder.font["cmap"].tables if t.format == 4 and t.platformID == 3]
    builder.save(target)
    print(f"  {target.name} : {target.stat().st_size // 1024} Ko, {len(cmap)} icônes")


def main():
    inter, phosphor, output = map(Path, sys.argv[1:4])
    output.mkdir(parents=True, exist_ok=True)
    for name, folder in WEIGHTS.items():
        build_text_font(inter / folder / f"Inter_{folder}.ttf", output / f"inter-{name}.ttf")
    build_icon_font(phosphor, output / "icons.ttf")


if __name__ == "__main__":
    main()
