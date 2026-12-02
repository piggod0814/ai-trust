# -*- coding: utf-8 -*-
"""UML 顺序图生成器（按 A4 印刷尺寸设计：画布 760~800px 对应正文宽 16.2cm）"""
import os, subprocess, pathlib

FONT = 'Arial, "Microsoft YaHei", sans-serif'
MONO = 'Arial, "Microsoft YaHei", sans-serif'

DEFS = '''<defs>
<marker id="filled" markerWidth="12" markerHeight="12" refX="10" refY="4.5" orient="auto">
  <path d="M0,0 L10,4.5 L0,9 z" fill="#000000"/>
</marker>
<marker id="open" markerWidth="12" markerHeight="12" refX="10" refY="4.5" orient="auto">
  <path d="M0,0 L10,4.5 L0,9" fill="none" stroke="#000000" stroke-width="1.2"/>
</marker>
</defs>'''


def esc(s):
    return s.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;')



def est_w(t):
    w = 0
    for ch in t:
        w += 12.2 if ord(ch) > 127 else 6.9
    return w

class Sequence:
    def __init__(self, w, lifelines, names, top=86, gap=42):
        self.w = w
        self.h = 0
        self.ll = lifelines
        self.names = names
        self.ops, self.alts, self.spans = [], [], {}
        self.y = top
        self.gap = gap

    def _span(self, i, y):
        lo, hi = self.spans.get(i, (y, y))
        self.spans[i] = (min(lo, y), max(hi, y))

    def msg(self, a, b, text, ret=False):
        y = self.y
        self.y += self.gap
        self._span(a, y); self._span(b, y)
        self.ops.append(('msg', a, b, y, text, ret))

    def self_msg(self, a, text):
        y = self.y
        self.y += 46
        self._span(a, y)
        self.ops.append(('self', a, y, text))

    def alt_open(self, i1, i2, cond, label='alt'):
        self.alts.append({'y0': self.y - 3, 'i1': i1, 'i2': i2, 'label': label,
                          'cond': cond, 'splits': [], 'y1': None})
        self.y += 34

    def alt_else(self, cond):
        a = self.alts[-1]
        a['splits'].append((self.y - 7, cond))
        self.y += 22

    def alt_end(self):
        a = self.alts[-1]
        a['y1'] = self.y - 22
        self.y += 22

    def headline(self):
        out = []
        for x, n in zip(self.ll, self.names):
            lines = n.split('\n')
            h = 32 if len(lines) == 1 else 44
            w = 124
            out.append(f'<rect x="{x-w/2}" y="28" width="{w}" height="{h}" fill="#ffffff" stroke="#000000" stroke-width="1.1"/>')
            cy = 28 + (21 if len(lines) == 1 else 19)
            for ln in lines:
                out.append(f'<text x="{x}" y="{cy}" text-anchor="middle" font-size="12" fill="#000000" '
                           f'font-family="{FONT}">{esc(ln)}</text>')
                cy += 14
            out.append(f'<line x1="{x}" y1="{28+h}" x2="{x}" y2="{self.h-14}" stroke="#000000" '
                       f'stroke-width="1" stroke-dasharray="4,3"/>')
        return '\n'.join(out)

    def render(self):
        parts = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{self.w}" height="{self.h}" '
                 f'viewBox="0 0 {self.w} {self.h}">', DEFS,
                 f'<rect width="{self.w}" height="{self.h}" fill="#ffffff"/>', self.headline()]

        for i, (lo, hi) in sorted(self.spans.items()):
            x = self.ll[i]
            parts.append(f'<rect x="{x-5}" y="{lo-8}" width="10" height="{hi-lo+18}" '
                         f'fill="#ffffff" stroke="#000000" stroke-width="0.8"/>')

        for a in self.alts:
            x1 = self.ll[a['i1']] - 56
            x2 = self.ll[a['i2']] + 56
            y0, y1 = a['y0'], a['y1']
            parts.append(f'<rect x="{x1}" y="{y0}" width="{x2-x1}" height="{y1-y0}" fill="none" stroke="#000000" stroke-width="1.1"/>')
            tabw = 46
            parts.append(f'<path d="M{x1},{y0} h{tabw} v11 l-6,6 h-{tabw-6} z" fill="#ffffff" stroke="#000000" stroke-width="1.1"/>')
            parts.append(f'<text x="{x1+tabw/2}" y="{y0+12.5}" text-anchor="middle" font-size="11" font-weight="700" '
                         f'fill="#000000" font-family="{MONO}">{a["label"]}</text>')
            parts.append(f'<text x="{x1+tabw+14}" y="{y0+12.5}" font-size="11" fill="#000000" '
                         f'font-family="{MONO}">{esc(a["cond"])}</text>')
            for sy, sc in a['splits']:
                parts.append(f'<line x1="{x1}" y1="{sy}" x2="{x2}" y2="{sy}" stroke="#000000" stroke-width="1" stroke-dasharray="5,3"/>')
                parts.append(f'<text x="{x1+11}" y="{sy+15}" font-size="11" fill="#000000" font-family="{MONO}">{esc(sc)}</text>')

        for op in self.ops:
            if op[0] == 'msg':
                _, a, b, y, text, ret = op
                x1, x2 = self.ll[a], self.ll[b]
                x1 += 5 if x2 > x1 else -5
                x2 -= 5 if x2 > x1 else -5
                dash = ' stroke-dasharray="6,4"' if ret else ''
                mk = 'open' if ret else 'filled'
                parts.append(f'<line x1="{x1}" y1="{y}" x2="{x2}" y2="{y}" stroke="#000000" stroke-width="1.1"{dash} marker-end="url(#{mk})"/>')
                cx = (x1 + x2) / 2
                lines = text.split('\n')
                wmax = max(est_w(ln) for ln in lines)
                bh = 13 * (len(lines) - 1) + 12
                ry = y - 6 - (len(lines) - 1) * 13 - 11
                parts.append(f'<rect x="{cx-wmax/2-3}" y="{ry}" width="{wmax+6}" height="{bh}" fill="#ffffff"/>')
                for k, ln in enumerate(lines):
                    ty = y - 6 - (len(lines) - 1 - k) * 13
                    parts.append(f'<text x="{cx}" y="{ty}" text-anchor="middle" font-size="12" fill="#000000" '
                                 f'font-family="{FONT}">{esc(ln)}</text>')
            else:
                _, a, y, text = op
                x = self.ll[a]
                parts.append(f'<path d="M{x+5},{y} h36 v20 h-36" fill="none" stroke="#000000" stroke-width="1.1" marker-end="url(#filled)"/>')
                tw = est_w(text)
                parts.append(f'<rect x="{x+46}" y="{y+3}" width="{tw+4}" height="14" fill="#ffffff"/>')
                parts.append(f'<text x="{x+48}" y="{y+13}" font-size="12" fill="#000000" font-family="{FONT}">{esc(text)}</text>')

        parts.append('</svg>')
        return '\n'.join(parts)

    def write(self, name):
        self.h = int(self.y + 14)
        html = (f'<!DOCTYPE html><html><head><meta charset="utf-8"><style>html,body{{margin:0;padding:0;'
                f'background:#fff}}svg{{display:block}}</style></head><body>{self.render()}</body></html>')
        base = os.path.dirname(os.path.abspath(__file__))
        p_html = os.path.join(base, name + '.html')
        open(p_html, 'w', encoding='utf-8').write(html)
        p_png = os.path.join(base, 'fig', name + '.png')
        subprocess.run([r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe',
                        '--headless=new', '--disable-gpu', f'--screenshot={p_png}',
                        f'--window-size={self.w},{self.h}', '--force-device-scale-factor=2',
                        pathlib.Path(p_html).as_uri()],
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        print('rendered', name, self.w, 'x', self.h)


# ============ UC1 登记存证（5 条生命线） ============
s = Sequence(814, [78, 243, 416, 586, 746],
             [':Web 前端', ':EvidenceService', '指纹服务\n(FastAPI)',
              ':AIContentEvidence\n(合约)', ':MySQL\n(索引库)'], top=90)
s.msg(0, 1, 'POST /evidence/upload(file)')
s.msg(1, 2, 'POST /api/fingerprint')
s.msg(2, 1, 'vector_hex + model', ret=True)
s.self_msg(1, 'key = SHA-256(向量字节)')
s.msg(1, 3, 'exists(key)')
s.msg(3, 1, 'true / false', ret=True)
s.alt_open(0, 4, '[链上已存在]')
s.msg(1, 0, '首次凭证（无新交易）', ret=True)
s.alt_else('[不存在]')
s.msg(1, 3, 'store(key, type, model,\ncreator, meta)')
s.msg(3, 1, 'receipt(txHash, block, status=0)', ret=True)
s.msg(1, 4, 'INSERT ai_evidence')
s.msg(4, 1, '1 row', ret=True)
s.msg(1, 0, '凭证 confirmed', ret=True)
s.alt_end()
s.write('f2_登记顺序图')

# ============ UC3 按文件查证（4 条生命线） ============
t = Sequence(760, [80, 268, 470, 664],
             [':Web 前端', ':EvidenceService', '指纹服务\n(FastAPI)',
              ':AIContentEvidence\n(合约)'], top=90)
t.msg(0, 1, 'POST /evidence/query-by-file')
t.msg(1, 2, 'POST /api/fingerprint')
t.msg(2, 1, 'vector_hex + model', ret=True)
t.self_msg(1, 'key = SHA-256(向量字节)')
t.msg(1, 3, 'query(key)  eth_call')
t.msg(3, 1, 'Evidence 五字段', ret=True)
t.alt_open(1, 3, '[链上命中]')
t.self_msg(1, 'found = true')
t.alt_else('[require "evidence not found"]')
t.self_msg(1, 'found = false（业务结果）')
t.alt_end()
t.msg(1, 0, '{found, record, key}', ret=True)
t.write('f3_查证顺序图')

# ============ UC6 存证对账（4 条生命线） ============
u = Sequence(760, [85, 282, 492, 680],
             ['运维人员\n(定时任务)', ':ReconcileService', ':AIContentEvidence\n(合约)',
              ':MySQL\n(ai_evidence)'], top=90)
u.msg(0, 1, 'GET /evidence/reconcile')
u.msg(1, 3, 'countAll()')
u.msg(3, 1, 'dbCount', ret=True)
u.msg(1, 2, 'totalCount()')
u.msg(2, 1, 'chainCount', ret=True)
u.msg(1, 3, 'selectAllKeys()')
u.msg(3, 1, '全部指纹键', ret=True)
u.alt_open(1, 3, '[每条索引记录]', label='loop')
u.msg(1, 2, 'exists(key)')
u.msg(2, 1, 'true / false', ret=True)
u.self_msg(1, '异常→skipped；不存在→待删集')
u.alt_end()
u.alt_open(0, 3, '[checked ≥ 3 且全部不在链上]')
u.self_msg(1, '安全阀：疑合约地址/群组配置错误')
u.msg(1, 0, '中止，不删任何记录', ret=True)
u.alt_else('[正常收敛]')
u.msg(1, 3, 'deleteByKey / updateSynced')
u.msg(3, 1, 'ok', ret=True)
u.msg(1, 0, '{checked, confirmed,\nremoved, skipped}', ret=True)
u.alt_end()
u.write('f4_对账顺序图')
