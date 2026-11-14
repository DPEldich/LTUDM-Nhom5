import os
import subprocess

def render_svg_to_png(svg_path, png_path, width, height):
    edge_bin = r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"
    if not os.path.exists(edge_bin):
        raise FileNotFoundError("Edge binary not found at: " + edge_bin)

    with open(svg_path, "r", encoding="utf-8") as f:
        svg_content = f.read()

    # Wrap in HTML
    html_content = f"""<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8">
<style>
  * {{ margin: 0; padding: 0; box-sizing: border-box; }}
  body {{ background: #FFFFFF; display: flex; align-items: center; justify-content: center; }}
</style>
</head>
<body>
{svg_content}
</body>
</html>"""

    temp_html = svg_path + ".html"
    with open(temp_html, "w", encoding="utf-8") as f:
        f.write(html_content)

    try:
        cmd = [
            edge_bin,
            "--headless",
            "--disable-gpu",
            f"--screenshot={png_path}",
            f"--window-size={width},{height}",
            temp_html
        ]
        res = subprocess.run(cmd, capture_output=True, text=True, timeout=15)
        if os.path.exists(png_path) and os.path.getsize(png_path) > 0:
            print(f"Rendered {png_path} ({os.path.getsize(png_path)} bytes)")
        else:
            print(f"Failed rendering {png_path}: {res.stderr}")
    finally:
        if os.path.exists(temp_html):
            os.remove(temp_html)

if __name__ == "__main__":
    img_dir = r"d:\java\ltudm\doan\LapTrinhUngDungMang-master\LTUDM-Nhom5\Report\images"
    
    # Diagram 1: Concurrency (850x560)
    render_svg_to_png(
        os.path.join(img_dir, "so_do_mo_hinh_dong_thoi.svg"),
        os.path.join(img_dir, "so_do_mo_hinh_dong_thoi.png"),
        850, 560
    )

    # Diagram 2: Framing (850x360)
    render_svg_to_png(
        os.path.join(img_dir, "so_do_khung_truyen_nhi_phan.svg"),
        os.path.join(img_dir, "so_do_khung_truyen_nhi_phan.png"),
        850, 360
    )

    # Diagram 3: Architecture (850x480)
    render_svg_to_png(
        os.path.join(img_dir, "so_do_kien_truc_he_thong.svg"),
        os.path.join(img_dir, "so_do_kien_truc_he_thong.png"),
        850, 480
    )
