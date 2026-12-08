package dev.w22ndc.demo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

public final class DemoClient extends JFrame {
    static final String VERSION = DemoClient.class.getPackage().getImplementationVersion() == null
        ? "dev" : DemoClient.class.getPackage().getImplementationVersion();
    private static final String[] MISSIONS = {"recon", "assembly", "training-range", "wave-speedlink",
        "part-condition", "camera-training", "recovery"};
    private static final Map<String, String> PHASES = Map.of("WAITING", "Ожидание старта", "RUNNING", "Матч идёт",
        "SUCCEEDED", "Победа", "FAILED", "Поражение", "DRAW", "Ничья", "ELIMINATED", "Сторона выбыла");

    private final JTextField server = new JTextField(GameApi.DEFAULT_SERVER, 28);
    private final JTextField room = new JTextField(9);
    private final JComboBox<String> scenario = new JComboBox<>(new String[]{"recon", "assembly", "training-range",
        "wave-speedlink", "part-condition", "camera-training", "recovery", "artifact-hunt", "ffa"});
    private final JButton create = new JButton("Создать");
    private final JButton join = new JButton("Войти по коду");
    private final JButton copy = new JButton("Копировать код");
    private final JButton leave = new JButton("Покинуть комнату");
    private final JButton start = new JButton("Начать FFA");
    private final JButton next = new JButton("Следующая миссия");
    private final JButton report = new JButton("Передать наблюдение");
    private final JButton send = new JButton("Отдать приказ");
    private final JButton cancel = new JButton("Отменить приказы");
    private final JButton workshop = new JButton("Мастерская");
    private final JComboBox<String> team = new JComboBox<>();
    private final JComboBox<String> locator = new JComboBox<>();
    private final JComboBox<String> unit = new JComboBox<>();
    private final JComboBox<String> order = new JComboBox<>();
    private final JCheckBox useHeight = new JCheckBox("Высота");
    private final JSpinner height = new JSpinner(new SpinnerNumberModel(5d, 0d, 1_000d, 1d));
    private final JLabel gameState = new JLabel("Подключитесь к комнате или создайте игру");
    private final JLabel status = new JLabel(" ");
    private final JLabel selected = new JLabel("Цель не выбрана");
    private final JTextArea observation = new JTextArea();
    private final JTextArea events = new JTextArea(5, 28);
    private final TacticalMap map = new TacticalMap(this::select, this::move);
    private final JPanel connection = row();
    private final JPanel actions = row();
    private final Map<String, List<String>> capabilities = new LinkedHashMap<>();
    private final LinkedHashSet<String> knownLocators = new LinkedHashSet<>();
    private final LinkedHashMap<Long, Long> pending = new LinkedHashMap<>();
    private final Map<String, UUID> joinIds = new LinkedHashMap<>();
    private final java.util.concurrent.ExecutorService worker = Executors.newSingleThreadExecutor(
        Thread.ofPlatform().daemon().name("w22ndc-http").factory());
    private GameApi api;
    private GameApi.Access access;
    private GameApi.View view;
    private TacticalMap.Mark target;
    private TacticalMap.Point destination;
    private String mission = "", versionLabel = "";
    private boolean busy, polling, changingOptions, campaignComplete;

    private DemoClient() {
        super("W22NDC · Java " + VERSION);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(790, 520));
        setSize(1100, 715);
        setLocationByPlatform(true);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent event) {
                if (access == null) dispose(); else leave(true);
            }
            @Override public void windowClosed(java.awt.event.WindowEvent event) { worker.shutdownNow(); }
        });

        var root = new JPanel(new BorderLayout(8, 8));
        root.setBorder(new EmptyBorder(10, 10, 10, 10));
        var header = new JPanel(new BorderLayout());
        gameState.setFont(gameState.getFont().deriveFont(Font.BOLD, 16f));
        header.add(gameState, BorderLayout.NORTH);
        var lobby = new JPanel(new java.awt.GridLayout(0, 1));
        connection.add(new JLabel("Сервер")); connection.add(server);
        connection.add(scenario); connection.add(create);
        connection.add(new JLabel("Код")); connection.add(room); connection.add(join);
        lobby.add(connection);
        team.getAccessibleContext().setAccessibleName("Выбрать свободную команду");
        actions.add(copy); actions.add(team); actions.add(start); actions.add(next); actions.add(leave);
        lobby.add(actions);
        header.add(lobby, BorderLayout.CENTER);
        root.add(header, BorderLayout.NORTH);

        var controls = new JPanel(new BorderLayout(5, 5));
        var commandRows = new JPanel(new java.awt.GridLayout(0, 1));
        var scanner = row();
        scanner.add(new JLabel("Локатор")); scanner.add(locator); scanner.add(report);
        commandRows.add(scanner);
        var selection = row();
        selection.add(new JLabel("Дрон")); selection.add(unit);
        selection.add(useHeight); selection.add(height); selection.add(new JLabel("м"));
        commandRows.add(selection);
        var orders = row();
        orders.add(order); orders.add(send);
        commandRows.add(orders);
        var tools = row();
        tools.add(cancel); tools.add(workshop);
        commandRows.add(tools);
        commandRows.add(selected);
        controls.add(commandRows, BorderLayout.NORTH);
        observation.setEditable(false);
        observation.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        events.setEditable(false);
        var tabs = new JTabbedPane();
        tabs.addTab("Наблюдение", new JScrollPane(observation));
        tabs.addTab("Журнал приказов", new JScrollPane(events));
        controls.add(tabs, BorderLayout.CENTER);
        var split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, map, controls);
        split.setResizeWeight(.65);
        split.setDividerLocation(670);
        root.add(split, BorderLayout.CENTER);
        root.add(status, BorderLayout.SOUTH);
        setContentPane(root);

        create.addActionListener(event -> create());
        join.addActionListener(event -> join());
        room.addActionListener(event -> join());
        copy.addActionListener(event -> copy());
        start.addActionListener(event -> change("POST", "rooms/start", null, ignored -> refresh()));
        leave.addActionListener(event -> leave(false));
        team.addActionListener(event -> changeTeam());
        next.addActionListener(event -> change("POST", "campaign/advance", GameApi.object().put("fromMission", mission), result -> {
            if (result.path("completed").asBoolean()) {
                campaignComplete = true;
                status.setText("Кампания завершена");
            } else {
                clearStage();
                refresh();
            }
        }));
        report.addActionListener(event -> {
            String id = pick(locator);
            if (!id.isEmpty()) change("POST", "locators/" + GameApi.segment(id) + "/report", null, ignored -> log("Наблюдение передано"));
        });
        unit.addActionListener(event -> { if (!changingOptions) update(); });
        locator.addActionListener(event -> { if (!changingOptions) showObservation(); });
        cancel.addActionListener(event -> change("DELETE", unitPath(), null, ignored -> log("Запрошена отмена приказов")));
        send.addActionListener(event -> sendOrder());
        workshop.addActionListener(event -> workshop());
        useHeight.addActionListener(event -> update());
        var timer = new Timer(1_100, event -> refresh());
        timer.start();
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosed(java.awt.event.WindowEvent event) { timer.stop(); }
        });
        update();
    }

    private static JPanel row() { return new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 3)); }
    private static String pick(JComboBox<String> combo) { return combo.getSelectedItem() instanceof String value ? value : ""; }
    private static String phase(GameApi.View view) { return view == null ? "" : view.session().path("phase").asText(); }

    private void connect(Callable<GameApi.Access> request, GameApi candidate) {
        execute(request, result -> {
            api = candidate;
            access = result;
            clearStage();
            campaignComplete = false;
            events.setText("");
            status.setText("Подключено");
            execute(() -> candidate.call("GET", "version", null, null), version -> {
                versionLabel = " · сервер " + version.path("version").asText("?");
                if (version.path("buildNumber").isIntegralNumber()) versionLabel += " · сборка " + version.path("buildNumber").asText();
                refresh();
            });
        });
    }

    private GameApi server() {
        try {
            return new GameApi(server.getText());
        } catch (IllegalArgumentException ex) {
            status.setText("Укажите адрес игрового сервера, например " + GameApi.DEFAULT_SERVER);
            return null;
        }
    }

    private void create() {
        if (access != null || busy) return;
        var candidate = server();
        if (candidate == null) return;
        String selection = pick(scenario);
        ObjectNode payload = GameApi.object();
        switch (selection) {
            case "artifact-hunt" -> payload.put("mode", "pvp");
            case "ffa" -> payload.put("mode", "ffa");
            default -> { payload.put("mode", "campaign"); payload.putObject("campaign").put("mission", selection); }
        }
        connect(() -> GameApi.Access.parse(candidate.call("POST", "games", null, payload)), candidate);
    }

    private void join() {
        if (access != null || busy) return;
        String code = room.getText().strip().toUpperCase(Locale.ROOT);
        if (!code.matches("[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{8}")) {
            status.setText("Введите восемь символов кода комнаты.");
            return;
        }
        var candidate = server();
        if (candidate == null) return;
        var requestId = joinIds.computeIfAbsent(server.getText().strip() + "/" + code, key -> UUID.randomUUID());
        connect(() -> candidate.join(code, requestId), candidate);
    }

    private void clearStage() {
        view = null;
        mission = "";
        knownLocators.clear();
        pending.clear();
        capabilities.clear();
        destination = null;
        target = null;
        map.reset();
    }

    private void copy() {
        if (access == null) return;
        String code = access.observer() ? access.observationCode() : access.roomCode();
        if (code.isBlank()) return;
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(code), null);
            status.setText("Код «" + code + "» скопирован");
        } catch (IllegalStateException ex) {
            status.setText("Код комнаты · " + code);
        }
    }

    private void changeTeam() {
        if (changingOptions || busy || access == null || !"WAITING".equals(phase(view))) return;
        String selectedTeam = pick(team);
        if (selectedTeam.isEmpty() || selectedTeam.equals("Сменить команду…")) return;
        change("POST", "rooms/team", GameApi.object().put("team", selectedTeam), result -> {
            try {
                access = GameApi.Access.parse(result);
                clearStage();
                refresh();
            } catch (java.io.IOException ex) {
                status.setText(ex.getMessage());
            }
        });
    }

    private void leave(boolean closing) {
        if (busy) return;
        if (access == null || access.observer()) { finishLeaving(closing); return; }
        if ("RUNNING".equals(phase(view)) &&
                JOptionPane.showConfirmDialog(this, "Выйти из игры?", "Комната", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        var current = access;
        execute(() -> {
            try { api.call("DELETE", "rooms/membership", current, null); }
            catch (GameApi.ApiError ex) { if (ex.status != 401 && ex.status != 404) throw ex; }
            return null;
        }, ignored -> finishLeaving(closing));
    }

    private void finishLeaving(boolean closing) {
        access = null;
        api = null;
        versionLabel = "";
        joinIds.clear();
        clearStage();
        if (closing) dispose();
        else status.setText("Вы вышли из комнаты");
    }

    private void refresh() {
        if (access == null || busy || polling) return;
        var current = access;
        var connectionApi = api;
        var remembered = new ArrayList<>(knownLocators);
        var pendingIds = pending.entrySet().stream().filter(entry -> System.nanoTime() - entry.getValue() < 90_000_000_000L)
            .map(Map.Entry::getKey).limit(12).toList();
        polling = true;
        worker.submit(() -> {
            try {
                var sample = connectionApi.sample(current, remembered, pendingIds);
                SwingUtilities.invokeLater(() -> {
                    if (access == current && !busy) display(sample);
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    if (access != current || busy) return;
                    if (ex instanceof GameApi.ApiError error && (error.status == 401 || error.status == 404)) {
                        finishLeaving(false);
                        status.setText("Комната закрыта или доступ отозван");
                        update();
                    } else status.setText("Обновление · " + message(ex));
                });
            } finally {
                SwingUtilities.invokeLater(() -> polling = false);
            }
        });
    }

    private void display(GameApi.View sample) {
        String stage = sample.session().path("objectives").path(0).path("id").asText();
        if (!mission.equals(stage)) clearStage();
        mission = stage;
        view = sample;
        knownLocators.addAll(sample.locators());
        capabilities.clear();
        for (var scan : sample.scans()) {
            for (var drone : scan.path("units")) addCapability(drone);
            for (var drone : scan.path("arena").path("units")) addCapability(drone);
        }
        sample.outcomes().forEach((id, outcome) -> {
            if (pending.remove(id) != null) log("#" + id + " · " + outcome);
        });
        pending.entrySet().removeIf(entry -> {
            if (System.nanoTime() - entry.getValue() < 90_000_000_000L) return false;
            log("#" + entry.getKey() + " · результат пока недоступен");
            return true;
        });
        map.update(sample);
        update();
        showObservation();
    }

    private void addCapability(JsonNode drone) {
        List<String> list = new ArrayList<>();
        drone.path("orders").forEach(value -> list.add(value.asText()));
        String id = drone.path("id").asText();
        if (!id.isBlank() && !list.isEmpty()) capabilities.put(id, List.copyOf(list));
    }

    private void showObservation() {
        if (view == null) { observation.setText(""); return; }
        var id = pick(locator);
        JsonNode value = view.scans().stream().filter(scan -> scan.path("locator").path("id").asText().equals(id))
            .findFirst().orElse(view.session());
        String text = value.toPrettyString();
        if (!text.equals(observation.getText())) {
            int position = observation.getCaretPosition();
            observation.setText(text);
            observation.setCaretPosition(Math.min(position, text.length()));
        }
    }

    private void select(TacticalMap.Mark mark) {
        if (mark != null && mark.own() && capabilities.containsKey(mark.id())) {
            unit.setSelectedItem(mark.id());
            target = null;
        } else target = mark;
        update();
    }

    private void move(TacticalMap.Point point) {
        if (!canOrder() || !capabilities.getOrDefault(pick(unit), List.of()).contains("GO")) return;
        destination = point;
        submitMove();
    }

    private void submitMove() {
        if (destination == null) {
            status.setText("Выберите пункт назначения правым кликом по карте.");
            return;
        }
        var payload = GameApi.object().put("type", "GO");
        var position = payload.putObject("target").put("x", destination.x()).put("y", destination.y());
        if (useHeight.isSelected()) position.put("z", ((Number) height.getValue()).doubleValue());
        sendUnit(payload);
    }

    private void sendOrder() {
        if (!canOrder()) return;
        var type = pick(order);
        if (type.equals("GO")) { submitMove(); return; }
        var payload = GameApi.object().put("type", type);
        switch (type) {
            case "FACE_PILE", "INSPECT", "TAKE" -> {
                if (target == null || !target.id().matches("pile:[0-9]+")) {
                    status.setText("Выберите видимую кучу на карте.");
                    return;
                }
                payload.put("pileId", Integer.parseInt(target.id().substring(5)));
            }
            case "FIRE" -> {
                if (target == null) { status.setText("Выберите видимую цель на карте."); return; }
                String id = target.id();
                if (!mission.equals("training-range")) payload.put("targetUnitId", id.startsWith("unit:") ? id.substring(5) : id);
            }
            case "TURN", "REPAIR" -> {
                String fields = "TURN".equals(type) ? "{\"headingRadians\":0}" : "{\"targetUnitId\":\"recovered\",\"partIds\":[]}";
                var parameters = requestFields(type, fields);
                if (parameters == null) return;
                payload.setAll(parameters);
                payload.put("type", type);
            }
            default -> { }
        }
        sendUnit(payload);
    }

    private void workshop() {
        if (!hasControl()) return;
        String initial = switch (mission) {
            case "recon" -> "{\"type\":\"DEPLOY_COLLECTOR\"}";
            case "ffa" -> "{\"type\":\"ASSEMBLE\",\"partIds\":[]}";
            case "training-range" -> "{\"type\":\"ASSEMBLE\",\"partIds\":[]}";
            default -> "{\"type\":\"ASSEMBLE_COLLECTOR\",\"partIds\":[]}";
        };
        var request = requestFields("Параметры мастерской", initial);
        if (request != null) change("POST", "workshop/actions", request, this::receipt);
    }

    private ObjectNode requestFields(String title, String example) {
        var editor = new JTextArea(example, 7, 42);
        if (JOptionPane.showConfirmDialog(this, new JScrollPane(editor), title,
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return null;
        try {
            if (GameApi.JSON.readTree(editor.getText()) instanceof ObjectNode value) return value;
        } catch (java.io.IOException ignored) { }
        status.setText("Введите JSON-объект с параметрами.");
        return null;
    }

    private String unitPath() { return "units/" + GameApi.segment(pick(unit)) + "/orders"; }
    private void sendUnit(ObjectNode payload) { change("POST", unitPath(), payload, this::receipt); }
    private void receipt(JsonNode result) {
        long id = result.path("orderId").asLong();
        if (id > 0) { pending.put(id, System.nanoTime()); log("#" + id + " · приказ принят"); }
        else log("Действие принято");
    }

    private void change(String method, String path, JsonNode body, Consumer<JsonNode> onSuccess) {
        if (access == null || access.observer() || busy) return;
        var current = access;
        execute(() -> api.call(method, path, current, body), onSuccess);
    }

    private void log(String line) {
        events.append(line + System.lineSeparator());
        if (events.getLineCount() > 160) {
            try { events.replaceRange("", 0, events.getLineEndOffset(24)); } catch (javax.swing.text.BadLocationException ignored) { }
        }
        events.setCaretPosition(events.getDocument().getLength());
        status.setText(line);
    }

    private <T> void execute(Callable<T> work, Consumer<T> success) {
        if (busy) return;
        busy = true;
        update();
        worker.submit(() -> {
            try {
                T result = work.call();
                SwingUtilities.invokeLater(() -> { busy = false; success.accept(result); update(); });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> { busy = false; status.setText(message(ex)); update(); });
            }
        });
    }

    private static String message(Exception ex) {
        return ex instanceof GameApi.ApiError ? ex.getMessage() : "Не удалось связаться с сервером";
    }

    private static void options(JComboBox<String> combo, List<String> values) {
        var current = new ArrayList<String>();
        for (int i = 0; i < combo.getItemCount(); i++) current.add(combo.getItemAt(i));
        if (current.equals(values)) return;
        String selected = pick(combo);
        combo.setModel(new DefaultComboBoxModel<>(values.toArray(String[]::new)));
        if (values.contains(selected)) combo.setSelectedItem(selected);
    }

    private boolean hasControl() {
        return access != null && !access.observer() && !busy && "RUNNING".equals(phase(view));
    }

    private boolean canOrder() { return hasControl() && capabilities.containsKey(pick(unit)); }

    private void update() {
        changingOptions = true;
        try {
            boolean connected = access != null;
            boolean player = connected && !access.observer();
            String currentPhase = phase(view);
            boolean waiting = "WAITING".equals(currentPhase);
            boolean ffa = "ffa".equals(mission);
            connection.setVisible(!connected);
            actions.setVisible(connected);
            create.setEnabled(!busy);
            join.setEnabled(!busy);
            leave.setEnabled(!busy);
            leave.setText(player ? "Покинуть комнату" : "Выйти из просмотра");
            if (connected) {
                String winner = view == null ? "" : view.session().path("winner").asText("");
                String code = access.observer() ? access.observationCode() : access.roomCode();
                gameState.setText((mission.isEmpty() ? "Подключение" : mission) + " · " + PHASES.getOrDefault(currentPhase, currentPhase)
                    + (access.team().isEmpty() ? "" : " · " + access.team()) + (code.isEmpty() ? "" : " · " + code)
                    + (winner.isEmpty() ? "" : " · победитель " + winner) + versionLabel);
            } else gameState.setText("Подключитесь к комнате или создайте игру");
            var available = new ArrayList<>(List.of("Сменить команду…"));
            int occupied = 0;
            boolean owner = false;
            if (waiting && view != null) {
                owner = player && access.team().equals(view.lobby().path("owner").asText());
                for (var slot : view.lobby().path("slots")) {
                    if (slot.path("occupied").asBoolean()) occupied++;
                    else available.add(slot.path("id").asText());
                }
            }
            options(team, available);
            team.setSelectedIndex(0);
            team.setVisible(player && waiting && available.size() > 1);
            team.setEnabled(!busy);
            start.setVisible(ffa && waiting && owner);
            start.setEnabled(!busy && occupied >= 2);
            next.setVisible(player && !campaignComplete && "SUCCEEDED".equals(currentPhase) && List.of(MISSIONS).contains(mission));
            next.setEnabled(!busy);
            options(locator, view == null ? List.of() : view.liveLocators());
            options(unit, List.copyOf(capabilities.keySet()));
            options(order, capabilities.getOrDefault(pick(unit), List.of()));
            report.setEnabled(hasControl() && !pick(locator).isEmpty());
            send.setEnabled(canOrder() && !pick(order).isEmpty());
            cancel.setEnabled(canOrder());
            workshop.setEnabled(hasControl());
            height.setEnabled(hasControl() && useHeight.isSelected());
            useHeight.setEnabled(hasControl());
            selected.setText(target == null ? "Правый клик · движение" : "Цель · " + target.id());
            map.selection(pick(unit), target == null ? "" : target.id());
        } finally {
            changingOptions = false;
        }
    }

    public static void main(String[] args) {
        if (List.of(args).equals(List.of("--version"))) {
            System.out.println(VERSION);
            return;
        }
        SwingUtilities.invokeLater(() -> {
            try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); }
            catch (ReflectiveOperationException | UnsupportedLookAndFeelException ignored) { }
            new DemoClient().setVisible(true);
        });
    }
}
