# KnoxQuest Motion, Micro-FX & Vector Glyph Integration Spec

Status: `[OFFLINE-VERIFIED]` (unit tests and native Intel Arc B580 OpenGL captures in `build/passB/`); in-game Project Zomboid 42.23.0 runtime behavior remains `[UNVERIFIED]`.

## 1. Package Inventory (`io.github.xhthc.knoxquest.ui.fx`)

| Class | Role | Runtime Cost |
| --- | --- | --- |
| `SpringMotion` | Exact closed-form critically damped springs (`Spring1D`, `Spring2D`), `damp`, easing curves, `dt` clamp (`0..0.05s`) | 0 allocations/frame |
| `QuestFxLayer` | Fixed 32-slot Struct-of-Arrays ring buffer: shape-matched completion pulses + ticks, claim slot confirm flash, node unlock reveal, capped edge chain flow, toast motion + 2 px hairline timer | 0 allocations/frame |
| `IconGlyphs` | [OFFLINE-VERIFIED] 25 vector glyphs with paired edges snapped around the same center (`1.5 px` stroke at `20 px`, scales `85%..125%`) | 0 allocations/frame |
| `FxDraw` / `ImGuiFx` | Primitive drawing sink + single reusable `ImDrawList` adapter (`fxDraw.bind(d)`) | 0 allocations/frame |

## 2. Hard Invariants

- **Frame-rate independence:** Analytical critically damped springs produce identical trajectories across 30 Hz, 60 Hz, 75 Hz, 144 Hz, and 240 Hz with zero overshoot from rest. Lag spikes (`dt > 0.05s`) clamp cleanly.
- **Strict `reducedMotion`:** When `prefs.reducedMotion == true`, springs snap immediately with `velocity = 0`, `QuestFxLayer.step(dt, true)` clears active transient rings, spawn calls become no-ops, edge flow emits 0 primitives, and toast offset snaps to `0`.
- **Flat-surface visual discipline:** No gradients, glow halos, pulsing dots, or capsule pills. All contours and hairlines use existing `theme.json` ABGR tokens.

## 3. FieldAtlas integration [OFFLINE-VERIFIED]

`FieldAtlas` owns the draw adapter, effect ring and springs. It binds the adapter to the active draw list. This does not create another ImGui context or install callbacks.

### A. Fields
```java
private final ImGuiFx fxDraw = new ImGuiFx();
private final QuestFxLayer fx = new QuestFxLayer();
private final SpringMotion.Spring1D railSpring = new SpringMotion.Spring1D(RAIL, SpringMotion.OMEGA_SIDEBAR);
private final SpringMotion.Spring1D modalSpring = new SpringMotion.Spring1D(0f, SpringMotion.OMEGA_MODAL);
```

### B. Frame step and sidebar slide
```java
fx.step(dt, reduced);
railWidth = railSpring.step(expand ? RAIL : TAB, dt, reduced);
```

### C. Vector glyphs
```java
var g = IconGlyphs.fromToolName(name);
if (g != null) IconGlyphs.draw(fxDraw.bind(d), g, x, y, 20f, c, pixel);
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

### E. Snapshot transitions
Compare consecutive snapshots of the same book for visible nodes in the current chapter:
- Quest transitions `LOCKED -> AVAILABLE`: `fx.spawnNodeUnlockWorld(id, node.x(), node.y(), baseR, q.shape(), stateColor(AVAILABLE));`
- Quest transitions to `COMPLETE_UNCLAIMED` or `CLAIMED`: `fx.spawnCompletionPulseWorld(node.x(), node.y(), baseR, q.shape(), stateColor(nextState));`
- Trigger `fx.spawnClaimFlash(px, y, 52, 52, brass)` only after a claim acknowledgement. The Collect list retains the slot coordinates because the claimed row disappears.
- Call `fx.renderScreen(fxDraw.bind(d));` at the end of `modal()` / `draw()`.

### F. Toast motion and 2 px countdown bar
```java
float fade = QuestFxLayer.toastAlpha(age, 3.6f, reduced);
float top = y + QuestFxLayer.toastOffsetY(age, 3.6f, reduced);
// ... draw toast card ...
if (!reduced) QuestFxLayer.renderToastTimerBar(fxDraw.bind(d), x, top, 344, 56, age, 3.6f, line, ready ? brass : green, fade);
```

## 4. Verification Commands

- Pure-Java unit tests (`--release 21`, zero PZ JARs): compile `core/{QuestModel,NodeShape}`, `ui/fx/{FxDraw,SpringMotion,QuestFxLayer,IconGlyphs}`, and `MotionFxTests` -> `java io.github.xhthc.knoxquest.MotionFxTests`.
- [OFFLINE-VERIFIED] `scripts/build_java.ps1 -TestImGuiIsolation` runs the motion suite and both native context orders. The Pass B `ThreadMXBean` probe measured zero bytes allocated on the calling thread during 20,000 warmed-up iterations with a primitive sink, all ten shapes, claim and unlock effects, orthogonal flow, a spring and check/lock glyphs. This measurement excludes the rest of the atlas, JNI and the game.
