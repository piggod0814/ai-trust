#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""生成 图3-3 后端分层与包结构（手工坐标，避免自动布局的连线交叉）"""
import os, subprocess

W, H = 720, 470
FONT = 'Microsoft YaHei, "Segoe UI", sans-serif'
INK = '#333333'
FILL = '#EAF2FA'

parts = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}">',
         f'<rect width="{W}" height="{H}" fill="#ffffff"/>',
         '<defs><marker id="ar" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" '
         f'orient="auto-start-reverse"><path d="M0,0 L10,5 L0,10 z" fill="{INK}"/></marker></defs>']


def box(x, y, w, h, label):
    parts.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="3" fill="{FILL}" '
                 f'stroke="{INK}" stroke-width="1.2"/>')
    parts.append(f'<text x="{x + w / 2}" y="{y + h / 2 + 5.4}" text-anchor="middle" font-size="15" '
                 f'font-weight="600" fill="#16233b" font-family=\'{FONT}\'>{label}</text>')


def arrow(pts, dash=False):
    d = ' '.join(f'{x},{y}' for x, y in pts)
    da = ' stroke-dasharray="5,4"' if dash else ''
    parts.append(f'<polyline points="{d}" fill="none" stroke="{INK}" stroke-width="1.2"'
                 f'{da} marker-end="url(#ar)"/>')


def label(x, y, text, anchor='middle'):
    parts.append(f'<text x="{x}" y="{y}" text-anchor="{anchor}" font-size="13.5" fill="#16233b" '
                 f'font-family=\'{FONT}\' stroke="#ffffff" stroke-width="3.4" '
                 f'paint-order="stroke">{text}</text>')


# ---- 包 ----
box(240, 30, 170, 50, 'controller')
box(40, 30, 130, 50, 'job')
box(530, 30, 150, 50, 'config')
box(240, 140, 170, 56, 'service')
box(40, 260, 120, 52, 'chain')
box(180, 260, 110, 52, 'client')
box(320, 260, 130, 52, 'mapper')
box(470, 260, 110, 52, 'dto')
box(240, 370, 170, 52, 'domain')

# ---- 依赖 ----
arrow([(325, 80), (325, 140)])                      # controller -> service
label(333, 114, '调用', 'start')

arrow([(105, 80), (105, 112), (272, 112), (272, 140)])   # job -> service
label(120, 105, '对账调度', 'start')

arrow([(270, 196), (100, 260)])                     # service -> chain
label(172, 246, '上链')

arrow([(305, 196), (235, 260)])                     # service -> client
label(268, 246, '取指纹')

arrow([(340, 196), (385, 260)])                     # service -> mapper
label(368, 248, '读写索引')

arrow([(390, 196), (525, 260)])                     # service -> dto
label(470, 250, '传输模型')

arrow([(410, 168), (690, 168), (690, 396), (410, 396)])   # service -> domain
label(600, 160, '判定规则', 'middle')

arrow([(385, 312), (385, 370)])                     # mapper -> domain
label(394, 348, '实体', 'start')

arrow([(100, 312), (100, 396), (240, 396)])         # chain -> domain

arrow([(600, 80), (600, 108), (392, 108), (392, 140)], dash=True)   # config -> service
label(500, 101, '装配 Bean', 'middle')

parts.append('</svg>')

base = os.path.dirname(os.path.abspath(__file__))
svg = '\n'.join(parts)
html = (f'<!DOCTYPE html><html><head><meta charset="utf-8"><style>html,body{{margin:0;padding:0;'
        f'background:#fff}}svg{{display:block}}</style></head><body>{svg}</body></html>')
open(os.path.join(base, 'fig33.html'), 'w', encoding='utf-8').write(html)

edge = r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
out = os.path.join(base, '图3-3_包结构.png')
subprocess.run([edge, '--headless=new', '--disable-gpu', f'--screenshot={out}',
                f'--window-size={W},{H}', '--force-device-scale-factor=2',
                'file:///' + os.path.join(base, 'fig33.html').replace('\\', '/')],
               capture_output=True)
print('ok', out)
