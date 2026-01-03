package com.aojoy.ascript.panel;

import com.aojoy.ascript.devices.AsDevice;
import com.aojoy.ascript.dialog.DeviceManagementDialog;
import com.aojoy.ascript.stroge.DeviceManagerService;
import com.intellij.ide.ActivityTracker;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.ValidationInfo;
import com.intellij.ui.JBColor;
import com.intellij.ui.SimpleListCellRenderer;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBTabbedPane;
import com.intellij.util.ui.FormBuilder;
import com.intellij.util.ui.JBUI;
import com.intellij.util.ui.UIUtil;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionListener;
import java.util.List;
import java.util.stream.Collectors;

public class As3ProjectSettingsPanel extends JPanel {
    private final ComboBox<AsDeviceWrapper> androidDeviceComboBox = new ComboBox<>();
    private final ComboBox<AsDeviceWrapper> iosDeviceComboBox = new ComboBox<>();
    private final JBTabbedPane tabbedPane = new JBTabbedPane();
    private final JBLabel errorLabel = new JBLabel();

    private Runnable settingsChangeListener;

    public void setSettingsChangeListener(Runnable listener) {
        this.settingsChangeListener = listener;
    }

    public As3ProjectSettingsPanel() {
        super(new BorderLayout());

        errorLabel.setForeground(JBColor.RED);
        errorLabel.setFont(JBUI.Fonts.smallFont());
        errorLabel.setBorder(JBUI.Borders.emptyLeft(5));

        // 监听 Tab 切换：当用户手动点击 iOS Tab 时，触发验证
        tabbedPane.addChangeListener(e -> updateValidationState());

        tabbedPane.addTab("Android", createPlatformPanel("Android", androidDeviceComboBox));
        tabbedPane.addTab("iOS", createPlatformPanel("iOS", iosDeviceComboBox));

        refreshAllComboBoxes();
        updateValidationState();

        add(FormBuilder.createFormBuilder()
//                .addComponent(new JBLabel("目标平台:"))
//                .addSeparator()
                .addComponentFillVertically(tabbedPane, 10)
                .addComponent(errorLabel)
                .getPanel(), BorderLayout.NORTH);
    }

    private JPanel createPlatformPanel(String platformName, ComboBox<AsDeviceWrapper> comboBox) {
        comboBox.addActionListener(e -> updateValidationState());

        JButton manageButton = new JButton("管理设备");
        manageButton.addActionListener(e -> {
            DeviceManagementDialog dialog = new DeviceManagementDialog(
                    DeviceManagerService.getInstance().getState().queryAllDevice()
            );
            if (dialog.showAndGet()) {
                refreshAllComboBoxes();
                // 核心修复：从对话框获取最后选中的设备，并跳转 Tab
                AsDevice lastSelected = dialog.getSelectedDevice();
                if (lastSelected != null) {
                    selectDeviceInUI(lastSelected);
                } else {
                    updateValidationState();
                }
            }
        });

        JPanel comboPane = new JPanel(new BorderLayout(5, 0));
        comboPane.add(comboBox, BorderLayout.CENTER);
        comboPane.add(manageButton, BorderLayout.EAST);

        comboBox.setRenderer(new SimpleListCellRenderer<>() {
            @Override
            public void customize(@NotNull JList<? extends AsDeviceWrapper> list, AsDeviceWrapper value, int index, boolean selected, boolean hasFocus) {
                if (value == null) {
                    setText("暂无可用设备 (请点击管理设备手动添加)");
                    setForeground(UIUtil.getInactiveTextColor());
                } else {
                    setText(value.getDisplayText());
                    setForeground(UIUtil.getListForeground());
                }
            }
        });

        return FormBuilder.createFormBuilder()
                .addComponent(new JBLabel("<html><b>" + platformName + " 工程配置</b></html>"))
                .addLabeledComponent("调试设备:", comboPane)
                .addVerticalGap(5)
                .getPanel();
    }

    public void updateValidationState() {
        ProjectConfiguration config = getProjectConfiguration();
        ComboBox<AsDeviceWrapper> currentCombo = (tabbedPane.getSelectedIndex() == 0)
                ? androidDeviceComboBox : iosDeviceComboBox;

        if (config.device == null) {
            currentCombo.putClientProperty("JComponent.outline", "error");
            errorLabel.setText("错误: 当前 " + config.platform + " 平台未选择调试设备");
            errorLabel.setVisible(true);
        } else {
            currentCombo.putClientProperty("JComponent.outline", null);
            errorLabel.setVisible(false);
        }

        ActivityTracker.getInstance().inc();
        if (settingsChangeListener != null) {
            settingsChangeListener.run(); // 这里会触发 Peer 里的伪造 Location 事件逻辑
        }

        currentCombo.repaint();
        this.revalidate();
        this.repaint();
    }

    public void selectDeviceInUI(AsDevice device) {
        if (device == null) return;

        // 1. 根据设备平台切换 Tab 页索引
        if (device.getPlatForm() == AsDevice.PlatForm.Android) {
            tabbedPane.setSelectedIndex(0);
            selectInCombo(androidDeviceComboBox, device);
        } else {
            tabbedPane.setSelectedIndex(1);
            selectInCombo(iosDeviceComboBox, device);
        }

        // 2. 切换后立即强制触发校验
        updateValidationState();
    }

    private void selectInCombo(ComboBox<AsDeviceWrapper> combo, AsDevice device) {
        for (int i = 0; i < combo.getItemCount(); i++) {
            AsDeviceWrapper wrapper = combo.getItemAt(i);
            if (wrapper != null && wrapper.device.getId().equals(device.getId())) {
                combo.setSelectedIndex(i);
                break;
            }
        }
    }

    public void refreshAllComboBoxes() {
        refreshSingleComboBox(androidDeviceComboBox, AsDevice.PlatForm.Android);
        refreshSingleComboBox(iosDeviceComboBox, AsDevice.PlatForm.Ios);
    }

    private void refreshSingleComboBox(ComboBox<AsDeviceWrapper> comboBox, AsDevice.PlatForm platform) {
        Object current = comboBox.getSelectedItem();
        String selectedId = (current instanceof AsDeviceWrapper) ? ((AsDeviceWrapper) current).device.getId() : null;

        // 暂时移除监听器，防止 removeAllItems 触发 updateValidationState 导致的死循环或闪烁
        ActionListener[] listeners = comboBox.getActionListeners();
        for (ActionListener l : listeners) comboBox.removeActionListener(l);

        comboBox.removeAllItems();

        List<AsDevice> devices = DeviceManagerService.getInstance().getState()
                .queryAllDevice().values().stream()
                .filter(d -> d.getPlatForm() == platform)
                .collect(Collectors.toList());

        if (!devices.isEmpty()) {
            AsDeviceWrapper toSelect = null;
            for (AsDevice d : devices) {
                AsDeviceWrapper wrapper = new AsDeviceWrapper(d);
                comboBox.addItem(wrapper);
                if (d.getId().equals(selectedId)) toSelect = wrapper;
            }
            if (toSelect != null) {
                comboBox.setSelectedItem(toSelect);
            } else {
                comboBox.setSelectedIndex(0);
            }
        }

        // 恢复监听器
        for (ActionListener l : listeners) comboBox.addActionListener(l);
    }

    public ProjectConfiguration getProjectConfiguration() {
        int index = tabbedPane.getSelectedIndex();
        String platform = (index == 0) ? "Android" : "iOS";
        ComboBox<AsDeviceWrapper> combo = (index == 0) ? androidDeviceComboBox : iosDeviceComboBox;
        Object selected = combo.getSelectedItem();
        AsDevice dev = (selected instanceof AsDeviceWrapper) ? ((AsDeviceWrapper) selected).device : null;
        return new ProjectConfiguration(platform, dev);
    }

    public @Nullable ValidationInfo doRealValidation() {
        ProjectConfiguration config = getProjectConfiguration();
        if (config.device == null) {
            ComboBox<AsDeviceWrapper> currentCombo = (tabbedPane.getSelectedIndex() == 0)
                    ? androidDeviceComboBox : iosDeviceComboBox;
            return new ValidationInfo("请选择调试设备", currentCombo);
        }
        return null;
    }

    // --- 内部类 ---
    public static class ProjectConfiguration {
        public final String platform;
        @Nullable public final AsDevice device;
        public ProjectConfiguration(String platform, @Nullable AsDevice device) {
            this.platform = platform;
            this.device = device;
        }
    }

    private static class AsDeviceWrapper {
        final AsDevice device;
        AsDeviceWrapper(AsDevice device) { this.device = device; }
        String getDisplayText() { return String.format("%s (%s)", device.getName(), device.getIp()); }
        @Override public String toString() { return getDisplayText(); }
    }
}