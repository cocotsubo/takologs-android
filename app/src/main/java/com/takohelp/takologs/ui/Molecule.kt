package com.takohelp.takologs.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.takohelp.takologs.core.tl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Molécule animée des fiches (assets/molecules3d.json, structures PubChem du domaine public, comme l'app iOS 60).
 * Elle tourne lentement et se fait tourner au doigt ; figée si les animations sont réduites.
 */
data class Molecule(val atoms: List<Atom>, val bonds: List<Bond>) {
    data class Atom(val z: Int, val x: Double, val y: Double, val depth: Double)
    data class Bond(val a: Int, val b: Int, val order: Int)

    companion object {
        /** `{d: 2|3, a: [[z, x, y(, z3)]], b: [[a, b, ordre]]}` → atomes centrés dans une sphère de rayon 1. */
        fun from(o: JSONObject): Molecule? {
            val raw = o.optJSONArray("a") ?: return null
            val n = raw.length()
            if (n == 0) return null
            val is3d = o.optInt("d") == 3
            val rows = (0 until n).map { i -> raw.getJSONArray(i).let { r -> DoubleArray(4) { r.optDouble(it, 0.0) } } }
            val cx = rows.sumOf { it[1] } / n
            val cy = rows.sumOf { it[2] } / n
            val cz = if (is3d) rows.sumOf { it[3] } / n else 0.0
            // Une structure à plat reçoit un léger relief pour tourner joliment.
            val atoms = rows.mapIndexed { i, r -> Atom(r[0].toInt(), r[1] - cx, -(r[2] - cy), if (is3d) r[3] - cz else ((i * 37) % 7 - 3) * 0.18) }
            val radius = max(0.5, atoms.maxOf { sqrt(it.x * it.x + it.y * it.y + it.depth * it.depth) })
            val b = o.optJSONArray("b")
            val bonds = (0 until (b?.length() ?: 0)).mapNotNull { i ->
                val r = b!!.getJSONArray(i)
                if (r.length() < 3 || r.getInt(0) !in 0 until n || r.getInt(1) !in 0 until n) null
                else Bond(r.getInt(0), r.getInt(1), r.getInt(2).let { if (it in 1..3) it else 1 })
            }
            return Molecule(atoms.map { Atom(it.z, it.x / radius, it.y / radius, it.depth / radius) }, bonds)
        }
    }
}

object MoleculeStore {
    @Volatile private var table: JSONObject? = null
    fun load(json: () -> String) { if (table == null) synchronized(this) { if (table == null) table = JSONObject(json()) } }
    fun molecule(slug: String): Molecule? = table?.optJSONObject(slug)?.let(Molecule::from)
}

@Composable
fun SubstanceMolecule(slug: String, reduceMotion: Boolean, size: Dp = 104.dp, fallback: @Composable () -> Unit = {}) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var molecule by remember(slug) { mutableStateOf<Molecule?>(null) }
    var loaded by remember(slug) { mutableStateOf(false) }
    LaunchedEffect(slug) {
        molecule = withContext(Dispatchers.Default) {
            MoleculeStore.load { ctx.assets.open("molecules3d.json").bufferedReader().use { it.readText() } }
            MoleculeStore.molecule(slug)
        }
        loaded = true
    }
    val m = molecule
    if (m == null) {
        if (loaded) fallback()
        return
    }
    var t by remember { mutableDoubleStateOf(0.0) }
    var drag by remember { mutableDoubleStateOf(0.0) }
    if (!reduceMotion) LaunchedEffect(m) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { t = (it - start) / 1e9 }
    }
    val desc = tl("Structure de la molécule, animée", "Molecule structure, animated")
    Canvas(
        Modifier.size(size).clip(CircleShape)
            .background(Brush.radialGradient(listOf(p.accent.copy(alpha = 0.30f), p.accent.copy(alpha = 0.06f))))
            .border(1.dp, p.accent.copy(alpha = 0.35f), CircleShape)
            .pointerInput(m) { detectHorizontalDragGestures { _, dx -> drag += dx / density / 60.0 } }
            .semantics { contentDescription = desc },
    ) { drawMolecule(m, t, drag, p) }
}

private fun atomColor(z: Int, carbon: Color): Color = when (z) {
    7 -> Color(0xFF4A7DFF)
    8 -> Color(0xFFFF5959)
    9, 17 -> Color(0xFF4DC28A)
    16 -> Color(0xFFF5C442)
    15 -> Color(0xFFFF9E1C)
    35 -> Color(0xFFB5661C)
    53 -> Color(0xFF8C4DBF)
    else -> carbon
}

private class Projected(val x: Float, val y: Float, val z: Double, val k: Float)

private fun DrawScope.drawMolecule(m: Molecule, t: Double, drag: Double, p: Palette) {
    val yaw = t * 0.55 + drag
    val pitch = 0.75 + 0.25 * sin(t * 0.37)
    val roll = 0.9 * sin(t * 0.21)
    val cr = cos(roll); val sr = sin(roll); val cy = cos(yaw); val sy = sin(yaw); val cp = cos(pitch); val sp = sin(pitch)
    val radius = size.minDimension * 0.45
    val unit = size.minDimension / 112f
    val pts = m.atoms.map { a ->
        val x1 = a.x * cy + a.depth * sy
        val z1 = -a.x * sy + a.depth * cy
        val y2 = a.y * cp - z1 * sp
        val z2 = a.y * sp + z1 * cp
        val k = 6.0 / (6.0 - z2)
        // Un léger roulis : une molécule plate n'est jamais vue exactement de profil.
        Projected((size.width / 2 + (x1 * cr - y2 * sr) * k * radius).toFloat(), (size.height / 2 + (x1 * sr + y2 * cr) * k * radius).toFloat(), z2, k.toFloat())
    }
    val carbon = p.foreground.copy(alpha = if (p.isDark) 0.82f else 0.70f)
    // Liaisons puis atomes, de l'arrière vers l'avant.
    for (b in m.bonds.sortedBy { pts[it.a].z + pts[it.b].z }) {
        val a = pts[b.a]; val c = pts[b.b]
        val alpha = (0.55 + 0.40 * ((a.z + c.z) / 2 + 1) / 2).toFloat().coerceIn(0f, 1f)
        val dx = c.x - a.x; val dy = c.y - a.y
        val len = max(0.001f, sqrt(dx * dx + dy * dy))
        val nx = -dy / len * unit; val ny = dx / len * unit
        val w = max(1.2f, 2.6f * (a.k + c.k) / 2) * unit * (if (b.order == 1) 1f else 0.75f)
        val offs = when (b.order) { 1 -> floatArrayOf(0f); 2 -> floatArrayOf(-1.9f, 1.9f); else -> floatArrayOf(-3f, 0f, 3f) }
        for (o in offs) drawLine(p.foreground.copy(alpha = alpha), Offset(a.x + nx * o * a.k, a.y + ny * o * a.k), Offset(c.x + nx * o * c.k, c.y + ny * o * c.k), w, StrokeCap.Round)
    }
    for (i in m.atoms.indices.sortedBy { pts[it].z }) {
        val z = m.atoms[i].z
        val q = pts[i]
        val r = (if (z == 6) 3.6f else 4.5f) * q.k * (1 + 0.07f * sin(t * 2.2 + i).toFloat()) * unit
        val col = atomColor(z, carbon)
        val center = Offset(q.x, q.y)
        if (z != 6) drawCircle(col.copy(alpha = 0.18f), r * 1.9f, center)
        drawCircle(Brush.radialGradient(listOf(col, col.copy(alpha = col.alpha * 0.65f)), Offset(q.x - r * 0.3f, q.y - r * 0.3f), r * 1.3f), r, center)
    }
}
