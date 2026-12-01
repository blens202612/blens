# -*- coding: utf-8 -*-
from docx import Document
p = r"D:\code\ai-dev\blens\蓝牙透镜-技术方案与产品设计蓝图-v2.0.docx"
d = Document(p)
heads = [para.text for para in d.paragraphs if para.style.name.startswith("Heading")]
print("HEADINGS:", len(heads))
for h in heads:
    print(" -", h)
print("TABLES:", len(d.tables))
print("PARAS:", len(d.paragraphs))
# 抽查关键内容是否写入
all_text = "\n".join(x.text for x in d.paragraphs)
for kw in ["MATCH_LOST", "neverForLocation", "U/L", "FOREGROUND_SERVICE_CONNECTED_DEVICE", "蓝牙透镜"]:
    print(kw, "->", kw in all_text)
