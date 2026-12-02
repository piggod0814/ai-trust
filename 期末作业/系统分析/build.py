# -*- coding: utf-8 -*-
"""把 正文_合并.md 渲染为 docx 与 pdf（同一份内容，两种排版后端）"""
import re, os, sys, subprocess, pathlib

BASE = os.path.dirname(os.path.abspath(__file__))
MD = os.path.join(BASE, '正文_合并.md')
TITLE = '基于区块链的 AI 生成内容可信标识系统'
SUBTITLE = '《UML 系统建模》课程作业 · 第 1—2 章（绪论 · 系统分析）'
INFO = [('项目名称', 'AI 内容可信标识系统（ai-trust）'),
        ('课程名称', 'UML 系统建模'),
        ('学　　院', '人工智能学院 · 区块链方向'),
        ('姓　　名', '张泽学（组长）'),
        ('学　　号', '202426703027'),
        ('小组成员', '张泽学、张程昊'),
        ('完成日期', '2026 年 11 月 22 日')]
EDGE = r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
CONTENT_W_CM = 16.2


# ---------------------------------------------------------------- 解析
def parse_table(rows):
    cells = []
    for r in rows:
        r = r.strip().strip('|')
        cells.append([c.strip() for c in r.split('|')])
    header = cells[0]
    body = [r for r in cells[1:] if not re.match(r'^:?-{2,}', r[0].replace(' ', ''))]
    return header, body


def parse(md):
    lines = md.split('\n')
    blocks, i = [], 0
    while i < len(lines):
        ln = lines[i]
        s = ln.strip()
        if not s:
            i += 1; continue
        if s.startswith('### '):
            blocks.append(('h3', s[4:].strip())); i += 1
        elif s.startswith('## '):
            blocks.append(('h2', s[3:].strip())); i += 1
        elif s.startswith('# '):
            blocks.append(('h1', s[2:].strip())); i += 1
        elif s.startswith('!['):
            m = re.match(r'!\[(.*?)\]\(([^|)]+)(?:\|(\d+))?\)', s)
            blocks.append(('img', m.group(1), m.group(2), int(m.group(3) or 100)))
            i += 1
        elif s.startswith('|'):
            rows = []
            while i < len(lines) and lines[i].strip().startswith('|'):
                rows.append(lines[i]); i += 1
            blocks.append(('table',) + parse_table(rows))
        elif re.match(r'^\d+\.\s', s):
            items = []
            while i < len(lines) and re.match(r'^\d+\.\s', lines[i].strip()):
                items.append(re.sub(r'^\d+\.\s+', '', lines[i].strip())); i += 1
            blocks.append(('ol', items))
        elif s.startswith('- '):
            items = []
            while i < len(lines) and lines[i].strip().startswith('- '):
                items.append(lines[i].strip()[2:]); i += 1
            blocks.append(('ul', items))
        else:
            para = []
            while i < len(lines):
                t = lines[i].strip()
                if not t or t.startswith(('#', '![', '|', '- ')) or re.match(r'^\d+\.\s', t):
                    break
                para.append(t); i += 1
            blocks.append(('p', ''.join(para)))
    return blocks


# ---------------------------------------------------------------- docx
def build_docx(blocks, out):
    from docx import Document
    from docx.shared import Pt, Cm, RGBColor
    from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_LINE_SPACING
    from docx.enum.table import WD_TABLE_ALIGNMENT
    from docx.enum.section import WD_SECTION
    from docx.oxml.ns import qn
    from docx.oxml import OxmlElement

    doc = Document()
    sec = doc.sections[0]
    sec.page_width, sec.page_height = Cm(21), Cm(29.7)
    sec.top_margin, sec.bottom_margin = Cm(2.4), Cm(2.2)
    sec.left_margin, sec.right_margin = Cm(2.4), Cm(2.4)

    normal = doc.styles['Normal']
    normal.font.name = 'Times New Roman'
    normal.font.size = Pt(11.5)
    normal._element.rPr.rFonts.set(qn('w:eastAsia'), '宋体')

    def set_font(run, cn='宋体', en='Times New Roman', size=12, bold=False,
                 color=None, italic=False):
        run.font.name = en
        run.font.size = Pt(size)
        run.bold = bold
        run.italic = italic
        run._element.rPr.rFonts.set(qn('w:eastAsia'), cn)
        if color:
            run.font.color.rgb = RGBColor.from_string(color)

    def add_inline(p, text, size=11.5, cn='宋体', color=None, bold_all=False):
        for part in re.split(r'(\*\*[^*]+\*\*|`[^`]+`)', text):
            if not part:
                continue
            if part.startswith('**') and part.endswith('**') and len(part) > 4:
                set_font(p.add_run(part[2:-2]), cn=cn, size=size, bold=True, color=color)
            elif part.startswith('`') and part.endswith('`') and len(part) > 2:
                r = p.add_run(part[1:-1])
                set_font(r, cn='Consolas', en='Consolas', size=size - 1,
                         bold=bold_all, color='9C3B22')
            else:
                set_font(p.add_run(part), cn=cn, size=size, bold=bold_all, color=color)

    # ---- 封面
    for _ in range(3):
        doc.add_paragraph()
    p = doc.add_paragraph(); p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    set_font(p.add_run(TITLE), cn='黑体', size=24, bold=True)
    p = doc.add_paragraph(); p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_before = Pt(10)
    set_font(p.add_run(SUBTITLE), cn='宋体', size=13, color='4A5568')

    p = doc.add_paragraph(); p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_before = Pt(6)
    set_font(p.add_run('　' * 2), size=10)

    t = doc.add_table(rows=len(INFO), cols=2)
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    t.autofit = False
    for r, (k, v) in zip(t.rows, INFO):
        for idx, txt in enumerate((k, v)):
            cell = r.cells[idx]
            cell.width = Cm(6.4) if idx == 0 else Cm(6.4)
            cp = cell.paragraphs[0]
            cp.alignment = WD_ALIGN_PARAGRAPH.CENTER if idx == 0 else WD_ALIGN_PARAGRAPH.LEFT
            set_font(cp.add_run(txt), cn='宋体', size=11, bold=(idx == 0))

    # ---- 正文
    for bi, b in enumerate(blocks):
        kind = b[0]
        if kind == 'h1':
            doc.add_page_break()
            p = doc.add_paragraph()
            p.alignment = WD_ALIGN_PARAGRAPH.CENTER
            p.paragraph_format.space_before = Pt(6)
            p.paragraph_format.space_after = Pt(18)
            set_font(p.add_run(b[1]), cn='黑体', size=18, bold=True)
        elif kind == 'h2':
            p = doc.add_paragraph()
            p.paragraph_format.space_before = Pt(14)
            p.paragraph_format.space_after = Pt(7)
            p.paragraph_format.keep_with_next = True
            set_font(p.add_run(b[1]), cn='黑体', size=14.5, bold=True)
        elif kind == 'h3':
            p = doc.add_paragraph()
            p.paragraph_format.space_before = Pt(10)
            p.paragraph_format.space_after = Pt(5)
            p.paragraph_format.keep_with_next = True
            set_font(p.add_run(b[1]), cn='黑体', size=12.5, bold=True)
        elif kind == 'p':
            nxt = blocks[bi + 1][0] if bi + 1 < len(blocks) else None
            if b[1].startswith('表 ') and nxt == 'table':
                cp = doc.add_paragraph()
                cp.alignment = WD_ALIGN_PARAGRAPH.CENTER
                cp.paragraph_format.space_before = Pt(6)
                cp.paragraph_format.space_after = Pt(3)
                cp.paragraph_format.keep_with_next = True
                set_font(cp.add_run(b[1]), cn='黑体', size=10.5, bold=True)
                continue
            p = doc.add_paragraph()
            pf = p.paragraph_format
            pf.first_line_indent = Pt(24)
            pf.line_spacing = 1.45
            pf.space_after = Pt(2)
            p.alignment = WD_ALIGN_PARAGRAPH.JUSTIFY
            add_inline(p, b[1], size=11.5)
        elif kind in ('ol', 'ul'):
            for n, item in enumerate(b[1], 1):
                p = doc.add_paragraph()
                pf = p.paragraph_format
                pf.left_indent = Pt(24)
                pf.first_line_indent = Pt(0)
                pf.line_spacing = 1.5
                pf.space_after = Pt(2)
                prefix = f'{n}. ' if kind == 'ol' else '· '
                add_inline(p, prefix + item, size=11.5)
        elif kind == 'img':
            _, alt, path, pct = b
            full = os.path.join(BASE, path)
            doc.add_paragraph().paragraph_format.space_after = Pt(0)
            p = doc.add_paragraph()
            p.alignment = WD_ALIGN_PARAGRAPH.CENTER
            p.paragraph_format.space_before = Pt(4)
            p.paragraph_format.space_after = Pt(3)
            p.paragraph_format.keep_with_next = True
            p.add_run().add_picture(full, width=Cm(min(CONTENT_W_CM, 15.9) * pct / 100))
            cap = doc.add_paragraph()
            cap.alignment = WD_ALIGN_PARAGRAPH.CENTER
            cap.paragraph_format.space_after = Pt(8)
            set_font(cap.add_run(alt), cn='宋体', size=10, color='4A5568')
        elif kind == 'table':
            _, header, body = b
            ncol = len(header)
            tb = doc.add_table(rows=len(body) + 1, cols=ncol)
            tb.style = 'Table Grid'
            tb.alignment = WD_TABLE_ALIGNMENT.CENTER
            tb.autofit = True
            _tblW = OxmlElement('w:tblW')
            _tblW.set(qn('w:w'), '5000'); _tblW.set(qn('w:type'), 'pct')
            tb._tbl.tblPr.append(_tblW)
            for j, h in enumerate(header):
                cell = tb.rows[0].cells[j]
                cell.text = ''
                pp = cell.paragraphs[0]
                pp.alignment = WD_ALIGN_PARAGRAPH.CENTER
                pp.paragraph_format.space_after = Pt(1)
                add_inline(pp, h, size=10, bold_all=True)
                shd = OxmlElement('w:shd')
                shd.set(qn('w:fill'), 'F0F4FB')
                cell._tc.get_or_add_tcPr().append(shd)
            trPr = tb.rows[0]._tr.get_or_add_trPr()
            th = OxmlElement('w:tblHeader'); trPr.append(th)
            for ri, row in enumerate(body, 1):
                for j in range(ncol):
                    cell = tb.rows[ri].cells[j]
                    cell.text = ''
                    pp = cell.paragraphs[0]
                    pp.paragraph_format.space_after = Pt(1)
                    pp.paragraph_format.line_spacing = 1.15
                    txt = row[j] if j < len(row) else ''
                    if j == 0:
                        _nw = OxmlElement('w:noWrap')
                        cell._tc.get_or_add_tcPr().append(_nw)
                    add_inline(pp, txt, size=10)
            for row in tb.rows:
                trPr = row._tr.get_or_add_trPr()
                cs = OxmlElement('w:cantSplit'); trPr.append(cs)
            doc.add_paragraph().paragraph_format.space_after = Pt(4)

    # ---- 页脚页码
    footer_p = sec.footer.paragraphs[0]
    footer_p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    r = footer_p.add_run('— ')
    set_font(r, size=9.5, color='6B7488')
    fld = OxmlElement('w:fldSimple'); fld.set(qn('w:instr'), 'PAGE')
    footer_p._p.append(fld)
    r2 = footer_p.add_run(' —')
    set_font(r2, size=9.5, color='6B7488')

    doc.save(out)
    print('docx ->', out)


# ---------------------------------------------------------------- html -> pdf
HTML_CSS = '''
@page { size: A4; margin: 24mm 24mm 20mm 24mm; }
* { box-sizing: border-box; }
body { margin:0; color:#1d2433; font-family:"Times New Roman","SimSun",serif; font-size:11.5pt; line-height:1.55; }
h1 { font-family:"SimHei","Microsoft YaHei"; font-size:18pt; text-align:center;
     page-break-before:always; margin:0 0 16px; padding-top:6px; }
h1:first-of-type { page-break-before:avoid; }
h2 { font-family:"SimHei","Microsoft YaHei"; font-size:14pt; margin:15px 0 7px;
     page-break-after:avoid; }
h3 { font-family:"SimHei","Microsoft YaHei"; font-size:12pt; margin:11px 0 5px;
     page-break-after:avoid; }
p { margin:3px 0; text-align:justify; text-indent:2em; }
ol, ul { margin:4px 0 4px 2em; padding-left:1.4em; }
li { margin:2px 0; text-align:justify; }
code { font-family:Consolas,monospace; font-size:10.5pt; color:#9c3b22; }
.tcap { text-align:center; font-size:10.5pt; font-weight:bold; margin:10px 0 5px; page-break-after:avoid; }
figure { margin:10px 0 9px; page-break-inside:avoid; text-align:center; }
figure img { display:block; margin:0 auto; max-width:100%; }
figcaption { font-size:10pt; color:#4a5568; margin-top:6px; text-align:center; }
table { width:100%; border-collapse:collapse; font-size:10pt; margin:8px 0 12px;
        page-break-inside:avoid; }
th, td { border:0.7px solid #9aa6bb; padding:4px 7px; text-align:left; vertical-align:top;
         line-height:1.4; }
th { background:#f0f4fb; font-weight:bold; text-align:center; white-space:nowrap; }
td:first-child { white-space:nowrap; }
.cover { text-align:center; page-break-after:always; padding-top:80px; }
.cover h1 { font-size:24pt; page-break-before:avoid; border:0; }
.cover .sub { font-size:13pt; color:#4a5568; margin-top:10px; }
.cover table { width:70%; margin:60px auto 0; font-size:11pt; }
.cover td { border:none; padding:6px 10px; }
.cover td:first-child { text-align:right; font-weight:bold; width:35%; }
'''


def build_pdf(blocks, out):
    def inline(t):
        t = t.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;')
        t = re.sub(r'\*\*(.+?)\*\*', r'<b>\1</b>', t)
        t = re.sub(r'`(.+?)`', r'<code>\1</code>', t)
        return t

    h = ['<!DOCTYPE html><html lang="zh-CN"><head><meta charset="utf-8">',
         f'<style>{HTML_CSS}</style></head><body>']
    h.append('<div class="cover"><h1>' + TITLE + '</h1>')
    h.append(f'<div class="sub">{SUBTITLE}</div><table>')
    for k, v in INFO:
        h.append(f'<tr><td>{k}</td><td>{v}</td></tr>')
    h.append('</table></div>')

    for bi, b in enumerate(blocks):
        k = b[0]
        if k in ('h1', 'h2', 'h3'):
            h.append(f'<{k}>{inline(b[1])}</{k}>')
        elif k == 'p':
            nxt = blocks[bi + 1][0] if bi + 1 < len(blocks) else None
            if b[1].startswith('表 ') and nxt == 'table':
                h.append(f'<div class="tcap">{inline(b[1])}</div>')
            else:
                h.append(f'<p>{inline(b[1])}</p>')
        elif k in ('ol', 'ul'):
            h.append(f'<{k}>' + ''.join(f'<li>{inline(i)}</li>' for i in b[1]) + f'</{k}>')
        elif k == 'img':
            _, alt, path, pct = b
            h.append(f'<figure><img src="{path}" style="width:{pct}%">'
                     f'<figcaption>{alt}</figcaption></figure>')
        elif k == 'table':
            _, header, body = b
            h.append('<table><tr>' + ''.join(f'<th>{inline(c)}</th>' for c in header) + '</tr>')
            for row in body:
                h.append('<tr>' + ''.join(f'<td>{inline(c)}</td>' for c in row) + '</tr>')
            h.append('</table>')
    h.append('</body></html>')

    p_html = os.path.join(BASE, '_render.html')
    open(p_html, 'w', encoding='utf-8').write('\n'.join(h))
    subprocess.run([EDGE, '--headless=new', '--disable-gpu',
                    f'--print-to-pdf={out}', '--no-pdf-header-footer',
                    '--virtual-time-budget=6000', pathlib.Path(p_html).as_uri()],
                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    print('pdf  ->', out, os.path.exists(out))


if __name__ == '__main__':
    blocks = parse(open(MD, encoding='utf-8').read())
    print('blocks', len(blocks))
    name = '期末作业_绪论与系统分析_张泽学_202426703027'
    build_docx(blocks, os.path.join(BASE, name + '.docx'))
    build_pdf(blocks, os.path.join(BASE, name + '.pdf'))
