package dev.w22ndc.demo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

final class TacticalMap extends JPanel {
    private static final Color GROUND = new Color(0x101D2E);
    private static final Color GRID = new Color(0x22374E);
    private static final Color FRIEND = new Color(0x74D6FF);
    private static final Map<String, Color> TEAMS = Map.of("BLUE", FRIEND, "RED", new Color(0xFF758A),
        "GREEN", new Color(0x7BE4A2), "AMBER", new Color(0xFFCC68));
    record Point(double x, double y) {
        static Point read(JsonNode position) { return new Point(position.path("x").asDouble(), position.path("y").asDouble()); }
    }
    record Mark(String id, String kind, Point position, double width, double depth, Color color, boolean own) {}
    private record Projection(double scale, double left, double top) {
        Point project(Point point) { return new Point(left + point.x * scale, top + point.y * scale); }
        Point world(MouseEvent event) { return new Point((event.getX() - left) / scale, (event.getY() - top) / scale); }
    }

    private final Map<String, Mark> marks = new LinkedHashMap<>();
    private double width = 60, height = 60;
    private String selected = "", selectedObject = "";
    private Projection projection;

    TacticalMap(Consumer<Mark> select, Consumer<Point> move) {
        setBackground(GROUND);
        setPreferredSize(new Dimension(690, 480));
        getAccessibleContext().setAccessibleName("Карта наблюдений");
        addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent event) {
                if (projection == null) return;
                var location = projection.world(event);
                if (SwingUtilities.isRightMouseButton(event)) {
                    if (location.x >= 0 && location.y >= 0 && location.x <= width && location.y <= height) move.accept(location);
                    return;
                }
                if (!SwingUtilities.isLeftMouseButton(event)) return;
                Mark nearest = null;
                double nearestDistance = Double.POSITIVE_INFINITY;
                for (var mark : marks.values()) {
                    double dx = location.x - mark.position.x, dy = location.y - mark.position.y;
                    double distance = Math.hypot(dx, dy);
                    double tolerance = 9 / projection.scale;
                    if (Math.abs(dx) <= Math.max(tolerance, mark.width / 2)
                            && Math.abs(dy) <= Math.max(tolerance, mark.depth / 2) && distance < nearestDistance) {
                        nearest = mark;
                        nearestDistance = distance;
                    }
                }
                select.accept(nearest);
            }
        });
    }

    void reset() {
        marks.clear();
        width = height = 60;
        selected = selectedObject = "";
        repaint();
    }

    void selection(String unit, String object) {
        selected = unit;
        selectedObject = object;
        repaint();
    }

    void update(GameApi.View view) {
        marks.clear();
        var preview = view.lobby().path("preview");
        if (preview.isObject()) {
            width = Math.max(1, preview.path("width").asDouble(60));
            height = Math.max(1, preview.path("height").asDouble(60));
            int wallId = 0;
            for (var wall : preview.path("walls")) {
                add("wall:" + ++wallId, "WALL", wall, wall.path("width").asDouble(), wall.path("height").asDouble(), null, false);
            }
            for (var base : preview.path("bases")) {
                String team = base.path("team").asText();
                add("base:" + team, "CENTER", base.path("position"), 8, 8, TEAMS.get(team), false);
            }
        }
        for (var scan : view.scans()) {
            var arena = scan.path("arena");
            width = arena.path("mapWidth").asDouble(width);
            height = arena.path("mapHeight").asDouble(height);
            var colors = new LinkedHashMap<String, Color>();
            for (var contact : arena.path("contacts")) {
                colors.put(contact.path("id").asText(), TEAMS.get(contact.path("team").asText()));
            }
            for (var object : scan.path("objects")) {
                var id = object.path("id").asText();
                var kind = object.path("kind").asText();
                add(id, kind, object.path("position"), object.path("widthMeters").asDouble(),
                    object.path("depthMeters").asDouble(), colors.get(id), false);
            }
            for (var unit : arena.path("units")) addUnit(unit.path("id").asText(), unit);
            var telemetry = scan.path("telemetry");
            for (String group : new String[]{"aircraft", "ground"}) {
                telemetry.path(group).fields().forEachRemaining(entry -> addUnit(entry.getKey(), entry.getValue()));
            }
            var locator = scan.path("locator");
            addUnit(locator.path("id").asText(), locator);
            add("Главный центр", "CENTER", telemetry.path("center").path("position"), 8, 8, FRIEND, false);
        }
        if (!preview.isObject() && view.scans().stream().noneMatch(scan -> scan.path("arena").has("mapWidth"))) {
            for (var mark : marks.values()) {
                width = Math.max(width, mark.position.x + mark.width / 2 + 12);
                height = Math.max(height, mark.position.y + mark.depth / 2 + 12);
            }
        }
        repaint();
    }

    private void addUnit(String id, JsonNode unit) {
        Mark footprint = marks.remove("unit:" + id);
        if (footprint == null) footprint = marks.get(id);
        add(id, "DRONE", unit.path("position"), footprint == null ? 0 : footprint.width,
            footprint == null ? 0 : footprint.depth, FRIEND, true);
    }

    private void add(String id, String kind, JsonNode position, double width, double depth, Color color, boolean own) {
        if (id.isEmpty() || !position.path("x").isNumber() || !position.path("y").isNumber()) return;
        var paint = color != null ? color : switch (kind) {
            case "WALL" -> new Color(0x677D94);
            case "PILE" -> new Color(0xD6A36B);
            case "CENTER" -> new Color(0xB0BFE5);
            default -> new Color(0xD5A6EE);
        };
        marks.put(id, new Mark(id, kind, Point.read(position), width, depth, paint, own));
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        var g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            double scale = Math.max(.001, Math.min((getWidth() - 34) / width, (getHeight() - 34) / height));
            projection = new Projection(scale, (getWidth() - width * scale) / 2, (getHeight() - height * scale) / 2);
            g.translate(projection.left, projection.top);
            g.setColor(GRID);
            g.draw(new Rectangle2D.Double(0, 0, width * scale, height * scale));
            for (int i = 1; i < 10; i++) {
                double x = width * scale * i / 10, y = height * scale * i / 10;
                g.draw(new java.awt.geom.Line2D.Double(x, 0, x, height * scale));
                g.draw(new java.awt.geom.Line2D.Double(0, y, width * scale, y));
            }
            for (var mark : marks.values()) if (!mark.own) paintMark(g, mark, scale);
            for (var mark : marks.values()) if (mark.own) paintMark(g, mark, scale);
        } finally {
            g.dispose();
        }
    }

    private void paintMark(Graphics2D g, Mark mark, double scale) {
        double x = mark.position.x * scale, y = mark.position.y * scale;
        double w = Math.max(8, mark.width * scale), h = Math.max(8, mark.depth * scale);
        g.setColor(mark.color);
        if ("WALL".equals(mark.kind) || "CENTER".equals(mark.kind)) {
            g.fill(new Rectangle2D.Double(x - w / 2, y - h / 2, w, h));
        } else {
            g.fill(new Ellipse2D.Double(x - w / 2, y - h / 2, w, h));
        }
        if (mark.id.equals(selected) || mark.id.equals(selectedObject)) {
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke(1.3f));
            g.draw(new Ellipse2D.Double(x - w / 2 - 4, y - h / 2 - 4, w + 8, h + 8));
            g.drawString(mark.id, (float) (x + w / 2 + 5), (float) (y - 4));
        }
    }
}
