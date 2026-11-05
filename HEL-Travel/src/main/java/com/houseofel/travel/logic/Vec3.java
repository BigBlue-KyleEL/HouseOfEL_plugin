package com.houseofel.travel.logic;

/** Plain 3D vector for the path math (no Bukkit types, so it can be unit tested). */
public record Vec3(double x, double y, double z) {
    public Vec3 add(Vec3 o) { return new Vec3(x + o.x, y + o.y, z + o.z); }
    public Vec3 sub(Vec3 o) { return new Vec3(x - o.x, y - o.y, z - o.z); }
    public Vec3 mul(double s) { return new Vec3(x * s, y * s, z * s); }
    public Vec3 withY(double ny) { return new Vec3(x, ny, z); }
    public double length() { return Math.sqrt(x * x + y * y + z * z); }
    public double distance(Vec3 o) { return sub(o).length(); }
    public double horizontalDistance(Vec3 o) { return Math.hypot(x - o.x, z - o.z); }
    public boolean isFinite() { return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z); }

    /** Linear blend from a (t = 0) to b (t = 1). */
    public static Vec3 lerp(Vec3 a, Vec3 b, double t) {
        return new Vec3(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t);
    }

    /** Horizontal unit vector for a Minecraft yaw (0 = south/+Z, 90 = west/-X). */
    public static Vec3 horizontalDirection(double yawDegrees) {
        double r = Math.toRadians(yawDegrees);
        return new Vec3(-Math.sin(r), 0, Math.cos(r));
    }
}
