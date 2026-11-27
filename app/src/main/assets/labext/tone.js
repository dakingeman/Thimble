// Thimble (R143): colour as the eye sees it, for dark pages.
// OKLab / OKLCH (Bjorn Ottosson, 2020) keeps hue and lightness the way people perceive them, so a darkened colour keeps its
// character instead of sliding into mud. APCA (Myndex, 0.0.98G) scores readability the way a dark screen is actually read:
// light text on a dark ground needs more lightness than the old 4.5:1 rule suggests.
var ThimbleTone = (function(){
  function lin(c){ c /= 255; return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4); }
  function gam(x){ x = x <= 0.0031308 ? 12.92 * x : 1.055 * Math.pow(x, 1 / 2.4) - 0.055; return Math.round(Math.max(0, Math.min(1, x)) * 255); }
  function lab(r, g, b){ r = lin(r); g = lin(g); b = lin(b);
    var l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b),
        m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b),
        s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
    return [0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s, 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s]; }
  function linOf(L, a, b){ var l = L + 0.3963377774 * a + 0.2158037573 * b, m = L - 0.1055613458 * a - 0.0638541728 * b, s = L - 0.0894841775 * a - 1.2914855480 * b;
    l = l * l * l; m = m * m * m; s = s * s * s;
    return [4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s, -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s, -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s]; }
  function fits(v){ return v[0] > -1e-4 && v[0] < 1.0001 && v[1] > -1e-4 && v[1] < 1.0001 && v[2] > -1e-4 && v[2] < 1.0001; }
  // back to sRGB; a colour that can't be shown keeps its lightness and hue and gives up chroma until it can
  function rgbOf(L, C, h){ var hr = h * Math.PI / 180, ca = Math.cos(hr), sa = Math.sin(hr), v = linOf(L, C * ca, C * sa);
    if (!fits(v)) { var lo = 0, hi = C; for (var i = 0; i < 18; i++) { var mid = (lo + hi) / 2; if (fits(linOf(L, mid * ca, mid * sa))) lo = mid; else hi = mid; } v = linOf(L, lo * ca, lo * sa); }
    return [gam(v[0]), gam(v[1]), gam(v[2])]; }
  function lch(r, g, b){ var o = lab(r, g, b), h = Math.atan2(o[2], o[1]) * 180 / Math.PI; return [o[0], Math.hypot(o[1], o[2]), h < 0 ? h + 360 : h]; }
  function Y(c){ return 0.2126729 * Math.pow(c[0] / 255, 2.4) + 0.7151522 * Math.pow(c[1] / 255, 2.4) + 0.0721750 * Math.pow(c[2] / 255, 2.4); }
  // APCA lightness contrast (Lc), 0 to about 106; positive = dark text on light, negative = light text on dark
  function apca(txt, bg){ var t = Y(txt), b = Y(bg), k = function(y){ return y > 0.022 ? y : y + Math.pow(0.022 - y, 1.414); }; t = k(t); b = k(b);
    if (Math.abs(b - t) < 0.0005) return 0;
    if (b > t) { var s = (Math.pow(b, 0.56) - Math.pow(t, 0.57)) * 1.14; return s < 0.1 ? 0 : (s - 0.027) * 100; }
    var s2 = (Math.pow(b, 0.65) - Math.pow(t, 0.62)) * 1.14; return s2 > -0.1 ? 0 : (s2 + 0.027) * 100; }

  // Surfaces. Orange, yellow and olive can't be dark and still look like themselves: a dark yellow is what the eye calls
  // brown or olive, whatever the screen. So those hues keep only a warm tint; cooler hues (blue, violet, green, red)
  // stay clearly coloured, because they still read as themselves when dark. Nothing is lighter than BG_MAX, so light
  // text always stands out on it.
  var BG_MAX = 0.32;
  function surface(rgb){ var p = lch(rgb[0], rgb[1], rgb[2]), h = p[2], warm = h >= 40 && h < 125, L = Math.min(p[0], warm ? 0.29 : BG_MAX), C = p[1];
    var cmax = (h >= 40 && h < 70) ? 0.016 : (h >= 70 && h < 125) ? 0.011 : 0.075;
    if (C <= cmax && L === p[0]) return rgb;
    return rgbOf(L, Math.min(C, cmax), h); }
  // Text and icons: light enough to read comfortably on the page (APCA about 75, the level for body text), never brighter than Thimble's soft white,
  // and never neon: chroma is kept gentle so coloured words don't glow on the dark ground.
  var FG_MIN = 0.84, FG_MAX = 0.895;
  function ink(rgb){ var p = lch(rgb[0], rgb[1], rgb[2]), L = Math.max(FG_MIN, Math.min(p[0], FG_MAX)), C = Math.min(p[1], 0.13);
    if (L === p[0] && C === p[1]) return rgb;
    return rgbOf(L, C, p[2]); }
  // the gentlest version of a colour (same hue) that reaches the wanted readability on a ground. Light words are tried first
  // (dark mode reads light on dark, and most coloured buttons carry light words); only where light words can't get there,
  // as on a light yellow or a bright orange, dark words are used instead.
  function readable(txt, bg, want){ var p = lch(txt[0], txt[1], txt[2]), C = Math.min(p[1], 0.13);
    var search = function(light){ var lo = light ? 0.5 : 0.0, hi = light ? 0.97 : 0.5, best = null;
      for (var i = 0; i < 14; i++) { var mid = (lo + hi) / 2, c = rgbOf(mid, C, p[2]), ok = Math.abs(apca(c, bg)) >= want;
        if (light) { if (ok) { best = c; hi = mid; } else lo = mid; } else { if (ok) { best = c; lo = mid; } else hi = mid; } }
      return best; };
    var l = search(true); if (l) return l;
    var d = search(false); if (d) return d;
    // R265 (IMDb's gold tags): on a mid-tone ground neither reaches the goal; the one the eye separates best (contrast ratio,
    // which the pixel check also uses) is taken. Dark words on gold, light words on a deep blue.
    var lw = rgbOf(0.97, C, p[2]), dk = rgbOf(0.12, C, p[2]), yb = Y(bg);
    var rl = (Y(lw) + 0.05) / (yb + 0.05), rd = (yb + 0.05) / (Y(dk) + 0.05);
    return rl >= rd ? lw : dk; }
  // R145: what each dark surface colour was before (keyed by the dark colour, rounded so a 1-level difference still matches).
  // When several originals land on the same dark colour, the most colourful one is kept: that's the one worth giving back.
  var ORIG = new Map();
  function qk(c){ return Math.round(c[0]) + ',' + Math.round(c[1]) + ',' + Math.round(c[2]); }
  // Every colour that ended up as a given dark colour is kept. Asked for the original, the most colourful one is given back
  // (a button and its hover shade are both the site's colour); greys don't count against it. Only two clearly different
  // hues on the same dark colour can't be told apart: then the part stays as it is.
  function remember(out, src){ var k = qk(out), list = ORIG.get(k); if (!list) ORIG.set(k, list = []);
    for (var i = 0; i < list.length; i++) if (list[i][0] === src[0] && list[i][1] === src[1] && list[i][2] === src[2]) return;
    if (list.length < 8) list.push(src); }
  function pick(list){ var best = null, bc = -1, hues = [];
    for (var i = 0; i < list.length; i++) { var p = lch(list[i][0], list[i][1], list[i][2]); if (p[1] >= 0.04) hues.push(p[2]); if (p[1] > bc) { bc = p[1]; best = list[i]; } }
    for (var a = 0; a < hues.length; a++) for (var b = a + 1; b < hues.length; b++) { var d = Math.abs(hues[a] - hues[b]); if (d > 180) d = 360 - d; if (d > 40) return null; }
    return best; }
  function original(out){ var hit = ORIG.get(qk(out)); if (hit) return pick(hit);
    for (var dr = -2; dr <= 2; dr++) for (var dg = -2; dg <= 2; dg++) for (var db = -2; db <= 2; db++) { hit = ORIG.get(qk([out[0] + dr, out[1] + dg, out[2] + db])); if (hit) return pick(hit); }
    return null; }
  // R145: a small part (button, tag, badge, label) keeps the site's own colour. Mid-tone colours stay as they are (only kept
  // out of the extremes); light yellows stay light (a dark yellow is what the eye calls brown); pale tints keep their tint,
  // a step lighter than what's around them so the shape still shows. Returns null when the part is better left dark.
  function accent(src, around){
    var p = lch(src[0], src[1], src[2]), L = p[0], C = p[1], h = p[2], aL = lch(around[0], around[1], around[2])[0];
    if (C >= 0.07) {
      if (h >= 70 && h < 120 && L > 0.72) return rgbOf(Math.min(L, 0.88), Math.min(C, 0.16), h);         // yellow: a light island, dark words on it
      return rgbOf(Math.max(0.42, Math.min(L, 0.6)), Math.min(C, 0.17), h);                              // keep the brand colour, mid-tone
    }
    if (C >= 0.02 && L > 0.8) return rgbOf(aL + 0.1, Math.min(Math.max(C * 1.6, 0.04), 0.07), h);          // pale tinted tag: its tint, a step up
    return null; }
  // a small neutral part (a grey tag or chip) that has melted into what's around it gets a step of its own
  function lift(cur, around){ var a = lch(around[0], around[1], around[2]), c = lch(cur[0], cur[1], cur[2]);
    if (Math.abs(c[0] - a[0]) >= 0.05) return null; return rgbOf(a[0] + 0.08, Math.min(c[1], 0.02), c[2]); }
  return {lch: lch, rgbOf: rgbOf, apca: apca, Y: Y, surface: surface, ink: ink, readable: readable, remember: remember, original: original, accent: accent, lift: lift};
})();
