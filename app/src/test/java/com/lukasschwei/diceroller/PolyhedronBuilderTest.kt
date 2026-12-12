package com.lukasschwei.diceroller

import com.lukasschwei.diceroller.engine.PolyhedronBuilder
import com.lukasschwei.diceroller.engine.Vec3
import com.lukasschwei.diceroller.model.PhysicalDieKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PolyhedronBuilderTest {

    @Test
    fun faceCountsMatchExpectedSides() {
        val expected = mapOf(
            PhysicalDieKind.D4 to 4,
            PhysicalDieKind.D6 to 6,
            PhysicalDieKind.D8 to 8,
            PhysicalDieKind.D10 to 10,
            PhysicalDieKind.D10_TENS to 10,
            PhysicalDieKind.D10_UNITS to 10,
            PhysicalDieKind.D12 to 12,
            PhysicalDieKind.D20 to 20,
            PhysicalDieKind.D100 to 100
        )

        for ((kind, count) in expected) {
            val mesh = PolyhedronBuilder.build(kind)
            assertEquals("Face count mismatch for $kind", count, mesh.faces.size)
        }
    }

    @Test
    fun allFacesAreValidConvexPolygonsAndReadable() {
        for (kind in PhysicalDieKind.entries) {
            val mesh = PolyhedronBuilder.build(kind)
            assertTrue("Hull vertices empty for $kind", mesh.hullVertices.isNotEmpty())
            assertTrue("Vertex count invalid for $kind", mesh.vertexCount >= mesh.faces.size * 3)

            // Verify every face has >= 3 vertices and positive polygon area along its normal
            for (face in mesh.faces) {
                assertTrue("Face ${face.index} on $kind has < 3 vertices", face.vertices3D.size >= 3)
                var areaSum = Vec3.ZERO
                val v0 = face.vertices3D[0]
                for (i in 1 until face.vertices3D.size - 1) {
                    val e1 = face.vertices3D[i] - v0
                    val e2 = face.vertices3D[i + 1] - v0
                    areaSum += e1.cross(e2)
                }
                assertTrue(
                    "Face ${face.index} on $kind does not wind outward",
                    areaSum.dot(face.normal) > 1e-5f
                )

                // Every hull vertex must lie inside or on the face's half-space
                val planeDist = face.normal.dot(v0)
                for (hv in mesh.hullVertices) {
                    assertTrue(
                        "Convexity violation on $kind face ${face.index}",
                        face.normal.dot(hv) <= planeDist + 1e-3f
                    )
                }

                // Verify resting orientation reads back this exact face's value
                val restingQ = mesh.restingOrientationForFace(face.index, yawRad = 0.7f)
                val readVal = mesh.readResult(restingQ)
                assertEquals(
                    "readResult mismatch on $kind face ${face.index}",
                    face.value,
                    readVal
                )

                // Verify UV bounds are valid [0, 1]
                for (p2d in face.polygonLocal2D) {
                    assertTrue(p2d.x in -0.05f..1.05f && p2d.y in -0.05f..1.05f)
                }
            }

            // Verify d100 covers 1..100 uniquely, has antipodal pairs summing to 101, and uniform areas
            if (kind == PhysicalDieKind.D100) {
                assertEquals((1..100).toSet(), mesh.faces.map { it.value }.toSet())
                val areas = mutableListOf<Float>()
                for (face in mesh.faces) {
                    val opp = mesh.faces.firstOrNull { (it.normal + face.normal).length() < 1e-3f }
                    assertTrue("Missing antipodal face for d100 face ${face.index}", opp != null)
                    assertEquals(101, face.value + opp!!.value)

                    var areaVec = Vec3.ZERO
                    val v0 = face.vertices3D[0]
                    for (k in 1 until face.vertices3D.size - 1) {
                        areaVec += (face.vertices3D[k] - v0).cross(face.vertices3D[k + 1] - v0)
                    }
                    areas.add(areaVec.length() * 0.5f)
                }
                val minArea = areas.min()
                val maxArea = areas.max()
                assertTrue("d100 face area ratio too large: ${maxArea / minArea}", maxArea / minArea < 2.2f)
            }
            // Verify d10 tens covers 0,10..90
            if (kind == PhysicalDieKind.D10_TENS) {
                assertEquals(setOf(0, 10, 20, 30, 40, 50, 60, 70, 80, 90), mesh.faces.map { it.value }.toSet())
            }
            // Verify d10 units covers 0..9
            if (kind == PhysicalDieKind.D10_UNITS) {
                assertEquals((0..9).toSet(), mesh.faces.map { it.value }.toSet())
            }
            // Verify bounding radius is close to max vertex norm
            val maxNorm = mesh.hullVertices.maxOf { it.length() }
            assertTrue(abs(maxNorm - mesh.boundingRadius) < 1e-3f)
        }
    }
}
