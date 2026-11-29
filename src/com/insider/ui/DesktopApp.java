package com.insider.ui;

import com.insider.analytics.BaselineProfile;
import com.insider.analytics.DeviationAnalyzer;
import com.insider.db.DatabaseManager;
import com.insider.logging.AlertLogger;
import com.insider.model.UserActivity;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class DesktopApp extends JFrame {

    private final DatabaseManager dbManager = new DatabaseManager();
    private final List<UserActivity> activities = new ArrayList<>();
    private final DeviationAnalyzer analyzer = new DeviationAnalyzer();
    private final AlertLogger logger = new AlertLogger();

    private final DefaultTableModel tableModel;
    private final JTable activityTable;
    private final JTextArea baselineArea;
    private final JTextArea alertArea;

    private final JTextField empIdField;
    private final JComboBox<String> actionCombo;
    private final JTextField volumeField;
    private final JSpinner hourSpinner;

    public DesktopApp() {
        super("Insider Threat Detector — Desktop Console (SQLite: Atlas Logistics)");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(980, 680);
        setLocationRelativeTo(null);

        activities.addAll(dbManager.loadAllActivities());

        String[] columns = {"Employee ID", "Action Type", "Volume (MB)", "Timestamp"};
        tableModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        activityTable = new JTable(tableModel);
        refreshActivityTable();

        baselineArea = new JTextArea(4, 60);
        baselineArea.setEditable(false);
        baselineArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

        alertArea = new JTextArea(8, 60);
        alertArea.setEditable(false);
        alertArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

        empIdField = new JTextField("EMP101", 10);
        actionCombo = new JComboBox<>(new String[]{
            "LOGIN", "FILE_COPY", "SENSITIVE_ACCESS", "USB_EXPORT"
        });
        volumeField = new JTextField("15.0", 8);
        hourSpinner = new JSpinner(new SpinnerNumberModel(10, 0, 23, 1));

        setLayout(new BorderLayout(10, 10));
        ((JPanel) getContentPane()).setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        add(buildTopFormPanel(), BorderLayout.NORTH);
        add(buildCenterSplitPanel(), BorderLayout.CENTER);
        add(buildBottomAlertsPanel(), BorderLayout.SOUTH);

        recalculateBaselineForCurrentEmp();
    }

    private JPanel buildTopFormPanel() {
        JPanel container = new JPanel(new GridLayout(2, 1, 6, 6));
        container.setBorder(BorderFactory.createTitledBorder("Activity & Analysis Controls"));

        JPanel fieldsRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        fieldsRow.add(new JLabel("Employee:"));
        fieldsRow.add(empIdField);

        fieldsRow.add(new JLabel("Action:"));
        fieldsRow.add(actionCombo);

        fieldsRow.add(new JLabel("Volume (MB):"));
        fieldsRow.add(volumeField);

        fieldsRow.add(new JLabel("Hour (0-23):"));
        fieldsRow.add(hourSpinner);

        JPanel buttonsRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        JButton addBtn = new JButton("Add Activity (Save DB)");
        addBtn.addActionListener(e -> onAddActivity());

        JButton baselineBtn = new JButton("Compute Baseline");
        baselineBtn.addActionListener(e -> recalculateBaselineForCurrentEmp());

        JButton analyzeBtn = new JButton("Analyze Activity");
        analyzeBtn.addActionListener(e -> onAnalyzeActivity());

        JButton reloadBtn = new JButton("Reload DB");
        reloadBtn.addActionListener(e -> onReloadDb());

        buttonsRow.add(addBtn);
        buttonsRow.add(baselineBtn);
        buttonsRow.add(analyzeBtn);
        buttonsRow.add(reloadBtn);

        container.add(fieldsRow);
        container.add(buttonsRow);

        return container;
    }

    private JSplitPane buildCenterSplitPanel() {
        JPanel tablePanel = new JPanel(new BorderLayout());
        tablePanel.setBorder(BorderFactory.createTitledBorder("Recorded Activities (SQLite)"));
        tablePanel.add(new JScrollPane(activityTable), BorderLayout.CENTER);

        JPanel statsPanel = new JPanel(new BorderLayout());
        statsPanel.setBorder(BorderFactory.createTitledBorder("Baseline Profile (Mean / Variance / StdDev)"));
        statsPanel.add(new JScrollPane(baselineArea), BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tablePanel, statsPanel);
        split.setResizeWeight(0.65);
        return split;
    }

    private JPanel buildBottomAlertsPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder("Alerts Output"));
        panel.add(new JScrollPane(alertArea), BorderLayout.CENTER);

        JButton clearBtn = new JButton("Clear Alerts");
        clearBtn.addActionListener(e -> alertArea.setText(""));

        JPanel btnBar = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        btnBar.add(clearBtn);
        panel.add(btnBar, BorderLayout.SOUTH);

        return panel;
    }

    private UserActivity readFormActivity() {
        String empId = empIdField.getText().trim();
        if (empId.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Please enter an Employee ID.", "Validation", JOptionPane.WARNING_MESSAGE);
            return null;
        }
        double volume;
        try {
            volume = Double.parseDouble(volumeField.getText().trim());
            if (volume < 0) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Volume must be a non-negative number.", "Validation", JOptionPane.WARNING_MESSAGE);
            return null;
        }
        int hour = (Integer) hourSpinner.getValue();
        String action = (String) actionCombo.getSelectedItem();
        LocalDateTime ts = LocalDateTime.now().withHour(hour).withMinute(15).withSecond(0).withNano(0);
        return new UserActivity(empId, action, volume, ts);
    }

    private void onAddActivity() {
        UserActivity act = readFormActivity();
        if (act == null) {
            return;
        }
        dbManager.insertActivity(act);
        activities.clear();
        activities.addAll(dbManager.loadAllActivities());
        refreshActivityTable();
        recalculateBaselineForCurrentEmp();
    }

    private void onReloadDb() {
        activities.clear();
        activities.addAll(dbManager.loadAllActivities());
        refreshActivityTable();
        recalculateBaselineForCurrentEmp();
    }

    private BaselineProfile recalculateBaselineForCurrentEmp() {
        String empId = empIdField.getText().trim();
        if (empId.isEmpty()) {
            empId = "EMP101";
        }
        BaselineProfile profile = new BaselineProfile(empId);
        profile.calculateBaseline(activities);
        baselineArea.setText(profile.toString());
        return profile;
    }

    private void onAnalyzeActivity() {
        UserActivity candidate = readFormActivity();
        if (candidate == null) {
            return;
        }
        BaselineProfile profile = recalculateBaselineForCurrentEmp();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        PrintStream capture = new PrintStream(baos, true, StandardCharsets.UTF_8);
        PrintStream originalOut = System.out;
        boolean triggered;
        try {
            System.setOut(capture);
            triggered = analyzer.analyze(candidate, profile, logger);
        } finally {
            System.setOut(originalOut);
        }

        String loggedOutput = baos.toString(StandardCharsets.UTF_8).trim();
        if (!loggedOutput.isEmpty()) {
            System.out.println(loggedOutput);
            alertArea.append(loggedOutput + System.lineSeparator());
        } else if (!triggered) {
            alertArea.append("[NORMAL] No anomaly detected for " + candidate.getEmployeeId()
                    + " (" + candidate.getActionType() + ", " + candidate.getDataVolumeMb() + " MB at "
                    + candidate.getTimestamp().getHour() + "h)" + System.lineSeparator());
        }
    }

    private void refreshActivityTable() {
        tableModel.setRowCount(0);
        for (UserActivity act : activities) {
            tableModel.addRow(new Object[]{
                act.getEmployeeId(),
                act.getActionType(),
                act.getDataVolumeMb(),
                act.getTimestamp()
            });
        }
    }

    public static void launch() {
        SwingUtilities.invokeLater(() -> new DesktopApp().setVisible(true));
    }

    public static void main(String[] args) {
        launch();
    }
}