package com.aojoy.ascript.panel;

import com.aojoy.ascript.devices.AsDevice;
import com.aojoy.ascript.dialog.DeviceManagementDialog;
import com.aojoy.ascript.stroge.DeviceManagerService;
import com.aojoy.ascript.utils.AScriptIcons;
import com.intellij.ide.ActivityTracker;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.ValidationInfo;
import com.intellij.ui.SimpleListCellRenderer;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.dsl.builder.BuilderKt;
import com.intellij.ui.dsl.builder.SegmentedButton;
import com.intellij.util.ui.FormBuilder;
import com.intellij.util.ui.JBUI;
import com.intellij.util.ui.UIUtil;
import kotlin.Unit;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.awt.*;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class MyProjectSettingsPanel extends JPanel {
    private final ComboBox<AsDeviceWrapper> androidCombo = new ComboBox<>();
    private final ComboBox<AsDeviceWrapper> iosCombo = new ComboBox<>();

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel cards = new JPanel(cardLayout);

    private SegmentedButton<String> platformSegmentedButton;
    private String currentPlatform = "Android";
    private Runnable settingsChangeListener;

    public MyProjectSettingsPanel() {
        super(new BorderLayout());

        // 1. 设置内容卡片
        // Android 和 iOS 使用带下拉框的面板，Windows 使用空面板
        cards.add(createPlatformPanel("Android", androidCombo), "Android");
        cards.add(createPlatformPanel("iOS", iosCombo), "iOS");
        cards.add(new JPanel(), "Windows");

        // 2. 构建顶部布局：目标平台与 SegmentedButton 同行
        JComponent topPanel = BuilderKt.panel(p -> {
            p.row("目标平台:", row -> {
                List<String> platforms = Arrays.asList("Android", "iOS", "Windows");
                platformSegmentedButton = row.segmentedButton(platforms, (presentation, item) -> {
                    if ("Android".equals(item)) presentation.setIcon(AScriptIcons.DEVICE_ANDROID);
                    else if ("iOS".equals(item)) presentation.setIcon(AScriptIcons.DEVICE_IOS);
                    else if ("Windows".equals(item)) presentation.setIcon(AScriptIcons.DEVICE_WINDOWS);

                    presentation.setText("\u2004" + item + "\u2004");
                    return Unit.INSTANCE;
                });

                platformSegmentedButton.setSelectedItem(currentPlatform);

                // 关键点：显式传入 null 解决 Java Lambda 识别问题
                platformSegmentedButton.whenItemSelected(null, item -> {
                    this.currentPlatform = item;
                    this.cardLayout.show(cards, item);
                    updateValidationState();
                    return Unit.INSTANCE;
                });
                return Unit.INSTANCE;
            });
            return Unit.INSTANCE;
        });

        // 3. 组装整体布局 (去掉了 errorLabel)
        JPanel mainPanel = FormBuilder.createFormBuilder()
                .addComponent(topPanel)
                .addSeparator(10)
                .addComponent(cards)
                .getPanel();

        mainPanel.setBorder(JBUI.Borders.empty(10, 20));
        add(mainPanel, BorderLayout.NORTH);

        refreshAllComboBoxes();
        updateValidationState();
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
                AsDevice lastSelected = dialog.getSelectedDevice();
                if (lastSelected != null) {
                    selectDeviceInUI(lastSelected);
                }
            }
        });

        JPanel comboPane = new JPanel(new BorderLayout(5, 0));
        comboPane.add(comboBox, BorderLayout.CENTER);
        comboPane.add(manageButton, BorderLayout.EAST);

        comboBox.setRenderer(new SimpleListCellRenderer<AsDeviceWrapper>() {
            @Override
            public void customize(@NotNull JList<? extends AsDeviceWrapper> list, AsDeviceWrapper value, int index, boolean selected, boolean hasFocus) {
                if (value == null) {
                    setText("暂无可用设备");
                    setForeground(UIUtil.getInactiveTextColor());
                } else {
                    setText(value.getDisplayText());
                    setForeground(UIUtil.getListForeground());
                }
            }
        });

        return FormBuilder.createFormBuilder()
                .addLabeledComponent("调试设备:", comboPane)
                .getPanel();
    }

    public void updateValidationState() {
        ComboBox<AsDeviceWrapper> currentCombo = getActiveCombo();
        // 如果是 Windows 平台，currentCombo 为空，不处理红框
        if (currentCombo != null) {
            ProjectConfiguration config = getProjectConfiguration();
            if (config.device == null) {
                currentCombo.putClientProperty("JComponent.outline", "error");
            } else {
                currentCombo.putClientProperty("JComponent.outline", null);
            }
        }

        if (settingsChangeListener != null) settingsChangeListener.run();
        ActivityTracker.getInstance().inc();
        this.repaint();
    }

    private @Nullable ComboBox<AsDeviceWrapper> getActiveCombo() {
        if ("iOS".equals(currentPlatform)) return iosCombo;
        if ("Android".equals(currentPlatform)) return androidCombo;
        return null; // Windows 不需要下拉框
    }

    public ProjectConfiguration getProjectConfiguration() {
        ComboBox<AsDeviceWrapper> combo = getActiveCombo();
        if (combo == null) {
            return new ProjectConfiguration(currentPlatform, null);
        }
        Object selected = combo.getSelectedItem();
        AsDevice dev = (selected instanceof AsDeviceWrapper) ? ((AsDeviceWrapper) selected).device : null;
        return new ProjectConfiguration(currentPlatform, dev);
    }

    /**
     * 外部验证逻辑：Windows 自动通过，Android/iOS 检查设备
     */
    @Nullable
    public ValidationInfo doRealValidation() {
        if ("Windows".equals(currentPlatform)) {
            return null;
        }

        ProjectConfiguration config = getProjectConfiguration();
        if (config.device == null) {
            return new ValidationInfo("请选择调试设备", getActiveCombo());
        }
        return null;
    }

    public void selectDeviceInUI(AsDevice device) {
        if (device == null) return;

        String targetPlatform = "Android";
        if (device.getPlatForm() == AsDevice.PlatForm.Ios) {
            targetPlatform = "iOS";
        }

        this.currentPlatform = targetPlatform;
        if (platformSegmentedButton != null) {
            platformSegmentedButton.setSelectedItem(targetPlatform);
        }
        cardLayout.show(cards, targetPlatform);

        ComboBox<AsDeviceWrapper> combo = getActiveCombo();
        if (combo != null) {
            for (int i = 0; i < combo.getItemCount(); i++) {
                AsDeviceWrapper wrapper = combo.getItemAt(i);
                if (wrapper != null && wrapper.device.getId().equals(device.getId())) {
                    combo.setSelectedIndex(i);
                    break;
                }
            }
        }
        updateValidationState();
    }

    public void refreshAllComboBoxes() {
        refreshSingle(androidCombo, AsDevice.PlatForm.Android);
        refreshSingle(iosCombo, AsDevice.PlatForm.Ios);
    }

    private void refreshSingle(ComboBox<AsDeviceWrapper> cb, AsDevice.PlatForm p) {
        cb.removeAllItems();
        List<AsDevice> list = DeviceManagerService.getInstance().getState().queryAllDevice().values().stream()
                .filter(d -> d.getPlatForm() == p).collect(Collectors.toList());
        for (AsDevice d : list) cb.addItem(new AsDeviceWrapper(d));
    }

    public void setSettingsChangeListener(Runnable listener) { this.settingsChangeListener = listener; }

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
        String getDisplayText() { return device.getName() + " (" + device.getIp() + ")"; }
    }
}