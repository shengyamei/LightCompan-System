# -*- coding: utf-8 -*-
"""一次性脚本：把成员D「内容安全任务表」导出为文本，便于审查与入库（只读，不改原文件）。"""
import io
import openpyxl

SRC = r"C:\Users\28631\Desktop\成员D内容安全任务表（13 个工作表，可编辑）.xlsx"
DST = r"E:\LightCompan-System\docs\deliverable_d_dump.txt"

wb = openpyxl.load_workbook(SRC, data_only=True)
out = io.StringIO()
print("sheets:", wb.sheetnames)
for ws in wb.worksheets:
    print(f"- {ws.title}: rows={ws.max_row}, cols={ws.max_column}")
    out.write(f"\n===== SHEET: {ws.title} (rows={ws.max_row}, cols={ws.max_column}) =====\n")
    for row in ws.iter_rows(values_only=True):
        vals = ["" if c is None else str(c).replace("\n", " / ").strip() for c in row]
        if any(vals):
            out.write(" | ".join(vals).rstrip(" |") + "\n")

with open(DST, "w", encoding="utf-8") as f:
    f.write(out.getvalue())
print("written:", DST, len(out.getvalue()), "chars")
