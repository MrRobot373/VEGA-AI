#!/usr/bin/env python3
"""Cascade layers (@layer, Chrome 99+) are ignored by older WebViews, which then drop every Tailwind rule.
Unwrap the blocks in place (their order already matches the layer order) and drop @layer order statements."""
import re, sys

def unwrap(css: str) -> str:
    out, i, n = [], 0, len(css)
    while i < n:
        m = re.compile(r"@layer\b").search(css, i)
        if not m:
            out.append(css[i:]); break
        out.append(css[i:m.start()])
        j = m.end()
        while j < n and css[j] not in "{;":
            j += 1
        if j >= n:
            out.append(css[m.start():]); break
        if css[j] == ";":                # "@layer a, b, c;" order statement
            i = j + 1; continue
        depth, k = 1, j + 1             # "@layer name { ... }" block: keep the inside
        while k < n and depth:
            depth += {"{": 1, "}": -1}.get(css[k], 0); k += 1
        out.append(unwrap(css[j + 1:k - 1])); i = k
    return "".join(out)

for path in sys.argv[1:]:
    src = open(path, encoding="utf-8").read()
    res = unwrap(src)
    open(path, "w", encoding="utf-8").write(res)
    print(f"{path}: @layer blocks {src.count('@layer')} -> {res.count('@layer')}")
