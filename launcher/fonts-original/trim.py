#!/usr/bin/env python3
"""Rebuilds cleanyourtv-plus's clock and Inter fonts in app/src/main/res/font/ from the untouched originals here.

    python3 -m pip install fonttools      # once
    python3 launcher/fonts-original/trim.py

Nothing a viewer can see is removed: every character, accent and OpenType feature stays.
- TrueType hinting goes (grid-fitting for tiny text on low-resolution screens; outlines are unchanged).
- Variable clock fonts keep their weight axis over what Clock weight asks for (Thin 250 to Bold 750, within the
  font's own range and always including its default): Android 12+ applies Typeface.create's weight to the 'wght'
  axis. Axes Android never sets on its own (opsz, SOFT, WONK, SCAN, BLED) are fixed at their defaults.
  The script compares every outline and advance with the original at the default and at weights 250, 400 and 750,
  and stops if one differs.
outfit.ttf is the official launcher's font and is left as it is.
"""
import os, sys
from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer
from fontTools.pens.recordingPen import DecomposingRecordingPen

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "app", "src", "main", "res", "font")


def points(value):
    for _, args in value:
        for p in args:
            if isinstance(p, tuple) and len(p) == 2 and all(isinstance(c, (int, float)) for c in p):
                yield p


def kept_axes(font):
    """Limits for instancer: wght kept over the app's weights, every other axis pinned to its default."""
    out = {}
    for a in font["fvar"].axes:
        if a.axisTag == "wght":
            lo = max(a.minValue, min(250, a.defaultValue))
            hi = min(a.maxValue, max(750, a.defaultValue))
            out["wght"] = (lo, hi) if lo < hi else lo
        else:
            out[a.axisTag] = a.defaultValue
    return out


def locations(original):
    """The places to compare: the default, and each weight the app asks for that the font can draw."""
    if "fvar" not in original:
        return [None]
    axes = {a.axisTag: a for a in original["fvar"].axes}
    base = {t: a.defaultValue for t, a in axes.items()}
    locs = [base]
    if "wght" in axes:
        w = axes["wght"]
        for weight in (250, 400, 750):
            locs.append(dict(base, wght=max(w.minValue, min(weight, w.maxValue))))
    return locs


def same_outlines(original, trimmed):
    for loc in locations(original):
        tloc = {"wght": loc["wght"]} if loc and "wght" in loc and "fvar" in trimmed else None
        if not same_at(original.getGlyphSet(location=loc) if loc else original.getGlyphSet(),
                       trimmed.getGlyphSet(location=tloc) if tloc else trimmed.getGlyphSet(),
                       original.getBestCmap(), trimmed.getBestCmap()):
            return False
    return True


def same_at(ga, gb, ca, cb):
    if set(ca) != set(cb):
        return False
    for cp, g in ca.items():
        pa, pb = DecomposingRecordingPen(ga), DecomposingRecordingPen(gb)
        ga[g].draw(pa)
        gb[cb[cp]].draw(pb)
        if ga[g].width != gb[cb[cp]].width or [o for o, _ in pa.value] != [o for o, _ in pb.value]:
            return False
        if any(abs(p[0] - q[0]) > 0.5 or abs(p[1] - q[1]) > 0.5 for p, q in zip(points(pa.value), points(pb.value))):
            return False
    return True


def dehinted(src):
    font = TTFont(src)
    opts = subset.Options()
    opts.hinting = False
    opts.layout_features = ["*"]
    opts.name_IDs = ["*"]
    opts.name_languages = ["*"]
    opts.name_legacy = True
    opts.notdef_outline = True
    opts.legacy_kern = True
    opts.symbol_cmap = True
    s = subset.Subsetter(opts)
    s.populate(unicodes=font.getBestCmap().keys(), glyphs=font.getGlyphOrder())
    s.subset(font)
    return font


def trim(name):
    """Hinting off, unused axes pinned; falls back to hinting off only, then to the original, if an outline moves."""
    src = os.path.join(HERE, name)
    dst = os.path.join(OUT, name)
    original = TTFont(src)
    attempts = []
    if "fvar" in original:
        attempts.append(("axes trimmed", lambda: instancer.instantiateVariableFont(dehinted(src), kept_axes(original))))
    attempts.append(("hinting removed", lambda: dehinted(src)))
    for label, make in attempts:
        make().save(dst)
        if same_outlines(TTFont(src), TTFont(dst)):
            print(f"{name}: {os.path.getsize(src):,} -> {os.path.getsize(dst):,} bytes ({label})")
            return
    with open(src, "rb") as a, open(dst, "wb") as b:
        b.write(a.read())
    print(f"{name}: kept as it was (any trim changed an outline)")


if __name__ == "__main__":
    for n in sorted(f for f in os.listdir(HERE) if f.endswith(".ttf")):
        trim(n)
