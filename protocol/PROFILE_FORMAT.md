# Profile JSON v1
Top level: `format` = "pocketgamepad-profile", `version` = 1, `name` (1-40 chars), `controls` (max 100). `id` is optional (ignored on import).

Control fields (all optional except `type`; values are clamped on import):
| field | meaning |
|---|---|
| type | BUTTON, STICK, DPAD, MOUSEPAD |
| label | max 12 chars |
| cx, cy | centre, 0..1 of screen width/height |
| size | height as fraction of screen height, 0.05..0.6; width = size * aspect (0.3..4) |
| color | signed ARGB int, 0 = theme colour; opacity 0.1..1 |
| shape | CIRCLE, ROUNDED, SQUARE (BUTTON) |
| visible, locked | booleans |
| actions | BUTTON: up to 6 actions pressed together; DPAD: [up, down, left, right]. Action = `K:<Windows VK 1..254>`, `M:L`/`M:R`/`M:M`, `S:U`/`S:D` |
| mode | HOLD, TOGGLE, TURBO; turboMs 30..2000 |
| axisPair | STICK: 0 = move (receiver maps to W/A/S/D), 1 = look (receiver maps to mouse movement) |
| deadZone 0..0.9, sensitivity 0.1..4, range 0.3..1.5, invertX, invertY | STICK / MOUSEPAD tuning |
