# AUTH-02 Visual Specification

## Design Direction
Bám sát ngôn ngữ thiết kế **Quiet, Form-Focused, & Typography-Led** (Antigravity-like clarity, VS Code-like discipline). Không bóng đổ nặng nề, không border chói gắt. 

## 1. Auth Card Container
- **Width Rules**: `360px` (Min) - `380px` (Preferred) - `400px` (Max).
- **Radius**: `12px` (`-fx-background-radius: 12px; -fx-border-radius: 12px`).
- **Padding**: `24px`.
- **Background**: `-color-bg-base`.
- **Border**: `1px solid -color-separator`.

## 2. Typography Hierarchy
1. **Brand Name**: 14px Semibold / Bold (`.auth-brand-name`)
2. **Page Title**: 24px Bold (`.auth-title`)
3. **Page Subtitle**: 13px Muted (`.auth-subtitle`)
4. **Field Label**: 12px Bold (`.auth-field-label`)
5. **Input Text / Placeholders**: 13px Regular / Muted
6. **Primary Button**: 13px Bold
7. **Helper / Demo Info**: 12px Muted, Monospace (cho credentials)

## 3. Segmented Control
- **Container**: Tonal fill (`-color-bg-control`), radius `8px`, padding `3px`.
- **Inactive Item**: 13px Normal, Muted Text. Hover background: `-color-bg-control-hover`.
- **Active Item**: 13px Bold, `-color-fg-strong`. Background: `-color-bg-base`. 
- **Active Affordance**: Subtle Drop Shadow (2px blur, 1px spread, 0.08 opacity).

## 4. Spacing Rhythm
Tuân thủ Grid 4 (4, 8, 12, 16, 20, 24).
- Brand ↔ Segmented/Form Region: `20px`
- Title ↔ Subtitle: `4px`
- Subtitle ↔ First Field Group: `16px`
- Between Field Groups: `16px`
- Label ↔ Input Field: `4px`
- Last Field ↔ Primary CTA: `20px` (Hoặc 12px nếu có Error Label chèn vào giữa)
- Primary CTA ↔ Helper Info: `12px`

## 5. Input Fields & Buttons
- **Height**: Đồng bộ `36px` (Desktop).
- **Radius**: `8px` cho fields và buttons.
- **Focus Ring**: `2px solid -color-focus` (System tokens), không gây layout shift. 
- Mọi interaction states (hover, pressed, disabled) thừa hưởng 100% từ UX-02 Components framework.
