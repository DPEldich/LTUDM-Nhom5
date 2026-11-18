from pathlib import Path
import base64
import json
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

sys.stdout.reconfigure(encoding="utf-8")
HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
DEST = ROOT / "Báo Cáo CK" / "C3"
CHROME = Path(r"C:\Program Files (x86)\Google\Chrome\Application\chrome.exe")
PROFILE = HERE / "svg-export-profile"
NS = "http://www.w3.org/2000/svg"
ET.register_namespace("", NS)

ARTIFACTS = [
    ("architecture", "3.2-kien-truc-he-thong.svg", "Kiến trúc hệ thống AlgoVisual"),
    ("packages", "3.2-module-package.svg", "Module và package chính"),
    ("classes", "3.2-so-do-lop.svg", "Các lớp nghiệp vụ chính phía server"),
]

EXPORT_JS = r"""
window.addEventListener('load', () => {
  const svg = document.querySelector('svg');
  svg.setAttribute('xmlns', 'http://www.w3.org/2000/svg');
  svg.setAttribute('lang', 'vi');
  const mode = MODE;
  const heading = HEADING;
  svg.querySelector('[id="archify-diagram-description"]').textContent = heading;
  svg.querySelectorAll('.semantic-sigil, .cl-badge, .cl-vis-chip, [fill="url(#grid)"]').forEach(e => e.remove());
  if (mode !== 'classes') svg.querySelectorAll('[data-legend]').forEach(e => e.remove());
  svg.querySelectorAll('text').forEach(t => {
    t.style.fontFamily = 'Arial, sans-serif';
    if (mode !== 'classes') {
      if (t.hasAttribute('data-node-label')) {
        t.style.fontSize = '20px';
        t.style.fontWeight = '700';
        t.setAttribute('y', Number(t.getAttribute('y')) - 4);
      } else if (t.closest('[data-node-id]')) {
        t.style.fontSize = '14px';
        t.setAttribute('y', Number(t.getAttribute('y')) + 6);
      } else if (t.closest('[data-edge-id]')) t.style.fontSize = '14px';
      else t.style.fontSize = '12px';
    } else {
      if (t.hasAttribute('data-node-label')) t.style.fontSize = '15px';
      else if (t.hasAttribute('data-class-member')) t.style.fontSize = '14px';
      const labels = {'Legend': 'Quan hệ', 'Depends on': 'Khởi tạo / phụ thuộc', 'Association': 'Tham chiếu'};
      if (labels[t.textContent]) t.textContent = labels[t.textContent];
    }
  });
  svg.querySelectorAll('g[data-edge-id]').forEach(g => {
    const text = g.querySelector('text');
    const mask = g.querySelector('rect.c-mask');
    if (!text || !mask) return;
    const b = text.getBBox();
    mask.setAttribute('x', b.x - 6);
    mask.setAttribute('y', b.y - 3);
    mask.setAttribute('width', b.width + 12);
    mask.setAttribute('height', b.height + 6);
  });
  if (mode === 'classes') {
    const second = svg.querySelector('[data-legend-semantic-kind="association"]');
    if (second) second.setAttribute('transform', 'translate(65 0)');
  }
  const props = ['fill','stroke','stroke-width','stroke-dasharray','stroke-dashoffset',
    'stroke-linecap','stroke-linejoin','stroke-opacity','fill-opacity','opacity',
    'font-family','font-size','font-weight','font-style','text-anchor','dominant-baseline',
    'paint-order','color','visibility','display'];
  const original = [svg, ...svg.querySelectorAll('*')];
  const styles = original.map(e => {
    const s = getComputedStyle(e);
    return props.map(k => [k, s.getPropertyValue(k)]);
  });
  const clone = svg.cloneNode(true);
  [clone, ...clone.querySelectorAll('*')].forEach((e, i) => {
    e.removeAttribute('style');
    for (const [k, v] of styles[i]) {
      if (k === 'display' || k === 'visibility') continue;
      e.setAttribute(k, v);
    }
    for (const a of [...e.attributes]) {
      if (a.name.startsWith('data-') || a.name.startsWith('on') ||
          ['tabindex','class','aria-pressed','aria-label'].includes(a.name)) e.removeAttribute(a.name);
    }
    if (e.getAttribute('role') === 'button') e.removeAttribute('role');
  });
  clone.querySelectorAll('style, script, animate, animateTransform, animateMotion').forEach(e => e.remove());
  const bounds = svg.getBBox();
  const width = Number(svg.viewBox.baseVal.width);
  const height = Math.ceil(bounds.y + bounds.height + 75);
  clone.setAttribute('viewBox', `0 0 ${width} ${height}`);
  clone.setAttribute('width', width);
  clone.setAttribute('height', height);
  const content = document.createElementNS('http://www.w3.org/2000/svg', 'g');
  content.setAttribute('transform', 'translate(0 44)');
  for (const el of [...clone.children]) {
    if (!['defs','title','desc'].includes(el.localName)) content.appendChild(el);
  }
  const bg = document.createElementNS('http://www.w3.org/2000/svg', 'rect');
  bg.setAttribute('width', width); bg.setAttribute('height', height); bg.setAttribute('fill', '#ffffff');
  clone.appendChild(bg);
  const title = document.createElementNS('http://www.w3.org/2000/svg', 'text');
  title.setAttribute('x', 32); title.setAttribute('y', 30);
  title.setAttribute('fill', '#172b4d'); title.setAttribute('font-family', 'Arial, sans-serif');
  title.setAttribute('font-size', '23'); title.setAttribute('font-weight', '700');
  title.textContent = heading;
  clone.appendChild(title);
  clone.appendChild(content);
  if (mode === 'packages') {
    const note = document.createElementNS('http://www.w3.org/2000/svg', 'text');
    note.setAttribute('x', '32'); note.setAttribute('y', '53');
    note.setAttribute('font-family', 'Arial, sans-serif');
    note.setAttribute('font-size', '13'); note.setAttribute('fill', '#475569');
    note.textContent = 'Mũi tên biểu thị phụ thuộc module.';
    clone.appendChild(note);
  }
  const result = new XMLSerializer().serializeToString(clone);
  const bytes = new TextEncoder().encode(result);
  let binary = ''; for (const byte of bytes) binary += String.fromCharCode(byte);
  document.body.textContent = 'SVG_BASE64_BEGIN' + btoa(binary) + 'SVG_BASE64_END';
});
"""


def chrome(*args):
    proc = subprocess.run(
        [str(CHROME), "--headless=new", "--disable-gpu", "--no-first-run",
         "--no-default-browser-check", f"--user-data-dir={PROFILE}", *args],
        capture_output=True, timeout=45, creationflags=subprocess.CREATE_NO_WINDOW,
    )
    if proc.returncode:
        raise RuntimeError(proc.stderr.decode("utf-8", errors="replace")[-2000:])
    return proc.stdout.decode("utf-8", errors="replace")


checks = []
for slug, filename, heading in ARTIFACTS:
    source = (HERE / f"{slug}.html").read_text(encoding="utf-8")
    source = re.sub(r"<script\b[\s\S]*?</script>", "", source, flags=re.I)
    source = re.sub(r'(<html\b[^>]*?)\sdata-theme="[^"]*"', r'\1', source)
    source = source.replace("<html ", '<html data-theme="light" ', 1)
    javascript = EXPORT_JS.replace("MODE", json.dumps(slug)).replace("HEADING", json.dumps(heading))
    source = source.replace("</body>", f"<script>{javascript}</script></body>")
    temporary = HERE / f"{slug}.export.html"
    temporary.write_text(source, encoding="utf-8")
    dom = chrome("--dump-dom", "--virtual-time-budget=1200", temporary.as_uri())
    match = re.search(r"SVG_BASE64_BEGIN([A-Za-z0-9+/=]+)SVG_BASE64_END", dom)
    assert match, f"SVG serialization failed: {slug}"
    raw = base64.b64decode(match.group(1)).decode("utf-8")
    svg = ET.fromstring(raw)
    assert svg.tag == f"{{{NS}}}svg"
    # Office-compatible SVG colors: replace CSS Color 4 values with sRGB hex.
    for element in svg.iter():
        for attribute in ("fill", "stroke", "color"):
            value = element.get(attribute, "")
            color = re.fullmatch(r"color\(srgb\s+([\d.]+)\s+([\d.]+)\s+([\d.]+)(?:\s*/\s*([\d.]+))?\)", value)
            if color:
                rgb = [max(0, min(255, round(float(v) * 255))) for v in color.groups()[:3]]
                element.set(attribute, "#" + "".join(f"{v:02x}" for v in rgb))
                if color.group(4) and attribute in ("fill", "stroke"):
                    opacity = attribute + "-opacity"
                    element.set(opacity, str(float(element.get(opacity, "1")) * float(color.group(4))))
    raw = ET.tostring(svg, encoding="unicode")
    assert not re.search(r"<(?:script|animate)\b|var\(--|onload=|<foreignObject\b", raw)
    labels = ["".join(t.itertext()) for t in svg.iter(f"{{{NS}}}text")]
    assert heading in labels
    destination = DEST / filename
    destination.write_text('<?xml version="1.0" encoding="UTF-8"?>\n' + raw, encoding="utf-8")
    dimensions = svg.get("viewBox").split()
    width, height = int(dimensions[2]), int(dimensions[3])
    preview = HERE / f"{slug}.png"
    chrome(f"--screenshot={preview}", f"--window-size={width},{height}", "--hide-scrollbars", destination.as_uri())
    checks.append({"file": str(destination), "size": destination.stat().st_size,
                   "width": width, "height": height, "labels": len(labels)})

(HERE / "svg-checks.json").write_text(json.dumps(checks, ensure_ascii=False, indent=2), encoding="utf-8")
print(json.dumps(checks, ensure_ascii=False, indent=2))
