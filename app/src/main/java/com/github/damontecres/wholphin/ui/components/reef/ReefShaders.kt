package com.github.damontecres.wholphin.ui.components.reef

/**
 * The small programs that run on the graphics chip. Plain OpenGL ES 2, so they work on every TV.
 *
 * Space is in metres: x to the right, y up, z into the tank. uCam = camera x, camera y, zoom, and how much
 * wider than 16:9 the screen is.
 */
internal object ReefShaders {
    private const val WIDE = ReefTank.WIDE
    private const val EYE = ReefTank.EYE
    private const val HORIZON = ReefTank.HORIZON
    private const val TALL = WIDE * 16f / 9f

    /** The water's surface and the sand, seen from the gallery floor */
    private const val SURFACE = 14f
    private const val SAND = -.6f

    /** How quickly the water hides things: per metre behind the window */
    private const val THICK = .062f

    // Old chips can't count finely in the colour programs. There "FINE" is as good as it gets
    private const val FINE = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
#define FINE highp
#else
#define FINE mediump
#endif
precision mediump float;
"""

    /** The colour of endless water, by place on the screen (-1..1). Far things fade to exactly this */
    private const val WATER = """
vec3 water(vec2 s) {
  float x = s.x + .10, d = exp(-x * x * 2.1), up = smoothstep(-.75, 1., s.y);
  vec3 c = mix(vec3(.010, .365, .70), vec3(.012, .635, .91), clamp(d * .95 + up * .18, 0., 1.));
  c = mix(c, vec3(.30, .84, .97), up * up * (d * .85 + .10));
  return c * (1. - .30 * (s.x * s.x * .55 + (1. - up) * .16));
}
"""

    private const val PLACE = """
uniform vec4 uCam;
vec4 place(vec3 p) {
  vec3 q = p - vec3(uCam.x, $EYE + uCam.y, 0.);
  return vec4(q.x * $WIDE * uCam.z, q.y * $TALL * uCam.w * uCam.z + ($HORIZON) * q.z, q.z - 1., q.z);
}
"""

    /** How much water is in front of a corner: its colour, and in a how clearly you still see through it */
    private const val FOG = """
varying vec4 vFog;
void fog(float z, float thick) {
  vec2 s = gl_Position.xy / gl_Position.w;
  vFog = vec4(water(clamp(s, -1.3, 1.3)), exp(-max(z - 10., 0.) * thick));
}
"""

    private const val SUN = "vec3(.78, .97, 1.)"
    private const val KEY = "vec3(1.12, 1.12, 1.05)"
    private const val SKY = "vec3(.44, .66, .80)"
    private const val DEEP = "vec3(.065, .26, .41)"

    // ---- The backdrop: water and reef. Drawn a slice at a time and kept, so it may be as rich as it likes

    const val WHOLE_VERTEX = """
attribute vec4 a;
varying vec2 vS;
void main() { vS = a.xy; gl_Position = vec4(a.xy, .99999, 1.); }
"""

    const val OPEN_WATER = """$FINE
varying FINE vec2 vS;
uniform sampler2D uNet;
uniform FINE vec4 uCam, uOff, uRays;
$WATER
void main() {
  vec3 sun = $SUN, c = water(vS);
  FINE float k = (vS.y - ($HORIZON)) / ($TALL * uCam.w * uCam.z);
  if (k > .02) { // the underside of the water's surface
    FINE float z = ${SURFACE - EYE} / k;
    FINE vec2 w = vec2(vS.x * z / ($WIDE * uCam.z) + uCam.x, z);
    float f = exp(-max(z - 18.4, 0.) * .115);
    float r = texture2D(uNet, w * vec2(.070, .098) + uOff.xy).b + texture2D(uNet, w * vec2(.043, .071) + uOff.zw).b - 1.;
    float g = texture2D(uNet, w * vec2(.036, .030) + uOff.zy).g - .5;
    float near = exp(-(vS.x + .16) * (vS.x + .16) * 3.6);
    float h = smoothstep(-.22, .42, r + g * .7), n = smoothstep(.24, .62, r + g * .5);
    c = mix(c, mix(vec3(.0094, .495, .71), sun, h * (.22 + .60 * near)) + sun * n * (.10 + .55 * near), f * (.26 + .56 * near));
  }
  // Sunlight coming down in long soft rays that lean away from the sun
  FINE float a = (vS.x + .12) / (2.9 - vS.y);
  float s = texture2D(uNet, vec2(a * .62 + uRays.x, .13 + uRays.y)).g * .6 + texture2D(uNet, vec2(a * 1.55 - uRays.z, .61 + uRays.y)).g * .4;
  float up = smoothstep(-.9, 1., vS.y);
  c += (sun - c) * smoothstep(.40, .74, s) * .34 * up * (.35 + .65 * up) * exp(-a * a * 9.);
  // A tiny bit of noise, so the soft colours don't show as bands
  FINE float noise = fract(52.98 * fract(dot(gl_FragCoord.xy, vec2(.06711, .00584))));
  gl_FragColor = vec4(c + (noise - .5) / 160., 1.);
}
"""

    /** A slice of reef. a = place on the screen, place in the picture. uDeep = distance, up or down, camera shift */
    const val SLICE_VERTEX = """
attribute vec4 a;
uniform vec4 uCam, uOff;
uniform vec3 uDeep;
varying vec2 vU, vS;
varying vec4 vNet;
void main() {
  vS = vec2(a.x * uCam.z, (a.y - ($HORIZON)) * uCam.w * uCam.z + ($HORIZON) + uDeep.y);
  vU = a.zw + vec2(uDeep.z, 0.);
  float z = uDeep.x;
  vec2 q = vec2(vS.x * z / ($WIDE * uCam.z) + uCam.x, (vS.y - ($HORIZON)) * z * .45 + z * .7);
  vNet = vec4(q * .17 + uOff.xy, q * .12 + uOff.zw);
  gl_Position = vec4(vS, 0., 1.);
}
"""

    /** Soft corals sway: the same in the picture and in the mask that hides fish behind them */
    private const val SWAY = """
uniform FINE float uT;
uniform float uSoft;
FINE vec2 sway(FINE vec2 u) {
  return u + vec2(sin(uT * .9 + u.x * 34. + u.y * 9.) * .0011 + sin(uT * .53 + u.x * 13. - u.y * 21.) * .0014, sin(uT * .7 + u.x * 40.) * .0012) * uSoft;
}
"""

    const val SLICE = """$FINE
varying FINE vec2 vU;
varying FINE vec4 vNet;
uniform sampler2D uTex, uNet;
uniform float uLight;
$SWAY
void main() {
  vec4 c = texture2D(uTex, sway(vU));
  float n = texture2D(uNet, vNet.xy).r + texture2D(uNet, vNet.zw).r;
  gl_FragColor = vec4(c.rgb * (1. + (min(n * n, .9) * 1.5 - .14) * uLight), c.a);
}
"""

    /** Where the reef hides fish: red = the front slices, green = also the middle ones, blue = also the far one */
    const val SLICE_MASK = """$FINE
varying FINE vec2 vU;
uniform sampler2D uTex;
uniform vec3 uHides;
$SWAY
void main() { gl_FragColor = vec4(uHides * texture2D(uTex, sway(vU)).a, 1.); }
"""

    const val SAND_FLOOR = """$FINE
varying FINE vec2 vS;
varying FINE vec2 vU;
uniform sampler2D uTex, uNet, uMask;
uniform FINE vec4 uSee, uFlow;
void main() {
  FINE float z = clamp(${EYE - SAND} * $TALL * uSee.w * uSee.z / max(($HORIZON) - vS.y, .02), 9., 90.);
  FINE vec2 u = vec2(vU.x + uSee.x * ${WIDE / 2.2f} / z, vU.y), w = vec2(vS.x * z / ($WIDE * uSee.z) + uSee.x, z);
  float n = texture2D(uNet, w * .15 + uFlow.xy).r + texture2D(uNet, w * .11 + uFlow.zw).r;
  float a = smoothstep(0., .10, vU.y);
  gl_FragColor = vec4((texture2D(uTex, u).rgb + $SUN * n * n * texture2D(uMask, u).r * .36) * a, a);
}
"""

    /** Lays the kept backdrop on the screen, sliding softly from the one before to the newest */
    const val KEPT_VERTEX = """
attribute vec4 a;
varying vec2 vU;
void main() { vU = a.zw; gl_Position = vec4(a.xy, .99999, 1.); }
"""

    const val KEPT = """$FINE
varying FINE vec2 vU;
uniform sampler2D uTex, uNext;
uniform float uMix;
void main() { gl_FragColor = vec4(mix(texture2D(uTex, vU).rgb, texture2D(uNext, vU).rgb, uMix), 1.); }
"""

    // ---- Animals

    /** Hides what is behind the reef, by looking it up in the mask */
    private const val HIDE = """
uniform sampler2D uMask;
uniform vec3 uHides;
uniform FINE vec2 uPixel;
bool hidden() { return dot(texture2D(uMask, gl_FragCoord.xy * uPixel).rgb, uHides) > .5; }
"""

    const val ANIMAL_VERTEX = """
attribute vec4 a, b, d;
attribute vec2 c;
uniform vec4 uAt, uWave, uWing, uOff;
uniform mat3 uTurn;
uniform float uWay;
varying vec2 vU;
varying vec3 vN, vSee;
varying vec4 vT, vNet;
$PLACE $WATER $FOG
void main() {
  vU = c;
  vec3 p = a.xyz * 2., t = d.xyz;
  float side = b.w, flap = a.w * 2.;
  // The nose looks to +x
  vec3 q = vec3(.42 - p.x, p.z, p.y), n = vec3(-b.x, b.z, b.y), k = vec3(-t.x, t.z, t.y);
  // The body's wave: small at the head, wide at the tail
  float e = max(p.x - .12, 0.), am = uWave.x * (.10 + e * e * 1.25), th = uWave.y * p.x - uWave.z;
  float si = sin(th), g = am * uWave.y * cos(th) + uWave.x * 2.5 * e * si;
  q.z += am * si;
  n = normalize(vec3(n.x + g * n.z, n.y, n.z - g * n.x));
  k = vec3(k.x + g * k.z, k.y, k.z - g * k.x);
  // Wings and side fins
  float h = flap * flap, beat = uWing.y - flap * uWing.z;
  q.y += uWing.x * sin(beat - p.x * 1.1) * h + uWing.w * h;
  n.z -= side * n.y * uWing.x * 2. * flap * sin(beat) * step(.03, uWing.x);
  n = normalize(n);
  vN = uTurn * n;
  vT = vec4(uTurn * k, d.w * uWay);
  vec3 w = uTurn * q * uAt.w + uAt.xyz;
  vSee = normalize(vec3(uCam.x, $EYE, 0.) - w);
  vNet = vec4(w.xz * .20 + uOff.xy, w.xz * .15 + uOff.zw);
  gl_Position = place(w);
  fog(w.z, $THICK);
}
"""

    const val ANIMAL = """$FINE
varying FINE vec2 vU;
varying vec3 vN, vSee;
varying vec4 vT, vFog;
varying FINE vec4 vNet;
uniform sampler2D uTex, uNet, uShape;
uniform float uBump;
#ifdef MASK
$HIDE
#endif
void main() {
#ifdef MASK
  if (hidden()) discard;
#endif
  vec3 g = normalize(vN), c = texture2D(uTex, vU).rgb, q = texture2D(uShape, vU).xyz;
  c *= c;
  vec3 t = normalize(vT.xyz + 1e-3), s = cross(g, t) * vT.w;
  vec2 b = (q.xy * 2. - 1.) * uBump;
  vec3 n = normalize(g + t * b.x + s * b.y), v = normalize(vSee), h = normalize(v + vec3(.12, 1., -.25));
  float y = n.y * .5 + .5, net = texture2D(uNet, vNet.xy).r + texture2D(uNet, vNet.zw).r;
  vec3 key = $KEY, sky = $SKY;
  vec3 l = mix($DEEP, sky, y * y * .6 + y * .4) * (.62 + .38 * smoothstep(-1., .3, g.y));
  l += key * max(n.y * .85 + .1 - n.z * .22, 0.) * (.80 + net * net * .55 * smoothstep(.15, .7, g.y));
  float shine = pow(max(dot(n, h), .001), mix(7., 60., q.z)) * q.z, f = 1. - max(dot(n, v), 0.);
  f *= f;
  vec3 r = c * l + key * shine * mix(.10, .75, q.z * q.z) * (.7 + net * .6) + sky * f * f * (.05 + .16 * max(n.y + .2, 0.)) * q.z;
  gl_FragColor = vec4(mix(vFog.rgb, sqrt(r) * mix(vec3(.35, .82, 1.), vec3(1.), vFog.a), vFog.a), 1.);
}
"""

    /** A whole school in one go: every corner knows which fish it belongs to */
    const val SCHOOL_VERTEX = """
attribute vec4 a, b;
attribute vec2 c;
uniform vec4 uAt[${ReefSchool.MOST}], uMove[${ReefSchool.MOST}];
varying vec2 vU;
varying vec3 vN, vSee;
$PLACE $WATER $FOG
void main() {
  vU = c;
  int i = int(a.w * 32767. + .5);
  vec4 at = uAt[i], m = uMove[i];
  vec3 p = a.xyz * 2., q = vec3(.42 - p.x, p.z, p.y), n = vec3(-b.x, b.z, b.y);
  float e = max(p.x - .1, 0.), am = .012 + e * e * .15, th = 6.4 * p.x - m.w, d = am * 6.4 * cos(th);
  q.z += am * sin(th);
  n = vec3(n.x + d * n.z, n.y, n.z - d * n.x);
  float cp = cos(m.z), sp = sin(m.z), cy = cos(m.y), sy = sin(m.y);
  q = vec3(q.x * cp - q.y * sp, q.x * sp + q.y * cp, q.z);
  n = vec3(n.x * cp - n.y * sp, n.x * sp + n.y * cp, n.z);
  q = vec3((q.x * cy - q.z * sy) * m.x, q.y, q.x * sy + q.z * cy);
  vN = vec3((n.x * cy - n.z * sy) * m.x, n.y, n.x * sy + n.z * cy);
  vec3 w = q * at.w + at.xyz;
  vSee = normalize(vec3(uCam.x, $EYE, 0.) - w);
  gl_Position = place(w);
  fog(w.z, $THICK);
}
"""

    const val SCHOOL = """$FINE
varying FINE vec2 vU;
varying vec3 vN, vSee;
varying vec4 vFog;
uniform sampler2D uTex;
#ifdef MASK
$HIDE
#endif
void main() {
#ifdef MASK
  if (hidden()) discard;
#endif
  vec3 c = texture2D(uTex, vU).rgb, n = normalize(vN), v = normalize(vSee), key = $KEY, sky = $SKY;
  c *= c;
  // Where on the skin this is: fins, eye, and scales that shine more behind the head
  float y = n.y * .5 + .5, fin = max(step(.71, vU.y), step(.805, vU.x)) * step(vU.x, .905);
  float shine = mix(mix(.5, .84, smoothstep(.12, .26, vU.x)), .37, fin);
  vec3 l = mix($DEEP, sky, y * y * .6 + y * .4) + key * max(n.y * .85 + .15 - n.z * .24, 0.) * .85;
  l = mix(l, sky * .8 + key * .42, fin * .6);
  float s = pow(max(dot(n, normalize(v + vec3(.12, 1., -.3))), .001), mix(5., 26., shine)) * shine * (1. - fin * .8), f = 1. - max(dot(n, v), 0.);
  f *= f;
  vec3 r = sqrt(c * l + (key * .30 + c * .5) * s + sky * f * f * .10) * mix(vec3(.35, .82, 1.), vec3(1.), vFog.a);
  gl_FragColor = vec4(mix(vFog.rgb, r, vFog.a), 1.);
}
"""

    // ---- Jellyfish. One shape; the beat and the trailing arms are worked out here. a = part, angle, along, across

    const val JELLY_VERTEX = """
attribute vec4 a;
uniform vec4 uAt, uKind;
uniform float uTilt;
uniform float uT;
varying vec4 vK;
varying vec3 vN, vSee;
$PLACE $WATER $FOG
void main() {
  float r = a.y, s = a.z, c = .5 + .5 * sin(uAt.w), late = .5 + .5 * sin(uAt.w - 1.1), co = cos(r), si = sin(r);
  vec3 p, n;
  if (a.x < 1.5) { // the bell, outside and the thinner skin inside
    float b = s * mix(1.62, 1.86, c * s), w = sin(b) * (1. - .20 * c * s * s) * (1. - .10 * a.x);
    w *= 1. + .045 * cos(r * 16.) * smoothstep(.80, 1., s);
    p = vec3(co * w, uKind.y * cos(b) * (1. + .16 * c) - a.x * .10 * (1. - s), si * w);
    n = normalize(vec3(co * sin(b), cos(b) + .12, si * sin(b)));
  } else if (a.x < 2.5) { // frilly arms under the middle
    float g = s * uKind.z, w = .20 * (1. - .75 * s) * (.6 + .4 * sin(s * 3.1)) * a.w;
    p = vec3(co * .16, -.02 - g * (1. + .06 * late), si * .16);
    p.xz += vec2(sin(uT * .55 - g * 1.5 + r) + .5 * sin(uT * .33 - g * 2.7 + r * 2.), cos(uT * .47 - g * 1.3 + r * 1.7)) * .20 * s * (1.2 + .4 * s);
    p.x += co * .09 * sin(g * 15. + r * 5. + a.w * 2.) * abs(a.w) - si * w;
    p.z += co * w + si * .09 * cos(g * 13. + r * 3.) * abs(a.w);
    p.y += .05 * sin(g * 17. + r) * a.w;
    n = normalize(vec3(co + .8 * sin(g * 15.), .3, si));
  } else { // thin threads from the rim
    float g = s * uKind.w * (.65 + .35 * fract(r * 7.13)), w = (1. - .20 * c) * (1. - .16 * late * s) * .97;
    p = vec3(co * w, uKind.y * cos(1.62 + .24 * c) - g, si * w);
    p.xz += vec2(sin(uT * .62 - g * 1.25 + r * 3.), cos(uT * .5 - g * 1.1 + r * 2.)) * .17 * s * (1. + s);
    p.x += a.w * .012;
    n = vec3(co, .2, si);
  }
  float cz = cos(uTilt), sz = sin(uTilt);
  p = vec3(p.x * cz - p.y * sz, p.x * sz + p.y * cz, p.z);
  vN = vec3(n.x * cz - n.y * sz, n.x * sz + n.y * cz, n.z);
  vec3 w = p * uKind.x + uAt.xyz;
  vSee = normalize(vec3(uCam.x, $EYE, 0.) - w);
  vK = vec4(a.x, r, s, 0.);
  gl_Position = place(w);
  fog(w.z, ${THICK * .8f});
}
"""

    const val JELLY = """$FINE
varying vec4 vFog;
varying FINE vec4 vK;
varying vec3 vN, vSee;
uniform float uGolden;
uniform vec3 uBody, uGlow;
void main() {
  vec3 n = normalize(vN), c, sun = $SUN;
  float e = 1. - abs(dot(n, normalize(vSee))), up = .55 + .45 * n.y, s = vK.z, a;
  if (vK.x < 1.5) {
    float rib = smoothstep(.55, 1., .5 + .5 * cos(vK.y * 16.)) * smoothstep(.12, .5, s) * uGolden;
    float dots = smoothstep(.75, 1., sin(vK.y * 40.) * sin(s * 46.)), lobe = abs(sin(vK.y * 2.)), ring = (s - .30 - .07 * lobe) / .045;
    float four = exp(-min(ring * ring, 20.)) * smoothstep(.12, .5, lobe) * (1. - uGolden); // the four rings of a moon jelly
    float rim = smoothstep(.90, 1., s);
    a = .10 + .62 * pow(e + .001, 1.7) + .30 * rib + .20 * rim + .10 * dots;
    c = mix(uBody, sun, .30 * e * e + .25 * rim) * (.62 + .55 * up);
    c = mix(c, uBody * .45, rib * .55);
    if (vK.x < .5) { a += four * .62; c = mix(c, uGlow, four * .85); } else a *= .55;
  } else if (vK.x < 2.5) {
    a = (.62 - .42 * s) * (.55 + .45 * abs(sin(s * 60. + vK.y * 3.)));
    c = mix(uGlow, sun, .25 + .3 * e) * (.65 + .4 * up);
  } else {
    a = .50 * (1. - s * .8);
    c = mix(uBody, sun, .35);
  }
  a = clamp(a, 0., .92) * vFog.a;
  gl_FragColor = vec4(mix(vFog.rgb, c, vFog.a * .9 + .1) * a, a * .86);
}
"""

    /** Drifting specks (a.w above 0) and bubbles that rise from the reef (below 0) */
    const val DOT_VERTEX = """
attribute vec4 a;
uniform float uT, uPx;
varying vec2 vK;
$PLACE
void main() {
  vec3 p = a.xyz;
  float r = fract(abs(a.w)), b = step(a.w, 0.), size, a1;
  if (b > .5) {
    // Whole turns in the clock's time, so nothing jumps when the clock starts again
    float h = fract(uT * (31. + floor(r * 8.)) / 628.3185 + r * 7.31);
    p.y = a.y + h * (12.5 - a.y);
    p.x += (sin(h * 40. + r * 50.) * .07 + sin(h * 11. + r * 9.) * .16) * h * 1.6;
    p.z += cos(h * 33. + r * 30.) * .06;
    a1 = smoothstep(0., .02, h) * (1. - smoothstep(.88, 1., h));
    size = (.018 + .040 * r * r) * (1. + h * .9);
  } else {
    p.x = mod(a.x + uT * 28. * (1. + step(.5, r)) / 628.3185 + 14., 28.) - 14. + .2 * sin(uT * .2 + r * 40.);
    p.y = mod(a.y - uT * 12. / 628.3185 + .6, 12.) - .6;
    a1 = .55;
    size = .008 + .012 * r;
  }
  gl_Position = place(p);
  vK = vec2(b, a1 * exp(-max(p.z - 10., 0.) * ${THICK * 1.2f}));
  gl_PointSize = max(1.4, size * uPx / p.z * 2.);
}
"""

    const val DOT = """
precision mediump float;
varying vec2 vK;
void main() {
  vec2 c = gl_PointCoord * 2. - 1., g = c + vec2(.35, .38);
  float d = dot(c, c);
  if (d > 1.) discard;
  float a = vK.x > .5 ? .16 + .75 * smoothstep(.45, .95, d) * (1. - smoothstep(.95, 1., d)) + .9 * (1. - smoothstep(0., .06, dot(g, g))) : (1. - d) * .55;
  a *= vK.y;
  gl_FragColor = vec4($SUN * a, a * .5);
}
"""

    // ---- The dark room in front of the window

    /** uFlip = -1 for the reflection in the floor */
    const val PERSON_VERTEX = """
attribute vec4 a, b, d;
uniform vec4 uBones[${ReefBody.JOINTS * 3}];
uniform vec4 uAt;
uniform float uFlip;
varying vec3 vN, vSee;
$PLACE
void main() {
  vec4 p = vec4(a.xyz * 2., 1.);
  int i = int(d.x + .5) * 3, j = int(d.y + .5) * 3;
  float w = d.z / 255.;
  vec4 r0 = mix(uBones[j], uBones[i], w), r1 = mix(uBones[j + 1], uBones[i + 1], w), r2 = mix(uBones[j + 2], uBones[i + 2], w);
  vec3 q = vec3(dot(r0, p), dot(r1, p), dot(r2, p)), n = vec3(dot(r0.xyz, b.xyz), dot(r1.xyz, b.xyz), dot(r2.xyz, b.xyz));
  float c = cos(uAt.w), s = sin(uAt.w);
  q = vec3(q.x * c + q.z * s, q.y, q.z * c - q.x * s) + uAt.xyz;
  q.y *= uFlip;
  vN = normalize(vec3(n.x * c + n.z * s, n.y * uFlip, n.z * c - n.x * s));
  vSee = normalize(q - vec3(uCam.x, $EYE, 0.));
  gl_Position = place(q);
}
"""

    /** People are dark shapes with the tank's light around their edges */
    const val PERSON = """
precision mediump float;
varying vec3 vN, vSee;
uniform vec4 uDark;
uniform float uRim;
void main() {
  vec3 n = normalize(vN);
  float e = 1. - abs(dot(n, normalize(vSee))), u = max(n.y, 0.);
  float f = pow(e + .001, 1.5) * smoothstep(-.25, .5, n.z) * (.7 + .4 * n.y) + .13 * u * u;
  gl_FragColor = vec4(uDark.rgb + vec3(.10, .52, .80) * f * uRim, uDark.a);
}
"""

    /** The sill under the window and the floor that shines a little. uBase = where the window ends */
    const val ROOM_VERTEX = """
attribute vec4 a;
uniform float uBase;
varying vec2 vS;
void main() {
  float y = a.y * .5 - .5;
  vS = vec2(a.x, y * (uBase + 1.));
  gl_Position = vec4(a.x, uBase + vS.y, .8999, 1.);
}
"""

    const val ROOM = """$FINE
varying FINE vec2 vS;
uniform FINE vec4 uOff;
uniform sampler2D uNet;
$WATER
void main() {
  FINE float d = -vS.y, q = max(d - .032, 0.);
  float sill = smoothstep(0., .004, d) * (1. - smoothstep(.030, .034, d));
  vec3 r = water(vec2(vS.x * .95, -.42 + q * 1.5));
  vec3 c = r * (.30 * exp(-q * 6.5) + .035) * (.72 + .56 * texture2D(uNet, vec2(vS.x * .5, q * .35) + uOff.xy).g);
  c = mix(c, r * .045, sill) + r * .35 * (1. - smoothstep(0., .004, abs(d - .003)));
  gl_FragColor = vec4(c, 1.);
}
"""
}
