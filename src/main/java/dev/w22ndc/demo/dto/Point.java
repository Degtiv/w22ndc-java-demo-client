package dev.w22ndc.demo.dto;

public record Point(double x, double y) {
    public Point {
        if (!Double.isFinite(x) || !Double.isFinite(y)) throw new IllegalArgumentException("Invalid coordinates");
    }
    public double distance(Point other) { return Math.hypot(other.x - x, other.y - y); }
    public double bearingTo(Point other) { return Math.atan2(other.y - y, other.x - x); }
    public Point offset(double angle, double meters) {
        return new Point(x + Math.cos(angle) * meters, y + Math.sin(angle) * meters);
    }
}
