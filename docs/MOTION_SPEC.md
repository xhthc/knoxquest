# KnoxQuest Motion, Micro-FX & Vector Glyph Integration Spec

Status: `[OFFLINE-VERIFIED]` (unit tests + native Intel Arc B580 OpenGL captures in `build/motion_lab/`); in-game Project Zomboid 42.23.0 runtime behavior remains `[UNVERIFIED]`.

## 1. Package Inventory (`io.github.xhthc.knoxquest.ui.fx`)

| Class | Role | Runtime Cost |
| --- | --- | --- |
| `SpringMotion` | Exact closed-form critically damped springs (`Spring1D`, `Spring2D`), `damp`, easing curves, `dt` clamp (`0..0.05s`) | 0 allocations/frame |
| `QuestFxLayer` | Fixed 32-slot Struct-of-Arrays ring buffer: shape-matched completion pulses + ticks, claim slot confirm flash, node unlock reveal, capped edge chain flow, toast motion + 2 px hairline timer | 0 allocations/frame |
| `IconGlyphs` | 25 pixel-snapped (`floor(x) + 0.5`) vector glyphs (`1.5 px` optical stroke at `20 px`, scales `85%..125%`) | 0 allocations/frame |
| `FxDraw` / `ImGuiFx` | Primitive drawing sink + single reusable `ImDrawList` adapter (`fxDraw.bind(d)`) | 0 allocations/frame |

## 2. Hard Invariants

- **Frame-rate independence:** Analytical critically damped springs produce identical trajectories across 30 Hz, 60 Hz, 75 Hz, 144 Hz, and 240 Hz with zero overshoot from rest. Lag spikes (`dt > 0.05s`) clamp cleanly.
- **Strict `reducedMotion`:** When `prefs.reducedMotion == true`, springs snap immediately with `velocity = 0`, `QuestFxLayer.step(dt, true)` clears active transient rings, spawn calls become no-ops, edge flow emits 0 primitives, and toast offset snaps to `0`.
- **Flat-surface visual discipline:** No gradients, glow halos, pulsing dots, or capsule pills. All contours and hairlines use existing `theme.json` ABGR tokens.

## 3. Minimal `FieldAtlas.java` Drop-In Call Sites (~15 Lines)

Once Phase 5.5 lands on `main`, wire the engine into `FieldAtlas` with these surgical edits:

### A. Fields (near `FieldAtlas.java:45`)
```java
private final ImGuiFx fxDraw = new ImGuiFx();
private final QuestFxLayer fx = new QuestFxLayer();
private final SpringMotion.Spring1D railSpring = new SpringMotion.Spring1D(RAIL, SpringMotion.OMEGA_SIDEBAR);
private final SpringMotion.Spring1D modalSpring = new SpringMotion.Spring1D(0f, SpringMotion.OMEGA_MODAL);
```

### B. Per-frame step & sidebar slide (`FieldAtlas.java:draw()`, lines 234-243)
```java
fx.step(dt, reduced);
railWidth = rail ? RAIL : railSpring.step(expand ? RAIL : TAB, dt, reduced);
```

### C. Unified vector glyphs (`FieldAtlas.java:glyph()`, lines 421-463)
Replace the ad-hoc `switch (name)` with a 2-line delegation:
```java
var g = IconGlyphs.fromToolName(name);
if (g != null) IconGlyphs.draw(fxDraw.bind(d), g, x, y, 20f, c);
```

### D. Graph edge flow, unlock scale & world-space pulses (`FieldAtlas.java:graph()` / `edge()` / `drawNode()`)
- Inside `edge()` when `hot && !reduced`:
  ```java
  fx.renderOrthogonalEdgeFlow(fxDraw.bind(d), x, y, mid, u, v, !from.equals(focus), col, thick, camera.getZoom(), reduced);
  ```
- Inside `drawNode()`: multiply drawn radius by `fx.nodeUnlockScale(id)` and modulate alpha by `fx.nodeUnlockAlpha(id)`.
- After the `for (var n : chapter.nodes())` loop in `graph()`:
  ```java
  fx.renderGraph(fxDraw.bind(d), camera.getPanX(), camera.getPanY(), camera.getZoom(), cx, cy);
  ```

### E. Snapshot diff triggers (inside `FieldAtlas.java:update(RenderSnapshot snap)`)
When `s != null && s.book() == snap.book()` and `chapter != null`:
- Quest transitions `LOCKED -> AVAILABLE`: `fx.spawnNodeUnlockWorld(id, node.x(), node.y(), baseR, q.shape(), stateColor(AVAILABLE));`
- Quest transitions to `COMPLETE_UNCLAIMED` or `CLAIMED`: `fx.spawnCompletionPulseWorld(node.x(), node.y(), baseR, q.shape(), stateColor(nextState));`
- On reward tile claim click (`FieldAtlas.java:rewards()` / `tile()`): `fx.spawnClaimFlash(px, y, 52, 52, brass);`
- Call `fx.renderScreen(fxDraw.bind(d));` at the end of `modal()` / `draw()`.

### F. Toast motion & 2 px countdown bar (`FieldAtlas.java:overlay()`, lines 928-941)
```java
float fade = QuestFxLayer.toastAlpha(age, 3.6f, reduced);
float top = y + QuestFxLayer.toastOffsetY(age, 3.6f, reduced);
// ... draw toast card ...
QuestFxLayer.renderToastTimerBar(fxDraw.bind(d), x, top, 344, 56, age, 3.6f, line, ready ? brass : green, fade);
```

## 4. Verification Commands

- Pure-Java unit tests (`--release 21`, zero PZ JARs): compile `core/{QuestModel,NodeShape}`, `ui/fx/{FxDraw,SpringMotion,QuestFxLayer,IconGlyphs}`, and `MotionFxTests` -> `java io.github.xhthc.knoxquest.MotionFxTests`.
- Native OpenGL Preview Lab (read-only `projectzomboid.jar`): run `io.github.xhthc.knoxquest.MotionLabPreview`, then `python scripts/render_brand_assets.py`.
