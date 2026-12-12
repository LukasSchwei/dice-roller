package com.lukasschwei.diceroller.engine

import com.lukasschwei.diceroller.model.PhysicalDieKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Metadata for one flat polygon face on a polyhedral die.
 * [polygonUV] contains normalized face polygon points centered around (0.5, 0.5) inside the face's cell.
 * [cornerLabels] is populated for d4 tetrahedra to draw the 3 apex numbers upright near each corner.
 */
data class PolyFace(
    val index: Int,
    val normal: Vec3,
    val value: Int,
    val label: String,
    val vertices3D: List<Vec3>,
    val polygonLocal2D: List<Vec2>,
    val cellCol: Int,
    val cellRow: Int,
    val cornerLabels: List<CornerLabel> = emptyList()
)

data class CornerLabel(
    val localPos: Vec2,
    val label: String
)

/**
 * Complete 3D mesh and physics hull for a [PhysicalDieKind].
 */
data class PolyhedronMesh(
    val kind: PhysicalDieKind,
    val isTetrahedron: Boolean,
    val boundingRadius: Float,
    val atlasCols: Int,
    val atlasRows: Int,
    val atlasSizePx: Int,
    val faces: List<PolyFace>,
    val hullVertices: List<Vec3>,
    val vertexData: FloatArray,
    val vertexCount: Int
) {
    /**
     * Reads the settled numeric face result for the given die orientation.
     * Tetrahedra (d4) read from the bottom resting face; all other dice read from the top face.
     */
    fun readResult(orientation: Quat): Int {
        var bestFace = faces.first()
        var bestY = if (isTetrahedron) Float.POSITIVE_INFINITY else Float.NEGATIVE_INFINITY
        for (face in faces) {
            val worldNormal = orientation.rotate(face.normal)
            if (isTetrahedron) {
                if (worldNormal.y < bestY) {
                    bestY = worldNormal.y
                    bestFace = face
                }
            } else {
                if (worldNormal.y > bestY) {
                    bestY = worldNormal.y
                    bestFace = face
                }
            }
        }
        return bestFace.value
    }

    /**
     * Returns a target orientation that places [faceIndex] cleanly at rest on the horizontal floor.
     */
    fun restingOrientationForFace(faceIndex: Int, yawRad: Float = 0f): Quat {
        val face = faces[faceIndex]
        val targetNormal = if (isTetrahedron) Vec3(0f, -1f, 0f) else Vec3(0f, 1f, 0f)
        val align = Quat.fromToRotation(face.normal, targetNormal)
        val yaw = Quat.fromAxisAngle(Vec3.UP, yawRad)
        return (yaw * align).normalized()
    }
}

/**
 * Procedurally constructs exact convex polyhedra (d4 through d100) via half-space clipping.
 */
object PolyhedronBuilder {

    private val cache = mutableMapOf<PhysicalDieKind, PolyhedronMesh>()

    fun get(kind: PhysicalDieKind): PolyhedronMesh = synchronized(cache) {
        cache.getOrPut(kind) { build(kind) }
    }

    fun build(kind: PhysicalDieKind): PolyhedronMesh {
        val normals = faceNormalsFor(kind)
        val values = faceValuesFor(kind)
        val labels = values.map { formatFaceLabel(kind, it) }
        val targetRadius = targetRadiusFor(kind)
        val isTet = kind == PhysicalDieKind.D4

        val (cols, rows, atlasPx) = when (kind) {
            PhysicalDieKind.D100 -> Triple(10, 10, 2048)
            PhysicalDieKind.D20 -> Triple(5, 4, 1024)
            PhysicalDieKind.D12 -> Triple(4, 3, 1024)
            PhysicalDieKind.D10, PhysicalDieKind.D10_TENS, PhysicalDieKind.D10_UNITS -> Triple(4, 3, 1024)
            PhysicalDieKind.D8 -> Triple(4, 2, 1024)
            PhysicalDieKind.D6 -> Triple(3, 2, 1024)
            PhysicalDieKind.D4 -> Triple(2, 2, 1024)
        }

        // First clip each tangent plane n_i · p = 1 against all other half-spaces n_j · p <= 1
        val rawFaces3D = ArrayList<List<Vec3>>(normals.size)
        val rawU = ArrayList<Vec3>(normals.size)
        val rawV = ArrayList<Vec3>(normals.size)
        var maxRadius = 0f

        for (i in normals.indices) {
            val n = normals[i]
            val (uAxis, vAxis) = tangentBasis(n)
            rawU.add(uAxis)
            rawV.add(vAxis)

            var poly = listOf(
                Vec2(-50f, -50f),
                Vec2(50f, -50f),
                Vec2(50f, 50f),
                Vec2(-50f, 50f)
            )
            for (j in normals.indices) {
                if (i == j) continue
                val nj = normals[j]
                val a = nj.dot(uAxis)
                val b = nj.dot(vAxis)
                val c = 1f - nj.dot(n)
                if (a * a + b * b < 1e-8f) continue
                poly = clipPolygonHalfSpace(poly, a, b, c)
            }
            val cleaned = deduplicate2D(poly)
            val verts3D = cleaned.map { p -> n + uAxis * p.x + vAxis * p.y }
            for (v in verts3D) {
                val len = v.length()
                if (len > maxRadius) maxRadius = len
            }
            rawFaces3D.add(verts3D)
        }

        val scale = if (maxRadius > 1e-6f) targetRadius / maxRadius else 1f
        val scaledFaces3D = rawFaces3D.map { face -> face.map { it * scale } }

        // Compute max 2D extent across all faces of this die so every face fits uniformly inside [0.06, 0.94]^2
        var max2DExtent = 0.001f
        val localPolys = ArrayList<List<Vec2>>(normals.size)
        for (i in normals.indices) {
            val n = normals[i]
            val uAxis = rawU[i]
            val vAxis = rawV[i]
            val centroid = scaledFaces3D[i].fold(Vec3.ZERO) { acc, v -> acc + v } / scaledFaces3D[i].size.toFloat()
            val pts2D = scaledFaces3D[i].map { v ->
                val rel = v - centroid
                Vec2(rel.dot(uAxis), rel.dot(vAxis))
            }
            for (p in pts2D) {
                max2DExtent = max(max2DExtent, max(kotlin.math.abs(p.x), kotlin.math.abs(p.y)))
            }
            localPolys.add(pts2D)
        }
        val uvNormScale = 0.43f / max2DExtent

        val polyFaces = ArrayList<PolyFace>(normals.size)
        val floatsList = ArrayList<Float>(normals.size * 3 * 8)

        for (i in normals.indices) {
            val col = i % cols
            val row = i / cols
            val normalizedLocal2D = localPolys[i].map { p ->
                Vec2(0.5f + p.x * uvNormScale, 0.5f - p.y * uvNormScale)
            }

            // Build corner labels for d4 tetrahedron: each vertex v is opposite to one unique face k != i.
            val corners = if (isTet) {
                val n = normals[i]
                val uAxis = rawU[i]
                val vAxis = rawV[i]
                val verts = scaledFaces3D[i]
                val centroid = verts.fold(Vec3.ZERO) { acc, v -> acc + v } / verts.size.toFloat()
                verts.mapIndexed { vIdx, vPos ->
                    val oppFaceIdx = normals.indices
                        .filter { it != i }
                        .minBy { k -> normals[k].dot(vPos) }
                    val towardCenter = (centroid - vPos) * 0.34f
                    val labelWorld = vPos + towardCenter - centroid
                    val lx = 0.5f + labelWorld.dot(uAxis) * uvNormScale
                    val ly = 0.5f - labelWorld.dot(vAxis) * uvNormScale
                    CornerLabel(Vec2(lx, ly), labels[oppFaceIdx])
                }
            } else {
                emptyList()
            }

            polyFaces.add(
                PolyFace(
                    index = i,
                    normal = normals[i],
                    value = values[i],
                    label = labels[i],
                    vertices3D = scaledFaces3D[i],
                    polygonLocal2D = normalizedLocal2D,
                    cellCol = col,
                    cellRow = row,
                    cornerLabels = corners
                )
            )

            // Triangulate convex polygon as triangle fan from vertex 0
            val v3 = scaledFaces3D[i]
            val n = normals[i]
            val cellMinU = col.toFloat() / cols.toFloat()
            val cellMinV = row.toFloat() / rows.toFloat()
            val cellW = 1f / cols.toFloat()
            val cellH = 1f / rows.toFloat()

            for (t in 1 until v3.size - 1) {
                val triIndices = intArrayOf(0, t, t + 1)
                for (idx in triIndices) {
                    val pos = v3[idx]
                    val localUV = normalizedLocal2D[idx]
                    val u = cellMinU + localUV.x * cellW
                    val v = cellMinV + localUV.y * cellH
                    floatsList.add(pos.x)
                    floatsList.add(pos.y)
                    floatsList.add(pos.z)
                    floatsList.add(n.x)
                    floatsList.add(n.y)
                    floatsList.add(n.z)
                    floatsList.add(u)
                    floatsList.add(v)
                }
            }
        }

        val uniqueHullVerts = deduplicate3D(scaledFaces3D.flatten())
        val vertexArray = floatsList.toFloatArray()

        return PolyhedronMesh(
            kind = kind,
            isTetrahedron = isTet,
            boundingRadius = targetRadius,
            atlasCols = cols,
            atlasRows = rows,
            atlasSizePx = atlasPx,
            faces = polyFaces,
            hullVertices = uniqueHullVerts,
            vertexData = vertexArray,
            vertexCount = vertexArray.size / 8
        )
    }

    private fun targetRadiusFor(kind: PhysicalDieKind): Float = when (kind) {
        PhysicalDieKind.D4 -> 0.56f
        PhysicalDieKind.D6 -> 0.52f
        PhysicalDieKind.D8 -> 0.56f
        PhysicalDieKind.D10, PhysicalDieKind.D10_TENS, PhysicalDieKind.D10_UNITS -> 0.57f
        PhysicalDieKind.D12 -> 0.56f
        PhysicalDieKind.D20 -> 0.58f
        PhysicalDieKind.D100 -> 0.72f
    }

    private fun formatFaceLabel(kind: PhysicalDieKind, value: Int): String = when (kind) {
        PhysicalDieKind.D10_TENS -> if (value == 0) "00" else value.toString()
        else -> value.toString()
    }

    private fun faceValuesFor(kind: PhysicalDieKind): List<Int> = when (kind) {
        PhysicalDieKind.D4 -> listOf(1, 2, 3, 4)
        // Antipodal pairs: (0,1), (2,3), (4,5) -> sum = 7
        PhysicalDieKind.D6 -> listOf(1, 6, 2, 5, 3, 4)
        // Antipodal pairs -> sum = 9
        PhysicalDieKind.D8 -> listOf(1, 8, 2, 7, 3, 6, 4, 5)
        // Antipodal pairs -> sum = 11 (1..10)
        PhysicalDieKind.D10 -> listOf(1, 10, 2, 9, 3, 8, 4, 7, 5, 6)
        // Antipodal pairs -> tens: (00,90), (10,80), (20,70), (30,60), (40,50)
        PhysicalDieKind.D10_TENS -> listOf(0, 90, 10, 80, 20, 70, 30, 60, 40, 50)
        // Antipodal pairs -> units: (0,9), (1,8), (2,7), (3,6), (4,5)
        PhysicalDieKind.D10_UNITS -> listOf(0, 9, 1, 8, 2, 7, 3, 6, 4, 5)
        // Antipodal pairs -> sum = 13
        PhysicalDieKind.D12 -> listOf(1, 12, 2, 11, 3, 10, 4, 9, 5, 8, 6, 7)
        // Antipodal pairs -> sum = 21
        PhysicalDieKind.D20 -> listOf(
            1, 20, 2, 19, 3, 18, 4, 17, 5, 16,
            6, 15, 7, 14, 8, 13, 9, 12, 10, 11
        )
        PhysicalDieKind.D100 -> (1..100).toList()
    }

    private fun faceNormalsFor(kind: PhysicalDieKind): List<Vec3> = when (kind) {
        PhysicalDieKind.D4 -> listOf(
            Vec3(1f, 1f, 1f).normalized(),
            Vec3(1f, -1f, -1f).normalized(),
            Vec3(-1f, 1f, -1f).normalized(),
            Vec3(-1f, -1f, 1f).normalized()
        )
        PhysicalDieKind.D6 -> listOf(
            Vec3(0f, 1f, 0f), Vec3(0f, -1f, 0f),
            Vec3(1f, 0f, 0f), Vec3(-1f, 0f, 0f),
            Vec3(0f, 0f, 1f), Vec3(0f, 0f, -1f)
        )
        PhysicalDieKind.D8 -> listOf(
            Vec3(1f, 1f, 1f).normalized(), Vec3(-1f, -1f, -1f).normalized(),
            Vec3(1f, 1f, -1f).normalized(), Vec3(-1f, -1f, 1f).normalized(),
            Vec3(1f, -1f, 1f).normalized(), Vec3(-1f, 1f, -1f).normalized(),
            Vec3(-1f, 1f, 1f).normalized(), Vec3(1f, -1f, -1f).normalized()
        )
        PhysicalDieKind.D10, PhysicalDieKind.D10_TENS, PhysicalDieKind.D10_UNITS -> {
            // Pentagonal trapezohedron normals arranged in 5 antipodal pairs
            val theta = Math.toRadians(52.0).toFloat()
            val sinT = sin(theta)
            val cosT = cos(theta)
            val out = ArrayList<Vec3>(10)
            for (k in 0 until 5) {
                val phi = (k * 2.0 * PI / 5.0).toFloat()
                val n = Vec3(sinT * cos(phi), cosT, sinT * sin(phi)).normalized()
                out.add(n)
                out.add(-n)
            }
            out
        }
        PhysicalDieKind.D12 -> {
            // 12 icosahedron vertices in 6 antipodal pairs
            val phi = ((1.0 + sqrt(5.0)) / 2.0).toFloat()
            val seeds = listOf(
                Vec3(0f, 1f, phi),
                Vec3(0f, -1f, phi),
                Vec3(1f, phi, 0f),
                Vec3(-1f, phi, 0f),
                Vec3(phi, 0f, 1f),
                Vec3(-phi, 0f, 1f)
            )
            seeds.flatMap { s ->
                val n = s.normalized()
                listOf(n, -n)
            }
        }
        PhysicalDieKind.D20 -> {
            // 20 dodecahedron vertices in 10 antipodal pairs
            val phi = ((1.0 + sqrt(5.0)) / 2.0).toFloat()
            val invPhi = 1f / phi
            val seeds = listOf(
                Vec3(1f, 1f, 1f),
                Vec3(1f, 1f, -1f),
                Vec3(1f, -1f, 1f),
                Vec3(-1f, 1f, 1f),
                Vec3(0f, invPhi, phi),
                Vec3(0f, -invPhi, phi),
                Vec3(invPhi, phi, 0f),
                Vec3(-invPhi, phi, 0f),
                Vec3(phi, 0f, invPhi),
                Vec3(-phi, 0f, invPhi)
            )
            seeds.flatMap { s ->
                val n = s.normalized()
                listOf(n, -n)
            }
        }
        PhysicalDieKind.D100 -> fibonacciSphereRelaxed(100)
    }

    private fun fibonacciSphereRelaxed(count: Int): List<Vec3> {
        val goldenAngle = (PI * (3.0 - sqrt(5.0))).toFloat()
        val pts = MutableList(count) { i ->
            val y = 1f - (i.toFloat() / (count - 1).toFloat()) * 2f
            val r = sqrt((1f - y * y).coerceAtLeast(0f))
            val theta = goldenAngle * i
            Vec3(cos(theta) * r, y, sin(theta) * r).normalized()
        }
        // Deterministic Coulomb repulsion to equalize face areas cleanly
        val forces = Array(count) { Vec3.ZERO }
        repeat(60) {
            for (i in 0 until count) forces[i] = Vec3.ZERO
            for (i in 0 until count) {
                val pi = pts[i]
                for (j in i + 1 until count) {
                    val diff = pi - pts[j]
                    val distSq = diff.lengthSquared().coerceAtLeast(1e-4f)
                    val repulse = diff / (distSq * sqrt(distSq))
                    forces[i] = forces[i] + repulse
                    forces[j] = forces[j] - repulse
                }
            }
            for (i in 0 until count) {
                val n = pts[i]
                // Project force onto tangent plane
                val tangent = forces[i] - n * forces[i].dot(n)
                pts[i] = (n + tangent * 0.015f).normalized()
            }
        }
        return pts
    }

    private fun tangentBasis(n: Vec3): Pair<Vec3, Vec3> {
        val ref = if (kotlin.math.abs(n.y) < 0.9f) Vec3(0f, 1f, 0f) else Vec3(0f, 0f, 1f)
        val u = ref.cross(n).normalized()
        val v = n.cross(u).normalized()
        return u to v
    }

    private fun clipPolygonHalfSpace(poly: List<Vec2>, a: Float, b: Float, c: Float): List<Vec2> {
        if (poly.isEmpty()) return emptyList()
        val out = ArrayList<Vec2>(poly.size + 1)
        val eps = 1e-6f
        for (i in poly.indices) {
            val curr = poly[i]
            val next = poly[(i + 1) % poly.size]
            val dCurr = a * curr.x + b * curr.y - c
            val dNext = a * next.x + b * next.y - c
            val currIn = dCurr <= eps
            val nextIn = dNext <= eps

            if (currIn) {
                out.add(curr)
                if (!nextIn) {
                    val t = dCurr / (dCurr - dNext)
                    out.add(Vec2(curr.x + t * (next.x - curr.x), curr.y + t * (next.y - curr.y)))
                }
            } else if (nextIn) {
                val t = dCurr / (dCurr - dNext)
                out.add(Vec2(curr.x + t * (next.x - curr.x), curr.y + t * (next.y - curr.y)))
            }
        }
        return out
    }

    private fun deduplicate2D(poly: List<Vec2>): List<Vec2> {
        if (poly.size <= 3) return poly
        val out = ArrayList<Vec2>(poly.size)
        for (p in poly) {
            if (out.isEmpty() || distSq2D(out.last(), p) > 1e-7f) {
                out.add(p)
            }
        }
        if (out.size > 3 && distSq2D(out.first(), out.last()) <= 1e-7f) {
            out.removeAt(out.lastIndex)
        }
        return out
    }

    private fun distSq2D(a: Vec2, b: Vec2): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return dx * dx + dy * dy
    }

    private fun deduplicate3D(verts: List<Vec3>): List<Vec3> {
        val out = ArrayList<Vec3>()
        for (v in verts) {
            if (out.none { (it - v).lengthSquared() < 1e-6f }) {
                out.add(v)
            }
        }
        return out
    }
}
