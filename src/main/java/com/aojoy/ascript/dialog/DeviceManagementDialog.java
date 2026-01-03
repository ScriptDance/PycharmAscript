package com.aojoy.ascript.dialog;

import com.aojoy.ascript.adb.AdbManager;
import com.aojoy.ascript.devices.AsDevice;
import com.aojoy.ascript.devices.DeviceScanner;
import com.intellij.icons.AllIcons;
import com.intellij.ide.ActivityTracker;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.ui.JBColor;
import com.intellij.ui.ToolbarDecorator;
import com.intellij.ui.components.panels.HorizontalLayout;
import com.intellij.ui.table.JBTable;
import com.intellij.util.ui.AsyncProcessIcon;
import com.intellij.util.ui.ColumnInfo;
import com.intellij.util.ui.JBUI;
import com.intellij.util.ui.ListTableModel;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public class DeviceManagementDialog extends DialogWrapper {
    private final Map<String, AsDevice> deviceMap;
    private JBTable deviceTable;
    private ListTableModel<AsDevice> tableModel;
    private AsDevice selectedDevice;

    private final AtomicBoolean isScanning = new AtomicBoolean(false);
    private final AtomicBoolean initialScanStarted = new AtomicBoolean(false);

    private final AsyncProcessIcon scanningIcon = new AsyncProcessIcon("DeviceScanner");
    private final JLabel statusLabel = new JLabel("正在扫描新设备..."); // 提升为成员变量

    public DeviceManagementDialog(Map<String, AsDevice> devices) {
        super(true);
        this.deviceMap = devices;
        setTitle("管理设备列表");
        setOKActionEnabled(false);
        scanningIcon.setVisible(false);
        init();
    }

    @Override
    protected JComponent createCenterPanel() {
        ColumnInfo<AsDevice, String>[] columns = new ColumnInfo[]{
                new ColumnInfo<AsDevice, String>("名称") {
                    @Nullable @Override public String valueOf(AsDevice item) { return item.getName(); }
                },
                new ColumnInfo<AsDevice, String>("平台") {
                    @Nullable @Override public String valueOf(AsDevice item) { return item.getPlatForm().name(); }
                },
                new ColumnInfo<AsDevice, String>("连接地址") {
                    @Nullable @Override public String valueOf(AsDevice item) {
                        return item.getConnectionMode() == AsDevice.ConnectionMode.ADB ? item.getIp() : item.getIp() + ":" + item.getPort();
                    }
                },
                new ColumnInfo<AsDevice, String>("模式") {
                    @Nullable @Override public String valueOf(AsDevice item) { return item.getConnectionMode().name(); }
                }
        };

        tableModel = new ListTableModel<>(columns, new ArrayList<>(deviceMap.values()));
        deviceTable = new JBTable(tableModel);

        deviceTable.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
                Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
                if (row >= 0 && row < tableModel.getRowCount()) {
                    AsDevice item = tableModel.getItem(row);
                    if (item.isRecentlyAdded() && !isSelected) {
                        c.setBackground(new JBColor(new Color(231, 250, 219), new Color(45, 69, 45)));
                    } else {
                        c.setBackground(isSelected ? table.getSelectionBackground() : table.getBackground());
                    }
                }
                return c;
            }
        });

        deviceTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    int row = deviceTable.rowAtPoint(e.getPoint());
                    if (row >= 0) editDevice(tableModel.getItem(row));
                }
            }
        });

        deviceTable.getSelectionModel().addListSelectionListener(e -> {
            selectedDevice = (deviceTable.getSelectedRow() >= 0) ? tableModel.getItem(deviceTable.getSelectedRow()) : null;
            setOKActionEnabled(selectedDevice != null);
        });

        AnAction refreshAction = new AnAction("扫描设备", "自动发现局域网设备", AllIcons.Actions.Refresh) {
            @Override
            public void actionPerformed(@NotNull AnActionEvent e) {
                performAutoScan();
            }
            @Override
            public void update(@NotNull AnActionEvent e) {
                e.getPresentation().setEnabled(!isScanning.get());
            }
        };

        JPanel tablePanel = ToolbarDecorator.createDecorator(deviceTable)
                .addExtraAction(refreshAction)
                .setAddAction(button -> addNewDevice())
                .setAddActionName("新增设备")
                .setRemoveAction(button -> {
                    int row = deviceTable.getSelectedRow();
                    if (row >= 0) {
                        AsDevice removed = tableModel.getItem(row);
                        deviceMap.remove(removed.getId());
                        tableModel.removeRow(row);
                    }
                })
                .setRemoveActionName("移除设备")
                .setEditAction(button -> editDevice(selectedDevice))
                .setEditActionName("编辑设备")
                .disableUpDownActions()
                .createPanel();

        tablePanel.addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && tablePanel.isShowing()) {
                if (initialScanStarted.compareAndSet(false, true)) {
                    SwingUtilities.invokeLater(this::performAutoScan);
                }
            }
        });

        JPanel statusPanel = new JPanel(new HorizontalLayout(5));
        statusPanel.add(scanningIcon);
        statusPanel.add(statusLabel); // 使用成员变量

        Timer syncTimer = new Timer(100, ev -> {
            boolean scanning = isScanning.get();
            statusPanel.setVisible(scanning);
            if (scanning) scanningIcon.resume(); else scanningIcon.suspend();
        });
        syncTimer.start();

        JPanel rootPanel = new JPanel(new BorderLayout());
        rootPanel.setBorder(JBUI.Borders.empty(15));
        rootPanel.add(tablePanel, BorderLayout.CENTER);

        JPanel bottomPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bottomPanel.add(statusPanel);
        rootPanel.add(bottomPanel, BorderLayout.SOUTH);

        rootPanel.setPreferredSize(new Dimension(850, 500));
        return rootPanel;
    }

    private void performAutoScan() {
        if (isScanning.get()) return;

        isScanning.set(true);
        deviceTable.setPaintBusy(true);
        scanningIcon.setVisible(true);
        scanningIcon.resume();
        statusLabel.setText("正在准备扫描...");

        ActivityTracker.getInstance().inc();

        for (int i = 0; i < tableModel.getRowCount(); i++) {
            tableModel.getItem(i).setRecentlyAdded(false);
        }
        deviceTable.repaint();

        ProgressManager.getInstance().run(new Task.Backgroundable(null, "正在扫描局域网设备...", true) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                indicator.setIndeterminate(false); // 启用进度条模式

                // 启动进度监听计时器
                Timer progressTimer = new Timer(100, e -> {
                    if (isScanning.get()) {
                        int percent = (int) (indicator.getFraction() * 100);
                        statusLabel.setText("正在扫描新设备... " + percent + "%");
                    }
                });
                progressTimer.start();

                try {
                    // 扫描adb设备
                    java.util.List<AsDevice> asDevices = AdbManager.scanDevices();
                    ApplicationManager.getApplication().invokeLater(() -> {
                        if (asDevices != null) {
                            for (AsDevice dev : asDevices) {
                                smartUpdate(dev, true);
                            }
                        }
                    });

                    //扫描 局域网设备
                    java.util.List<AsDevice> scannedDevices = DeviceScanner.scanLocalDevices(9096, indicator);
                    ApplicationManager.getApplication().invokeLater(() -> {
                        if (scannedDevices != null) {
                            for (AsDevice dev : scannedDevices) {
                                smartUpdate(dev, true);
                            }
                        }
                    });
                } finally {
                    progressTimer.stop();
                }
            }

            @Override
            public void onFinished() {
                isScanning.set(false);
                deviceTable.setPaintBusy(false);
                scanningIcon.suspend();
                scanningIcon.setVisible(false);

                ApplicationManager.getApplication().invokeLater(() -> {
                    ActivityTracker.getInstance().inc();
                    deviceTable.repaint();
                });
            }
        });
    }

    private void smartUpdate(AsDevice device, boolean isFromScan) {
        String id = device.getId();
        int existingRow = -1;
        for (int i = 0; i < tableModel.getRowCount(); i++) {
            if (tableModel.getItem(i).getId().equals(id)) {
                existingRow = i;
                break;
            }
        }
        if (existingRow != -1) {
            if (!isFromScan) {
                device.setRecentlyAdded(false);
                deviceMap.put(id, device);
                tableModel.setItem(existingRow, device);
            }
        } else {
            device.setRecentlyAdded(true);
            deviceMap.put(id, device);
            tableModel.addRow(device);
        }
    }

    private void addNewDevice() {
        AddDeviceDialog dialog = new AddDeviceDialog(null);
        if (dialog.showAndGet()) {
            AsDevice newDev = null;
            try {
                newDev = dialog.guessDevice();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            if (newDev != null) smartUpdate(newDev, false);
        }
    }

    private void editDevice(AsDevice oldDevice) {
        if (oldDevice == null) return;
        AddDeviceDialog dialog = new AddDeviceDialog(oldDevice);
        if (dialog.showAndGet()) {
            AsDevice result = null;
            try {
                result = dialog.guessDevice();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            if (result == null) return;
            result.setRecentlyAdded(false);
            if (!oldDevice.getId().equals(result.getId())) {
                deviceMap.remove(oldDevice.getId());
            }
            deviceMap.put(result.getId(), result);
            int row = -1;
            for (int i = 0; i < tableModel.getRowCount(); i++) {
                if (tableModel.getItem(i).getId().equals(oldDevice.getId())) { row = i; break; }
            }
            if (row != -1) tableModel.setItem(row, result);
            else tableModel.setItems(new ArrayList<>(deviceMap.values()));
        }
    }

    public AsDevice getSelectedDevice() { return selectedDevice; }
}