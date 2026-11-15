from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

ROOT=Path(__file__).resolve().parents[1]
out=Path(sys.argv[1]).resolve()
document=(out/'database-diagram.html').read_text(encoding='utf-8')
markup=re.search(r'<svg\b[\s\S]*?</svg>',document).group(0)
markup=re.sub(r'<style\b[^>]*>[\s\S]*?</style>','',markup)
svg=ET.fromstring(markup)
svg.set('xmlns','http://www.w3.org/2000/svg')
svg.set('lang','vi')
svg.set('viewBox','0 0 1858 1050')
svg.set('width','1858')
svg.set('height','1050')
svg.attrib.pop('data-animation',None)
style=ET.Element('style')
style.text='''
svg{--text-muted:#b6c4d5;--mask:#10151c;--lane-stroke:#425267;font-family:Arial,sans-serif;background:#10151c}
text{font-family:Arial,sans-serif}.t-primary{fill:#e8eef5}.t-muted,.er-type{fill:#b6c4d5}.t-database{fill:#cfb8ff}.t-messagebus{fill:#ffba82}
.c-mask{fill:#10151c;stroke:none}.c-grid{fill:none;stroke:#344050}.a-default,.a-dashed{fill:none;stroke:#a4b4c8;stroke-width:1.7}.a-dashed{stroke-dasharray:6 4}
.m-default,.m-dashed{fill:#a4b4c8}.m-emphasis{fill:#70dbb0}.m-security{fill:#ff96aa}.s-database{color:#cfb8ff}
.er-hue-database{--hue:#c5b0ff;--wash:#29243d}.er-hue-backend{--hue:#79d8b3;--wash:#182e2d}.er-hue-frontend{--hue:#7dd8ed;--wash:#172c38}.er-hue-cloud{--hue:#ebc376;--wash:#30291e}
.er-band{fill:none;stroke:#344050;stroke-dasharray:none}.er-band-pill,.er-table-header{fill:var(--wash);stroke:none}.er-band-label{fill:var(--hue)}
.er-table{fill:#171e28;stroke:var(--hue);stroke-width:1}.er-table-cap{stroke:var(--hue)}.er-header-rule{stroke:#425267}.er-row-rule{stroke-opacity:0}.er-zebra{fill:#202936}.er-name-pk{font-weight:700}
.er-key-badge{fill:#302844;stroke:none}.er-key-badge[data-er-badge="fk"]{fill:#3a2a20}.er-key-badge[data-er-badge="uk"]{fill:none;stroke:#74849b}.er-key-badge+text{text-anchor:middle}
.er-legend-hit{fill:transparent}.er-legend-route,.er-legend-edge,.er-legend-divider{stroke:#9cacc0;stroke-linecap:round}.er-legend-glyph{fill:none;stroke:#b6c4d5}
'''
svg.insert(0,style)
bg=ET.Element('rect',{'x':'0','y':'0','width':'1858','height':'1050','fill':'#10151c'})
svg.insert(1,bg)
for parent in list(svg.iter()):
    for child in list(parent):
        if 'semantic-sigil' in child.get('class','').split():
            parent.remove(child)
translated={'Legend':'Chú giải','Primary key':'Khóa chính','Foreign key':'Khóa ngoại','Unique key':'Khóa duy nhất','One':'Một','Many':'Nhiều','Optional':'Có thể vắng'}
for element in svg.iter():
    for attribute in list(element.attrib):
        if attribute.lower().startswith('on') or attribute=='tabindex':
            del element.attrib[attribute]
    if element.tag=='desc':
        element.text='Bảy bảng, 56 trường và bảy khóa ngoại của algovisual.public; mọi khóa ngoại đều ON DELETE CASCADE.'
    if element.tag=='text':
        if element.text in translated: element.text=translated[element.text]
        classes=element.get('class','')
        if element.text in ('PK','FK','UK'): element.set('font-size','10')
        elif 'er-title' in classes: element.set('font-size','16')
        elif 'er-type' in classes: element.set('font-size','13')
        else: element.set('font-size','14')

# Domain pills are decorative; the full-width domain frame identifies the group.
for element in svg.iter():
    if element.get('class')=='er-band-pill':
        element.set('fill','none')
        element.set('class','domain-label-background')

notes=[
 ('AlgoVisual · algovisual.public · 7 bảng / 56 trường / 7 FK · 15/11/2026',930,True),
 ('PK ghép: dataset_stars(dataset_id, user_id); account_usages(user_id, run_id).',958,False),
 ('UK ghép: dataset_load_events(dataset_id, user_id, idempotency_key); idempotency_records(user_id, operation, idempotency_key).',984,False),
 ('NULL: cột được phép trống. Mọi FK: ON DELETE CASCADE. run_id và idempotency_key không phải FK. migration_history đứng độc lập.',1010,False),
 ('Phía con đều 0..n. Riêng datasets.owner_id cho phép 0..1 chủ sở hữu. Đường liền: FK thuộc PK; nét đứt: FK không thuộc PK.',1036,False)
]
for text,y,bold in notes:
    node=ET.SubElement(svg,'text',{'x':'24','y':str(y),'fill':'#e8eef5' if bold else '#b6c4d5','font-size':'16' if bold else '14','font-weight':'700' if bold else '400'})
    node.text=text
ET.indent(svg,space='  ')
result=ET.tostring(svg,encoding='unicode')
assert '<script' not in result.lower()
assert '<animate' not in result.lower()
assert 'onload=' not in result.lower()
assert len([e for e in svg.iter() if 'data-er-row' in e.attrib])==56
(ROOT/'ERD.svg').write_text('<?xml version="1.0" encoding="UTF-8"?>\n'+result,encoding='utf-8')
print('Exported ERD.svg: 7 tables, 56 columns; static SVG with Arial.')
