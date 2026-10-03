# UI-12.2 TYPOGRAPHY & TECHNICAL INPUT SYSTEM GUIDE

**Algorithm Studio — JavaFX Desktop Client**  
**Version**: 1.0.0  
**Phase**: UI-12.2 Corrective Pass  

---

## 1. Principles of Desktop Typography

1. **Quiet Hierarchy**: The interface prioritizes data clarity and visual structure over decorative prose.
2. **Deterministic Scale**: Four strict font sizes govern 95%+ of all interface elements. No odd sizes, no active font sizes below 12px.
3. **Typography Separation**:
   - UI chrome and labels utilize clean, neutral sans-serif fonts.
   - Code inputs, JSON matrices, and numeric tokens utilize fixed-pitch monospace fonts.
4. **No External Network Dependencies**: All font stacks resolve against native operating system installations (Windows Segoe UI, macOS SF Pro, Linux sans-serif) with bundled fallbacks.

---

## 2. Type Scale Specification

| Role | Font Size | Weight | Line / Padding | Primary Selectors | Description |
|---|---|---|---|---|---|
| **Page Title** | `24px` | `700 (Bold)` | Margin bottom 4px | `.page-title`, `.h1`, `.auth-title` | Main view header and auth page titles. |
| **Section Title** | `16px` | `600–700 (Bold)` | Margin bottom 2–8px | `.section-title`, `.h2`, `.auth-brand-title` (20px) | Card headers, inspector section titles, major group titles. |
| **Body / Label / Input** | `13px` | `400–500 (Regular/Medium)` | Standard component heights: 32px | `.body-text`, `.field`, `.text-field`, `.nav-button`, `.auth-field-label` | Standard form controls, descriptions, sidebar items, table rows. |
| **Meta / Caption / Badge** | `12px` | `400–600 (Normal/Bold)` | Compact component heights: 24–28px | `.caption`, `.badge`, `.breadcrumb-label`, `.nav-section-label`, `.sidebar-account-role` | Secondary metadata, tags, status pills, hints, breadcrumbs. |

> [!IMPORTANT]
> **Zero 11px Policy**: `11px` is strictly deprecated across the entire application. The absolute minimum legible text size for desktop UI elements is `12px`.

---

## 3. Font Family Families

### A. General UI Sans-Serif Stack
Used for all application chrome, forms, tables, sidebars, topbars, and dialogs:
```css
-fx-font-family: "Segoe UI Variable Text", "Segoe UI Variable", "Segoe UI", "SF Pro Text", -apple-system, sans-serif;
```

### B. Technical Code & Monospace Stack
Used exclusively for Graph JSON, CPU process payload inputs, and structured data chips:
```css
-fx-font-family: "Cascadia Code", "Consolas", "JetBrains Mono", monospace;
-fx-font-size: 13px;
-fx-font-weight: normal;
```

---

## 4. Technical Input Visual Style (VS Code-Inspired)

Applied to Graph JSON payload (`.graph-payload-input`) and CPU process JSON textarea (`.cpu-payload-input`):

- **Font Family**: `"Cascadia Code", "Consolas", "JetBrains Mono", monospace`
- **Font Size**: `13px`
- **Font Weight**: `normal` (no bolding)
- **Inner Padding**: `10px 12px`
- **Line Spacing**: `2px`
- **Border**: Quiet `1px` subtle outline (`-color-border`) with `6px` radius
- **Focus Ring**: Clear `1.5px` border with primary accent focus (`-color-focus`)
- **Helper Copy**: Single clean caption line below the editor (e.g., `Cấu trúc: [{name, arrival, burst, priority}]`).

---

## 5. Copy Density & Content Rules

1. **Maximal Density Per Block**:
   - 1 Title
   - 1 Short supporting line (optional)
   - 1 Helper/hint if required for validation
2. **Eyebrows Deprecation**:
   - Redundant category eyebrows repeating the page title (e.g. `PHÂN TÍCH THUẬT TOÁN ĐỒ THỊ`) are eliminated.
3. **Action-Oriented Imperatives**:
   - Use direct action phrases: `Phân tích đồ thị` instead of `Bắt đầu phân tích đồ thị`.
   - Use `Mở lập lịch` instead of `Bắt đầu lập lịch CPU`.
   - Use `Phân tích` instead of `Gửi yêu cầu`.
   - Use `Khôi phục mặc định` instead of `Khôi phục dữ liệu mẫu`.
