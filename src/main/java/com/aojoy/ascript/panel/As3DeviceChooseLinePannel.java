package com.aojoy.ascript.panel;

import com.aojoy.ascript.devices.AsDevice;
import com.aojoy.ascript.dialog.DeviceManagementDialog;
import com.aojoy.ascript.stroge.DeviceManagerService;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.ui.SimpleListCellRenderer;
import com.intellij.util.ui.FormBuilder;
import com.intellij.util.ui.UIUtil;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionListener;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class As3DeviceChooseLinePannel extends JPanel {
    private final ComboBox<AsDeviceWrapper> deviceComboBox = new ComboBox<>();
    private final JPanel deviceRowPanel;
    private String currentPlatform = "Android";
    private Runnable settingsChangeListener;
    private Consumer<String> platformRequestChangeListener; // 新增：用于请求外部切换平台

    public As3DeviceChooseLinePannel() {
        super(new BorderLayout());
        deviceRowPanel = createDeviceRow();

        add(FormBuilder.createFormBuilder()
                .addComponent(deviceRowPanel)
                .getPanel(), BorderLayout.NORTH);

        refreshDeviceList(null);
    }

    private JPanel createDeviceRow() {
        deviceComboBox.addActionListener(e -> {
            updateValidationState();
        });

        JButton manageButton = new JButton("管理设备");
        manageButton.addActionListener(e -> {
            DeviceManagementDialog dialog = new DeviceManagementDialog(
                    DeviceManagerService.getInstance().getState().queryAllDevice()
            );

            if (dialog.showAndGet()) {
                AsDevice selectedDevice = dialog.getSelectedDevice();
                if (selectedDevice != null) {
                    String devicePlat = selectedDevice.getPlatForm() == AsDevice.PlatForm.Android ? "Android" : "iOS";

                    // 如果选中的设备平台与当前面板不一致，通知外部切换平台
                    if (!devicePlat.equalsIgnoreCase(currentPlatform)) {
                        if (platformRequestChangeListener != null) {
                            platformRequestChangeListener.accept(devicePlat);
                        }
                    }
                    // 刷新列表并尝试选中该设备
                    refreshDeviceList(selectedDevice);
                } else {
                    refreshDeviceList(null);
                }
            }
        });

        deviceComboBox.setRenderer(new SimpleListCellRenderer<>() {
            @Override
            public void customize(@NotNull JList<? extends AsDeviceWrapper> list, AsDeviceWrapper value, int index, boolean selected, boolean hasFocus) {
                if (value == null) {
                    setText("请选择调试设备...");
                    setForeground(UIUtil.getInactiveTextColor());
                } else {
                    setText(value.getDisplayText());
                    setForeground(UIUtil.getListForeground());
                }
            }
        });

        JPanel pane = new JPanel(new BorderLayout(5, 0));
        pane.add(deviceComboBox, BorderLayout.CENTER);
        pane.add(manageButton, BorderLayout.EAST);
        return pane;
    }

    public void updatePlatform(String platform) {
        this.currentPlatform = platform;
        boolean isWindows = "Windows".equalsIgnoreCase(platform);

        deviceRowPanel.setVisible(!isWindows);

        if (!isWindows) {
            refreshDeviceList(null);
        } else {
            deviceComboBox.putClientProperty("JComponent.outline", null);
            if (settingsChangeListener != null) settingsChangeListener.run();
        }

        this.revalidate();
        this.repaint();
    }

    /**
     * @param preferredDevice 刷新后希望默认选中的设备
     */
    public void refreshDeviceList(AsDevice preferredDevice) {
        ActionListener[] listeners = deviceComboBox.getActionListeners();
        for (ActionListener l : listeners) deviceComboBox.removeActionListener(l);

        deviceComboBox.removeAllItems();

        AsDevice.PlatForm targetPlatform = "Android".equalsIgnoreCase(currentPlatform)
                ? AsDevice.PlatForm.Android : AsDevice.PlatForm.Ios;

        List<AsDevice> devices = DeviceManagerService.getInstance().getState()
                .queryAllDevice().values().stream()
                .filter(d -> d.getPlatForm() == targetPlatform)
                .collect(Collectors.toList());

        AsDeviceWrapper toSelect = null;
        if (devices.isEmpty()) {
            deviceComboBox.addItem(null);
        } else {
            for (AsDevice d : devices) {
                AsDeviceWrapper wrapper = new AsDeviceWrapper(d);
                deviceComboBox.addItem(wrapper);
                // 如果是用户刚才选中的设备，记录下来
                if (preferredDevice != null && d.getId().equals(preferredDevice.getId())) {
                    toSelect = wrapper;
                }
            }

            if (toSelect != null) {
                deviceComboBox.setSelectedItem(toSelect);
            } else {
                deviceComboBox.setSelectedIndex(0);
            }
        }

        for (ActionListener l : listeners) deviceComboBox.addActionListener(l);
        updateValidationState();
    }

    public void updateValidationState() {
        boolean needsValidation = deviceRowPanel.isVisible();
        Object selected = deviceComboBox.getSelectedItem();
        boolean hasDevice = selected instanceof AsDeviceWrapper;

        if (needsValidation) {
            deviceComboBox.putClientProperty("JComponent.outline", hasDevice ? null : "error");
        } else {
            deviceComboBox.putClientProperty("JComponent.outline", null);
        }

        deviceComboBox.repaint();

        if (settingsChangeListener != null) {
            settingsChangeListener.run();
        }
    }

    public void setPlatformRequestChangeListener(Consumer<String> listener) {
        this.platformRequestChangeListener = listener;
    }

    public As3ProjectSettingsPanel.ProjectConfiguration getProjectConfiguration() {
        Object selected = deviceComboBox.getSelectedItem();
        AsDevice dev = (selected instanceof AsDeviceWrapper) ? ((AsDeviceWrapper) selected).device : null;
        return new As3ProjectSettingsPanel.ProjectConfiguration(currentPlatform, dev);
    }

    public void setSettingsChangeListener(Runnable listener) {
        this.settingsChangeListener = listener;
    }

    private static class AsDeviceWrapper {
        final AsDevice device;
        AsDeviceWrapper(AsDevice device) { this.device = device; }
        String getDisplayText() {
            return device == null ? "" : String.format("%s (%s)", device.getName(), device.getIp());
        }
        @Override public String toString() { return getDisplayText(); }
    }
}