// @ts-check
'use strict';
/**
 * 팩 GLSL 셰이더(F10f, docs/shader-plan.md) — VS Code 없이 도는 순수 함수(단위 시험 대상).
 * 모드가 넣는 값·도우미 목록, 셰이더의 uniform 선언 읽기, .uicss·.uiml 의 shader("경로", …) 안 인자 위치 찾기.
 */

/** 모드가 넣는 값과 도우미(제작자가 선언하지 않고 쓴다). doc 은 영어 원문, l10n 으로 옮긴다. */
const PROVIDED = [
  { name: 'effect', kind: 'function', detail: 'vec4 effect(vec2 uv, vec4 color)', doc: 'Write this function: it returns the color of one pixel. uv is 0-1 inside the element; color is the image color for image-shader, otherwise white.' },
  { name: 'uTime', kind: 'value', detail: 'float uTime', doc: "Seconds on the document's animation clock." },
  { name: 'uSize', kind: 'value', detail: 'vec2 uSize', doc: 'Element size in GUI pixels.' },
  { name: 'uPixel', kind: 'value', detail: 'vec2 uPixel', doc: 'This pixel inside the element, in GUI pixels (uv * uSize).' },
  { name: 'uMouse', kind: 'value', detail: 'vec2 uMouse', doc: 'Mouse inside the element in GUI pixels, or -1 when the mouse is outside.' },
  { name: 'uHover', kind: 'value', detail: 'float uHover', doc: '1 while the mouse is over the element, else 0.' },
  { name: 'uHoverTime', kind: 'value', detail: 'float uHoverTime', doc: 'Seconds since the hover state last changed.' },
  { name: 'uPressed', kind: 'value', detail: 'float uPressed', doc: '1 while the left button is held over the element, else 0.' },
  { name: 'uOpacity', kind: 'value', detail: 'float uOpacity', doc: "The element's opacity (already applied to the result)." },
  { name: 'uRadii', kind: 'value', detail: 'vec4 uRadii', doc: 'Corner radii in GUI pixels: top-left, top-right, bottom-right, bottom-left. Corners are clipped for you.' },
  { name: 'uImage', kind: 'value', detail: 'sampler2D uImage', doc: 'The image of an image-shader; read it anywhere with texture(uImage, uv).' },
  { name: 'uIterMax', kind: 'value', detail: 'int uIterMax', doc: 'The current loop cap. Every loop stops after this many iterations in total per pixel; the cap follows your frame rate.' },
  { name: 'noise2', kind: 'function', detail: 'float noise2(vec2 p)', doc: 'Smooth value noise, 0-1.' },
  { name: 'fbm', kind: 'function', detail: 'float fbm(vec2 p)', doc: 'Fractal noise (5 octaves of noise2), about 0-1.' },
  { name: 'hash12', kind: 'function', detail: 'float hash12(vec2 p)', doc: 'Pseudo-random 0-1 from a 2D point.' },
  { name: 'sdCircle', kind: 'function', detail: 'float sdCircle(vec2 p, float r)', doc: 'Signed distance to a circle of radius r around the origin.' },
  { name: 'sdRoundBox', kind: 'function', detail: 'float sdRoundBox(vec2 p, vec2 halfSize, float r)', doc: 'Signed distance to a rounded box centered at the origin.' },
  { name: 'hsv2rgb', kind: 'function', detail: 'vec3 hsv2rgb(vec3 hsv)', doc: 'HSV (all 0-1) to RGB.' },
  { name: 'rgb2hsv', kind: 'function', detail: 'vec3 rgb2hsv(vec3 rgb)', doc: 'RGB to HSV (all 0-1).' },
  { name: 'rot2', kind: 'function', detail: 'mat2 rot2(float angle)', doc: 'Rotation matrix for an angle in radians.' },
  { name: 'easeInOut', kind: 'function', detail: 'float easeInOut(float t)', doc: 'Smoothstep easing of t clamped to 0-1.' },
];

/** 주석을 같은 길이의 공백으로 바꾼다(위치 유지). */
function stripComments(text) {
  return text.replace(/\/\*[\s\S]*?\*\/|\/\/[^\n]*/g, (m) => m.replace(/[^\n]/g, ' '));
}

/**
 * 셰이더의 uniform 선언(선언 순서): {name, type, init}. shader() 의 인자가 이 순서로 들어간다(S3).
 * @param {string} text
 * @returns {{name: string, type: string, init: string | null}[]}
 */
function uniforms(text) {
  const out = [];
  const re = /\buniform\s+(?:(?:lowp|mediump|highp)\s+)?(\w+)\s+([^;]+);/g;
  const src = stripComments(text);
  let m;
  while ((m = re.exec(src))) {
    const type = m[1];
    for (const part of splitTop(m[2])) {
      const eq = part.indexOf('=');
      const name = (eq < 0 ? part : part.slice(0, eq)).trim();
      if (/^\w+$/.test(name)) out.push({ name, type, init: eq < 0 ? null : part.slice(eq + 1).trim() });
    }
  }
  return out;
}

/** 괄호 밖의 쉼표로 나눈다. */
function splitTop(s) {
  const parts = [];
  let depth = 0, start = 0;
  for (let i = 0; i < s.length; i++) {
    const c = s[i];
    if (c === '(') depth++;
    else if (c === ')') depth--;
    else if (c === ',' && depth === 0) {
      parts.push(s.slice(start, i));
      start = i + 1;
    }
  }
  parts.push(s.slice(start));
  return parts;
}

/**
 * 커서가 shader("경로", …) 안의 인자에 있으면 {path, arg}(arg 는 0부터, 경로 뒤 첫 인자가 0). 아니면 null.
 * @param {string} text
 * @param {number} offset
 */
function shaderCallAt(text, offset) {
  const before = text.slice(0, offset);
  const start = before.lastIndexOf('shader(');
  if (start < 0) return null;
  const inner = before.slice(start + 7);
  const pm = /^\s*(?:"([^"]*)"|'([^']*)'|&quot;(.*?)&quot;)/.exec(inner);
  if (!pm) return null;
  let depth = 0, commas = 0, quote = '';
  for (const c of inner.slice(pm[0].length)) {
    if (quote) {
      if (c === quote) quote = '';
    } else if (c === '"' || c === "'") quote = c;
    else if (c === '(') depth++;
    else if (c === ')') {
      if (depth === 0) return null;                                   // 호출이 이미 닫혔다
      depth--;
    } else if (c === ',' && depth === 0) commas++;
  }
  if (commas === 0) return null;                                       // 아직 경로 안이거나 경로 바로 뒤
  return { path: pm[1] ?? pm[2] ?? pm[3] ?? '', arg: commas - 1 };
}

/** uniform 타입에 맞는 CSS 값 꼴(인자 힌트에 보인다). */
function argHint(type) {
  switch (type) {
    case 'float': case 'int': case 'bool': return 'number';
    case 'vec2': case 'ivec2': return '2 numbers';
    case 'vec3': case 'ivec3': return '3 numbers';
    case 'vec4': case 'ivec4': return 'color or 4 numbers';
    case 'sampler2D': return 'url(image)';
    default: return 'not supported';
  }
}

module.exports = { PROVIDED, uniforms, shaderCallAt, argHint, stripComments };
