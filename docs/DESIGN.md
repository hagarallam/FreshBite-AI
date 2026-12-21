# FreshBite design system

What `src/main/resources/static/css/site.css` codes today (section "1. Design tokens", `:root`).
Every page uses only these CSS custom properties (UI-1, UI-12). If this file and the CSS disagree,
the CSS is the truth: update this file.

## Brand mood
A warm, home-style Egyptian kitchen in Dubai: fresh and trustworthy. Deep green leads, warm cream
and sand backgrounds, a serif display font for headings, real dish photos in one square shape.
Orange is kept for one spot only: the cart-count badge.

## Colour palette
| Token | Hex / value | Used for |
|---|---|---|
| `--fb-primary` | `#166534` | Main actions, links, focus outline, accents |
| `--fb-primary-dark` | `#14532D` | Hover and pressed states |
| `--fb-primary-soft` | `#E8F3EC` | Pale green fills (labels, icon circles) |
| `--fb-accent` | `#F97316` | Cart-count badge only |
| `--fb-accent-soft` | `#FBF3D5` | "Waiting for payment" pill and notes |
| `--fb-ink` | `#1C1917` | Body text |
| `--fb-muted` | `#57534E` | Secondary text |
| `--fb-cream` | `#FFF8F0` | Page background |
| `--fb-surface` | `#FFFFFF` | Cards |
| `--fb-sand` | `#F1E4D3` | Warm neutral fills |
| `--fb-border-strong` | `#8A847E` | Input borders |
| `--fb-success` / `--fb-success-soft` | `#2F7D32` / `#E8F5E9` | Success text / fills |
| `--fb-danger` / `--fb-danger-soft` | `#B42318` / `#FEF3F2` | Errors / error fills |
| `--fb-info-soft` | `#E8F0FB` | "On the way" pill (text in `--fb-focus`) |
| `--fb-focus` | `#1A5FB4` | Blue text on the info pill |

Checked contrast (from the CSS notes): white on primary 7.13:1, primary on cream 6.77:1, primary on
primary-soft 6.27:1, ink on accent 6.24:1. Every gradient stop behind white text is the primary
colour or darker (`--fb-primary-grad`, `--fb-primary-grad-hover`), so it stays at least 4.5:1.
Translucent helpers (`--fb-cream-glass`, `--fb-surface-glass`, `--fb-ink-glass`, `--fb-on-ink-*`,
`--fb-ring-*`, `--fb-hairline`) and the banner/page gradients (`--fb-hero-bg`, `--fb-hero-fade`,
`--fb-page-bg`, `--fb-photo-shade`) are built from the same colours.

## Type
- Display (headings h1-h3): `--fb-font-display` = Fraunces (SIL Open Font License, self-hosted in
  `static/fonts/fraunces-latin.woff2`, weights 600-700, `font-display: swap`), falling back to
  Iowan Old Style, Palatino Linotype, Book Antiqua, Georgia, serif.
- Body: `--fb-font-body` = system-ui, -apple-system, Segoe UI, Roboto, Helvetica Neue, Arial, sans-serif.
- Body line height 1.5; headings 1.15 with -0.01em letter spacing.

| Token | Size |
|---|---|
| `--fb-text-xs` | 0.8125rem (13 px) |
| `--fb-text-sm` | 0.875rem (14 px) |
| `--fb-text-md` | 1rem (16 px, body) |
| `--fb-text-lead` | 1.125rem (18 px) |
| `--fb-text-lg` | 1.25rem (20 px) |
| `--fb-text-xl` | 1.75rem (28 px) |
| `--fb-text-hero` | 1.75rem on phones, 2.5rem (40 px) from 1024 px (page title, h1) |

## Spacing scale
`--fb-space-1` to `--fb-space-8`: 4, 8, 12, 16, 24, 32, 48, 64 px.

## Radius
`--fb-radius-sm` 8 px (inputs, small boxes), `--fb-radius` 16 px (cards, banner),
`--fb-radius-pill` 999px (chips, pills, badges).

## Shadows
- `--fb-shadow-sm`: light lift for small cards.
- `--fb-shadow`: default card depth (three soft layers).
- `--fb-shadow-lg`: banner photos and raised elements.
- `--fb-shadow-primary` / `--fb-shadow-primary-hover`: green glow under primary buttons.
- `--fb-header-shadow`, `--fb-photo-ring`, `--fb-ring-primary`: header edge, white ring around
  photos, soft green glow around a field being typed in.

## Sizes and layout
Tap target `--fb-tap` 44 px; inputs `--fb-input-h` 48 px; icons 16 / 24 px; logo 36 px; cart
thumbnails 72 / 96 px; empty-state art 160 px; content width `--fb-content` 80rem (1280 px);
header `--fb-header-h` 64 px; staff table row `--fb-table-row-h` 56 px.
Mobile first: one column at 375 px, then breakpoints at 640, 768, 1024 and 1200 px
(dish grid 2, 3 and 4 columns).

## Motion
| Token | Value | Used for |
|---|---|---|
| `--fb-fast` | 150ms | Hover, colour and border changes |
| `--fb-medium` | 250ms | Toasts, dish card lift |
| `--fb-pulse` | 380ms | Cart button pulse after Add (at most 400 ms) |
| `--fb-fade-out` | 200ms | A removed cart line fading out |
| `--fb-ease` | `cubic-bezier(0.2, 0.8, 0.2, 1)` | Every transition |
| `--fb-lift` / `--fb-zoom` | -4px / 1.04 | Dish card lift and photo zoom on hover |

**Reduced motion:** under `@media (prefers-reduced-motion: reduce)` every animation and transition
is cut to 0.01ms, and dish cards no longer lift or zoom. Smooth scrolling is only switched on under
`prefers-reduced-motion: no-preference`.

## Focus and states
Keyboard focus: a 3 px `--fb-primary` outline with a 2 px offset on links, buttons and fields.
Pressed links and pill-shaped links darken to `--fb-primary-dark`.

## Do / don't
- Do use a token for every colour, size, space, radius, shadow and timing; add a new token here
  and in `:root` before using a new value.
- Don't use orange (`--fb-accent`) for buttons or text: it is reserved for the cart-count badge.
- Don't add motion that runs by itself or ignores `prefers-reduced-motion`.
