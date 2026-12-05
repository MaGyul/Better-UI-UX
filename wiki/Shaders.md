# Shaders

![The shader_demo pack](images/Shaders-demo.png)

UI packs can draw element backgrounds and images with their own GLSL fragment shaders: flowing gradients, noise, a light that follows the mouse,
glowing borders, image waves and dissolves. You write one function, `effect()`; the mod adds everything around it.

Shaders need the optional **`shader-glsl` addon** ([Installation](Installation)). Without it, shader layers stay empty and `image-shader` images are drawn plain,
with a warning.

## Using a shader

```css
.hero  { background-image: shader("fx/plasma.fsh", 1.5, #4F8EF7, url("noise.png")); }
.photo { image-shader: shader("fx/wave.fsh", 0.03); }
```

- `background-image: shader(...)` is a background layer like `url()` or a gradient (layers, `background-clip`, `border-radius` all apply; corners are clipped).
- `image-shader: shader(...)` runs an `<image>` or `<video>` through a shader. The shader reads the image as `uImage`.
- The path is relative to the file, like images, and the file ends in `.fsh` or `.glsl` (at most 64 KB). In your own `config/better-uiux/ui/` documents the path is
  relative to `config/better-uiux/shaders/`.
- After the path come the **arguments**. They go to the shader's `uniform` declarations **in the order they are declared**:

| Argument | Fits uniform |
|---|---|
| a number (`1.5`, `90deg` → radians, `250ms` → seconds, `50%` → 0.5, `calc(...)`) | `float`, `int`, `bool` |
| 2–4 numbers separated by spaces (`0.2 0.4`) | `vec2`–`vec4`, `ivec2`–`ivec4` |
| a colour (`#FF8000`, `rgb(...)`) | `vec4` (0–1 RGBA) |
| `url("image.png")` | `sampler2D` |

- Missing arguments use the GLSL default (`uniform float speed = 1.0;`), or 0. At most 16 number/colour arguments and 3 images (2 for `image-shader`, whose first texture is the image).
- `var()` works inside the arguments. A wrong argument (a colour for a `sampler2D`, …) draws nothing and says which argument.
- The file is reloaded within half a second after you save it.

## Writing a shader

```glsl
// fx/plasma.fsh
uniform float speed = 1.0;   // 1st argument
uniform vec4  tint;          // 2nd argument: a colour
uniform sampler2D noise;     // 3rd argument: url(...)

vec4 effect(vec2 uv, vec4 color) {          // uv: 0-1 inside the element; color: the image colour for image-shader, otherwise white
    float n = texture(noise, uv + uTime * 0.05 * speed).r;
    return mix(color, tint, n) * color.a;
}
```

You write `effect()` and anything above it (your own functions, constants, `#define`). Don't write `main()`, `#version` or outputs.

### Inputs

| Name | Type | Meaning |
|---|---|---|
| `uTime` | `float` | seconds on the document's animation clock |
| `uSize` | `vec2` | element size in GUI pixels |
| `uPixel` | `vec2` | this pixel inside the element in GUI pixels (`uv * uSize`) |
| `uMouse` | `vec2` | mouse inside the element in GUI pixels, `-1` when it is outside |
| `uHover` | `float` | 1 while the mouse is over the element |
| `uHoverTime` | `float` | seconds since the hover state last changed (ripples, fades) |
| `uPressed` | `float` | 1 while the left button is held over the element |
| `uOpacity` | `float` | the element's opacity (already applied to your result) |
| `uRadii` | `vec4` | corner radii: top-left, top-right, bottom-right, bottom-left |
| `uImage` | `sampler2D` | the image of an `image-shader` |
| `uIterMax` | `int` | the current loop cap (see below) |

### Helpers

`noise2(p)` smooth noise 0–1, `fbm(p)` fractal noise, `hash12(p)` random 0–1, `sdCircle(p, r)`, `sdRoundBox(p, halfSize, r)` signed distances,
`hsv2rgb(c)`, `rgb2hsv(c)`, `rot2(angle)` rotation matrix, `easeInOut(t)`.

### Animation

- Two `shader()` values with the same path and the same number of arguments interpolate argument by argument in `transition` and `@keyframes`
  (numbers and colours; images switch halfway):
  `#tile { background-image: shader("fx/flow.fsh", 0.05); transition: background-image 0.8s; } #tile:hover { background-image: shader("fx/flow.fsh", 1.5); }`
- A variable registered with `@property` can be transitioned and fed in with `var()`:
  `@property --progress { syntax: "<number>"; inherits: true; initial-value: 0; }`
  `#img { image-shader: shader("fx/dissolve.fsh", var(--progress)); transition: --progress 1.2s; } #img:hover { --progress: 1; }`

### Examples

The addon contains the pack **`better_uiux_shader:shader_demo`** with nine examples (flowing gradient, noise water, mouse light, glowing border,
hover ripple, `shader()` transition, image wave, dissolve, mask texture): `/uiux open better_uiux_shader:shader_demo/index`.
Copy its `fx/*.fsh` files as a starting point.

## Safety

A shader that loops forever can freeze the graphics driver, and OpenGL has no time limit. So the addon reads every shader as a syntax tree before it is used:

- **Every loop gets a cap.** `for`, `while` and `do` loops stop after `uIterMax` iterations in total per pixel. The cap follows your frame rate:
  the mod measures how long shaders take on the GPU and keeps them within about 20% of a frame (it starts at 256, at most 16384). A very heavy shader can
  therefore draw less on a slow computer. If even the smallest cap is too slow, the layer is left empty.
- **Loops that can never end are rejected**: a loop whose condition is missing or literally `true` and that nothing `break`s, `return`s or `discard`s out of.
  The layer stays empty and the error overlay says why.
- **Compile errors** leave only that layer empty and are shown with the line number in your file. The game keeps running.

### Server packs

- A server sends a pack with shaders only when the **server** has the addon. Packs with a broken shader or a loop that can never end are not sent;
  the server log and `/serverui reload` say which file and why.
- Your client checks every shader again before using it.
- Shaders whose loops are all proven to end (a `for` with constant bounds whose counter the body doesn't touch) are drawn without asking.
  If a server shader has a loop that can't be proven to end (it stops only at the cap), you are **asked once per server** the first time it would be drawn.
  The default is deny; the choice is remembered in `config/better-uiux/server-shader-consent.toml` (`/uiux consent reset` clears it).

## Settings

```toml
[shaders]
enabled = true          # off: shader layers stay empty, image-shader images are drawn plain
serverShaders = true    # off: only shaders of your own packs are drawn
```

Both are also on the Screens tab of the config screen ([Configuration](Configuration)).

## Editors

- The in-game code editor colours `.fsh`/`.glsl` files and lists the shaders a document uses in its file menu ([In-Game Editor](In-Game-Editor)).
- The VS Code extension highlights them, completes and explains the inputs and helpers, and shows the shader's uniforms as argument hints inside `shader("…", …)`
  ([VS Code Extension](VS-Code-Extension)).

## License

The `shader-glsl` addon is licensed **AGPL-3.0** because it bundles glsl-transformer (AGPL-3.0), which parses the shaders. The mod itself stays Apache-2.0;
packs and shaders you write are yours.

## Limits

- Shaders draw backgrounds and images only. Reading what is behind the element or its children (refraction, post-processing) is not supported.
- One pass per shader. `#include` and function-like macros are not supported in a way that is checked.
- With CSS `filter` on the element, shader layers are not drawn.
- Compile errors of a shader file on disk (your `config/better-uiux/shaders/` folder, a folder pack or a linked pack) also show up in VS Code on that file, at the reported line, while the extension is connected. Shaders inside a zip or jar pack only show them in the game's error overlay.
