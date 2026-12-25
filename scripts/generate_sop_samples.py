# -*- coding: utf-8 -*-
"""Generate 10 simulated factory SOP documents in Word and PDF."""

from __future__ import annotations

import subprocess
import sys
from pathlib import Path

from docx import Document
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_LINE_SPACING
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt, RGBColor

ROOT = Path(__file__).resolve().parents[1]
OUT_DIR = ROOT / "docs" / "sop-samples"
TMP_DIR = OUT_DIR / "_tmp_docx"

NAVY = RGBColor(0x1F, 0x3A, 0x5F)
RED = RGBColor(0x8B, 0x1E, 0x1E)
GRAY = RGBColor(0x55, 0x55, 0x55)


def set_run_font(run, name_cn="宋体", name_en="Times New Roman", size=12, bold=False, color=None):
    run.bold = bold
    run.font.size = Pt(size)
    run.font.name = name_en
    if color is not None:
        run.font.color.rgb = color
    rpr = run._element.get_or_add_rPr()
    rfonts = rpr.get_or_add_rFonts()
    rfonts.set(qn("w:ascii"), name_en)
    rfonts.set(qn("w:hAnsi"), name_en)
    rfonts.set(qn("w:eastAsia"), name_cn)


def set_paragraph_format(paragraph, before=0, after=6, line=22, align=None, first_line=None):
    fmt = paragraph.paragraph_format
    fmt.space_before = Pt(before)
    fmt.space_after = Pt(after)
    fmt.line_spacing_rule = WD_LINE_SPACING.EXACTLY
    fmt.line_spacing = Pt(line)
    if align is not None:
        paragraph.alignment = align
    if first_line is not None:
        fmt.first_line_indent = Cm(first_line)


def shade_cell(cell, hex_color):
    tc = cell._tc
    tcpr = tc.get_or_add_tcPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:fill"), hex_color)
    shd.set(qn("w:val"), "clear")
    tcpr.append(shd)


def set_cell_border(cell):
    tc = cell._tc
    tcpr = tc.get_or_add_tcPr()
    tc_borders = OxmlElement("w:tcBorders")
    for edge in ("top", "left", "bottom", "right"):
        element = OxmlElement(f"w:{edge}")
        element.set(qn("w:val"), "single")
        element.set(qn("w:sz"), "4")
        element.set(qn("w:color"), "8AA0B8")
        tc_borders.append(element)
    tcpr.append(tc_borders)


def prevent_row_split(row):
    tr = row._tr
    trpr = tr.get_or_add_trPr()
    cant = OxmlElement("w:cantSplit")
    trpr.append(cant)


def add_page_number(paragraph):
    run1 = paragraph.add_run("第 ")
    set_run_font(run1, size=9, color=GRAY)
    fld_begin = OxmlElement("w:fldChar")
    fld_begin.set(qn("w:fldCharType"), "begin")
    instr = OxmlElement("w:instrText")
    instr.set(qn("xml:space"), "preserve")
    instr.text = " PAGE "
    fld_end = OxmlElement("w:fldChar")
    fld_end.set(qn("w:fldCharType"), "end")
    run = paragraph.add_run()
    run._r.append(fld_begin)
    run._r.append(instr)
    run._r.append(fld_end)
    set_run_font(run, size=9, color=GRAY)
    run2 = paragraph.add_run(" 页")
    set_run_font(run2, size=9, color=GRAY)


def configure_styles(doc):
    normal = doc.styles["Normal"]
    normal.font.name = "Times New Roman"
    normal.font.size = Pt(12)
    normal._element.rPr.rFonts.set(qn("w:eastAsia"), "宋体")
    for style_name, size, cn in (("Heading 1", 16, "黑体"), ("Heading 2", 14, "黑体"), ("Heading 3", 12, "黑体")):
        style = doc.styles[style_name]
        style.font.color.rgb = NAVY
        style.font.size = Pt(size)
        style.font.bold = True
        style.font.name = "Times New Roman"
        style._element.rPr.rFonts.set(qn("w:eastAsia"), cn)


def add_header_footer(doc, sop):
    section = doc.sections[0]
    section.page_width = Cm(21.0)
    section.page_height = Cm(29.7)
    section.left_margin = Cm(2.2)
    section.right_margin = Cm(2.2)
    section.top_margin = Cm(2.4)
    section.bottom_margin = Cm(2.2)
    section.header_distance = Cm(0.8)
    section.footer_distance = Cm(0.8)
    section.different_first_page_header_footer = False

    header = section.header
    header.is_linked_to_previous = False
    hp = header.paragraphs[0]
    hp.clear()
    set_paragraph_format(hp, before=0, after=0, line=16, align=WD_ALIGN_PARAGRAPH.LEFT)
    run = hp.add_run(f"{sop['code']}  |  {sop['title']}  |  版本 {sop['version']}  |  演示样本")
    set_run_font(run, name_cn="微软雅黑", size=9, color=NAVY)

    hp2 = header.add_paragraph()
    set_paragraph_format(hp2, before=0, after=0, line=14)
    run = hp2.add_run(f"版本号水印：{sop['code']}-{sop['version']}    受控状态：演示样本，禁止带入真实产线")
    set_run_font(run, name_cn="微软雅黑", size=8, color=GRAY)

    footer = section.footer
    footer.is_linked_to_previous = False
    fp = footer.paragraphs[0]
    fp.clear()
    set_paragraph_format(fp, before=0, after=0, line=16, align=WD_ALIGN_PARAGRAPH.CENTER)
    run = fp.add_run(f"封装一厂工艺文件  ·  {sop['code']}  ·  {sop['version']}  ·  ")
    set_run_font(run, name_cn="微软雅黑", size=9, color=GRAY)
    add_page_number(fp)


def add_text(doc, text, size=12, bold=False, align=None, first_line=None, before=0, after=6, color=None, cn="宋体"):
    p = doc.add_paragraph()
    set_paragraph_format(p, before=before, after=after, align=align, first_line=first_line)
    run = p.add_run(text)
    set_run_font(run, name_cn=cn, size=size, bold=bold, color=color)
    return p


def add_heading_cn(doc, text, level):
    p = doc.add_heading(text, level=level)
    for run in p.runs:
        set_run_font(run, name_cn="黑体", size=16 if level == 1 else 14 if level == 2 else 12, bold=True, color=NAVY)
    set_paragraph_format(p, before=12 if level == 1 else 8, after=6, line=24)
    return p


def add_clause(doc, number, text):
    p = doc.add_paragraph()
    set_paragraph_format(p, before=1, after=4, line=22)
    run = p.add_run(f"{number}  {text}")
    set_run_font(run, size=12)
    return p


def add_blank(doc):
    p = doc.add_paragraph()
    set_paragraph_format(p, before=0, after=0, line=12)
    return p


def set_table_widths(table, widths_cm):
    table.autofit = False
    table.allow_autofit = False
    tbl = table._tbl
    tbl_pr = tbl.tblPr if tbl.tblPr is not None else OxmlElement("w:tblPr")
    tbl_w = tbl_pr.find(qn("w:tblW"))
    if tbl_w is None:
        tbl_w = OxmlElement("w:tblW")
        tbl_pr.append(tbl_w)
    total = int(sum(widths_cm) * 567)
    tbl_w.set(qn("w:w"), str(total))
    tbl_w.set(qn("w:type"), "dxa")
    grid = tbl.find(qn("w:tblGrid"))
    if grid is not None:
        for child in list(grid):
            grid.remove(child)
    else:
        grid = OxmlElement("w:tblGrid")
        tbl_pr.addnext(grid)
    for width in widths_cm:
        grid_col = OxmlElement("w:gridCol")
        grid_col.set(qn("w:w"), str(int(width * 567)))
        grid.append(grid_col)
    for row in table.rows:
        for idx, cell in enumerate(row.cells):
            tc = cell._tc
            tc_pr = tc.get_or_add_tcPr()
            tc_w = tc_pr.find(qn("w:tcW"))
            if tc_w is None:
                tc_w = OxmlElement("w:tcW")
                tc_pr.append(tc_w)
            tc_w.set(qn("w:w"), str(int(widths_cm[idx] * 567)))
            tc_w.set(qn("w:type"), "dxa")


def fill_table(table, rows, header=True, widths_cm=None):
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.autofit = False
    if widths_cm:
        set_table_widths(table, widths_cm)
    for r_idx, row_data in enumerate(rows):
        row = table.rows[r_idx]
        prevent_row_split(row)
        for c_idx, value in enumerate(row_data):
            cell = row.cells[c_idx]
            cell.text = ""
            p = cell.paragraphs[0]
            set_paragraph_format(p, before=2, after=2, line=18)
            run = p.add_run(str(value))
            is_header = header and r_idx == 0
            set_run_font(run, name_cn="微软雅黑" if is_header else "宋体", size=10.5, bold=is_header, color=NAVY if is_header else None)
            set_cell_border(cell)
            if is_header:
                shade_cell(cell, "D9E4F2")
            elif r_idx % 2 == 0:
                shade_cell(cell, "F7F9FC")


def default_widths(col_count):
    usable = 16.6
    if col_count == 2:
        return [4.2, 12.4]
    if col_count == 4:
        return [2.6, 3.2, 7.6, 3.2]
    if col_count == 5:
        return [4.0, 3.2, 3.4, 2.2, 3.8]
    return [usable / col_count] * col_count


def add_table(doc, headers, data_rows, widths_cm=None):
    table = doc.add_table(rows=1 + len(data_rows), cols=len(headers))
    fill_table(table, [headers] + data_rows, widths_cm=widths_cm or default_widths(len(headers)))
    add_blank(doc)
    return table


def add_cover(doc, sop):
    add_text(doc, "封装一厂工艺文件", size=14, bold=True, align=WD_ALIGN_PARAGRAPH.CENTER, cn="黑体", color=NAVY, after=4)
    add_text(doc, "标准作业程序  SOP", size=12, align=WD_ALIGN_PARAGRAPH.CENTER, cn="微软雅黑", color=GRAY, after=10)
    add_text(doc, sop["title"], size=22, bold=True, align=WD_ALIGN_PARAGRAPH.CENTER, cn="黑体", color=NAVY, after=8)
    add_text(doc, f"文件编号：{sop['code']}", size=14, align=WD_ALIGN_PARAGRAPH.CENTER, cn="黑体", after=2)
    add_text(doc, f"版本：{sop['version']}    生效日期：{sop['effective_date']}", size=12, align=WD_ALIGN_PARAGRAPH.CENTER, after=8)
    add_text(
        doc,
        "本文件为 SOP 智能问答系统联调用演示样本。文中机台编号、程式名称和工艺参数均为模拟值，禁止作为真实生产放行依据。",
        size=10.5,
        align=WD_ALIGN_PARAGRAPH.CENTER,
        color=RED,
        after=10,
    )

    meta = [
        ["项目", "内容"],
        ["文件编号", sop["code"]],
        ["文件名称", sop["title"]],
        ["版本", sop["version"]],
        ["工序", sop["process"]],
        ["适用机台", sop["machines"]],
        ["适用程式名称", sop["recipes"]],
        ["编制", sop["author"]],
        ["审核", sop["reviewer"]],
        ["批准", sop["approver"]],
        ["密级", "内部演示"],
        ["下游关联文件", sop["related"]],
    ]
    table = doc.add_table(rows=len(meta), cols=2)
    fill_table(table, meta, header=True, widths_cm=[4.2, 12.4])
    add_blank(doc)
    add_text(doc, "修订记录", size=12, bold=True, cn="黑体", before=6)
    add_table(
        doc,
        ["版本", "日期", "修订说明", "修订人"],
        sop["revisions"],
    )


def render_sop(sop, path: Path):
    doc = Document()
    configure_styles(doc)
    add_header_footer(doc, sop)
    core = doc.core_properties
    core.title = f"{sop['code']} {sop['title']}"
    core.subject = "封装一厂标准作业程序演示样本"
    core.author = "工艺工程部"
    core.category = sop["code"]
    core.comments = f"version={sop['version']}; process={sop['process']}"

    add_cover(doc, sop)

    add_heading_cn(doc, "1 目的", 1)
    for para in sop["purpose"]:
        add_text(doc, para, first_line=0.74)

    for section in sop.get("special_sections", []):
        add_heading_cn(doc, section["title"], 1)
        add_text(doc, section["summary"], first_line=0.74)
        for idx, clause in enumerate(section["clauses"], start=1):
            add_clause(doc, f"{section['no']}.{idx}", clause)
        if section.get("table"):
            add_text(doc, section.get("table_caption", "本节工艺参数如下，作业时按表执行，不得凭记忆改写。"), size=10.5, color=GRAY)
            add_table(doc, section["table"]["headers"], section["table"]["rows"])

    add_heading_cn(doc, "2 适用范围", 1)
    for para in sop["scope"]:
        add_text(doc, para, first_line=0.74)

    add_heading_cn(doc, "3 职责", 1)
    add_table(doc, ["岗位", "职责"], sop["duties"])

    add_heading_cn(doc, "4 物料、工装与安全", 1)
    add_heading_cn(doc, "4.1 物料与工装", 2)
    for para in sop.get("materials_intro", []):
        add_text(doc, para, first_line=0.74)
    for idx, item in enumerate(sop["materials"], start=1):
        add_clause(doc, f"4.1.{idx}", item)
    add_heading_cn(doc, "4.2 安全注意事项", 2)
    for para in sop.get("safety_intro", []):
        add_text(doc, para, first_line=0.74)
    for idx, item in enumerate(sop["safety"], start=1):
        add_clause(doc, f"4.2.{idx}", item)

    add_heading_cn(doc, f"5 {sop['process']}", 1)
    add_text(doc, sop["process_intro"], first_line=0.74)
    for step in sop["steps"]:
        add_heading_cn(doc, step["title"], 2)
        add_text(doc, step["summary"], first_line=0.74)
        for para in step.get("details", []):
            add_text(doc, para, first_line=0.74)
        for idx, clause in enumerate(step["clauses"], start=1):
            add_clause(doc, f"{step['no']}.{idx}", clause)
        if step.get("table"):
            add_text(doc, step.get("table_caption", "本步骤工艺参数如下，作业时按表执行，不得凭记忆改写。"), size=10.5, color=GRAY)
            add_table(doc, step["table"]["headers"], step["table"]["rows"])

    add_heading_cn(doc, "6 工艺参数汇总", 1)
    add_text(doc, "下表为本章参数的检索汇总。回答参数类问题时，以本表及第5章步骤中的原文数值为准。", first_line=0.74)
    add_table(doc, ["参数名", "标准值", "允许范围", "单位", "适用对象"], sop["param_summary"])

    add_heading_cn(doc, "7 异常处理", 1)
    for idx, item in enumerate(sop["exceptions"], start=1):
        add_clause(doc, f"7.{idx}", item)

    add_heading_cn(doc, "8 记录与流转", 1)
    for idx, item in enumerate(sop["records"], start=1):
        add_clause(doc, f"8.{idx}", item)

    add_heading_cn(doc, "9 相关文件", 1)
    for idx, item in enumerate(sop["references"], start=1):
        add_clause(doc, f"9.{idx}", item)

    add_heading_cn(doc, "10 附录 术语与章节索引", 1)
    add_text(doc, "本附录给出正式术语，便于按文件编号、机台编号、程式名称和章节号定位原文。", first_line=0.74)
    add_table(doc, ["术语", "含义", "出现章节"], sop["glossary"])
    add_text(doc, f"文件结束。来源标识：{sop['code']} {sop['version']}。", size=10.5, color=GRAY, align=WD_ALIGN_PARAGRAPH.RIGHT)

    path.parent.mkdir(parents=True, exist_ok=True)
    doc.save(path)


PROCESS_EXPAND = {
    "SOP-RC-001": {
        "focus": "程式名称、机台编号和关键参数必须与受控清单一致",
        "check": "工单、机台编号、程式名称和参数卡",
        "stop": "名称不符、参数超范围或未审核下载",
    },
    "SOP-WB-003": {
        "focus": "焊接温度、超声功率和键合时间必须按原文执行",
        "check": "机台编号、程式名称、焊接温度实测值和首件外观",
        "stop": "温度超上限、连续虚焊或程式与机台不匹配",
    },
    "SOP-DA-004": {
        "focus": "点胶量、贴片压力和位置公差必须按参数表执行",
        "check": "胶点形状、贴片位置、固化温度和首件旋转角",
        "stop": "胶点异常、位置超差或固化温度偏离",
    },
    "SOP-DC-002": {
        "focus": "刀片参数、进给速度和崩边宽度必须按原文执行",
        "check": "来料厚度、对刀结果、崩边和清洗效果",
        "stop": "刀片破裂、崩边超标或来料厚度不符",
    },
    "SOP-MK-001": {
        "focus": "打标内容、模板版本和激光参数必须与工单一致",
        "check": "字符内容、打标位置、激光功率和首件照片",
        "stop": "漏打、重影、内容错误或抽排故障",
    },
    "SOP-UF-002": {
        "focus": "底部填充胶回温、针头高度和单颗胶量必须按原文执行",
        "check": "胶材批号、预热温度、对边胶线和溢胶宽度",
        "stop": "填充不足、胶量超差或胶材超过使用时限",
    },
    "SOP-ET-001": {
        "focus": "机台编号 PVD001 和刻蚀参数必须原样使用",
        "check": "腔体压力、射频功率、气体流量和首片刻蚀深度",
        "stop": "真空不足、功率偏离、深度超差或误调用程式",
    },
    "SOP-MD-005": {
        "focus": "模温、注塑压力和后固化时间必须按原文执行",
        "check": "键合等待时间、模温、首模充填和冲线情况",
        "stop": "超时未塑封、模温偏离、冲线或未充填",
    },
    "SOP-JS-003": {
        "focus": "减薄后厚度必须以 §2.1 五点测量值为准",
        "check": "来料厚度、砂轮状态、五点厚度和片内极差",
        "stop": "厚度超差、§2.1 未双人签字或砂轮破损",
    },
    "SOP-FT-006": {
        "focus": "测试程式名称、金样结果和良率下限必须按原文执行",
        "check": "打标内容、程式名称、金样、良率和数量平衡",
        "stop": "金样失败、良率低于下限、错混批或数量不平衡",
    },
}


def char_count(text):
    return len(text or "")


def expand_clause(sop, section_no, clause, long_step=False):
    meta = PROCESS_EXPAND[sop["code"]]
    core = clause.rstrip("。；; ")
    extra = (
        f"执行本条时，操作员先核对本工序要求的{meta['check']}，确认无误后再动手。"
        f"{meta['focus']}。记录必须写原文数值和完整编号，不得改成口头简称或约数。"
        f"做完后由本人在记录表勾选完成，涉及关键参数的还须第二人复核。"
        f"若出现{meta['stop']}，立即停止当前步骤，隔离在制品并报告值班工程师，不得自行放宽标准后继续生产。"
        f"本条未完成或记录不全时，不得进入下一小步骤。"
    )
    text = f"{core}。{extra}"
    if not long_step:
        return text
    long_tail = (
        f"本小步骤按“准备—执行—复核—记录—交接”连续做完，中途离开机台前必须把当前状态写在记录表上。"
        f"准备阶段再次确认机台编号 {sop['machines']}、程式名称 {sop['recipes']}、文件编号 {sop['code']} 和版本 {sop['version']}，"
        f"并核对本节标题对应的作业条件已经满足。执行阶段只按本节原文和参数表操作，禁止套用其他机台或其他文件的数值。"
        f"复核阶段对照{meta['check']}逐项检查，发现一项不符就整步重做。记录阶段写清工单号、实测值、判定结果、操作员和复核人。"
        f"交接阶段确认下一工序需要的标识、数量和放行签字齐全。上述任一环节缺失，本小步骤视为未完成。"
        f"夜班、交接班和设备刚维修后的第一批，也按同样长度的核对动作执行，不得因为赶产量缩短描述中的任何检查。"
        f"若现场条件与本节文字不一致，以受控原文为准，并通知工艺工程师评估后再决定是否继续。"
    )
    text = text + long_tail
    while char_count(text) < 420:
        text += "复核时把本节已完成动作再口述一遍，确认没有漏项。"
    return text


def enrich_sop(sop):
    meta = PROCESS_EXPAND[sop["code"]]
    sop["materials_intro"] = [
        (
            f"本节规定 {sop['code']} 上机前必须备齐的物料与工装。领用时核对文件编号、版本 {sop['version']}、"
            f"机台编号和程式名称，缺一项不得开始第5章作业。"
        ),
        f"物料状态要能支撑后续二级步骤连续执行。{meta['focus']}。发现过期、破损或标识不清的物料，立即隔离并更换。",
    ]
    sop["safety_intro"] = [
        f"本节安全要求覆盖 {sop['process']} 的全部二级步骤。未完成安全确认，不得开机、不得送料、不得下载程式。",
        f"出现{meta['stop']}这类情况时，先保证人身和设备安全，再按第7章处置。安全条款与工艺条款同时生效。",
    ]
    sop["materials"] = [
        expand_clause(sop, "4.1", item, long_step=(idx == 0))
        for idx, item in enumerate(sop["materials"])
    ]
    sop["safety"] = [
        expand_clause(sop, "4.2", item, long_step=(idx == 0))
        for idx, item in enumerate(sop["safety"])
    ]
    for step in sop["steps"]:
        step["summary"] = (
            f"{step['summary'].rstrip('。')}。"
            f"本二级标题下的正文要一次看完再操作，先读完作业说明，再按小步骤编号逐条执行。"
            f"{meta['focus']}。本节做完并记录后，才能进入下一节。"
        )
        step["details"] = [
            (
                f"{step['title']}开始前，操作员站在机台正面，核对工单、流程卡和机台当前状态。"
                f"确认适用机台为 {sop['machines']}，计划调用程式为 {sop['recipes']}。"
                f"若机台正在生产其他产品，先完成清线和记录，不得直接覆盖当前程式。"
            ),
            (
                f"{step['title']}执行过程中，把本节小步骤当作不可跳过的检查单。"
                f"每做完一条，就在记录表对应栏填写实测值或“已完成”。"
                f"需要参数的，按本节参数表或第6章汇总表原文填写；需要判定的，写合格或不合格及原因。"
                f"本节结束后，值班工程师按{meta['check']}抽查，抽查不通过则退回本步骤重做。"
            ),
        ]
        new_clauses = []
        for idx, clause in enumerate(step["clauses"]):
            # 每个二级步骤至少把第 1 条写成超过 400 字的长步骤，便于验证子块二次切分。
            new_clauses.append(expand_clause(sop, step["no"], clause, long_step=(idx == 0)))
        step["clauses"] = new_clauses
    for section in sop.get("special_sections", []):
        section["summary"] = (
            f"{section['summary'].rstrip('。')}。"
            f"本节是后续工序引用的放行依据，测量、复核和签字都要写进同一份记录。"
        )
        section["clauses"] = [
            expand_clause(sop, section["no"], clause, long_step=(idx == 0))
            for idx, clause in enumerate(section["clauses"])
        ]
    sop["revisions"] = list(sop["revisions"]) + [
        ["2026v3", "2026-12-26", "加长二级标题下作业说明，部分小步骤超过400字", "工艺工程"],
    ]
    return sop


def sop_docs():
    common_rev = lambda code: [
        ["2026v1", "2026-03-12", "首次发布演示样本", "工艺工程"],
        ["2026v2", "2026-07-08", "补充参数表和异常处理", "工艺工程"],
        ["2026v3", "2026-11-20", "按现行程式名称修订参数", "工艺工程"],
    ]
    return [
        {
            "code": "SOP-RC-001",
            "title": "机台程式建立与参数设置规则",
            "version": "2026v3",
            "effective_date": "2026-11-21",
            "process": "程式建立与参数设置",
            "machines": "WB-08、WB-12、DA-03、PVD001、UF-02",
            "recipes": "按产品族命名，见第5.2节",
            "author": "工艺工程师 陈立",
            "reviewer": "工艺主管 刘倩",
            "approver": "制造经理 赵衡",
            "related": "SOP-WB-003、SOP-ET-001、SOP-UF-002",
            "revisions": common_rev("SOP-RC-001"),
            "format": "docx",
            "purpose": [
                "本文件规定封装一厂机台程式建立规则和参数设置规则，保证操作员按统一方法建立程式、录入参数并完成审核下载。",
                "程式名称、机台编号和关键参数必须与受控清单一致。口头改参数、复制未审核程式投入生产，均按严重违规处理。",
            ],
            "scope": [
                "适用于封装一厂键合、贴装、刻蚀、底部填充等机台的程式新建、复制、修订、参数设置和首件放行。",
                "本文件回答“如何建立程式”“参数怎么设置”“参数设置注意事项”和“程式建立规则”这类作业问题。具体工序动作仍以对应工序 SOP 为准。",
            ],
            "duties": [
                ["操作员", "按本文件建立或调用程式，不得擅自改受控参数。"],
                ["值班工程师", "审核程式名称、机台编号和关键参数，完成首件确认。"],
                ["工艺工程师", "维护程式命名规则、参数上下限和版本。"],
            ],
            "materials": [
                "机台控制计算机、条码枪、受控程式清单、当班工单和首件检验记录表。",
                "工艺参数卡必须为当前生效版本。发现纸质旧版参数卡，立即停用并交工艺工程师回收。",
            ],
            "safety": [
                "建立程式前确认机台处于待机或工程模式，禁止在自动运行中覆盖当前生产程式。",
                "参数设置完成后先做空跑或首件，未完成首件确认不得批量生产。",
                "涉及高温、高压、真空和化学品的机台，设置参数时同步确认安全联锁有效。",
            ],
            "process_intro": "程式建立按“核对工单—命名程式—录入参数—审核下载—首件放行”执行。每一步做完并记录后，才能进入下一步。",
            "steps": [
                {
                    "no": "5.1",
                    "title": "5.1 建立程式前的准备",
                    "summary": "开始建立程式前，先把工单、机台和受控清单核对清楚，避免把别的产品程式误建到当前机台。",
                    "clauses": [
                        "核对工单上的产品型号、封装形式、机台编号和计划程式名称，四项全部一致后才能登录机台控制系统。",
                        "确认当前机台编号。键合使用 WB-08 或 WB-12，贴装使用 DA-03，刻蚀使用 PVD001，底部填充使用 UF-02。机台编号必须原样录入，不得简写。",
                        "打开受控程式清单，确认目标程式名称尚未被占用；若为修订，确认旧版本已停用。",
                        "准备当班空白程式建立记录表，记录建立人、时间和工单号。",
                    ],
                },
                {
                    "no": "5.2",
                    "title": "5.2 程式建立规则",
                    "summary": "如何建立程式按固定命名和审批路径执行。程式名称是后续检索和防错的精确标识，必须完整填写。",
                    "clauses": [
                        "程式名称命名规则为：工序代码-机台编号-产品族-版本。示例：键合程式名称为 WB-WB08-QFN48-V3，刻蚀程式名称为 ET-PVD001-QFN-V2，底部填充程式名称为 UF-UF02-QFN48-V1。",
                        "新建程式时选择“新建”，不得直接覆盖正在生产的程式。复制程式只允许从同机台、同产品族的已批准程式复制。",
                        "程式说明栏填写产品型号、适用机台编号和关键尺寸，禁止只写简称或口语名称。",
                        "程式建立完成后状态为“待审核”。未审核程式不得下载到生产模式。",
                        "审核通过后，由值班工程师执行下载，并在记录表上签署程式名称、机台编号和版本。",
                    ],
                    "table": {
                        "headers": ["参数名", "标准值", "单位", "说明"],
                        "rows": [
                            ["程式名称长度", "12～32", "字符", "必须含工序代码、机台编号和版本"],
                            ["版本号格式", "V+数字", "无", "与 SOP 版本分开管理"],
                            ["下载前状态", "已审核", "无", "待审核程式禁止下载"],
                        ],
                    },
                    "table_caption": "程式建立相关控制参数如下。",
                },
                {
                    "no": "5.3",
                    "title": "5.3 参数设置规则",
                    "summary": "参数怎么设置，以对应工序 SOP 的参数表为唯一依据。本步骤规定录入顺序、单位和复核方法。",
                    "clauses": [
                        "先设置安全相关参数，再设置工艺参数。温度、压力、时间、功率必须带单位录入。",
                        "参数值按原文录入。例如键合工序焊接温度标准值为 260±5℃，不得写成“大约 260℃”或“260 度左右”。",
                        "同一参数在不同机台可能不同。WB-08 焊接温度按 SOP-WB-003 执行，WB-12 焊接温度按该文件中 WB-12 专表执行，禁止互相套用。",
                        "每录入一组参数，由第二人按参数卡复核。复核不一致时停止下载，重新核对原文。",
                        "参数设置完成后保存，系统生成参数快照。快照编号写入程式建立记录表。",
                    ],
                },
                {
                    "no": "5.4",
                    "title": "5.4 参数设置注意事项",
                    "summary": "参数设置注意事项用于防止错机台、错单位、错版本和未审核下载。",
                    "clauses": [
                        "禁止凭经验把温度上调或下调。需要变更时，必须取得工艺工程师书面变更，并更新程式版本。",
                        "注意区分标准值、上限值和下限值。例如焊接温度上限值以 SOP-WB-003 原文为准，不得用标准值替代上限值。",
                        "机台编号、程式名称属于精确标识，复制粘贴后必须再目视核对一遍。",
                        "发现参数卡、SOP 原文和机台当前值三者不一致时，立即停机并报告值班工程师。",
                        "夜班同样执行双人复核，不得因人手不足省略。",
                    ],
                },
                {
                    "no": "5.5",
                    "title": "5.5 首件确认与放行",
                    "summary": "程式下载后必须完成首件确认。首件不合格时，程式退回待审核，不得继续生产。",
                    "clauses": [
                        "接上一步参数复核结果，确认无误后下载程式，切换到工程模式制作 3 颗首件。",
                        "首件按对应工序 SOP 检验。键合首件检查焊点外观和拉力，刻蚀首件检查刻蚀深度，底部填充首件检查胶量覆盖。",
                        "首件合格后，值班工程师在记录表签署“同意量产”，操作员方可切换自动模式。",
                        "首件不合格时记录实测值，通知工艺工程师，禁止自行放宽标准。",
                    ],
                },
            ],
            "param_summary": [
                ["程式名称规则", "工序代码-机台编号-产品族-版本", "按命名规则", "无", "全部机台"],
                ["WB-08 键合程式名称", "WB-WB08-QFN48-V3", "与清单一致", "无", "WB-08"],
                ["PVD001 刻蚀程式名称", "ET-PVD001-QFN-V2", "与清单一致", "无", "PVD001"],
                ["UF-02 底部填充程式名称", "UF-UF02-QFN48-V1", "与清单一致", "无", "UF-02"],
                ["下载前状态", "已审核", "仅已审核可下载", "无", "全部机台"],
                ["首件数量", "3", "不得少于 3", "颗", "全部机台"],
            ],
            "exceptions": [
                "程式名称与工单不一致：停止建立，重新按第5.2节命名，不得临时改简称。",
                "参数超出允许范围：系统应拒绝保存；若机台未拦截，操作员也必须停止并报告。",
                "误下载未审核程式：立即切回待机，隔离已产出在制品，通知值班工程师。",
                "机台编号选错：不得在错误机台上继续改参数，应退出后按正确机台重新建立。",
            ],
            "records": [
                "每建立或修订一个程式，填写《程式建立记录表》，保存期限不少于 2 年。",
                "记录内容包括工单号、机台编号、程式名称、版本、参数快照编号、首件结果和签署人。",
                "本工序完成后，按产品路线转入对应工序 SOP。键合前准备见 SOP-WB-003，刻蚀见 SOP-ET-001。",
            ],
            "references": [
                "SOP-WB-003 金线键合作业，版本 2026v3。",
                "SOP-ET-001 PVD001机台刻蚀作业，版本 2026v3。",
                "SOP-UF-002 底部填充胶涂覆操作，版本 2026v3。",
                "SOP-DA-004 芯片贴装作业，版本 2026v3。",
            ],
            "glossary": [
                ["程式", "机台执行某一产品加工的受控程序", "5.2"],
                ["程式名称", "程式的唯一精确标识", "5.2"],
                ["参数设置", "按 SOP 原文录入温度、压力、时间等", "5.3"],
                ["首件", "量产前用于确认程式和参数的样品", "5.5"],
            ],
        },
        {
            "code": "SOP-WB-003",
            "title": "金线键合作业",
            "version": "2026v3",
            "effective_date": "2026-11-21",
            "process": "金线键合",
            "machines": "WB-08、WB-12",
            "recipes": "WB-WB08-QFN48-V3、WB-WB12-QFN48-V2",
            "author": "工艺工程师 陈立",
            "reviewer": "工艺主管 刘倩",
            "approver": "制造经理 赵衡",
            "related": "SOP-DA-004、SOP-MD-005",
            "revisions": common_rev("SOP-WB-003"),
            "format": "docx",
            "purpose": [
                "本文件规定金线键合的作业方法、焊接温度和检验要求，保证焊点连接可靠。",
                "焊接温度、超声功率和键合时间必须按本文件原文执行。温度偏差可能导致虚焊或芯片损伤。",
            ],
            "scope": [
                "适用于封装一厂 WB-08、WB-12 机台的 QFN48 产品金线键合。",
                "上游工序为 SOP-DA-004 芯片贴装，下游工序为 SOP-MD-005 塑封成型。",
            ],
            "duties": [
                ["键合操作员", "按步骤完成焊接前准备、温度确认、键合和自检。"],
                ["值班工程师", "确认焊接温度、程式名称和首件结果。"],
                ["工艺工程师", "维护焊接温度窗口和异常处置标准。"],
            ],
            "materials": [
                "金线、劈刀、框架或基板、离子风机、拉力计和外观显微镜。",
                "WB-08 使用程式名称 WB-WB08-QFN48-V3；WB-12 使用程式名称 WB-WB12-QFN48-V2。",
            ],
            "safety": [
                "加热台工作时禁止徒手触碰。待温度降到 50℃ 以下再清理轨道。",
                "更换劈刀前关闭超声和加热，确认气压为零。",
                "发现火花、异响或温控报警立即按下急停。",
            ],
            "process_intro": "金线键合按焊接前准备、焊接温度设置、键合操作、过程检验和完工流转执行。关键参数必须原文摘录，不得估算。",
            "steps": [
                {
                    "no": "5.1",
                    "title": "5.1 焊接前准备",
                    "summary": "焊接前准备只解决来料、工装和机台状态，不包含焊接温度设定。温度设定在第5.2节执行。",
                    "clauses": [
                        "核对工单、框架批次和芯片贴装完成标识，确认上游 SOP-DA-004 已放行。",
                        "检查金线型号、劈刀编号和线夹张力，劈刀寿命达到上限时必须更换。",
                        "清洁加热台和轨道，确认无残留胶渣、金线碎屑和异物。",
                        "打开离子风机，确认风速正常。检查机台急停、安全门和真空吸附有效。",
                        "调出对应程式名称。WB-08 调出 WB-WB08-QFN48-V3，WB-12 调出 WB-WB12-QFN48-V2。程式名称不符时停止作业。",
                        "焊接前准备完成后，在记录表勾选“准备完成”，然后进入焊接温度设置。",
                    ],
                },
                {
                    "no": "5.2",
                    "title": "5.2 焊接温度设置",
                    "summary": "本节给出焊接温度设多少、焊接温度上限值是多少。不同机台参数不同，必须按机台编号选用。",
                    "clauses": [
                        "WB-08 机台焊接温度标准值为 260±5℃，单位为摄氏度。作业时加热台实测温度必须落在 255℃ 至 265℃ 之间。",
                        "WB-08 机台焊接温度上限值为 265℃，下限值为 255℃。超过上限值立即停机，不得继续键合。",
                        "WB-12 机台焊接温度标准值为 255±5℃，焊接温度上限值为 260℃，下限值为 250℃。WB-12 不得套用 WB-08 的 260±5℃。",
                        "温度到达设定值后保温 10 分钟，再用表面温度计复核一点。复核值与设定值偏差超过 3℃ 时重新校准。",
                        "禁止把焊接温度写成“大约 260℃”。记录时必须写原文，例如“WB-08 焊接温度 260±5℃”。",
                        "温度确认合格后，值班工程师在记录表签署，方可开始键合。",
                    ],
                    "table": {
                        "headers": ["参数名", "标准值", "允许范围", "单位", "适用机台"],
                        "rows": [
                            ["焊接温度", "260±5", "255～265", "℃", "WB-08"],
                            ["焊接温度上限值", "265", "不得高于 265", "℃", "WB-08"],
                            ["焊接温度", "255±5", "250～260", "℃", "WB-12"],
                            ["焊接温度上限值", "260", "不得高于 260", "℃", "WB-12"],
                            ["到温保温时间", "10", "10～15", "分钟", "WB-08 / WB-12"],
                        ],
                    },
                    "table_caption": "焊接温度参数表。回答“焊接温度设多少”时，以本表原文为准。",
                },
                {
                    "no": "5.3",
                    "title": "5.3 金线键合操作",
                    "summary": "温度合格后执行键合。操作中持续观察焊点外观和机台报警。",
                    "clauses": [
                        "接上一步温度确认结果，装载框架，确认轨道定位和真空吸附正常后启动自动键合。",
                        "首件先键合 3 颗。检查第一焊点、第二焊点和线弧高度，全部合格再批量生产。",
                        "WB-08 超声功率标准值为 85±5，键合时间标准值为 12±2 ms，键合压力标准值为 30±3 gf。",
                        "生产中每 30 分钟巡检一次焊点外观。发现虚焊、塌线、偏球立即停机。",
                        "更换金线或劈刀后，必须重新做首件，不得直接恢复批量。",
                    ],
                    "table": {
                        "headers": ["参数名", "标准值", "允许范围", "单位", "适用机台"],
                        "rows": [
                            ["超声功率", "85±5", "80～90", "无", "WB-08"],
                            ["键合时间", "12±2", "10～14", "ms", "WB-08"],
                            ["键合压力", "30±3", "27～33", "gf", "WB-08"],
                            ["线弧高度", "180±20", "160～200", "μm", "QFN48"],
                        ],
                    },
                },
                {
                    "no": "5.4",
                    "title": "5.4 过程检验",
                    "summary": "过程检验确认键合质量，不合格品隔离，不得流入塑封。",
                    "clauses": [
                        "每班至少做一次拉力测试。金线拉力标准值为不低于 6 gf。",
                        "外观检验检查漏焊、球偏、线伤和污染。抽检比例为每料盒 5 颗。",
                        "拉力或外观不合格时，该料盒整批隔离，通知值班工程师。",
                        "检验结果填写《键合过程检验记录》，记录机台编号、程式名称和焊接温度实测值。",
                    ],
                },
                {
                    "no": "5.5",
                    "title": "5.5 完工与流转",
                    "summary": "键合完成后清理机台，产品转入塑封。做完金线键合接下来做塑封成型，见 SOP-MD-005。",
                    "clauses": [
                        "当班结束前清洁加热台，关闭离子风机，加热台进入降温。",
                        "在流程卡上填写完成数量、不良数量、机台编号 WB-08 或 WB-12、程式名称和焊接温度。",
                        "合格品随流程卡移交塑封工序。塑封作业按 SOP-MD-005 执行，键合完成后 4 小时内应完成塑封投料。",
                        "未完成检验的产品不得移交。",
                    ],
                },
            ],
            "param_summary": [
                ["焊接温度", "260±5", "255～265", "℃", "WB-08"],
                ["焊接温度上限值", "265", "≤265", "℃", "WB-08"],
                ["焊接温度", "255±5", "250～260", "℃", "WB-12"],
                ["焊接温度上限值", "260", "≤260", "℃", "WB-12"],
                ["金线拉力", "≥6", "不低于 6", "gf", "QFN48"],
                ["键合后至塑封投料时限", "4", "不超过 4", "小时", "与 SOP-MD-005 衔接"],
            ],
            "exceptions": [
                "焊接温度超过上限值：立即停机，隔离当批产品，待温度回到窗口并重新首件。",
                "连续两颗虚焊：停止自动运行，检查劈刀、金线和温度，未查明原因不得继续。",
                "程式名称与机台不匹配：退出当前程式，按第5.1节重新调用。",
                "拉力低于 6 gf：整批隔离，禁止流入 SOP-MD-005。",
            ],
            "records": [
                "填写《金线键合生产记录》和《键合过程检验记录》。",
                "记录必须包含机台编号、程式名称、焊接温度实测值、首件结果和检验人。",
                "记录保存不少于 2 年。",
            ],
            "references": [
                "SOP-RC-001 机台程式建立与参数设置规则。",
                "SOP-DA-004 芯片贴装作业。",
                "SOP-MD-005 塑封成型作业。",
            ],
            "glossary": [
                ["焊接温度", "键合加热台工作温度", "5.2"],
                ["焊接温度上限值", "允许达到的最高加热温度", "5.2"],
                ["焊接前准备", "来料、工装和机台状态确认，不含温度设定", "5.1"],
                ["程式名称", "机台调用的受控程序名", "5.1"],
            ],
        },
        {
            "code": "SOP-DA-004",
            "title": "芯片贴装作业",
            "version": "2026v3",
            "effective_date": "2026-11-21",
            "process": "芯片贴装",
            "machines": "DA-03",
            "recipes": "DA-DA03-QFN48-V4",
            "author": "工艺工程师 周宁",
            "reviewer": "工艺主管 刘倩",
            "approver": "制造经理 赵衡",
            "related": "SOP-DC-002、SOP-WB-003",
            "revisions": common_rev("SOP-DA-004"),
            "format": "docx",
            "purpose": [
                "本文件规定 DA-03 机台芯片贴装的作业步骤、点胶参数和贴片精度要求。",
                "贴装位置偏移或胶量失控会影响后续金线键合和可靠性。",
            ],
            "scope": [
                "适用于封装一厂 DA-03 机台 QFN48 产品芯片贴装。",
                "上游工序为 SOP-DC-002 晶圆切割，下游工序为 SOP-WB-003 金线键合。",
            ],
            "duties": [
                ["贴装操作员", "完成上料、点胶、贴片、固化和自检。"],
                ["值班工程师", "确认程式名称 DA-DA03-QFN48-V4 和首件精度。"],
                ["工艺工程师", "维护胶量、贴片压力和位置公差。"],
            ],
            "materials": [
                "切割后晶圆、框架、导电银胶、点胶针头和吸嘴。",
                "银胶使用前确认回温完成，超时银胶禁止上机。",
            ],
            "safety": [
                "更换针头前关闭点胶气压。银胶接触皮肤后立即用规定清洗剂清理。",
                "固化炉工作时不得打开炉门。取料前确认炉温降到安全温度。",
            ],
            "process_intro": "芯片贴装按来料确认、银胶准备、点胶贴片、固化和流转执行。",
            "steps": [
                {
                    "no": "5.1",
                    "title": "5.1 来料与机台确认",
                    "summary": "贴装开始前确认切割来料和 DA-03 机台状态。",
                    "clauses": [
                        "核对晶圆批次、框架批次和工单，确认 SOP-DC-002 切割检验已放行。",
                        "确认机台编号为 DA-03，调出程式名称 DA-DA03-QFN48-V4。",
                        "检查吸嘴、顶针和轨道，确认无堵塞、无裂纹。",
                        "确认离子风机和真空值正常后，方可上料。",
                    ],
                },
                {
                    "no": "5.2",
                    "title": "5.2 银胶准备与点胶",
                    "summary": "点胶量和点胶位置决定贴装质量，必须按参数表执行。",
                    "clauses": [
                        "银胶回温时间标准值为 60 分钟，回温环境温度为 23±2℃。",
                        "点胶气压标准值为 0.25±0.03 MPa，点胶时间标准值为 80±10 ms。",
                        "每点一基板检查一次胶点形状，胶点应居中，不得拉丝或溢出焊盘。",
                        "连续 3 个胶点异常时停机，更换针头并重新首件。",
                    ],
                    "table": {
                        "headers": ["参数名", "标准值", "允许范围", "单位", "适用机台"],
                        "rows": [
                            ["银胶回温时间", "60", "60～90", "分钟", "DA-03"],
                            ["点胶气压", "0.25±0.03", "0.22～0.28", "MPa", "DA-03"],
                            ["点胶时间", "80±10", "70～90", "ms", "DA-03"],
                            ["胶点直径", "0.45±0.05", "0.40～0.50", "mm", "QFN48"],
                        ],
                    },
                },
                {
                    "no": "5.3",
                    "title": "5.3 芯片贴装",
                    "summary": "点胶完成后立即贴片，控制贴片压力和位置精度。",
                    "clauses": [
                        "接上一步点胶结果，确认胶点合格后拾取芯片并贴装到框架焊盘。",
                        "贴片压力标准值为 1.2±0.2 N，贴片位置公差为 ±50 μm。",
                        "首件 3 颗用显微镜检查旋转角和溢胶。旋转角不得超过 2°。",
                        "贴装过程中禁止打开安全门。发生吸晶失败时按机台提示复位，连续失败 3 次停机。",
                    ],
                },
                {
                    "no": "5.4",
                    "title": "5.4 固化",
                    "summary": "贴装后的产品进入固化，固化不足不得转入键合。",
                    "clauses": [
                        "固化温度标准值为 175±5℃，固化时间标准值为 60±5 分钟。",
                        "进炉前清点数量，出炉后核对数量，防止混料。",
                        "固化完成后冷却至室温，再检查芯片剪切强度抽测。",
                        "剪切强度低于标准时整批隔离，不得移交 SOP-WB-003。",
                    ],
                    "table": {
                        "headers": ["参数名", "标准值", "允许范围", "单位", "适用对象"],
                        "rows": [
                            ["固化温度", "175±5", "170～180", "℃", "银胶固化"],
                            ["固化时间", "60±5", "55～65", "分钟", "银胶固化"],
                            ["贴片位置公差", "±50", "不超过 ±50", "μm", "QFN48"],
                        ],
                    },
                },
                {
                    "no": "5.5",
                    "title": "5.5 完工与流转",
                    "summary": "做完芯片贴装接下来做金线键合，见 SOP-WB-003。",
                    "clauses": [
                        "填写流程卡，记录机台编号 DA-03、程式名称 DA-DA03-QFN48-V4、点胶参数和固化炉号。",
                        "合格品移交键合工序。键合作业按 SOP-WB-003 执行。",
                        "清理点胶系统和轨道，剩余银胶按规定回存。",
                    ],
                },
            ],
            "param_summary": [
                ["点胶气压", "0.25±0.03", "0.22～0.28", "MPa", "DA-03"],
                ["贴片压力", "1.2±0.2", "1.0～1.4", "N", "DA-03"],
                ["固化温度", "175±5", "170～180", "℃", "银胶固化"],
                ["固化时间", "60±5", "55～65", "分钟", "银胶固化"],
                ["贴片位置公差", "±50", "不超过 ±50", "μm", "QFN48"],
            ],
            "exceptions": [
                "胶点拉丝或溢出：停机清洁针头，重新首件。",
                "贴片位置超差：隔离已贴产品，校准视觉系统后再生产。",
                "固化温度偏离 175±5℃：该炉产品隔离，通知工艺工程师评估。",
            ],
            "records": [
                "填写《芯片贴装生产记录》，包含机台编号、程式名称、胶量和首件结果。",
                "固化炉温曲线随批保存。",
            ],
            "references": [
                "SOP-DC-002 晶圆切割作业。",
                "SOP-WB-003 金线键合作业。",
                "SOP-RC-001 机台程式建立与参数设置规则。",
            ],
            "glossary": [
                ["银胶", "芯片贴装用导电胶", "5.2"],
                ["程式名称", "DA-DA03-QFN48-V4", "5.1"],
                ["固化", "使银胶达到规定强度的加热过程", "5.4"],
            ],
        },
        {
            "code": "SOP-DC-002",
            "title": "晶圆切割作业",
            "version": "2026v3",
            "effective_date": "2026-11-21",
            "process": "晶圆切割",
            "machines": "DC-05",
            "recipes": "DC-DC05-QFN48-V2",
            "author": "工艺工程师 周宁",
            "reviewer": "工艺主管 刘倩",
            "approver": "制造经理 赵衡",
            "related": "SOP-JS-003、SOP-DA-004",
            "revisions": common_rev("SOP-DC-002"),
            "format": "docx",
            "purpose": [
                "本文件规定 DC-05 机台晶圆切割的作业步骤、刀片参数和清洗要求。",
                "切割崩边超标会造成后续贴装和键合失效。",
            ],
            "scope": [
                "适用于封装一厂 DC-05 机台减薄后晶圆的切割。",
                "上游工序为 SOP-JS-003 晶圆减薄，下游工序为 SOP-DA-004 芯片贴装。",
            ],
            "duties": [
                ["切割操作员", "完成贴膜、对刀、切割、清洗和检验。"],
                ["值班工程师", "确认刀片型号、程式名称和首件崩边。"],
                ["工艺工程师", "维护进给速度、主轴转速和切割深度。"],
            ],
            "materials": [
                "减薄后晶圆、切割膜、刀片、去离子水和清洗架。",
                "刀片型号必须与程式名称 DC-DC05-QFN48-V2 匹配。",
            ],
            "safety": [
                "更换刀片前停主轴，确认转速为零。",
                "切割进行中禁止打开防护罩。",
                "去离子水泄漏时先停机再处理地面。",
            ],
            "process_intro": "晶圆切割按来料确认、贴膜对刀、切割清洗、检验流转执行。",
            "steps": [
                {
                    "no": "5.1",
                    "title": "5.1 来料确认",
                    "summary": "切割前确认减薄厚度和晶圆外观，来料依据 SOP-JS-003。",
                    "clauses": [
                        "核对晶圆批次，确认 SOP-JS-003 §2.1 减薄厚度确认已完成并签字。",
                        "检查晶圆表面无裂纹、无残胶。厚度不符时拒收，退回减薄工序。",
                        "确认机台编号 DC-05，调出程式名称 DC-DC05-QFN48-V2。",
                    ],
                },
                {
                    "no": "5.2",
                    "title": "5.2 贴膜与对刀",
                    "summary": "贴膜气泡和对刀偏差会直接造成切偏。",
                    "clauses": [
                        "在贴膜机上完成晶圆贴膜，膜面不得有直径超过 1 mm 的气泡。",
                        "安装刀片后执行对刀，刀片露出量按参数表设置。",
                        "对刀失败超过 2 次时更换刀片，不得强行生产。",
                    ],
                    "table": {
                        "headers": ["参数名", "标准值", "允许范围", "单位", "适用机台"],
                        "rows": [
                            ["主轴转速", "30000±500", "29500～30500", "rpm", "DC-05"],
                            ["进给速度", "40±5", "35～45", "mm/s", "DC-05"],
                            ["切割深度", "切入膜面 20", "15～25", "μm", "DC-05"],
                            ["冷却水流量", "1.2±0.1", "1.1～1.3", "L/min", "DC-05"],
                        ],
                    },
                },
                {
                    "no": "5.3",
                    "title": "5.3 切割与清洗",
                    "summary": "按程式完成切割后立即清洗，防止硅屑残留。",
                    "clauses": [
                        "接上一步对刀结果，启动自动切割。首片切割后检查切割道宽度和崩边。",
                        "崩边宽度标准为不超过 15 μm。超标时停机检查刀片和进给速度。",
                        "切割完成后用去离子水清洗，清洗时间标准值为 90±10 秒。",
                        "清洗后甩干，确认表面无水痕和硅屑。",
                    ],
                },
                {
                    "no": "5.4",
                    "title": "5.4 检验与流转",
                    "summary": "做完晶圆切割接下来做芯片贴装，见 SOP-DA-004。",
                    "clauses": [
                        "每片抽检 5 颗芯片外观，记录崩边和切偏。",
                        "合格晶圆随流程卡移交贴装工序，贴装按 SOP-DA-004 执行。",
                        "填写机台编号 DC-05、程式名称和刀片编号。",
                    ],
                },
            ],
            "param_summary": [
                ["主轴转速", "30000±500", "29500～30500", "rpm", "DC-05"],
                ["进给速度", "40±5", "35～45", "mm/s", "DC-05"],
                ["崩边宽度", "≤15", "不超过 15", "μm", "QFN48"],
                ["清洗时间", "90±10", "80～100", "秒", "DC-05"],
            ],
            "exceptions": [
                "切割中刀片破裂：立即停机，隔离当前晶圆，更换刀片并检查主轴。",
                "崩边超标：停止切割，保留首件照片，通知工艺工程师。",
                "来料厚度与 SOP-JS-003 记录不符：拒收并退回。",
            ],
            "records": [
                "填写《晶圆切割生产记录》，记录刀片编号、程式名称和崩边结果。",
            ],
            "references": [
                "SOP-JS-003 晶圆减薄作业，重点章节 §2.1。",
                "SOP-DA-004 芯片贴装作业。",
            ],
            "glossary": [
                ["崩边", "切割后芯片边缘缺损", "5.3"],
                ["程式名称", "DC-DC05-QFN48-V2", "5.1"],
                ["对刀", "确认刀片高度与切割深度", "5.2"],
            ],
        },
        {
            "code": "SOP-MK-001",
            "title": "激光打标作业",
            "version": "2026v3",
            "effective_date": "2026-11-21",
            "process": "激光打标",
            "machines": "LM-02",
            "recipes": "MK-LM02-QFN48-V1",
            "author": "工艺工程师 孙琪",
            "reviewer": "工艺主管 刘倩",
            "approver": "制造经理 赵衡",
            "related": "SOP-MD-005、SOP-FT-006",
            "revisions": common_rev("SOP-MK-001"),
            "format": "docx",
            "purpose": [
                "本文件规定 LM-02 机台激光打标的内容、位置和检验要求。",
                "打标内容错误会导致追溯失败，必须按工单原文执行。",
            ],
            "scope": [
                "适用于封装一厂塑封后 QFN48 产品激光打标。",
                "上游工序为 SOP-MD-005 塑封成型，下游工序为 SOP-FT-006 成品测试与外观检验。",
            ],
            "duties": [
                ["打标操作员", "核对打标内容，完成打标和外观检查。"],
                ["值班工程师", "确认打标模板、程式名称和首件字符。"],
                ["工艺工程师", "维护激光功率、打标速度和模板版本。"],
            ],
            "materials": [
                "塑封后产品、打标模板、吸尘装置和字符检具。",
                "程式名称固定为 MK-LM02-QFN48-V1。",
            ],
            "safety": [
                "激光器工作时不得直视出光口，防护罩必须关闭。",
                "烟尘抽排异常时立即停止打标。",
            ],
            "process_intro": "激光打标按内容核对、参数确认、打标作业和检验流转执行。",
            "steps": [
                {
                    "no": "5.1",
                    "title": "5.1 打标内容核对",
                    "summary": "打标前必须把工单字符与模板逐字核对。",
                    "clauses": [
                        "核对工单上的产品型号、批次号和日期码，确认与 MES 下发内容一致。",
                        "确认机台编号 LM-02，调出程式名称 MK-LM02-QFN48-V1。",
                        "打开打标模板，模板版本必须为当前生效版。字符多一笔或少一笔都不得生产。",
                        "首件打标后用检具和目视同时确认，签字后才能批量。",
                    ],
                },
                {
                    "no": "5.2",
                    "title": "5.2 激光参数设置",
                    "summary": "激光功率和速度决定字迹清晰度，不得随意加大功率。",
                    "clauses": [
                        "激光功率标准值为 8.5±0.3 W，打标速度标准值为 800±50 mm/s。",
                        "焦距按产品厚度设定，QFN48 焦距补偿值为 0。",
                        "参数修改必须由值班工程师执行，操作员只允许调用已审核程式。",
                    ],
                    "table": {
                        "headers": ["参数名", "标准值", "允许范围", "单位", "适用机台"],
                        "rows": [
                            ["激光功率", "8.5±0.3", "8.2～8.8", "W", "LM-02"],
                            ["打标速度", "800±50", "750～850", "mm/s", "LM-02"],
                            ["打标深度", "25±5", "20～30", "μm", "QFN48"],
                            ["字符高度", "0.80±0.05", "0.75～0.85", "mm", "QFN48"],
                        ],
                    },
                },
                {
                    "no": "5.3",
                    "title": "5.3 打标作业与检验",
                    "summary": "批量打标过程中按频次抽检字符和位置。",
                    "clauses": [
                        "接上一步首件确认结果，开始批量打标。每料盒抽检 3 颗。",
                        "字符应完整、清晰、位置居中，不得打到引脚或功能区。",
                        "发现漏打、重影或内容错误，立即停机，隔离已打标产品。",
                        "内容错误的产品不得流入测试，必须由值班工程师判定返工或报废。",
                    ],
                },
                {
                    "no": "5.4",
                    "title": "5.4 完工与流转",
                    "summary": "做完激光打标接下来做成品测试与外观检验，见 SOP-FT-006。",
                    "clauses": [
                        "在流程卡记录机台编号 LM-02、程式名称、模板版本和抽检结果。",
                        "合格品移交测试工序，测试按 SOP-FT-006 执行。",
                        "清理吸尘盒，关闭激光器和抽排。",
                    ],
                },
            ],
            "param_summary": [
                ["激光功率", "8.5±0.3", "8.2～8.8", "W", "LM-02"],
                ["打标速度", "800±50", "750～850", "mm/s", "LM-02"],
                ["打标深度", "25±5", "20～30", "μm", "QFN48"],
                ["程式名称", "MK-LM02-QFN48-V1", "与清单一致", "无", "LM-02"],
            ],
            "exceptions": [
                "打标内容与工单不符：整批隔离，禁止流入 SOP-FT-006。",
                "激光功率超范围：停机，重新调用程式并做首件。",
                "抽排故障：停止作业，修复后再生产。",
            ],
            "records": [
                "填写《激光打标生产记录》，保存首件照片和抽检结果。",
            ],
            "references": [
                "SOP-MD-005 塑封成型作业。",
                "SOP-FT-006 成品测试与外观检验。",
            ],
            "glossary": [
                ["日期码", "用于追溯的生产日期标识", "5.1"],
                ["程式名称", "MK-LM02-QFN48-V1", "5.1"],
                ["模板版本", "打标字符的受控版本", "5.1"],
            ],
        },
        {
            "code": "SOP-UF-002",
            "title": "底部填充胶涂覆操作",
            "version": "2026v3",
            "effective_date": "2026-11-21",
            "process": "底部填充胶涂覆",
            "machines": "UF-02",
            "recipes": "UF-UF02-QFN48-V1",
            "author": "工艺工程师 孙琪",
            "reviewer": "工艺主管 刘倩",
            "approver": "制造经理 赵衡",
            "related": "SOP-DA-004、SOP-WB-003",
            "revisions": common_rev("SOP-UF-002"),
            "format": "pdf",
            "purpose": [
                "本文件规定 UF-02 机台底部填充胶涂覆操作的步骤、胶量参数和固化要求。",
                "底部填充胶涂覆不足或溢胶超标会影响焊点可靠性。作业文件中的正式名称是底部填充胶，不得用口头简称替代记录。",
            ],
            "scope": [
                "适用于封装一厂 UF-02 机台需要底部填充的产品。",
                "本工序在芯片贴装或凸点互连完成后、后续可靠性相关工序前执行。具体路线以工单为准。",
            ],
            "duties": [
                ["点胶操作员", "按步骤完成胶材准备、涂覆、检查和固化移交。"],
                ["值班工程师", "确认针头高度、胶量和程式名称。"],
                ["工艺工程师", "维护底部填充胶型号、涂覆路径和固化曲线。"],
            ],
            "materials": [
                "底部填充胶、点胶针头、基板或框架、预热台和电子秤。",
                "胶材型号必须与工单一致。开封后超过使用时限的底部填充胶禁止上机。",
            ],
            "safety": [
                "配戴防护手套和护目镜。底部填充胶接触皮肤后立即清洗。",
                "预热台高温，取放产品使用耐热夹具。",
                "胶材泄漏先停机，再用规定吸附材料处理，禁止用水直接冲洗机台电气部位。",
            ],
            "process_intro": "底部填充胶涂覆按胶材准备、机台参数设置、涂覆操作、外观检查和固化执行。",
            "steps": [
                {
                    "no": "5.1",
                    "title": "5.1 胶材准备",
                    "summary": "涂覆前完成底部填充胶回温、脱泡和有效期确认。",
                    "clauses": [
                        "从冷藏柜取出底部填充胶，回温时间标准值为 90 分钟，回温完成前禁止开盖使用。",
                        "核对胶材批号、有效期和工单要求，三者一致后登记上机。",
                        "按设备说明完成脱泡。脱泡后胶筒内不得有连续气泡。",
                        "确认机台编号 UF-02，调出程式名称 UF-UF02-QFN48-V1。",
                    ],
                },
                {
                    "no": "5.2",
                    "title": "5.2 涂覆参数设置",
                    "summary": "针头高度、点胶温度和胶量是底部填充胶涂覆的关键参数。",
                    "clauses": [
                        "预热台温度标准值为 90±5℃，点胶针筒温度标准值为 40±2℃。",
                        "针头高度标准值为 120±10 μm，涂覆速度标准值为 8±1 mm/s。",
                        "单颗胶量标准值为 6.5±0.5 mg。每班用电子秤抽测 3 次。",
                        "参数设置完成后保存，并由值班工程师复核。禁止把胶量写成“适量”。",
                    ],
                    "table": {
                        "headers": ["参数名", "标准值", "允许范围", "单位", "适用机台"],
                        "rows": [
                            ["预热台温度", "90±5", "85～95", "℃", "UF-02"],
                            ["针筒温度", "40±2", "38～42", "℃", "UF-02"],
                            ["针头高度", "120±10", "110～130", "μm", "UF-02"],
                            ["涂覆速度", "8±1", "7～9", "mm/s", "UF-02"],
                            ["单颗胶量", "6.5±0.5", "6.0～7.0", "mg", "QFN48"],
                        ],
                    },
                    "table_caption": "底部填充胶涂覆参数表。回答胶量、温度和针头高度时以本表原文为准。",
                },
                {
                    "no": "5.3",
                    "title": "5.3 底部填充胶涂覆操作",
                    "summary": "按路径完成底部填充胶涂覆，保证毛细填充完整，同时控制溢胶。",
                    "clauses": [
                        "将产品放到预热台，确认温度到达 90±5℃ 后再开始涂覆。",
                        "针头沿规定边涂覆，胶液通过毛细作用填入芯片底部。涂覆过程中不得中途抬针停顿。",
                        "涂覆完成后观察对边是否出现均匀胶线。对边无胶或胶线中断，判定为填充不足。",
                        "溢胶宽度不得超过 0.20 mm。溢胶进入焊盘或功能区时，该颗隔离。",
                        "每 20 颗检查一次针头挂胶。挂胶明显时清洁针头，并重新确认针头高度。",
                    ],
                },
                {
                    "no": "5.4",
                    "title": "5.4 外观检查与固化",
                    "summary": "涂覆检查合格后进入固化，固化不足不得流转。",
                    "clauses": [
                        "外观检查项目包括填充完整性、溢胶宽度和表面气泡。",
                        "固化温度标准值为 150±5℃，固化时间标准值为 90±5 分钟。",
                        "固化后冷却至室温，再抽检空洞。发现连续空洞时整批隔离。",
                        "填写机台编号 UF-02、程式名称、胶材批号和单颗胶量实测值。",
                    ],
                    "table": {
                        "headers": ["参数名", "标准值", "允许范围", "单位", "适用对象"],
                        "rows": [
                            ["固化温度", "150±5", "145～155", "℃", "底部填充胶"],
                            ["固化时间", "90±5", "85～95", "分钟", "底部填充胶"],
                            ["溢胶宽度", "≤0.20", "不超过 0.20", "mm", "QFN48"],
                        ],
                    },
                },
                {
                    "no": "5.5",
                    "title": "5.5 完工与流转",
                    "summary": "固化合格后按工单路线流转，并清理点胶系统。",
                    "clauses": [
                        "合格品随流程卡移交下一工序。路线要求键合的，按 SOP-WB-003 执行。",
                        "当班结束清洗针头和胶路，剩余底部填充胶按规定回存并标识开封时间。",
                        "未完成固化的产品不得离开本工序。",
                    ],
                },
            ],
            "param_summary": [
                ["预热台温度", "90±5", "85～95", "℃", "UF-02"],
                ["针头高度", "120±10", "110～130", "μm", "UF-02"],
                ["单颗胶量", "6.5±0.5", "6.0～7.0", "mg", "QFN48"],
                ["固化温度", "150±5", "145～155", "℃", "底部填充胶"],
                ["固化时间", "90±5", "85～95", "分钟", "底部填充胶"],
                ["回温时间", "90", "不少于 90", "分钟", "底部填充胶"],
            ],
            "exceptions": [
                "填充不足：该颗隔离，检查针头高度和预热温度后重新首件。",
                "单颗胶量超出 6.5±0.5 mg：停止涂覆，校准点胶系统。",
                "胶材超过使用时限：立即下机，更换新胶筒并记录。",
            ],
            "records": [
                "填写《底部填充胶涂覆记录》，包含胶材批号、机台编号、程式名称和胶量。",
            ],
            "references": [
                "SOP-RC-001 机台程式建立与参数设置规则。",
                "SOP-DA-004 芯片贴装作业。",
                "SOP-WB-003 金线键合作业。",
            ],
            "glossary": [
                ["底部填充胶", "填入芯片底部、保护互连焊点的胶材", "5.3"],
                ["底部填充胶涂覆操作", "本文件规定的正式作业名称", "5.3"],
                ["程式名称", "UF-UF02-QFN48-V1", "5.1"],
                ["针头高度", "针头尖端到基板表面的距离", "5.2"],
            ],
        },
        {
            "code": "SOP-ET-001",
            "title": "PVD001机台刻蚀作业",
            "version": "2026v3",
            "effective_date": "2026-11-21",
            "process": "机台刻蚀",
            "machines": "PVD001",
            "recipes": "ET-PVD001-QFN-V2",
            "author": "工艺工程师 韩磊",
            "reviewer": "工艺主管 刘倩",
            "approver": "制造经理 赵衡",
            "related": "SOP-RC-001、SOP-FT-006",
            "revisions": common_rev("SOP-ET-001"),
            "format": "pdf",
            "purpose": [
                "本文件规定 PVD001 机台刻蚀作业步骤和 PVD001 机台刻蚀参数，保证刻蚀深度和均匀性满足要求。",
                "机台编号 PVD001 必须原样使用。检索、记录和程式调用都不得写成 PVD1 或其他简称。",
            ],
            "scope": [
                "仅适用于封装一厂机台编号为 PVD001 的刻蚀作业。其他刻蚀机台参数见各自 SOP，不得套用本文件。",
                "本文件给出 PVD001 机台刻蚀参数，包括腔体压力、射频功率、气体流量和刻蚀时间。",
            ],
            "duties": [
                ["刻蚀操作员", "完成点检、装片、调用程式、过程监控和卸片。"],
                ["值班工程师", "确认 PVD001 状态、程式名称和首片刻蚀深度。"],
                ["工艺工程师", "维护 PVD001 机台刻蚀参数窗口。"],
            ],
            "materials": [
                "待刻蚀晶圆或基板、晶圆盒、无尘布和深度测量仪。",
                "PVD001 专用程式名称：ET-PVD001-QFN-V2。",
            ],
            "safety": [
                "腔体未卸真空前禁止打开腔门。",
                "工艺气体报警时立即停止进气，撤离并报告。",
                "射频电源工作时不得拆卸匹配器连接。",
            ],
            "process_intro": "PVD001 机台刻蚀按开机点检、参数确认、装片刻蚀、深度测量和记录执行。",
            "steps": [
                {
                    "no": "5.1",
                    "title": "5.1 PVD001 开机点检",
                    "summary": "刻蚀前确认机台编号 PVD001 的真空、气体和冷却状态。",
                    "clauses": [
                        "到机台前核对设备标识，确认当前设备就是机台编号 PVD001。",
                        "检查冷却水流量、工艺气体压力和真空泵状态。任一项超限不得开机。",
                        "确认腔体内无碎片、无残留基板。完成点检表后登录控制系统。",
                        "调出程式名称 ET-PVD001-QFN-V2。程式名称不符时停止，不得选用近似名称。",
                    ],
                },
                {
                    "no": "5.2",
                    "title": "5.2 PVD001机台刻蚀参数确认",
                    "summary": "本节是 PVD001机台刻蚀参数的原文出处。作业前必须逐项确认，不得凭记忆填写。",
                    "clauses": [
                        "PVD001 机台腔体压力标准值为 8.0±0.3 Pa。",
                        "PVD001 机台射频功率标准值为 350±10 W。",
                        "PVD001 机台主刻蚀气体流量标准值为 40±2 sccm，辅助气体流量标准值为 10±1 sccm。",
                        "PVD001 机台刻蚀时间标准值为 95±5 秒。",
                        "PVD001 机台刻蚀深度目标值为 1.20±0.08 μm。首片必须实测深度。",
                        "以上参数仅适用于 PVD001。其他机台即使工序名称相同，也不得使用本表数值。",
                    ],
                    "table": {
                        "headers": ["参数名", "标准值", "允许范围", "单位", "适用机台"],
                        "rows": [
                            ["腔体压力", "8.0±0.3", "7.7～8.3", "Pa", "PVD001"],
                            ["射频功率", "350±10", "340～360", "W", "PVD001"],
                            ["主刻蚀气体流量", "40±2", "38～42", "sccm", "PVD001"],
                            ["辅助气体流量", "10±1", "9～11", "sccm", "PVD001"],
                            ["刻蚀时间", "95±5", "90～100", "秒", "PVD001"],
                            ["刻蚀深度", "1.20±0.08", "1.12～1.28", "μm", "PVD001"],
                            ["程式名称", "ET-PVD001-QFN-V2", "与清单一致", "无", "PVD001"],
                        ],
                    },
                    "table_caption": "PVD001机台刻蚀参数表。查询“PVD001机台刻蚀参数”时，以本表原文为准。",
                },
                {
                    "no": "5.3",
                    "title": "5.3 装片与刻蚀",
                    "summary": "参数确认后装片，启动 PVD001 自动刻蚀并监控曲线。",
                    "clauses": [
                        "接上一步参数确认结果，按槽位装片，核对片号与工单一致。",
                        "关闭腔门，启动程式 ET-PVD001-QFN-V2。过程中监控压力、功率和气体流量曲线。",
                        "任一曲线超出第5.2节允许范围时，中止该片并保留日志。",
                        "刻蚀结束后等待腔体回充完成，再开腔卸片。",
                    ],
                },
                {
                    "no": "5.4",
                    "title": "5.4 深度测量与流转",
                    "summary": "首片和抽检片测量刻蚀深度，合格后流转。",
                    "clauses": [
                        "首片测量 5 点刻蚀深度，平均值和极差都要记录。深度必须满足 1.20±0.08 μm。",
                        "深度不合格时，PVD001 停止生产，通知工艺工程师，不得自行修改刻蚀时间。",
                        "合格批次在流程卡记录机台编号 PVD001、程式名称 ET-PVD001-QFN-V2 和深度实测值。",
                        "需要后续测试的产品移交 SOP-FT-006。",
                    ],
                },
            ],
            "param_summary": [
                ["腔体压力", "8.0±0.3", "7.7～8.3", "Pa", "PVD001"],
                ["射频功率", "350±10", "340～360", "W", "PVD001"],
                ["主刻蚀气体流量", "40±2", "38～42", "sccm", "PVD001"],
                ["刻蚀时间", "95±5", "90～100", "秒", "PVD001"],
                ["刻蚀深度", "1.20±0.08", "1.12～1.28", "μm", "PVD001"],
                ["程式名称", "ET-PVD001-QFN-V2", "与清单一致", "无", "PVD001"],
            ],
            "exceptions": [
                "真空无法达到设定：停止作业，检查腔门密封和泵组，修复前 PVD001 不得生产。",
                "射频功率偏离 350±10 W：中止当前片，保留报警记录。",
                "刻蚀深度超差：隔离该批，禁止流入测试。",
                "误调用非 ET-PVD001-QFN-V2 程式：立即停机，隔离已加工产品。",
            ],
            "records": [
                "填写《PVD001 刻蚀生产记录》，必须手写或系统录入机台编号 PVD001。",
                "保留首片深度数据和关键参数曲线编号。",
            ],
            "references": [
                "SOP-RC-001 机台程式建立与参数设置规则。",
                "SOP-FT-006 成品测试与外观检验。",
            ],
            "glossary": [
                ["PVD001", "本文件适用的刻蚀机台编号", "5.1"],
                ["PVD001机台刻蚀参数", "腔体压力、射频功率、气体流量、刻蚀时间和刻蚀深度", "5.2"],
                ["程式名称", "ET-PVD001-QFN-V2", "5.1"],
            ],
        },
        {
            "code": "SOP-MD-005",
            "title": "塑封成型作业",
            "version": "2026v3",
            "effective_date": "2026-11-21",
            "process": "塑封成型",
            "machines": "MD-07",
            "recipes": "MD-MD07-QFN48-V3",
            "author": "工艺工程师 韩磊",
            "reviewer": "工艺主管 刘倩",
            "approver": "制造经理 赵衡",
            "related": "SOP-WB-003、SOP-MK-001",
            "revisions": common_rev("SOP-MD-005"),
            "format": "pdf",
            "purpose": [
                "本文件规定 MD-07 机台塑封成型的作业步骤、模温和注塑参数。",
                "塑封空洞、冲线和未充填会导致产品报废，参数必须按原文执行。",
            ],
            "scope": [
                "适用于封装一厂金线键合完成后的 QFN48 产品塑封。",
                "上游工序为 SOP-WB-003 金线键合，下游工序为 SOP-MK-001 激光打标。键合完成后 4 小时内应投料塑封。",
            ],
            "duties": [
                ["塑封操作员", "完成清模、装料、注塑、后固化和外观检查。"],
                ["值班工程师", "确认模温、注塑压力和程式名称。"],
                ["工艺工程师", "维护塑封料型号和成型窗口。"],
            ],
            "materials": [
                "键合完成框架、塑封料饼、清模材料和后固化架。",
                "塑封料回温完成后方可上机。程式名称：MD-MD07-QFN48-V3。",
            ],
            "safety": [
                "模具高温，清模时使用专用工具和耐热手套。",
                "注塑过程中禁止将手伸入合模区域。",
                "后固化炉开门前确认温度降到安全范围。",
            ],
            "process_intro": "塑封成型按来料确认、清模预热、注塑成型、后固化和流转执行。做完金线键合接下来做本工序。",
            "steps": [
                {
                    "no": "5.1",
                    "title": "5.1 来料确认",
                    "summary": "塑封前确认键合放行状态和等待时间。",
                    "clauses": [
                        "核对流程卡，确认 SOP-WB-003 键合检验合格。",
                        "确认键合完成至塑封投料未超过 4 小时。超时产品隔离，由工艺工程师评估。",
                        "确认机台编号 MD-07，调出程式名称 MD-MD07-QFN48-V3。",
                    ],
                },
                {
                    "no": "5.2",
                    "title": "5.2 清模与预热",
                    "summary": "模具清洁和模温稳定是防止粘模和未充填的前提。",
                    "clauses": [
                        "按清模周期清洁上下模，确认排气槽畅通。",
                        "上模温度标准值为 175±3℃，下模温度标准值为 175±3℃。",
                        "模温到达后保温 15 分钟，再开始正式注塑。",
                    ],
                    "table": {
                        "headers": ["参数名", "标准值", "允许范围", "单位", "适用机台"],
                        "rows": [
                            ["上模温度", "175±3", "172～178", "℃", "MD-07"],
                            ["下模温度", "175±3", "172～178", "℃", "MD-07"],
                            ["注塑压力", "8.0±0.4", "7.6～8.4", "MPa", "MD-07"],
                            ["注塑时间", "12±1", "11～13", "秒", "MD-07"],
                            ["保压时间", "80±5", "75～85", "秒", "MD-07"],
                        ],
                    },
                },
                {
                    "no": "5.3",
                    "title": "5.3 注塑成型",
                    "summary": "按程式完成注塑，首模必须检查充填和冲线。",
                    "clauses": [
                        "接上一步模温确认结果，装入框架和塑封料饼，启动自动成型。",
                        "首模检查有无未充填、空洞、冲线和溢料。冲线导致金线短路的产品报废。",
                        "注塑压力、注塑时间和保压时间按第5.2节参数表执行。",
                        "连续两模外观异常时停机，检查模具和料饼状态。",
                    ],
                },
                {
                    "no": "5.4",
                    "title": "5.4 后固化",
                    "summary": "成型后产品进入后固化，后固化不足不得打标。",
                    "clauses": [
                        "后固化温度标准值为 175±5℃，后固化时间标准值为 4±0.2 小时。",
                        "进炉和出炉清点数量，防止混批。",
                        "后固化完成后冷却，再检查翘曲和表面气孔。",
                    ],
                    "table": {
                        "headers": ["参数名", "标准值", "允许范围", "单位", "适用对象"],
                        "rows": [
                            ["后固化温度", "175±5", "170～180", "℃", "塑封后产品"],
                            ["后固化时间", "4±0.2", "3.8～4.2", "小时", "塑封后产品"],
                        ],
                    },
                },
                {
                    "no": "5.5",
                    "title": "5.5 完工与流转",
                    "summary": "做完塑封成型接下来做激光打标，见 SOP-MK-001。",
                    "clauses": [
                        "合格品随流程卡移交打标工序，打标按 SOP-MK-001 执行。",
                        "记录机台编号 MD-07、程式名称、模温和后固化炉号。",
                        "清理料筒和模具，关闭加热。",
                    ],
                },
            ],
            "param_summary": [
                ["上模温度", "175±3", "172～178", "℃", "MD-07"],
                ["注塑压力", "8.0±0.4", "7.6～8.4", "MPa", "MD-07"],
                ["保压时间", "80±5", "75～85", "秒", "MD-07"],
                ["后固化温度", "175±5", "170～180", "℃", "塑封后产品"],
                ["后固化时间", "4±0.2", "3.8～4.2", "小时", "塑封后产品"],
                ["键合后投料时限", "4", "不超过 4", "小时", "与 SOP-WB-003 衔接"],
            ],
            "exceptions": [
                "键合后超过 4 小时未塑封：产品隔离，不得擅自投料。",
                "模温偏离 175±3℃：停止注塑，待温度回到窗口并重新首模。",
                "出现冲线或未充填：隔离该模产品，检查模具排气和注塑压力。",
            ],
            "records": [
                "填写《塑封成型生产记录》和后固化炉温记录。",
            ],
            "references": [
                "SOP-WB-003 金线键合作业。",
                "SOP-MK-001 激光打标作业。",
            ],
            "glossary": [
                ["冲线", "注塑过程中金线被树脂推动移位", "5.3"],
                ["后固化", "成型后使塑封料完全固化的加热过程", "5.4"],
                ["程式名称", "MD-MD07-QFN48-V3", "5.1"],
            ],
        },
        {
            "code": "SOP-JS-003",
            "title": "晶圆减薄作业",
            "version": "2026v3",
            "effective_date": "2026-11-21",
            "process": "晶圆减薄",
            "machines": "BG-01",
            "recipes": "JS-BG01-QFN48-V2",
            "author": "工艺工程师 韩磊",
            "reviewer": "工艺主管 刘倩",
            "approver": "制造经理 赵衡",
            "related": "SOP-DC-002",
            "revisions": common_rev("SOP-JS-003"),
            "format": "pdf",
            "purpose": [
                "本文件规定 BG-01 机台晶圆减薄作业步骤和厚度控制要求。",
                "减薄厚度直接影响后续切割和封装可靠性，必须以测量值为准。",
            ],
            "scope": [
                "适用于封装一厂 BG-01 机台来料晶圆减薄。",
                "下游工序为 SOP-DC-002 晶圆切割。切割来料确认会引用本文件 SOP-JS-003 §2.1。",
            ],
            "duties": [
                ["减薄操作员", "完成贴膜、减薄、揭膜前厚度测量和记录。"],
                ["值班工程师", "审核 §2.1 减薄厚度确认结果。"],
                ["工艺工程师", "维护目标厚度和砂轮参数。"],
            ],
            "materials": [
                "来料晶圆、减薄膜、粗磨砂轮、精磨砂轮和测厚仪。",
                "程式名称：JS-BG01-QFN48-V2。机台编号：BG-01。",
            ],
            "safety": [
                "砂轮运转时禁止打开防护罩。",
                "更换砂轮前确认主轴停止。",
                "测厚时轻放晶圆，防止崩边。",
            ],
            "process_intro": "晶圆减薄按来料确认、减薄加工、厚度确认和流转执行。厚度放行以本章 §2.1 减薄厚度确认为准。",
            "special_sections": [
                {
                    "no": "2.1",
                    "title": "2.1 减薄厚度确认",
                    "summary": "本节编号为 SOP-JS-003 §2.1，是切割工序来料确认必须核对的章节。",
                    "clauses": [
                        "减薄完成后，在晶圆中心和四周共测 5 点厚度。",
                        "QFN48 产品减薄后目标厚度标准值为 150±5 μm。任一点超出 145～155 μm 即判定不合格。",
                        "厚度确认结果必须由操作员测量、值班工程师复核，双方签字后才能移交切割。",
                        "SOP-JS-003 §2.1 未签字的晶圆，SOP-DC-002 必须拒收。",
                        "厚度记录写原文，例如“减薄后厚度 150±5 μm”，不得写成“大约 150 μm”。",
                    ],
                    "table": {
                        "headers": ["参数名", "标准值", "允许范围", "单位", "适用对象"],
                        "rows": [
                            ["减薄后目标厚度", "150±5", "145～155", "μm", "QFN48"],
                            ["厚度测量点数", "5", "不得少于 5", "点", "每片晶圆"],
                            ["片内厚度极差", "≤4", "不超过 4", "μm", "每片晶圆"],
                        ],
                    },
                    "table_caption": "SOP-JS-003 §2.1 减薄厚度确认参数表。",
                },
            ],
            "steps": [
                {
                    "no": "5.1",
                    "title": "5.1 来料与贴膜",
                    "summary": "减薄前确认来料厚度和表面状态，并完成保护膜粘贴。",
                    "clauses": [
                        "测量来料晶圆厚度，记录批号和片号。",
                        "检查正面无污染、无裂纹。不合格来料隔离。",
                        "粘贴减薄膜，膜面气泡直径不得超过 1 mm。",
                        "确认机台编号 BG-01，调出程式名称 JS-BG01-QFN48-V2。",
                    ],
                },
                {
                    "no": "5.2",
                    "title": "5.2 粗磨与精磨",
                    "summary": "按粗磨、精磨两段完成减薄，过程中监控电流和进给。",
                    "clauses": [
                        "粗磨后预留精磨余量。精磨完成后进入 §2.1 减薄厚度确认。",
                        "粗磨砂轮转速标准值为 2800±50 rpm，精磨砂轮转速标准值为 3200±50 rpm。",
                        "精磨进给速度标准值为 0.3±0.05 μm/s。",
                        "出现异常振动或电流尖峰立即停机，检查砂轮和真空吸附。",
                    ],
                    "table": {
                        "headers": ["参数名", "标准值", "允许范围", "单位", "适用机台"],
                        "rows": [
                            ["粗磨砂轮转速", "2800±50", "2750～2850", "rpm", "BG-01"],
                            ["精磨砂轮转速", "3200±50", "3150～3250", "rpm", "BG-01"],
                            ["精磨进给速度", "0.3±0.05", "0.25～0.35", "μm/s", "BG-01"],
                            ["真空吸附压力", "-80±5", "-85～-75", "kPa", "BG-01"],
                        ],
                    },
                },
                {
                    "no": "5.3",
                    "title": "5.3 清洗与流转",
                    "summary": "厚度确认合格后清洗，移交切割工序。",
                    "clauses": [
                        "接上一步 §2.1 确认结果，清洗晶圆表面磨削液残留。",
                        "合格晶圆随流程卡移交 SOP-DC-002。流程卡必须附 §2.1 厚度记录。",
                        "填写机台编号 BG-01 和程式名称 JS-BG01-QFN48-V2。",
                    ],
                },
            ],
            "param_summary": [
                ["减薄后目标厚度", "150±5", "145～155", "μm", "QFN48，见 §2.1"],
                ["片内厚度极差", "≤4", "不超过 4", "μm", "QFN48，见 §2.1"],
                ["粗磨砂轮转速", "2800±50", "2750～2850", "rpm", "BG-01"],
                ["精磨砂轮转速", "3200±50", "3150～3250", "rpm", "BG-01"],
                ["程式名称", "JS-BG01-QFN48-V2", "与清单一致", "无", "BG-01"],
            ],
            "exceptions": [
                "厚度超出 150±5 μm：该片隔离，不得移交切割。",
                "§2.1 未完成双人签字：切割工序拒收。",
                "砂轮破损：停机更换，已加工晶圆全数重测厚度。",
            ],
            "records": [
                "填写《晶圆减薄厚度记录》，章节依据为 SOP-JS-003 §2.1。",
            ],
            "references": [
                "SOP-DC-002 晶圆切割作业。",
            ],
            "glossary": [
                ["§2.1", "本文件减薄厚度确认章节", "2.1"],
                ["减薄后目标厚度", "150±5 μm", "2.1"],
                ["程式名称", "JS-BG01-QFN48-V2", "5.1"],
            ],
        },
        {
            "code": "SOP-FT-006",
            "title": "成品测试与外观检验",
            "version": "2026v3",
            "effective_date": "2026-11-21",
            "process": "成品测试与外观检验",
            "machines": "FT-09、外观检验台 VI-01",
            "recipes": "FT-FT09-QFN48-V5",
            "author": "工艺工程师 孙琪",
            "reviewer": "工艺主管 刘倩",
            "approver": "制造经理 赵衡",
            "related": "SOP-MK-001、SOP-ET-001",
            "revisions": common_rev("SOP-FT-006"),
            "format": "pdf",
            "purpose": [
                "本文件规定成品电测试和外观检验的步骤、测试条件和判定标准。",
                "测试程序名称和判定限值必须与受控版本一致，错程序测试的批次不得入库。",
            ],
            "scope": [
                "适用于封装一厂打标完成后的 QFN48 成品。",
                "上游工序为 SOP-MK-001 激光打标。部分刻蚀验证批也可从 SOP-ET-001 转入本工序做专项测试。",
            ],
            "duties": [
                ["测试操作员", "调用测试程序，完成电测试和分档。"],
                ["外观检验员", "按抽样计划检查打标、塑封和引脚外观。"],
                ["值班工程师", "确认程序名称、良率异常和批次放行。"],
            ],
            "materials": [
                "打标完成产品、测试插座、金样和外观限度样本。",
                "测试程式名称：FT-FT09-QFN48-V5。机台编号：FT-09。",
            ],
            "safety": [
                "更换插座前停止测试机，确认高压输出关闭。",
                "金样和限度样本不得流入成品批。",
            ],
            "process_intro": "成品测试与外观检验按来料核对、程序确认、电测试、外观检验和入库执行。",
            "steps": [
                {
                    "no": "5.1",
                    "title": "5.1 来料与程序确认",
                    "summary": "测试前核对打标内容和测试程序，防止错混批。",
                    "clauses": [
                        "核对流程卡和产品打标内容，确认与工单一致。打标异常批不得测试。",
                        "确认机台编号 FT-09，调出程式名称 FT-FT09-QFN48-V5。",
                        "使用金样验证测试机。金样失败时停止量产测试。",
                        "确认测试温度。常温测试环境温度为 25±3℃。",
                    ],
                },
                {
                    "no": "5.2",
                    "title": "5.2 电测试作业",
                    "summary": "按受控程序完成开短路、功能测试和分档。",
                    "clauses": [
                        "装料后启动自动测试。测试过程中不得打开测试头防护罩。",
                        "开短路测试失败的产品进入不良档，不得复测后直接混入良品，除非值班工程师批准按规定复测。",
                        "当班良率低于 98.5% 时停机，通知值班工程师分析。",
                        "测试完成后核对投入数、良品数和不良数，数量必须平衡。",
                    ],
                    "table": {
                        "headers": ["参数名", "标准值", "允许范围", "单位", "适用对象"],
                        "rows": [
                            ["测试环境温度", "25±3", "22～28", "℃", "FT-09"],
                            ["当班良率下限", "98.5", "不低于 98.5", "%", "QFN48"],
                            ["金样验证频次", "每班开班 1 次", "程序变更后追加", "次", "FT-09"],
                            ["程式名称", "FT-FT09-QFN48-V5", "与清单一致", "无", "FT-09"],
                        ],
                    },
                },
                {
                    "no": "5.3",
                    "title": "5.3 外观检验",
                    "summary": "电测试合格品进入外观检验，检查打标、塑封体和引脚。",
                    "clauses": [
                        "外观检验在 VI-01 检验台进行，照度标准值为 800～1200 lux。",
                        "检查项目包括打标不清、塑封缺损、污染、引脚氧化和毛刺。",
                        "抽样按当批数量执行。发现一件致命缺陷，该批加严检验。",
                        "外观不合格品隔离，不得与良品混放。",
                    ],
                },
                {
                    "no": "5.4",
                    "title": "5.4 放行与入库",
                    "summary": "电测试和外观检验都合格后，批次才能入库。",
                    "clauses": [
                        "值班工程师审核测试记录和外观记录，签署放行。",
                        "记录机台编号 FT-09、程式名称 FT-FT09-QFN48-V5、良率和检验员。",
                        "未放行批次留在待判区，禁止提前入库。",
                    ],
                },
            ],
            "param_summary": [
                ["测试环境温度", "25±3", "22～28", "℃", "FT-09"],
                ["当班良率下限", "98.5", "不低于 98.5", "%", "QFN48"],
                ["外观检验照度", "800～1200", "不得低于 800", "lux", "VI-01"],
                ["程式名称", "FT-FT09-QFN48-V5", "与清单一致", "无", "FT-09"],
            ],
            "exceptions": [
                "金样失败：停止测试，校准测试机并重新验证。",
                "良率低于 98.5%：停机分析，未查明原因不得继续。",
                "打标内容与工单不符：整批退回 SOP-MK-001 处理。",
                "数量不平衡：暂停入库，重新清点。",
            ],
            "records": [
                "保存测试数据、金样记录和外观检验记录，保存期限不少于 2 年。",
            ],
            "references": [
                "SOP-MK-001 激光打标作业。",
                "SOP-ET-001 PVD001机台刻蚀作业。",
            ],
            "glossary": [
                ["金样", "用于验证测试机状态的标准样品", "5.1"],
                ["程式名称", "FT-FT09-QFN48-V5", "5.1"],
                ["良率下限", "98.5%", "5.2"],
            ],
        },
    ]


def convert_to_pdf(docx_path: Path, pdf_path: Path):
    pdf_path.parent.mkdir(parents=True, exist_ok=True)
    docx_abs = str(docx_path.resolve())
    pdf_abs = str(pdf_path.resolve())
    script = f"""
$ErrorActionPreference = 'Stop'
$word = New-Object -ComObject Word.Application
$word.Visible = $false
$word.DisplayAlerts = 0
try {{
  $doc = $word.Documents.Open('{docx_abs}')
  $doc.SaveAs([ref] '{pdf_abs}', [ref] 17)
  $doc.Close($false)
}} finally {{
  $word.Quit()
  [System.Runtime.InteropServices.Marshal]::ReleaseComObject($word) | Out-Null
}}
"""
    subprocess.run(
        ["powershell", "-NoProfile", "-Command", script],
        check=True,
    )


def write_index(docs):
    lines = [
        "封装一厂 SOP 演示样本目录",
        "用途：SOP 智能问答系统知识库联调。参数为模拟值，禁止用于真实生产。",
        "文档规则：一级标题为工序/章节，二级标题为步骤，条款编号为 x.x.x；二级标题下含较长作业说明，部分小步骤超过400字；含页眉页脚、版本号、机台编号、程式名称和工艺参数表。",
        "",
        "序号\t文件编号\t文件名称\t版本\t格式\t文件名",
    ]
    for idx, sop in enumerate(docs, start=1):
        filename = f"{sop['code']}_{sop['title']}_{sop['version']}.{sop['format']}"
        lines.append(f"{idx}\t{sop['code']}\t{sop['title']}\t{sop['version']}\t{sop['format'].upper()}\t{filename}")
    (OUT_DIR / "目录.txt").write_text("\n".join(lines) + "\n", encoding="utf-8")


def main():
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    TMP_DIR.mkdir(parents=True, exist_ok=True)
    docs = [enrich_sop(sop) for sop in sop_docs()]
    if len(docs) != 10:
        raise SystemExit(f"expected 10 SOPs, got {len(docs)}")

    for sop in docs:
        stem = f"{sop['code']}_{sop['title']}_{sop['version']}"
        docx_path = (OUT_DIR / f"{stem}.docx") if sop["format"] == "docx" else (TMP_DIR / f"{stem}.docx")
        render_sop(sop, docx_path)
        if sop["format"] == "pdf":
            pdf_path = OUT_DIR / f"{stem}.pdf"
            convert_to_pdf(docx_path, pdf_path)
            print(f"PDF  {pdf_path.name}")
        else:
            print(f"DOCX {docx_path.name}")

    write_index(docs)
    print(f"done: {OUT_DIR}")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        raise
