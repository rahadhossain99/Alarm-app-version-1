# iOS 26 Liquid Glass Design Skill & References (GlassAlarm v2.7.0)

This project implements the Apple iOS 26 Liquid Glass & Human Interface Guidelines architecture adapted for Android Jetpack Compose.

## Referenced GitHub Repositories & Skills
1. **conorluddy/LiquidGlassReference** — iOS 26 Liquid Glass core rules:
   - Liquid Glass is **chrome-only** (floating tab bar, collapsing header pill, floating `+` button). Never apply glass to scrolling alarm list rows.
   - Avoid stacking glass-on-glass.
   - Concentric geometry (`innerRadius = outerRadius - padding`).
2. **Kyant0/AndroidLiquidGlass** — Jetpack Compose AGSL optics & motion:
   - Effect order: `colorFilter (vibrancy) -> blur -> lens`.
   - Circular lens bevel profile: `circleMap(x) = 1.0 - sqrt(1.0 - x * x)`.
   - Corner-weighted 7-band Gaussian spectral dispersion (each RGB channel sums to `1.00`, avoiding 3-channel color ghosting).
   - Floating bottom tab bar: `64.dp` outer height, `4.dp` padding, `56.dp` concentric active pill, asymmetric jelly squish springs (`scaleX: damping=0.62, stiffness=280`, `scaleY: damping=0.70, stiffness=260`), and subtle bar press bulge (`1.025f`).
3. **kizaki-r/compose-liquid-glass** — Fresnel rim & light-mode artifact fix:
   - Separate crisp specular rim outside the refraction shader.
   - Light-mode Fresnel tuned to `0.10` (vs `0.22` dark mode) to prevent middle dark shadow bands on light pills.
4. **wondelai/skills (`ios-hig-design`) & Apple HIG**:
   - Authentic `UISwitch` proportions: `51x31dp` track, `27x27dp` pure white thumb, `2dp` inset, no checkmark inside.
   - Clean inset grouped alarm rows (`20.dp` radius, borderless light mode, whisper `0.5.dp` dark mode hairline).
   - Tabular numerals (`fontFeatureSettings = "tnum"`) for clock times and zero horizontal jitter.
   - Concentric `CircleShape` slide-to-stop track and snooze button on the ringing lock screen.
