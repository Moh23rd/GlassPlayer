package app.nacre.player.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import android.graphics.RuntimeShader
import kotlin.math.min

/**
 * The clear ("liquid") surface: a port of the lens pass of the liquid-glass kit's
 * control shader (controls/glass/runtime.ts, FRAGMENT, MIT) to an Android AGSL
 * runtime shader. The layer it is applied to holds the page's backdrop crop, so
 * `content.eval(coord)` is the glass seen from straight through.
 *
 * Kept from the kit: the rounded-box bevel height field, the surface normal and
 * refraction with chromatic dispersion, the top reflection, inner shading, the
 * rim light on the lit side, the caustic and the fresnel term. The kit reads its
 * backdrop with blur mips at the rim; this port samples the sharp backdrop.
 * Pointer light, lens mask and drop shadow are left out: the Compose layer is
 * already clipped to the shape and the shadow is drawn by the caller.
 */
private const val LENS_AGSL = """
uniform shader content;
uniform float2 uSize;
uniform float uRadius;
uniform float uBevel;
uniform float uRefract;
uniform float uDisp;
uniform float uRim;
uniform float uCaustic;
uniform float uTopRefl;
uniform float uInner;
uniform float uTint;
uniform float uPx;
uniform float3 uSurface;

float sdRound(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - halfSize + float2(r);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float bevelH(float2 local, float2 halfSize, float r, float w) {
    float d = clamp(-sdRound(local, halfSize, r) / w, 0.0, 1.0);
    float t = 1.0 - pow(d, 0.7142857142857143);
    return sqrt(max(1.0 - t * t, 0.0));
}

half4 main(float2 px) {
    float2 halfSize = uSize * 0.5;
    float2 local = px - halfSize;
    float r = min(uRadius, min(halfSize.x, halfSize.y));
    float bw = max(uBevel, 0.001);
    float dist = sdRound(local, halfSize, r);
    float h = bevelH(local, halfSize, r, bw);
    float depth = clamp(1.0 - h, 0.0, 1.0);
    float edge = smoothstep(bw * 0.35, 0.0, -dist);

    float e = 1.25;
    float2 slope = float2(bevelH(local + float2(e, 0.0), halfSize, r, bw) - h,
                          bevelH(local + float2(0.0, e), halfSize, r, bw) - h) / e * 42.0;
    float2 sdfSlope = float2(sdRound(local + float2(e, 0.0), halfSize, r) - dist,
                             sdRound(local + float2(0.0, e), halfSize, r) - dist);
    float2 sdfDir = dot(sdfSlope, sdfSlope) > 0.000001 ? normalize(sdfSlope) : float2(0.0);
    float3 normal = normalize(float3(-slope, 1.0));

    float2 refr = -sdfDir * uRefract * pow(edge, 1.6);
    float disp = uDisp * 0.35;
    float2 lo = float2(0.5);
    float2 hi = uSize - float2(0.5);
    float2 atG = clamp(px + refr, lo, hi);
    float2 atR = clamp(px + refr * (1.0 + disp), lo, hi);
    float2 atB = clamp(px + refr * (1.0 - disp), lo, hi);
    half4 tr = content.eval(atR);
    half4 tg = content.eval(atG);
    half4 tb = content.eval(atB);
    float3 glass = float3(tr.r + (1.0 - tr.a) * uSurface.r,
                          tg.g + (1.0 - tg.a) * uSurface.g,
                          tb.b + (1.0 - tb.a) * uSurface.b);

    float nx = local.x / max(halfSize.x, 1.0);
    float ly = local.y / max(halfSize.y, 1.0);
    float3 refl = float3(1.0, 1.0, 0.72) * ((smoothstep(0.75, -0.05, ly) * (-0.12 * nx + 1.0) * uTopRefl) * 0.6 + 0.02);
    glass *= pow(clamp(1.0 - refl, 0.0, 1.0), float3(0.4545454545454545));

    glass = mix(glass, uSurface, uTint);

    float up = clamp(-sdfDir.y, 0.0, 1.0);
    float left = clamp(-sdfDir.x, 0.0, 1.0);
    float right = clamp(sdfDir.x, 0.0, 1.0);
    float down = clamp(sdfDir.y, 0.0, 1.0);
    float shade1 = smoothstep(bw * -0.19, bw * -0.024, dist) * (up + left * 0.6 + right * 0.3 + down * 0.15) * uInner * 2.2;
    glass *= pow(clamp(1.0 - shade1, 0.0, 1.0), 0.4545454545454545);
    float shade2 = smoothstep(bw * -0.73, bw * -0.13, dist) * left * uInner * 2.0;
    glass *= pow(clamp(1.0 - shade2, 0.0, 1.0), 0.4545454545454545);
    float ecc = (dist + bw * 0.45) / (bw * 0.26);
    float shade3 = exp(-pow(abs(ecc), 2.0)) * (right * 0.9 + up * 0.5 + left * 0.4 + down * 0.3) * uInner * 1.5;
    glass *= pow(clamp(1.0 - shade3, 0.0, 1.0), 0.4545454545454545);

    float rimW = max(uPx * 1.1, 1.0);
    float rimMask = smoothstep(rimW * 1.6, 0.0, abs(dist + rimW * 1.8));
    float band = exp(-pow(abs(local.y / max(halfSize.y * 0.5, 1.0)), 2.0));
    float rimAmt = rimMask * (pow(right, 2.0) * band * 0.9 + pow(down, 2.0) * 0.2 + pow(left, 2.0) * 0.55);
    float fres = pow(clamp(1.0 - normal.z, 0.0, 1.0), 6.0) * right * 0.02;
    glass += float3(1.0, 1.0, 1.0) * (rimAmt * uRim + fres);
    glass += float3(1.0, 0.92, 0.86) * (smoothstep(0.72, 0.98, depth) * down * uCaustic);

    return half4(clamp(glass, 0.0, 1.0), 1.0);
}
"""

/** One shader per glass node: uniforms differ per node. Null where AGSL cannot compile. */
@Composable
internal fun rememberLensShader(): RuntimeShader? = remember {
    runCatching { RuntimeShader(LENS_AGSL) }
        .onFailure { android.util.Log.w("NacreGlass", "Lens AGSL shader did not compile; clear glass falls back", it) }
        .getOrNull()
}

internal class LensUniforms {
    fun apply(
        shader: RuntimeShader,
        size: Size,
        cornerPx: Float,
        density: Density,
        tint: Float,
        surface: Color,
        palette: GlassPalette,
    ) {
        val short = min(size.width, size.height).coerceAtLeast(1f)
        val bezel = min(palette.liquidBezel * short, 20f.dpPx(density))
        shader.setFloatUniform("uSize", size.width, size.height)
        shader.setFloatUniform("uRadius", cornerPx)
        shader.setFloatUniform("uBevel", bezel)
        shader.setFloatUniform("uRefract", bezel * palette.liquidRefract)
        shader.setFloatUniform("uDisp", 0.12f)
        shader.setFloatUniform("uRim", palette.liquidRim)
        shader.setFloatUniform("uCaustic", 0.08f)
        shader.setFloatUniform("uTopRefl", 0.30f)
        shader.setFloatUniform("uInner", 0.10f)
        shader.setFloatUniform("uTint", tint)
        shader.setFloatUniform("uPx", with(density) { 1.dp.toPx() })
        shader.setFloatUniform("uSurface", surface.red, surface.green, surface.blue)
    }
}

private fun Float.dpPx(density: Density): Float = with(density) { this@dpPx.dp.toPx() }
