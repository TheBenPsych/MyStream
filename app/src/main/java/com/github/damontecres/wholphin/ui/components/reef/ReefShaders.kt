package com.github.damontecres.wholphin.ui.components.reef

/**
 * The small programs the graphics chip runs to draw the reef (OpenGL ES 2, so every TV has them).
 *
 * A layer is a finished picture on a grid that knows how far away each part is (a = slope across, slope
 * up, distance, sway), so when the camera drifts, near things slide past far things. The light net on
 * the sand comes from one small picture that repeats: red and green are soft clouds, blue is the net.
 * .01047 is the 0.6 degrees the reef's camera looked up.
 */
internal object ReefShaders {
    /** Very old graphics chips have no fine numbers in the colour step; they use the coarse ones */
    private const val HEAD = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
#define FINE highp
#else
#define FINE mediump
#endif
precision mediump float;
"""

    const val LAYER_VERTEX = """
precision highp float;
attribute vec4 a;
uniform vec2 uCam, uScale; uniform float uT, uSway; uniform vec4 uCut;
varying vec2 vUv, vMask, vS; varying float vSway;
void main() {
  vec2 s = a.xy;
  float w = a.w * a.w * uSway;
  s.x += w * (sin(uT * .62 + a.x * 9.) * .0115 + sin(uT * 1.13 + a.x * 21. + a.y * 8.) * .0045);
  s.y += w * sin(uT * .83 + a.x * 13.) * .0022;
  vS = a.xy; vSway = a.w * uSway;
  vUv = vec2(a.x * uCut.x + .5, (.5 - a.y * uCut.y - uCut.z) * uCut.w);
  vMask = vec2(a.x * uCut.x + .5, .5 - a.y * uCut.y);
  s -= uCam / a.z;
  gl_Position = vec4(s * uScale, 0., 1.);
}
"""

    /**
     * The moving light net on sand and rock. The mask says how much sun a spot gets. On the sand the net
     * lies flat, so it gets finer farther away; the sand is .0105 - vS.y steep there. On the rocks in
     * front it is simply as fine as it would be in the middle of them.
     */
    private fun lightNet(sand: Boolean) =
        """
  FINE float d = ${if (sand) "min(3.05 / max(.0105 - vS.y, .10), 21.5)" else "13."};
  FINE vec2 p = vec2(vS.x * d, d + vS.y * d * .7) * .30;
  float k1 = texture2D(uNet, p + uOff.xy).b, k2 = texture2D(uNet, p * .83 + uOff.zw).b;
  float k = min(k1, k2) * 1.5 + (k1 + k2) * .32;
  c.rgb *= 1. + texture2D(uMask, vMask).r * (k - .30) * uLight;
"""

    private const val RAYS = """
  FINE float ang = vS.x / (1.05 - vS.y);
  float r = texture2D(uNet, vec2(ang * .95, .31) + uOff2.xy).g * texture2D(uNet, vec2(ang * 1.7, .77) + uOff2.zw).g;
  c.rgb += uRayC * max(r - .235, 0.) * 1.15 * clamp((vS.y + .17) * 2.35, 0., 1.);
"""

    /** The underside of the water's surface, far above */
    private const val SURFACE = """
  FINE float up = max(vS.y - .092, .001);
  FINE float away = 2.6 / up;
  float s1 = texture2D(uNet, vec2(vS.x * away * .035, away * .055) + uOff3.xy).b;
  float s2 = texture2D(uNet, vec2(vS.x * away * .045, away * .07) + uOff3.zw).b;
  c.rgb += uRayC * (s1 * s2 * 2.2 + .5 * min(s1, s2)) * smoothstep(.0, .15, up) * .50;
"""

    /** The open water with its [sand], and the reef. Rays and surface are only worked out where they show */
    fun solid(
        sand: Boolean,
        rays: Boolean,
        surface: Boolean,
    ) = HEAD +
        """
uniform sampler2D uTex, uMask, uNet;
uniform FINE vec4 uOff, uOff2, uOff3; uniform float uLight; uniform vec3 uRayC;
varying vec2 vUv, vMask; varying FINE vec2 vS;
void main() {
  vec4 c = texture2D(uTex, vUv);
""" + lightNet(sand) + (if (rays) RAYS else "") + (if (surface) SURFACE else "") +
        """
  gl_FragColor = c;
}
"""

    /** Corals and grass that sway */
    const val SOFT =
        HEAD + """
uniform sampler2D uTex, uNet;
uniform FINE vec4 uOff; uniform float uLight; uniform FINE float uClock;
varying vec2 vUv; varying FINE vec2 vS; varying float vSway;
void main() {
  vec2 u = vUv;
  u.x += vSway * .0011 * sin(vS.y * 95. + vS.x * 40. + uClock * 1.7);
  vec4 c = texture2D(uTex, u);
  float k = texture2D(uNet, vS * 4.2 + uOff.xy).b;
  c.rgb *= 1. + (k - .16) * uLight * .55;
  gl_FragColor = c;
}
"""

    /**
     * A fish (a = place along the body, height, thickness, loose edge). The spine bends in six steps,
     * more toward the tail. uPos = x, height, distance, size; uSwim = beat, swing, yaw, pitch;
     * uDir = facing, fin clock. The side fin is drawn the same way with its own picture places (b).
     */
    private fun fishVertex(fin: Boolean) =
        """
precision highp float;
attribute vec4 a; ${if (fin) "attribute vec2 b;" else ""}
uniform vec2 uScale, uCam, uDir; uniform vec4 uPos, uSwim; ${if (fin) "" else "uniform vec2 uTall;"}
varying vec2 vUv, vW; varying vec3 vR; varying float vUp;
void main() {
  float x = a.x, th = 0., z = 0., dx = 0., st = max(x - .16, -.16) / 6., q = .16;
  for (int i = 0; i < 6; i++) {
    q += st;
    th = uSwim.y * (.05 + .95 * q * q) * cos(q * 5.2 - uSwim.x);
    z += sin(th) * st; dx += (1. - cos(th)) * st;
  }
  z += a.w * .020 * sin(x * 17. - uDir.y * 3.1 + a.y * 9.);
  vec3 p = vec3(x - .42 - dx - sin(th) * a.z, a.y, cos(th) * a.z + z);
  float cy = cos(uSwim.z), sy = sin(uSwim.z), cp = cos(uSwim.w), sp = sin(uSwim.w);
  p = vec3(p.x * cy + p.z * sy, p.y, p.z * cy - p.x * sy);
  p = vec3(p.x * cp + p.y * sp, p.y * cp - p.x * sp, p.z);
  p.x *= uDir.x;
  p *= uPos.w;
  vR = vec3(cos(th + uSwim.z), sin(th + uSwim.z), uDir.x);
  vec2 w = uPos.xy + p.xy;
  vW = w;
  vec2 s = (w - uCam) / (uPos.z - p.z);
  s.y -= .01047;
  vUp = s.y;
  vUv = ${if (fin) "b" else "vec2(x, (uTall.y - a.y) / (uTall.y - uTall.x))"};
  gl_Position = vec4(s * uScale, 0., 1.);
}
"""

    val FISH_VERTEX = fishVertex(fin = false)
    val FIN_VERTEX = fishVertex(fin = true)

    /** The fish's colours in the reef's light, fading into the water with distance */
    fun fishColour(fin: Boolean) =
        HEAD +
            """
uniform sampler2D uTex, uShape, uNet;
uniform FINE vec4 uOff; uniform vec3 uSun, uAmb, uWatA, uWatB, uFog; uniform float uLight, uNight, uShown;
varying vec2 vUv; varying vec3 vR; varying FINE vec2 vW; varying float vUp;
void main() {
  vec4 t = texture2D(uTex, vUv);
  if (t.a < .01) discard;
  vec3 alb = t.rgb / t.a;
  alb *= alb;
""" + (
                if (fin) {
                    "  vec3 n = vec3(0., 0., 1.);\n"
                } else {
                    """
  vec4 nn = texture2D(uShape, vUv);
  vec3 n = vec3(nn.rg * 2. - 1., 0.);
  n.z = sqrt(max(1. - dot(n.xy, n.xy), .03));
"""
                }
            ) + """
  n = vec3(n.x * vR.x + n.z * vR.y, n.y, n.z * vR.x - n.x * vR.y);
  n.x *= vR.z;
  vec3 l = vec3(.2199, .8597, .4599);
  float dif = clamp(dot(n, l) * .78 + .22, 0., 1.);
  float k = min(texture2D(uNet, vW * .30 + n.xy * .05 + uOff.xy).b, texture2D(uNet, vW * .25 + n.xy * .05 + uOff.zw).b);
  float sun = dif * (.86 + uLight * k * 1.9 * clamp(n.y + .35, 0., 1.));
  vec3 c = alb * (uSun * sun + uAmb * (.71 + .29 * n.y));
""" + (
                if (fin) {
                    ""
                } else {
                    """
  float s = max(dot(n, vec3(.1287, .5031, .8546)), 0.);
  s *= s; s *= s; s *= s;
  float s2 = s * s;
  s2 *= s2;
  c += uSun * (s * .055 + s2 * .34) * nn.b;
"""
                }
            ) + """
  float rim = 1. - max(n.z, 0.);
  c += uAmb * rim * rim * .16;
  c += alb * uNight * vec3(.30, .34, .42);
  float y = clamp(.5 - vUp * 2.05, 0., 1.);
  c = c * uFog + (uWatA * (1. - y) * (1. - y) + uWatB) * (1. - uFog);
  c = c / (1. + c * .25) * 1.15;
  gl_FragColor = vec4(sqrt(clamp(c, 0., 1.)), 1.) * t.a * uShown;
}
"""

    /** Bubbles and drifting specks (a = place and size, b = how bright) */
    const val DOT_VERTEX = """
precision highp float;
attribute vec4 a; attribute float b;
uniform vec2 uScale, uCam; uniform float uPx;
varying float vA;
void main() {
  vec2 s = (a.xy - uCam) / a.z;
  s.y -= .01047;
  gl_Position = vec4(s * uScale, 0., 1.);
  gl_PointSize = max(a.w / a.z * uPx, 1.5);
  vA = b;
}
"""

    const val BUBBLE =
        HEAD + """
uniform vec3 uCol; varying float vA;
void main() {
  vec2 p = gl_PointCoord * 2. - 1.;
  float r = dot(p, p);
  if (r > 1.) discard;
  float e = smoothstep(.42, .92, r) * (1. - smoothstep(.93, 1., r));
  vec2 h = p - vec2(-.36, -.40), l = p - vec2(.34, .42);
  float v = e * (.34 + .5 * clamp(-p.y * .7 + .35, 0., 1.)) + (1. - smoothstep(.0, .09, dot(h, h))) * .95
    + .20 * (1. - smoothstep(.0, .12, dot(l, l))) + .05;
  gl_FragColor = vec4(uCol, .35) * v * vA;
}
"""

    const val SPECK =
        HEAD + """
uniform vec3 uCol; varying float vA;
void main() {
  vec2 p = gl_PointCoord * 2. - 1.;
  float r = max(1. - dot(p, p), 0.);
  gl_FragColor = vec4(uCol, .35) * r * r * vA;
}
"""
}
