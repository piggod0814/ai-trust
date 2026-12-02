# -*- coding: utf-8 -*-
"""实体类图（按 A4 印刷尺寸设计，画布 760px 对应正文宽 16.2cm）"""
import subprocess, os, pathlib

W, H = 716, 664
FONT = 'Arial, "Microsoft YaHei", sans-serif'
MONO = 'Arial, "Microsoft YaHei", sans-serif'


def esc(s):
    return s.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;')


class Cls:
    def __init__(self, name, stereo, x, y, w, attrs, methods=None, color='#ffffff'):
        self.name, self.stereo, self.x, self.y, self.w = name, stereo, x, y, w
        self.attrs, self.methods, self.color = attrs, methods or [], color
        self.head = 42 if stereo else 30
        self.h = self.head + len(attrs) * 18 + 9
        if self.methods:
            self.h += 8 + len(self.methods) * 18

    def svg(self):
        x, y, w, h = self.x, self.y, self.w, self.h
        p = [f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="#ffffff" stroke="#000000" stroke-width="1.2"/>',
             f'<rect x="{x}" y="{y}" width="{w}" height="{self.head}" fill="{self.color}" stroke="#000000" stroke-width="1.2"/>']
        cy = y + 16
        if self.stereo:
            p.append(f'<text x="{x+w/2}" y="{cy}" text-anchor="middle" font-size="11" fill="#000000" '
                     f'font-family="{MONO}">&#171;{esc(self.stereo)}&#187;</text>')
            cy += 16
        p.append(f'<text x="{x+w/2}" y="{cy}" text-anchor="middle" font-size="13" '
                 f'fill="#000000" font-family="{FONT}">{esc(self.name)}</text>')
        ay = y + self.head
        for a in self.attrs:
            ay += 18
            vis, rest = a[0], a[1:]
            tag = ''
            if '«' in rest:
                rest, note = rest.split('«', 1)
                tag = f'<tspan font-size="10" fill="#000000" font-family="{MONO}"> &#171;{esc(note.rstrip("»"))}&#187;</tspan>'
            p.append(f'<text x="{x+10}" y="{ay}" font-size="12" fill="#000000" font-family="{MONO}">'
                     f'{esc(vis)} {esc(rest)}{tag}</text>')
        if self.methods:
            ay += 8
            p.append(f'<line x1="{x}" y1="{ay}" x2="{x+w}" y2="{ay}" stroke="#000000" stroke-width="0.9"/>')
            for m in self.methods:
                ay += 18
                p.append(f'<text x="{x+10}" y="{ay}" font-size="12" fill="#000000" font-family="{MONO}">{esc(m)}</text>')
        return '\n'.join(p)


classes = [
    Cls('Evidence', 'struct 链上', 30, 40, 310, [
        '+ contentHash: string «PK»',
        '+ contentType: string',
        '+ aiModel: string',
        '+ creator: string',
        '+ metadata: string',
        '+ timestamp: uint256',
    ], color='#eeeeee'),
    Cls('EvidenceRecord', 'entity 链下索引', 420, 40, 310, [
        '+ id: Long «PK»',
        '+ fingerprintKey: String «UK»',
        '+ vectorHex: String',
        '+ vectorDim: Integer',
        '+ algorithm: String',
        '+ contentType: String',
        '+ aiModel: String',
        '+ creator: String',
        '+ metadata: String',
        '+ txHash: String «UK»',
        '+ blockNumber: Long',
        '+ chainTime: Long',
        '+ createdAt: LocalDateTime',
        '+ synced: Integer',
    ], methods=['+ toListItem(): Map'], color='#ffffff'),
    Cls('Certificate', 'VO 凭证', 30, 386, 310, [
        '+ contentId: String',
        '+ fingerprintKey: String',
        '+ contractAddress: String',
        '+ blockNumber: Long',
        '+ txHash: String',
        '+ abiVersion: String',
    ]),
    Cls('VerificationResult', 'VO 核验结论', 420, 386, 310, [
        '+ verdict: Verdict',
        '+ hitKey: String',
        '+ similarity: double',
        '+ threshold: double',
        '+ algorithm: String',
        '+ chainVerified: boolean',
        '+ scanned: int',
    ]),
    Cls('Verdict', 'enumeration', 470, 583, 210, [' SAME', ' UNCERTAIN', ' DIFFERENT']),
]

edges = [
    # EvidenceRecord -> Evidence（派生）
    f'<line x1="420" y1="124" x2="340" y2="124" stroke="#000000" stroke-width="1.1" '
    f'stroke-dasharray="6,4" marker-end="url(#a)"/>'
    f'<text x="380" y="115" text-anchor="middle" font-size="11" fill="#000000" font-family="{FONT}">&#171;derive&#187;</text>',
    # Certificate -> Evidence（引用）
    f'<line x1="185" y1="386" x2="185" y2="199" stroke="#000000" stroke-width="1.1" '
    f'stroke-dasharray="6,4" marker-end="url(#a)"/>'
    f'<text x="192" y="292" font-size="11" fill="#000000" font-family="{FONT}">引用链上记录</text>',
    # VerificationResult -> Certificate（命中后出具）
    f'<line x1="420" y1="455" x2="340" y2="455" stroke="#000000" stroke-width="1.1" '
    f'stroke-dasharray="6,4" marker-end="url(#a)"/>'
    f'<text x="380" y="447" text-anchor="middle" font-size="11" fill="#000000" font-family="{FONT}">命中后出具</text>',
    # VerificationResult -> Verdict（取值范围）
    f'<line x1="575" y1="563" x2="575" y2="583" stroke="#000000" stroke-width="1.1" '
    f'stroke-dasharray="6,4" marker-end="url(#a)"/>'
    f'<text x="590" y="570" font-size="11" fill="#000000" font-family="{FONT}">&#171;type&#187;</text>',
]

svg = f'''<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}">
<defs><marker id="a" markerWidth="10" markerHeight="10" refX="8.5" refY="4" orient="auto">
<path d="M0,0 L9,4 L0,8" fill="none" stroke="#000000" stroke-width="1.1"/></marker></defs>
<rect width="{W}" height="{H}" fill="#ffffff"/>
<g transform="translate(-22,-32)">
{''.join(c.svg() for c in classes)}
{''.join(edges)}
</g>
</svg>'''

base = os.path.dirname(os.path.abspath(__file__))
p_html = os.path.join(base, 'fig_class.html')
open(p_html, 'w', encoding='utf-8').write(
    f'<!DOCTYPE html><html><head><meta charset="utf-8"><style>html,body{{margin:0;padding:0;background:#fff}}'
    f'svg{{display:block}}</style></head><body>{svg}</body></html>')
subprocess.run([r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe',
                '--headless=new', '--disable-gpu', f'--screenshot={os.path.join(base, "fig", "f5_实体类图.png")}',
                f'--window-size={W},{H}', '--force-device-scale-factor=2', pathlib.Path(p_html).as_uri()],
               stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
print('rendered class diagram', W, H)
