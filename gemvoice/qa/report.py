"""Excel report from QaMatrixTest results.

    python3 gemvoice/qa/report.py gemvoice/build/qa/external_chatgpt.tsv [gemvoice/build/qa/external_cursor.tsv ...] [-o report.xlsx]

Sheets: Summary (pass rate by source, feature, style and language, as formulas), Failures, Bad tests (cases whose
expectation could not be checked: fix the case, not Gem), All cases.
"""
import csv, os, sys
from openpyxl import Workbook
from openpyxl.styles import Font, PatternFill, Alignment
from openpyxl.formatting.rule import CellIsRule
from openpyxl.utils import get_column_letter

args = sys.argv[1:]
out = "gem-voice-test-report.xlsx"
if "-o" in args: i = args.index("-o"); out = args[i + 1]; del args[i:i + 2]
if not args: print(__doc__); sys.exit(1)

rows = []
for p in args:
    src = os.path.basename(p).removesuffix(".tsv").removeprefix("external_")
    with open(p, encoding="utf-8") as f:
        for r in csv.DictReader(f, delimiter="\t", quoting=csv.QUOTE_NONE):
            r["source"] = src; rows.append(r)

F = "Arial"; body = Font(name=F, size=10); bold = Font(name=F, bold=True)
hf = Font(name=F, bold=True, color="FFFFFF"); hfill = PatternFill("solid", fgColor="1F2937")
green = PatternFill("solid", fgColor="DCFCE7"); red = PatternFill("solid", fgColor="FEE2E2"); amber = PatternFill("solid", fgColor="FEF3C7")
COLS = ["source", "id", "feature", "command", "style", "lang", "setup", "said", "expect", "result", "why", "intent", "kind", "screen", "reply_en", "reply_hi", "changed", "apps"]
HEAD = ["Source", "ID", "Feature", "Command", "Style", "Language", "Car setup", "What was said", "Expected", "Result", "Why", "Understood as",
        "Reply kind", "Screen", "Reply (English)", "Reply (Hindi)", "Car changes", "App actions"]
WID = [10, 8, 12, 24, 14, 10, 12, 42, 30, 9, 40, 22, 10, 12, 44, 40, 34, 22]

def table(ws, data):
    for j, h in enumerate(HEAD, 1):
        c = ws.cell(row=1, column=j, value=h); c.font = hf; c.fill = hfill
        ws.column_dimensions[get_column_letter(j)].width = WID[j - 1]
    for i, r in enumerate(data, 2):
        for j, k in enumerate(COLS, 1):
            c = ws.cell(row=i, column=j, value=r.get(k, "")); c.font = body
            c.alignment = Alignment(wrap_text=k in ("said", "why", "reply_en", "reply_hi", "changed"), vertical="top")
    n = len(data) + 1
    ws.freeze_panes = "I2"; ws.auto_filter.ref = f"A1:R{max(n, 2)}"
    ws.conditional_formatting.add(f"J2:J{max(n, 2)}", CellIsRule(operator="equal", formula=['"PASS"'], fill=green))
    ws.conditional_formatting.add(f"J2:J{max(n, 2)}", CellIsRule(operator="equal", formula=['"FAIL"'], fill=red))
    ws.conditional_formatting.add(f"J2:J{max(n, 2)}", CellIsRule(operator="equal", formula=['"BADTEST"'], fill=amber))
    return n

wb = Workbook()
sm = wb.active; sm.title = "Summary"
al = wb.create_sheet("All cases"); n = table(al, rows)
table(wb.create_sheet("Failures"), [r for r in rows if r["result"] == "FAIL"])
table(wb.create_sheet("Bad tests"), [r for r in rows if r["result"] == "BADTEST"])

sm["A1"] = "Gem voice test report"; sm["A1"].font = Font(name=F, bold=True, size=16)
sm["A2"] = "Pass rate leaves out BADTEST rows (cases whose expectation names something that doesn't exist: fix the case)."; sm["A2"].font = Font(name=F, size=9, italic=True)
R = f"'All cases'!J2:J{n}"
def block(title, col, start):
    vals = []
    for r in rows:
        if r[col] not in vals: vals.append(r[col])
    sm.cell(row=start, column=1, value=title).font = bold
    for j, h in enumerate([title, "Cases", "Pass", "Fail", "Bad test", "Pass rate"], 1):
        c = sm.cell(row=start + 1, column=j, value=h); c.font = hf; c.fill = hfill
    L = {"source": "A", "feature": "C", "style": "E", "lang": "F"}[col]
    rng = f"'All cases'!{L}2:{L}{n}"
    for k, v in enumerate(sorted(vals, key=str), start + 2):
        sm.cell(row=k, column=1, value=v or "(blank)" if col != "source" else v)
        crit = f'A{k}' if v else '""'
        sm.cell(row=k, column=2, value=f"=COUNTIF({rng},{crit})")
        sm.cell(row=k, column=3, value=f'=COUNTIFS({rng},{crit},{R},"PASS")')
        sm.cell(row=k, column=4, value=f'=COUNTIFS({rng},{crit},{R},"FAIL")')
        sm.cell(row=k, column=5, value=f'=COUNTIFS({rng},{crit},{R},"BADTEST")')
        c = sm.cell(row=k, column=6, value=f'=IFERROR(C{k}/(C{k}+D{k}),"-")'); c.number_format = "0.0%"
        for j in range(1, 7): sm.cell(row=k, column=j).font = body
    end = start + 1 + len(vals)
    sm.conditional_formatting.add(f"F{start + 2}:F{end}", CellIsRule(operator="lessThan", formula=["0.9"], fill=red))
    sm.conditional_formatting.add(f"F{start + 2}:F{end}", CellIsRule(operator="greaterThanOrEqual", formula=["0.98"], fill=green))
    return end + 2

sm["A4"] = "All cases"; sm["A4"].font = bold
sm["B4"] = f"=COUNTA('All cases'!B2:B{n})"
sm["A5"] = "Pass rate"; sm["B5"] = f'=IFERROR(COUNTIF({R},"PASS")/(COUNTIF({R},"PASS")+COUNTIF({R},"FAIL")),"-")'; sm["B5"].number_format = "0.0%"
sm["A6"] = "Bad tests (fix the case)"; sm["B6"] = f'=COUNTIF({R},"BADTEST")'
for c in ("A4", "A5", "A6", "B4", "B5", "B6"): sm[c].font = bold
row = 8
for title, col in [("Source", "source"), ("Feature", "feature"), ("Style", "style"), ("Language", "lang")]:
    row = block(title, col, row)
for j, w in enumerate([34, 10, 10, 10, 10, 11], 1): sm.column_dimensions[get_column_letter(j)].width = w
wb.save(out); print(out, len(rows), "cases")
