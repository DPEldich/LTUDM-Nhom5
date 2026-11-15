import re
import os
from docx import Document
from docx.shared import Inches, Pt, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import parse_xml
from docx.oxml.ns import nsdecls

def create_report_docx(md_path, docx_path):
    if not os.path.exists(md_path):
        print(f"Skipping (not found): {md_path}")
        return

    doc = Document()
    base_dir = os.path.dirname(os.path.abspath(md_path))

    # Set Margins (Standard VN University Thesis: Left 3cm, Right 2cm, Top 2cm, Bottom 2cm)
    for section in doc.sections:
        section.top_margin = Inches(0.79)     # 2 cm
        section.bottom_margin = Inches(0.79)  # 2 cm
        section.left_margin = Inches(1.18)    # 3 cm
        section.right_margin = Inches(0.79)   # 2 cm

    # Base Normal Style
    style_normal = doc.styles['Normal']
    style_normal.font.name = 'Times New Roman'
    style_normal.font.size = Pt(13)
    style_normal.font.color.rgb = RGBColor(0x11, 0x18, 0x27)

    with open(md_path, 'r', encoding='utf-8') as f:
        lines = f.readlines()

    in_code_block = False
    is_mermaid_block = False
    code_lines = []

    in_table = False
    table_lines = []

    def add_styled_run(paragraph, text, is_bold=False, is_italic=False, is_code=False):
        run = paragraph.add_run(text)
        run.font.name = 'Times New Roman'
        run.font.size = Pt(13)
        run.bold = is_bold
        run.italic = is_italic
        if is_code:
            run.font.name = 'Courier New'
            run.font.size = Pt(11.5)
            run.font.color.rgb = RGBColor(0x7C, 0x3A, 0xED)
        return run

    def parse_inline_formatting(paragraph, text, font_size=13):
        pattern = re.compile(r'(`[^`]+`|\*\*\*[^*]+\*\*\*|\*\*[^*]+\*\*|\*[^*]+\*)')
        parts = pattern.split(text)
        for part in parts:
            if not part:
                continue
            if part.startswith('`') and part.endswith('`'):
                r = add_styled_run(paragraph, part[1:-1], is_code=True)
                r.font.size = Pt(font_size - 1.5)
            elif part.startswith('***') and part.endswith('***'):
                r = add_styled_run(paragraph, part[3:-3], is_bold=True, is_italic=True)
                r.font.size = Pt(font_size)
            elif part.startswith('**') and part.endswith('**'):
                r = add_styled_run(paragraph, part[2:-2], is_bold=True)
                r.font.size = Pt(font_size)
            elif part.startswith('*') and part.endswith('*'):
                r = add_styled_run(paragraph, part[1:-1], is_italic=True)
                r.font.size = Pt(font_size)
            else:
                r = add_styled_run(paragraph, part)
                r.font.size = Pt(font_size)

    def flush_table(lines_to_render):
        if not lines_to_render:
            return
        rows_data = []
        for l in lines_to_render:
            if re.match(r'^\s*\|?\s*[-:]+[-| :]*\|?\s*$', l):
                continue
            cols = [c.strip() for c in l.strip().strip('|').split('|')]
            rows_data.append(cols)

        if not rows_data:
            return

        max_cols = max(len(r) for r in rows_data)
        table = doc.add_table(rows=len(rows_data), cols=max_cols)
        table.autofit = True

        for row_idx, r_data in enumerate(rows_data):
            row = table.rows[row_idx]
            is_header = (row_idx == 0)
            for col_idx in range(max_cols):
                cell = row.cells[col_idx]
                cell_text = r_data[col_idx] if col_idx < len(r_data) else ""
                
                if is_header:
                    shd = parse_xml(r'<w:shd {} w:fill="E0E7FF"/>'.format(nsdecls('w')))
                    cell._tc.get_or_add_tcPr().append(shd)
                else:
                    if row_idx % 2 == 1:
                        shd = parse_xml(r'<w:shd {} w:fill="F9FAFB"/>'.format(nsdecls('w')))
                        cell._tc.get_or_add_tcPr().append(shd)

                borders = parse_xml(r'<w:tcBorders {}><w:top w:val="single" w:sz="4" w:space="0" w:color="D1D5DB"/><w:bottom w:val="single" w:sz="4" w:space="0" w:color="D1D5DB"/><w:left w:val="single" w:sz="4" w:space="0" w:color="D1D5DB"/><w:right w:val="single" w:sz="4" w:space="0" w:color="D1D5DB"/></w:tcBorders>'.format(nsdecls('w')))
                cell._tc.get_or_add_tcPr().append(borders)

                p = cell.paragraphs[0]
                p.alignment = WD_ALIGN_PARAGRAPH.CENTER if is_header else WD_ALIGN_PARAGRAPH.LEFT
                p.paragraph_format.space_before = Pt(3)
                p.paragraph_format.space_after = Pt(3)
                p.paragraph_format.line_spacing = 1.15
                if is_header:
                    r = p.add_run(cell_text)
                    r.font.name = 'Times New Roman'
                    r.font.size = Pt(11)
                    r.bold = True
                    r.font.color.rgb = RGBColor(0x1E, 0x1B, 0x4B)
                else:
                    parse_inline_formatting(p, cell_text, font_size=11)

    i = 0
    while i < len(lines):
        raw_line = lines[i].rstrip('\r\n')

        # Check markdown image: ![caption](path)
        img_match = re.match(r'^\s*!\[(.*?)\]\((.*?)\)\s*$', raw_line)
        if img_match:
            caption = img_match.group(1)
            rel_path = img_match.group(2)
            # Resolve image path
            img_full = os.path.normpath(os.path.join(base_dir, rel_path))
            
            # If path points to svg, prefer png if exists
            if img_full.endswith('.svg'):
                png_variant = img_full[:-4] + '.png'
                if os.path.exists(png_variant):
                    img_full = png_variant
            
            if os.path.exists(img_full):
                p_img = doc.add_paragraph()
                p_img.alignment = WD_ALIGN_PARAGRAPH.CENTER
                p_img.paragraph_format.space_before = Pt(14)
                p_img.paragraph_format.space_after = Pt(4)
                run_img = p_img.add_run()
                run_img.add_picture(img_full, width=Inches(6.0))
            else:
                print(f"Warning: Image not found: {img_full}")
            i += 1
            continue

        # Check figure caption: *Hình X.Y: ...*
        cap_match = re.match(r'^\s*\*([Hh]ình\s+\d+\.\d+.*)\*\s*$', raw_line)
        if cap_match:
            cap_text = cap_match.group(1)
            p_cap = doc.add_paragraph()
            p_cap.alignment = WD_ALIGN_PARAGRAPH.CENTER
            p_cap.paragraph_format.space_before = Pt(2)
            p_cap.paragraph_format.space_after = Pt(12)
            run_cap = p_cap.add_run(cap_text)
            run_cap.font.name = 'Times New Roman'
            run_cap.font.size = Pt(11)
            run_cap.italic = True
            run_cap.bold = True
            run_cap.font.color.rgb = RGBColor(0x4B, 0x55, 0x63)
            i += 1
            continue

        # Check code block toggle
        if raw_line.strip().startswith('```'):
            if in_code_block:
                if not is_mermaid_block:
                    # Render standard code block
                    table = doc.add_table(rows=1, cols=1)
                    table.autofit = False
                    cell = table.cell(0, 0)
                    shd = parse_xml(r'<w:shd {} w:fill="F3F4F6"/>'.format(nsdecls('w')))
                    cell._tc.get_or_add_tcPr().append(shd)
                    borders = parse_xml(r'<w:tcBorders {}><w:top w:val="single" w:sz="6" w:space="0" w:color="E5E7EB"/><w:bottom w:val="single" w:sz="6" w:space="0" w:color="E5E7EB"/><w:left w:val="single" w:sz="4" w:space="0" w:color="E5E7EB"/><w:right w:val="single" w:sz="4" w:space="0" w:color="E5E7EB"/></w:tcBorders>'.format(nsdecls('w')))
                    cell._tc.get_or_add_tcPr().append(borders)
                    p = cell.paragraphs[0]
                    p.paragraph_format.space_before = Pt(4)
                    p.paragraph_format.space_after = Pt(4)
                    p.paragraph_format.line_spacing = 1.15
                    code_text = '\n'.join(code_lines)
                    run = p.add_run(code_text)
                    run.font.name = 'Courier New'
                    run.font.size = Pt(9.5)
                    run.font.color.rgb = RGBColor(0x1F, 0x29, 0x37)
                code_lines = []
                in_code_block = False
                is_mermaid_block = False
            else:
                in_code_block = True
                is_mermaid_block = 'mermaid' in raw_line.strip().lower()
                code_lines = []
            i += 1
            continue

        if in_code_block:
            code_lines.append(raw_line)
            i += 1
            continue

        # Check markdown table
        if raw_line.strip().startswith('|') and raw_line.strip().endswith('|'):
            table_lines.append(raw_line)
            in_table = True
            i += 1
            continue
        else:
            if in_table:
                flush_table(table_lines)
                table_lines = []
                in_table = False

        # Blank line
        if not raw_line.strip():
            i += 1
            continue

        # Horizontal rule
        if raw_line.strip() == '---':
            p = doc.add_paragraph()
            p.paragraph_format.space_before = Pt(6)
            p.paragraph_format.space_after = Pt(6)
            p_border = parse_xml(r'<w:pBdr {}><w:bottom w:val="single" w:sz="6" w:space="1" w:color="D1D5DB"/></w:pBdr>'.format(nsdecls('w')))
            p._p.get_or_add_pPr().append(p_border)
            i += 1
            continue

        # Heading 1: # ...
        if raw_line.startswith('# '):
            p = doc.add_paragraph()
            p.alignment = WD_ALIGN_PARAGRAPH.CENTER
            p.paragraph_format.space_before = Pt(20)
            p.paragraph_format.space_after = Pt(12)
            p.paragraph_format.keep_with_next = True
            run = p.add_run(raw_line[2:].strip())
            run.font.name = 'Times New Roman'
            run.font.size = Pt(16)
            run.bold = True
            run.font.color.rgb = RGBColor(0x1E, 0x1B, 0x4B)
            i += 1
            continue

        # Heading 2: ## ...
        if raw_line.startswith('## '):
            p = doc.add_paragraph()
            p.paragraph_format.space_before = Pt(14)
            p.paragraph_format.space_after = Pt(6)
            p.paragraph_format.keep_with_next = True
            run = p.add_run(raw_line[3:].strip())
            run.font.name = 'Times New Roman'
            run.font.size = Pt(14)
            run.bold = True
            run.font.color.rgb = RGBColor(0x31, 0x2E, 0x81)
            i += 1
            continue

        # Heading 3: ### ...
        if raw_line.startswith('### '):
            p = doc.add_paragraph()
            p.paragraph_format.space_before = Pt(10)
            p.paragraph_format.space_after = Pt(4)
            p.paragraph_format.keep_with_next = True
            run = p.add_run(raw_line[4:].strip())
            run.font.name = 'Times New Roman'
            run.font.size = Pt(13)
            run.bold = True
            run.font.color.rgb = RGBColor(0x43, 0x38, 0xCA)
            i += 1
            continue

        # Heading 4: #### ...
        if raw_line.startswith('#### '):
            p = doc.add_paragraph()
            p.paragraph_format.space_before = Pt(8)
            p.paragraph_format.space_after = Pt(3)
            p.paragraph_format.keep_with_next = True
            run = p.add_run(raw_line[5:].strip())
            run.font.name = 'Times New Roman'
            run.font.size = Pt(13)
            run.bold = True
            run.italic = True
            run.font.color.rgb = RGBColor(0x37, 0x41, 0x51)
            i += 1
            continue

        # Bullet point: - ...
        if raw_line.strip().startswith('- '):
            p = doc.add_paragraph(style='List Bullet')
            p.alignment = WD_ALIGN_PARAGRAPH.JUSTIFY
            p.paragraph_format.space_before = Pt(2)
            p.paragraph_format.space_after = Pt(2)
            p.paragraph_format.line_spacing = 1.3
            text = raw_line.strip()[2:]
            parse_inline_formatting(p, text)
            i += 1
            continue

        # Numbered list: 1. ...
        num_match = re.match(r'^\s*(\d+)\.\s+(.*)$', raw_line)
        if num_match:
            p = doc.add_paragraph(style='List Number')
            p.alignment = WD_ALIGN_PARAGRAPH.JUSTIFY
            p.paragraph_format.space_before = Pt(2)
            p.paragraph_format.space_after = Pt(2)
            p.paragraph_format.line_spacing = 1.3
            text = num_match.group(2)
            parse_inline_formatting(p, text)
            i += 1
            continue

        # Normal paragraph
        p = doc.add_paragraph()
        p.alignment = WD_ALIGN_PARAGRAPH.JUSTIFY
        p.paragraph_format.space_before = Pt(2)
        p.paragraph_format.space_after = Pt(4)
        p.paragraph_format.line_spacing = 1.35
        p.paragraph_format.first_line_indent = Inches(0.35)
        parse_inline_formatting(p, raw_line.strip())
        i += 1

    if in_table:
        flush_table(table_lines)

    try:
        doc.save(docx_path)
        print(f"Generated docx successfully: {docx_path}")
    except PermissionError:
        fallback_path = docx_path[:-5] + "_new.docx"
        doc.save(fallback_path)
        print(f"Warning: {docx_path} is currently open in Microsoft Word. Saved new version to: {fallback_path}")

if __name__ == '__main__':
    script_dir = os.path.dirname(os.path.abspath(__file__))
    repo_root = os.path.abspath(os.path.join(script_dir, "..", ".."))
    report_dir = os.path.join(repo_root, "Report")

    # 1. Convert Chapter 1
    create_report_docx(
        os.path.join(report_dir, "Chuong_1", "Chuong_1_Tong_Quan_De_Tai.md"),
        os.path.join(report_dir, "Chuong_1", "Chuong_1_Tong_Quan_De_Tai.docx")
    )

    # 2. Convert Chapter 2
    create_report_docx(
        os.path.join(report_dir, "Chuong_2", "Chuong_2_Cong_Nghe_Su_Dung.md"),
        os.path.join(report_dir, "Chuong_2", "Chuong_2_Cong_Nghe_Su_Dung.docx")
    )

    # 3. Convert Chapter 3
    create_report_docx(
        os.path.join(report_dir, "Chuong_3", "Chuong_3_Thiet_Ke_He_Thong.md"),
        os.path.join(report_dir, "Chuong_3", "Chuong_3_Thiet_Ke_He_Thong.docx")
    )
