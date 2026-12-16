package com.minidaw.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

class RabbitHoleState {
    companion object { const val TRAIL_LEN = 16; const val RINGS = 18; const val SEGS = 36 }
    var time = 0f; var rot = 0f
    var bass = 0f; var mid = 0f; var treb = 0f
    var bassAtt = 0f; var midAtt = 0f; var trebAtt = 0f

    val histCx = FloatArray(TRAIL_LEN); val histCy = FloatArray(TRAIL_LEN)
    val histRot = FloatArray(TRAIL_LEN); val histZoom = FloatArray(TRAIL_LEN); val histHueMix = FloatArray(TRAIL_LEN)
    var head = 0; var filled = 0

    val px = FloatArray(SEGS + 1); val py = FloatArray(SEGS + 1)
    val prevPx = FloatArray(SEGS + 1); val prevPy = FloatArray(SEGS + 1)
    fun step(spec: FloatArray, nb: Int, scopeBuf: FloatArray, scLen: Int, dt: Float = 0.033f) {
        var bSum = 0f; var mSum = 0f; var tSum = 0f
        val bEnd = (nb * 0.22f).toInt().coerceIn(1, nb)
        val mEnd = (nb * 0.65f).toInt().coerceIn(bEnd + 1, nb)
        for (i in 0 until bEnd) { val lin = ((spec[i] + 72f) / 72f).coerceIn(0f, 1.25f); bSum += lin * lin }
        for (i in bEnd until mEnd) { val lin = ((spec[i] + 72f) / 72f).coerceIn(0f, 1.25f); mSum += lin * lin }
        for (i in mEnd until nb) { val lin = ((spec[i] + 72f) / 72f).coerceIn(0f, 1.25f); tSum += lin * lin }
        var rms = 0f; val stepSc = max(1, scLen / 64); var cntSc = 0; var idx = 0
        while (idx < scLen) { val v = scopeBuf[idx]; rms += v * v; cntSc++; idx += stepSc }
        rms = if (cntSc > 0) sqrt(rms / cntSc) * 2.2f else 0f

        val rawB = (sqrt(bSum / bEnd) * 1.35f + rms * 0.45f).coerceIn(0f, 2.2f)
        val rawM = (sqrt(mSum / max(1, mEnd - bEnd)) * 1.45f).coerceIn(0f, 2.2f)
        val rawT = (sqrt(tSum / max(1, nb - mEnd)) * 1.65f).coerceIn(0f, 2.2f)

        bass = bass * 0.45f + rawB * 0.55f; mid = mid * 0.50f + rawM * 0.50f; treb = treb * 0.45f + rawT * 0.55f
        bassAtt = bassAtt * 0.88f + bass * 0.12f; midAtt = midAtt * 0.88f + mid * 0.12f; trebAtt = trebAtt * 0.88f + treb * 0.12f

        time += dt * (1.0f + 0.55f * bassAtt + 0.35f * midAtt)
        rot += dt * (0.38f + 0.65f * (mid - midAtt).coerceAtLeast(0f) + 0.25f * trebAtt)

        histCx[head] = 0.22f * sin(time * 0.73f) + 0.08f * cos(time * 1.61f) * (1f + 0.4f * mid)
        histCy[head] = 0.18f * cos(time * 0.57f) + 0.07f * sin(time * 1.37f) * (1f + 0.4f * bass)
        histRot[head] = rot
        histZoom[head] = 1.0f + 0.18f * (bass - bassAtt).coerceIn(-0.4f, 0.9f) + 0.06f * sin(time * 1.9f)
        histHueMix[head] = ((treb - bass * 0.55f) * 0.85f + 0.5f + 0.25f * sin(time * 0.4f)).coerceIn(0f, 1f)
        head = (head + 1) % TRAIL_LEN
        if (filled < TRAIL_LEN) filled++
    }
}

private val NEON_MAGENTA = Color(0xFFFF00FF)
private val NEON_VIOLET = Color(0xFFD500F9)
private val NEON_GREEN = Color(0xFF00FF66)
private val NEON_LIME = Color(0xFF39FF14)

private fun lerpNeon(t: Float, depth: Float): Color {
    val m = (t * 0.75f + depth * 0.35f + 0.15f * sin(depth * 6.283f)).coerceIn(0f, 1f)
    val c1 = if (depth > 0.5f) NEON_MAGENTA else NEON_VIOLET
    val c2 = if (depth > 0.5f) NEON_GREEN else NEON_LIME
    return Color(c1.red + (c2.red - c1.red) * m, c1.green + (c2.green - c1.green) * m, c1.blue + (c2.blue - c1.blue) * m, 1f)
}

fun DrawScope.drawRabbitHole(st: RabbitHoleState, scopeBuf: FloatArray, scLen: Int, fullscreen: Boolean) {
    val w = size.width; val h = size.height
    if (w <= 4f || h <= 4f) return
    drawRect(Color(0xFF040208))

    val halfW = w * 0.5f; val halfH = h * 0.5f
    val maxR = hypot(halfW, halfH) * 1.15f
    val trailLayers = if (fullscreen) RabbitHoleState.TRAIL_LEN else 8
    val rings = if (fullscreen) RabbitHoleState.RINGS else 12
    val segs = RabbitHoleState.SEGS
    val nLayers = min(st.filled, trailLayers)
    if (nLayers == 0) return

    for (layerIdx in (nLayers - 1) downTo 0) {
        val slot = (st.head - 1 - layerIdx + RabbitHoleState.TRAIL_LEN) % RabbitHoleState.TRAIL_LEN
        val ageNorm = layerIdx.toFloat() / max(1, nLayers).toFloat()
        val isHead = layerIdx == 0
        val layerAlpha = if (isHead) 0.95f else (1f - ageNorm).pow(1.85f) * 0.36f
        if (layerAlpha < 0.02f) continue

        val warpScale = st.histZoom[slot] * (1f + ageNorm * 0.14f)
        val baseAngle = st.histRot[slot] - ageNorm * 0.22f
        val vanishX = halfW + st.histCx[slot] * halfW * (1f - ageNorm * 0.25f)
        val vanishY = halfH + st.histCy[slot] * halfH * (1f - ageNorm * 0.25f)
        val hueMix = st.histHueMix[slot]
        val phase = (st.time * 0.85f - ageNorm * 0.12f) % 1f
        val strokeW = if (isHead) (if (fullscreen) 2.0f else 1.4f) else 1.1f

        for (r in 0 until rings) {
            val zNorm = ((r + phase) / rings.toFloat()).coerceIn(0.01f, 1f)
            val persp = zNorm.pow(1.65f)
            val radX = maxR * persp * warpScale
            val radY = radX * (0.68f + 0.16f * sin(st.time * 0.9f + zNorm * 3.14f))
            val cx = vanishX + (halfW - vanishX) * persp * 0.65f
            val cy = vanishY + (halfH - vanishY) * persp * 0.65f
            val ringTwist = baseAngle + (1f - zNorm) * (1.35f + 0.45f * st.bassAtt)
            val col = lerpNeon(hueMix, zNorm).copy(alpha = (layerAlpha * (0.25f + 0.75f * zNorm)).coerceIn(0f, 1f))
            for (s in 0..segs) {
                val a = (s.toFloat() / segs.toFloat()) * (2f * PI.toFloat()) + ringTwist
                val waveIdx = ((s % segs) * scLen / segs).coerceIn(0, max(0, scLen - 1))
                val audioMod = if (isHead && scLen > 0) scopeBuf[waveIdx] * 0.14f * (0.3f + st.bass) else 0f
                val deform = 1f + 0.12f * sin(a * 3f + st.time * 2.1f) * st.trebAtt + audioMod
                val lx = cos(a) * radX * deform; val ly = sin(a) * radY * deform
                val rotScreen = 0.25f * sin(st.time * 0.42f)
                val cs = cos(rotScreen); val sn = sin(rotScreen)
                st.px[s] = cx + lx * cs - ly * sn; st.py[s] = cy + lx * sn + ly * cs
            }
            for (s in 0 until segs) drawLine(col, Offset(st.px[s], st.py[s]), Offset(st.px[s + 1], st.py[s + 1]), strokeW)
            if (isHead && r > 0) {
                val rayCol = col.copy(alpha = (col.alpha * 0.65f).coerceIn(0f, 1f))
                val stepRay = if (fullscreen) 2 else 3
                var s = 0; while (s < segs) { drawLine(rayCol, Offset(st.prevPx[s], st.prevPy[s]), Offset(st.px[s], st.py[s]), strokeW * 0.85f); s += stepRay }
            }
            if (isHead) for (s in 0..segs) { st.prevPx[s] = st.px[s]; st.prevPy[s] = st.py[s] }
        }
    }
    val coreX = halfW + st.histCx[(st.head - 1 + RabbitHoleState.TRAIL_LEN) % RabbitHoleState.TRAIL_LEN] * halfW
    val coreY = halfH + st.histCy[(st.head - 1 + RabbitHoleState.TRAIL_LEN) % RabbitHoleState.TRAIL_LEN] * halfH
    val coreR = (if (fullscreen) 26f else 14f) * (0.8f + 0.55f * st.bass)
    drawCircle(NEON_MAGENTA.copy(alpha = 0.25f), coreR * 1.8f, Offset(coreX, coreY))
    drawCircle(NEON_GREEN.copy(alpha = 0.65f), coreR, Offset(coreX, coreY), style = Stroke(2f))
}

@Composable
fun HudFullscreenOverlay(ui: UiState) {
    if (!ui.hudFullscreen) return
    val h = ui.hud
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    Box(
        Modifier.fillMaxSize().background(Color.Black).focusRequester(focusRequester)
            .onPreviewKeyEvent { if (it.key == Key.Escape) { ui.hudFullscreen = false; true } else false }
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { ui.hudFullscreen = false }) }
    ) {
        ui.tick
        if (h.layout == 3) {
            Canvas(Modifier.fillMaxSize()) { ui.tick; drawRabbitHole(h.rabbit, h.scopeBuf, h.SC, fullscreen = true) }
            Text("THE RABBIT HOLE  v1.1", color = NEON_GREEN.copy(alpha = 0.75f), fontSize = 11.sp, modifier = Modifier.align(Alignment.BottomStart).padding(12.dp))
        } else HudModuleFull(ui, h.sel)

        Row(
            Modifier.align(Alignment.TopEnd).padding(10.dp).background(Color(0xAA090B10), RoundedCornerShape(4.dp))
                .border(1.dp, HPal.line, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            val srcName = if (h.followSel) "Follow Sel" else if (h.scopeSrc < 0) "MST" else (ui.tracks.firstOrNull { it.id == h.scopeSrc }?.name ?: "MST")
            Text("SRC: $srcName", color = HPal.text, fontSize = 11.sp)
            Btn("✕", false, Modifier.width(28.dp).height(24.dp), onColor = Pal.red) { ui.hudFullscreen = false }
        }
    }
}
