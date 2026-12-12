package com.lukasschwei.diceroller.engine

import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class Vec2(val x: Float, val y: Float)

data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    operator fun div(s: Float) = Vec3(x / s, y / s, z / s)
    operator fun unaryMinus() = Vec3(-x, -y, -z)

    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z

    fun cross(o: Vec3): Vec3 = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )

    fun lengthSquared(): Float = x * x + y * y + z * z

    fun length(): Float = sqrt(lengthSquared())

    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-6f) this / len else Vec3(0f, 1f, 0f)
    }

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
        val UP = Vec3(0f, 1f, 0f)
    }
}

data class Quat(val w: Float, val x: Float, val y: Float, val z: Float) {

    operator fun times(o: Quat): Quat = Quat(
        w * o.w - x * o.x - y * o.y - z * o.z,
        w * o.x + x * o.w + y * o.z - z * o.y,
        w * o.y - x * o.z + y * o.w + z * o.x,
        w * o.z + x * o.y - y * o.x + z * o.w
    )

    fun normalized(): Quat {
        val len = sqrt(w * w + x * x + y * y + z * z)
        return if (len > 1e-6f) Quat(w / len, x / len, y / len, z / len) else IDENTITY
    }

    fun conjugate(): Quat = Quat(w, -x, -y, -z)

    fun rotate(v: Vec3): Vec3 {
        val qx = x
        val qy = y
        val qz = z
        val qw = w
        // t = 2 * cross(q.xyz, v)
        val tx = 2f * (qy * v.z - qz * v.y)
        val ty = 2f * (qz * v.x - qx * v.z)
        val tz = 2f * (qx * v.y - qy * v.x)
        // v' = v + qw * t + cross(q.xyz, t)
        return Vec3(
            v.x + qw * tx + (qy * tz - qz * ty),
            v.y + qw * ty + (qz * tx - qx * tz),
            v.z + qw * tz + (qx * ty - qy * tx)
        )
    }

    fun toMat4(translation: Vec3 = Vec3.ZERO): FloatArray {
        val xx = x * x
        val yy = y * y
        val zz = z * z
        val xy = x * y
        val xz = x * z
        val yz = y * z
        val wx = w * x
        val wy = w * y
        val wz = w * z

        return floatArrayOf(
            1f - 2f * (yy + zz), 2f * (xy + wz), 2f * (xz - wy), 0f,
            2f * (xy - wz), 1f - 2f * (xx + zz), 2f * (yz + wx), 0f,
            2f * (xz + wy), 2f * (yz - wx), 1f - 2f * (xx + yy), 0f,
            translation.x, translation.y, translation.z, 1f
        )
    }

    companion object {
        val IDENTITY = Quat(1f, 0f, 0f, 0f)

        fun fromAxisAngle(axis: Vec3, angleRad: Float): Quat {
            val n = axis.normalized()
            val half = angleRad * 0.5f
            val s = sin(half)
            return Quat(cos(half), n.x * s, n.y * s, n.z * s).normalized()
        }

        fun fromToRotation(from: Vec3, to: Vec3): Quat {
            val f = from.normalized()
            val t = to.normalized()
            val d = f.dot(t).coerceIn(-1f, 1f)
            if (d > 0.99995f) return IDENTITY
            if (d < -0.99995f) {
                var ortho = Vec3(1f, 0f, 0f).cross(f)
                if (ortho.lengthSquared() < 1e-4f) {
                    ortho = Vec3(0f, 0f, 1f).cross(f)
                }
                return fromAxisAngle(ortho.normalized(), Math.PI.toFloat())
            }
            val c = f.cross(t)
            return Quat(1f + d, c.x, c.y, c.z).normalized()
        }

        fun slerp(a: Quat, b: Quat, t: Float): Quat {
            var q2 = b
            var dot = a.w * q2.w + a.x * q2.x + a.y * q2.y + a.z * q2.z
            if (dot < 0f) {
                q2 = Quat(-q2.w, -q2.x, -q2.y, -q2.z)
                dot = -dot
            }
            if (dot > 0.9995f) {
                return Quat(
                    a.w + t * (q2.w - a.w),
                    a.x + t * (q2.x - a.x),
                    a.y + t * (q2.y - a.y),
                    a.z + t * (q2.z - a.z)
                ).normalized()
            }
            val theta0 = acos(dot.coerceIn(-1f, 1f))
            val theta = theta0 * t
            val sinTheta = sin(theta)
            val sinTheta0 = sin(theta0)
            val s0 = cos(theta) - dot * sinTheta / sinTheta0
            val s1 = sinTheta / sinTheta0
            return Quat(
                s0 * a.w + s1 * q2.w,
                s0 * a.x + s1 * q2.x,
                s0 * a.y + s1 * q2.y,
                s0 * a.z + s1 * q2.z
            ).normalized()
        }
    }
}

object Mat4Math {
    fun multiply(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(16)
        for (col in 0 until 4) {
            for (row in 0 until 4) {
                var sum = 0f
                for (k in 0 until 4) {
                    sum += a[k * 4 + row] * b[col * 4 + k]
                }
                out[col * 4 + row] = sum
            }
        }
        return out
    }

    fun perspective(fovYDeg: Float, aspect: Float, near: Float, far: Float): FloatArray {
        val f = 1f / tan(Math.toRadians(fovYDeg.toDouble()) / 2.0).toFloat()
        val nf = 1f / (near - far)
        return floatArrayOf(
            f / aspect, 0f, 0f, 0f,
            0f, f, 0f, 0f,
            0f, 0f, (far + near) * nf, -1f,
            0f, 0f, 2f * far * near * nf, 0f
        )
    }

    fun lookAt(eye: Vec3, target: Vec3, up: Vec3): FloatArray {
        val f = (target - eye).normalized()
        val s = f.cross(up).normalized()
        val u = s.cross(f)
        return floatArrayOf(
            s.x, u.x, -f.x, 0f,
            s.y, u.y, -f.y, 0f,
            s.z, u.z, -f.z, 0f,
            -s.dot(eye), -u.dot(eye), f.dot(eye), 1f
        )
    }
}
