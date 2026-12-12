package com.lukasschwei.diceroller.engine

import com.lukasschwei.diceroller.model.PhysicalDieSpec
import com.lukasschwei.diceroller.model.RollSpeed
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Rigid-body state for a single physical 3D die in the tray.
 */
data class DieBody(
    val spec: PhysicalDieSpec,
    val mesh: PolyhedronMesh,
    var position: Vec3,
    var velocity: Vec3,
    var orientation: Quat,
    var angularVelocity: Vec3,
    val scale: Float = 1f,
    var settled: Boolean = false,
    var settledValue: Int? = null,
    var lowSpeedTimer: Float = 0f,
    var settleBlendTarget: Quat? = null,
    var settleBlendProgress: Float = 0f
) {
    val effectiveRadius: Float get() = mesh.boundingRadius * scale
}

/**
 * Deterministic-timestep 3D rigid-body physics engine for polyhedral dice inside a bounded tray.
 * Supports dynamic scaling for large dice pools, convex-hull vertex floor & wall collisions,
 * sphere-sphere die collisions, natural face-settling torque, and safe settle-time capping.
 */
class DicePhysicsEngine(
    private val random: Random = Random.Default
) {
    var trayHalfWidth: Float = 3.1f
        private set
    var trayHalfDepth: Float = 4.2f
        private set

    val bodies = mutableListOf<DieBody>()
    var isRolling: Boolean = false
        private set

    var rollSpeed: RollSpeed = RollSpeed.NORMAL

    var onImpact: ((Float) -> Unit)? = null
    var onAllSettled: ((Map<Int, Int>) -> Unit)? = null

    private var elapsedRollTime: Float = 0f
    private var accumulator: Float = 0f
    private var impactCooldown: Float = 0f

    fun setTrayBounds(halfWidth: Float, halfDepth: Float) {
        trayHalfWidth = halfWidth.coerceAtLeast(1.8f)
        trayHalfDepth = halfDepth.coerceAtLeast(2.2f)
        for (body in bodies) {
            val r = body.effectiveRadius
            body.position = Vec3(
                body.position.x.coerceIn(-trayHalfWidth + r, trayHalfWidth - r),
                body.position.y.coerceAtLeast(0f),
                body.position.z.coerceIn(-trayHalfDepth + r, trayHalfDepth - r)
            )
        }
    }

    /**
     * Computes a uniform visual & physics scale factor so small pools stay large
     * and large pools (up to 100+ dice) fit comfortably within the screen bounds.
     */
    fun computeDieScale(physicalCount: Int, halfWidth: Float = trayHalfWidth, halfDepth: Float = trayHalfDepth): Float {
        if (physicalCount <= 4) return 1.0f
        val area = (halfWidth * 2f) * (halfDepth * 2f)
        val cellDiameter = sqrt(area / physicalCount.toFloat()) * 0.72f
        return (cellDiameter / 1.32f).coerceIn(0.20f, 1.0f)
    }

    /**
     * Spawns and throws all dice in [specs] into the tray with optional directional flick vector.
     */
    fun throwDice(
        specs: List<PhysicalDieSpec>,
        flickX: Float = 0f,
        flickZ: Float = 0f
    ) {
        bodies.clear()
        elapsedRollTime = 0f
        accumulator = 0f
        impactCooldown = 0f

        if (specs.isEmpty()) {
            isRolling = false
            return
        }

        val count = specs.size
        val dieScale = computeDieScale(count)
        val cols = ceil(sqrt(count.toDouble())).toInt().coerceAtLeast(1)
        val rows = ceil(count.toDouble() / cols).toInt().coerceAtLeast(1)

        val usableW = (trayHalfWidth * 1.62f).coerceAtLeast(1.2f)
        val usableD = (trayHalfDepth * 1.62f).coerceAtLeast(1.4f)
        val stepX = usableW / cols
        val stepZ = usableD / rows

        val hasFlick = abs(flickX) > 0.1f || abs(flickZ) > 0.1f
        val flickMag = sqrt(flickX * flickX + flickZ * flickZ).coerceAtLeast(1e-4f)
        val dirX = if (hasFlick) flickX / flickMag else 0f
        val dirZ = if (hasFlick) flickZ / flickMag else 0f

        for ((index, spec) in specs.withIndex()) {
            val mesh = PolyhedronBuilder.get(spec.physicalKind)
            val effRadius = mesh.boundingRadius * dieScale
            val col = index % cols
            val row = index / cols

            val baseX = ((col + 0.5f) / cols - 0.5f) * usableW
            val baseZ = ((row + 0.5f) / rows - 0.5f) * usableD
            val jitterX = (random.nextFloat() - 0.5f) * min(0.35f * dieScale, stepX * 0.35f)
            val jitterZ = (random.nextFloat() - 0.5f) * min(0.35f * dieScale, stepZ * 0.35f)

            val marginX = (effRadius + 0.08f).coerceAtMost(trayHalfWidth * 0.9f)
            val marginZ = (effRadius + 0.08f).coerceAtMost(trayHalfDepth * 0.9f)
            val spawnX = (baseX + jitterX - dirX * 0.6f * dieScale).coerceIn(
                -trayHalfWidth + marginX,
                trayHalfWidth - marginX
            )
            val spawnZ = (baseZ + jitterZ - dirZ * 0.6f * dieScale).coerceIn(
                -trayHalfDepth + marginZ,
                trayHalfDepth - marginZ
            )
            val spawnY = 2.0f + (index % 6) * (0.22f * dieScale) + random.nextFloat() * 0.5f

            val velX = if (hasFlick) {
                dirX * (4.5f + random.nextFloat() * 2.5f) + (random.nextFloat() - 0.5f) * 2.2f
            } else {
                -spawnX * 0.65f + (random.nextFloat() - 0.5f) * 4.8f
            }
            val velZ = if (hasFlick) {
                dirZ * (4.5f + random.nextFloat() * 2.5f) + (random.nextFloat() - 0.5f) * 2.2f
            } else {
                -spawnZ * 0.65f + (random.nextFloat() - 0.5f) * 4.8f
            }
            val velY = -1.5f + random.nextFloat() * 2.0f

            val randAxis = Vec3(
                random.nextFloat() - 0.5f,
                random.nextFloat() - 0.5f,
                random.nextFloat() - 0.5f
            ).normalized()
            val initQuat = Quat.fromAxisAngle(randAxis, random.nextFloat() * (2f * PI.toFloat()))
            val angVel = Vec3(
                (random.nextFloat() - 0.5f) * 22f,
                (random.nextFloat() - 0.5f) * 18f,
                (random.nextFloat() - 0.5f) * 22f
            )

            bodies.add(
                DieBody(
                    spec = spec,
                    mesh = mesh,
                    position = Vec3(spawnX, spawnY, spawnZ),
                    velocity = Vec3(velX, velY, velZ),
                    orientation = initQuat,
                    angularVelocity = angVel,
                    scale = dieScale
                )
            )
        }
        isRolling = true
    }

    /**
     * Places idle showcase dice in the tray without triggering a roll completion.
     */
    fun placeShowcase(specs: List<PhysicalDieSpec>) {
        bodies.clear()
        isRolling = false
        val count = specs.size
        if (count == 0) return

        val dieScale = computeDieScale(count)
        val cols = ceil(sqrt(count.toDouble())).toInt().coerceAtLeast(1)
        val rows = ceil(count.toDouble() / cols).toInt().coerceAtLeast(1)
        val spanW = min(trayHalfWidth * 1.55f, (cols - 1) * (1.35f * dieScale).coerceAtLeast(0.32f))
        val spanD = min(trayHalfDepth * 1.55f, (rows - 1) * (1.35f * dieScale).coerceAtLeast(0.32f))

        for ((index, spec) in specs.withIndex()) {
            val mesh = PolyhedronBuilder.get(spec.physicalKind)
            val col = index % cols
            val row = index / cols
            val x = if (cols == 1) 0f else ((col.toFloat() / (cols - 1)) - 0.5f) * spanW
            val z = if (rows == 1) 0f else ((row.toFloat() / (rows - 1)) - 0.5f) * spanD
            val maxFaceIdx = mesh.faces.indexOfFirst { it.value == mesh.kind.sides }.coerceAtLeast(0)
            val q = mesh.restingOrientationForFace(maxFaceIdx, yawRad = (index * 0.45f))
            val lowestY = lowestVertexY(mesh, q, dieScale)
            bodies.add(
                DieBody(
                    spec = spec,
                    mesh = mesh,
                    position = Vec3(x, -lowestY, z),
                    velocity = Vec3.ZERO,
                    orientation = q,
                    angularVelocity = Vec3.ZERO,
                    scale = dieScale,
                    settled = true,
                    settledValue = mesh.readResult(q)
                )
            )
        }
    }

    /**
     * Advances physics by [frameDtSeconds].
     */
    fun step(frameDtSeconds: Float) {
        if (!isRolling || bodies.isEmpty()) return

        val clampedFrameDt = frameDtSeconds.coerceIn(0f, 0.05f) * rollSpeed.timeScale
        elapsedRollTime += clampedFrameDt
        impactCooldown = (impactCooldown - clampedFrameDt).coerceAtLeast(0f)

        val largePool = bodies.size > 30
        val fixedDt = if (largePool) 1f / 180f else 1f / 240f
        val maxSubsteps = if (largePool) 4 else 8

        accumulator += clampedFrameDt
        var substeps = 0
        while (accumulator >= fixedDt && substeps < maxSubsteps) {
            stepSub(fixedDt)
            accumulator -= fixedDt
            substeps++
        }

        if (bodies.all { it.settled }) {
            isRolling = false
            val results = bodies.associate { body ->
                body.spec.physicalId to (body.settledValue ?: body.mesh.readResult(body.orientation))
            }
            onAllSettled?.invoke(results)
        }
    }

    private fun stepSub(dt: Float) {
        val gravity = -32f
        val maxRollTime = if (rollSpeed == RollSpeed.FAST) 2.6f else 3.9f
        val largePool = bodies.size > 16

        // 1. Integrate motion and resolve floor + wall collisions
        for (body in bodies) {
            if (body.settled) continue

            val targetQ = body.settleBlendTarget
            if (targetQ != null) {
                body.settleBlendProgress = (body.settleBlendProgress + dt * 10f).coerceAtMost(1f)
                body.orientation = Quat.slerp(body.orientation, targetQ, body.settleBlendProgress)
                val lowestY = lowestVertexY(body.mesh, body.orientation, body.scale)
                body.position = Vec3(body.position.x, -lowestY, body.position.z)
                body.velocity = Vec3.ZERO
                body.angularVelocity = Vec3.ZERO
                if (body.settleBlendProgress >= 1f) {
                    body.orientation = targetQ
                    body.settled = true
                    body.settledValue = body.mesh.readResult(targetQ)
                }
                continue
            }

            body.velocity = Vec3(body.velocity.x, body.velocity.y + gravity * dt, body.velocity.z)

            val linDamp = (1f - 0.35f * dt).coerceAtLeast(0f)
            val angDamp = (1f - 0.85f * dt).coerceAtLeast(0f)
            body.velocity = body.velocity * linDamp
            body.angularVelocity = body.angularVelocity * angDamp

            body.position = body.position + body.velocity * dt
            val wx = body.angularVelocity.x
            val wy = body.angularVelocity.y
            val wz = body.angularVelocity.z
            val dq = Quat(0f, wx * 0.5f * dt, wy * 0.5f * dt, wz * 0.5f * dt) * body.orientation
            body.orientation = Quat(
                body.orientation.w + dq.w,
                body.orientation.x + dq.x,
                body.orientation.y + dq.y,
                body.orientation.z + dq.z
            ).normalized()

            val effR = body.effectiveRadius
            val inertia = (0.4f * effR * effR).coerceAtLeast(0.015f)
            val invInertia = 1f / inertia
            val restitution = 0.42f
            val friction = 0.58f
            val useFastSphere = largePool && body.mesh.hullVertices.size > 32

            // Floor collision
            var deepestY = 0f
            var contactWorld = Vec3.ZERO
            var contactCount = 0
            var contactSum = Vec3.ZERO

            if (useFastSphere) {
                val rY = -effR * 0.96f
                val wyPos = body.position.y + rY
                if (wyPos < 0.008f) {
                    contactCount = 1
                    contactSum = Vec3(0f, rY, 0f)
                    if (wyPos < 0f) {
                        deepestY = wyPos
                        contactWorld = contactSum
                    }
                }
            } else {
                for (localV in body.mesh.hullVertices) {
                    val r = body.orientation.rotate(localV) * body.scale
                    val wyPos = body.position.y + r.y
                    if (wyPos < 0.008f) {
                        contactCount++
                        contactSum = contactSum + r
                        if (wyPos < deepestY) {
                            deepestY = wyPos
                            contactWorld = r
                        }
                    }
                }
            }

            if (deepestY < 0f) {
                body.position = Vec3(body.position.x, body.position.y - deepestY, body.position.z)
                val avgR = if (contactCount > 0) contactSum / contactCount.toFloat() else contactWorld
                val velAtContact = body.velocity + body.angularVelocity.cross(avgR)
                val vn = velAtContact.y
                if (vn < 0f) {
                    val rCrossN = avgR.cross(Vec3.UP)
                    val denom = 1f + rCrossN.lengthSquared() * invInertia
                    val bounce = if (vn < -1.1f) restitution else 0f
                    val jn = -(1f + bounce) * vn / denom
                    if (jn > 0f) {
                        val impulseN = Vec3(0f, jn, 0f)
                        body.velocity = body.velocity + impulseN
                        body.angularVelocity = body.angularVelocity + avgR.cross(impulseN) * invInertia

                        val vt = Vec3(velAtContact.x, 0f, velAtContact.z)
                        val vtLen = vt.length()
                        if (vtLen > 1e-4f) {
                            val tDir = vt / vtLen
                            val rCrossT = avgR.cross(tDir)
                            val denomT = 1f + rCrossT.lengthSquared() * invInertia
                            val jt = (-vtLen / denomT).coerceIn(-friction * jn, friction * jn)
                            val impulseT = tDir * jt
                            body.velocity = body.velocity + impulseT
                            body.angularVelocity = body.angularVelocity + avgR.cross(impulseT) * invInertia
                        }

                        if (-vn > 1.8f && impactCooldown <= 0f) {
                            impactCooldown = 0.045f
                            onImpact?.invoke((-vn / 14f).coerceIn(0.15f, 1f))
                        }
                    }
                }

                // Natural face-settling torque when resting on floor at low speed
                val speedSq = body.velocity.lengthSquared()
                val angSq = body.angularVelocity.lengthSquared()
                if (speedSq < 3.5f && angSq < 25f) {
                    val nearestFace = nearestRestingFace(body.mesh, body.orientation)
                    val currentNormal = body.orientation.rotate(nearestFace.normal)
                    val targetNormal = if (body.mesh.isTetrahedron) Vec3(0f, -1f, 0f) else Vec3(0f, 1f, 0f)
                    val torque = currentNormal.cross(targetNormal) * 28f
                    body.angularVelocity = body.angularVelocity + torque * dt
                    body.angularVelocity = body.angularVelocity * (1f - 5.5f * dt).coerceAtLeast(0f)
                    body.velocity = Vec3(
                        body.velocity.x * (1f - 5.0f * dt).coerceAtLeast(0f),
                        body.velocity.y,
                        body.velocity.z * (1f - 5.0f * dt).coerceAtLeast(0f)
                    )
                }
            }

            // Wall collisions (4 tray walls)
            resolveWallCollision(body, invInertia, restitution = 0.52f, useFastSphere = useFastSphere)

            // Check low-speed settle condition
            val isRestingOnFloor = deepestY <= 0.01f
            if (isRestingOnFloor && body.velocity.lengthSquared() < 0.06f && body.angularVelocity.lengthSquared() < 0.16f) {
                body.lowSpeedTimer += dt
            } else {
                body.lowSpeedTimer = 0f
            }

            if (body.lowSpeedTimer > 0.22f || elapsedRollTime > maxRollTime) {
                val nearestIdx = nearestRestingFaceIndex(body.mesh, body.orientation)
                val yaw = extractYaw(body.orientation)
                body.settleBlendTarget = body.mesh.restingOrientationForFace(nearestIdx, yaw)
                body.settleBlendProgress = 0f
            }
        }

        // 2. Sphere-sphere die-vs-die collisions
        for (i in 0 until bodies.size) {
            val a = bodies[i]
            for (j in i + 1 until bodies.size) {
                val b = bodies[j]
                if (a.settled && b.settled) continue

                val minDist = (a.effectiveRadius + b.effectiveRadius) * 0.86f
                val delta = b.position - a.position
                val distSq = delta.lengthSquared()
                if (distSq < minDist * minDist) {
                    val dist = sqrt(distSq).coerceAtLeast(1e-4f)
                    val n = if (dist > 1e-3f) delta / dist else Vec3(1f, 0f, 0f)
                    val overlap = minDist - dist

                    if (a.settled) {
                        b.position = b.position + n * overlap
                    } else if (b.settled) {
                        a.position = a.position - n * overlap
                    } else {
                        a.position = a.position - n * (overlap * 0.5f)
                        b.position = b.position + n * (overlap * 0.5f)
                    }

                    val relVel = b.velocity - a.velocity
                    val vn = relVel.dot(n)
                    if (vn < 0f) {
                        val e = 0.55f
                        val jImp = -(1f + e) * vn * 0.5f
                        val imp = n * jImp
                        if (!a.settled) {
                            a.velocity = a.velocity - imp
                            a.angularVelocity = a.angularVelocity + Vec3(-n.z, 0.2f, n.x) * (jImp * 2.5f)
                        }
                        if (!b.settled) {
                            b.velocity = b.velocity + imp
                            b.angularVelocity = b.angularVelocity - Vec3(-n.z, 0.2f, n.x) * (jImp * 2.5f)
                        }
                        if (-vn > 2.2f && impactCooldown <= 0f) {
                            impactCooldown = 0.045f
                            onImpact?.invoke((-vn / 14f).coerceIn(0.15f, 1f))
                        }
                    }
                }
            }
        }
    }

    private fun resolveWallCollision(
        body: DieBody,
        invInertia: Float,
        restitution: Float,
        useFastSphere: Boolean
    ) {
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY

        if (useFastSphere) {
            val r = body.effectiveRadius
            minX = body.position.x - r
            maxX = body.position.x + r
            minZ = body.position.z - r
            maxZ = body.position.z + r
        } else {
            for (localV in body.mesh.hullVertices) {
                val r = body.orientation.rotate(localV) * body.scale
                val wx = body.position.x + r.x
                val wz = body.position.z + r.z
                if (wx < minX) minX = wx
                if (wx > maxX) maxX = wx
                if (wz < minZ) minZ = wz
                if (wz > maxZ) maxZ = wz
            }
        }

        if (minX < -trayHalfWidth) {
            body.position = Vec3(body.position.x + (-trayHalfWidth - minX), body.position.y, body.position.z)
            if (body.velocity.x < 0f) {
                val impactSpeed = -body.velocity.x
                body.velocity = Vec3(impactSpeed * restitution, body.velocity.y, body.velocity.z)
                body.angularVelocity = body.angularVelocity + Vec3(0f, 0.5f, -1.2f) * (impactSpeed * invInertia * 0.15f)
                if (impactSpeed > 1.8f && impactCooldown <= 0f) {
                    impactCooldown = 0.05f
                    onImpact?.invoke((impactSpeed / 12f).coerceIn(0.15f, 1f))
                }
            }
        } else if (maxX > trayHalfWidth) {
            body.position = Vec3(body.position.x - (maxX - trayHalfWidth), body.position.y, body.position.z)
            if (body.velocity.x > 0f) {
                val impactSpeed = body.velocity.x
                body.velocity = Vec3(-impactSpeed * restitution, body.velocity.y, body.velocity.z)
                body.angularVelocity = body.angularVelocity + Vec3(0f, -0.5f, 1.2f) * (impactSpeed * invInertia * 0.15f)
                if (impactSpeed > 1.8f && impactCooldown <= 0f) {
                    impactCooldown = 0.05f
                    onImpact?.invoke((impactSpeed / 12f).coerceIn(0.15f, 1f))
                }
            }
        }

        if (minZ < -trayHalfDepth) {
            body.position = Vec3(body.position.x, body.position.y, body.position.z + (-trayHalfDepth - minZ))
            if (body.velocity.z < 0f) {
                val impactSpeed = -body.velocity.z
                body.velocity = Vec3(body.velocity.x, body.velocity.y, impactSpeed * restitution)
                body.angularVelocity = body.angularVelocity + Vec3(1.2f, 0.5f, 0f) * (impactSpeed * invInertia * 0.15f)
                if (impactSpeed > 1.8f && impactCooldown <= 0f) {
                    impactCooldown = 0.05f
                    onImpact?.invoke((impactSpeed / 12f).coerceIn(0.15f, 1f))
                }
            }
        } else if (maxZ > trayHalfDepth) {
            body.position = Vec3(body.position.x, body.position.y, body.position.z - (maxZ - trayHalfDepth))
            if (body.velocity.z > 0f) {
                val impactSpeed = body.velocity.z
                body.velocity = Vec3(body.velocity.x, body.velocity.y, -impactSpeed * restitution)
                body.angularVelocity = body.angularVelocity + Vec3(-1.2f, -0.5f, 0f) * (impactSpeed * invInertia * 0.15f)
                if (impactSpeed > 1.8f && impactCooldown <= 0f) {
                    impactCooldown = 0.05f
                    onImpact?.invoke((impactSpeed / 12f).coerceIn(0.15f, 1f))
                }
            }
        }
    }

    private fun lowestVertexY(mesh: PolyhedronMesh, q: Quat, scale: Float): Float {
        var minY = Float.POSITIVE_INFINITY
        for (v in mesh.hullVertices) {
            val wy = q.rotate(v).y * scale
            if (wy < minY) minY = wy
        }
        return minY
    }

    private fun nearestRestingFaceIndex(mesh: PolyhedronMesh, q: Quat): Int {
        var bestIdx = 0
        var bestY = if (mesh.isTetrahedron) Float.POSITIVE_INFINITY else Float.NEGATIVE_INFINITY
        for (i in mesh.faces.indices) {
            val wy = q.rotate(mesh.faces[i].normal).y
            if (mesh.isTetrahedron) {
                if (wy < bestY) {
                    bestY = wy
                    bestIdx = i
                }
            } else {
                if (wy > bestY) {
                    bestY = wy
                    bestIdx = i
                }
            }
        }
        return bestIdx
    }

    private fun nearestRestingFace(mesh: PolyhedronMesh, q: Quat): PolyFace =
        mesh.faces[nearestRestingFaceIndex(mesh, q)]

    private fun extractYaw(q: Quat): Float {
        val fwd = q.rotate(Vec3(0f, 0f, 1f))
        return kotlin.math.atan2(fwd.x, fwd.z)
    }
}
