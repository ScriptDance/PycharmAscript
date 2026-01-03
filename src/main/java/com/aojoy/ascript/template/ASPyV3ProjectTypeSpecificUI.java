package com.aojoy.ascript.template;

import com.aojoy.ascript.panel.As3DeviceChooseLinePannel;
import com.aojoy.ascript.utils.AScriptIcons;
import com.intellij.ide.ActivityTracker;
import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import com.intellij.ui.dsl.builder.AlignX;
import com.intellij.ui.dsl.builder.Panel;
import com.intellij.ui.dsl.builder.Row;
import com.intellij.ui.dsl.builder.SegmentedButton;
import com.jetbrains.python.newProjectWizard.PyV3ProjectTypeSpecificUI;
import com.jetbrains.python.newProjectWizard.projectPath.ProjectPathProvider;
import kotlin.Unit;
import kotlin.jvm.functions.Function3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.awt.*;
import java.util.Arrays;
import java.util.List;

public class ASPyV3ProjectTypeSpecificUI implements PyV3ProjectTypeSpecificUI<AsSetting> {

    @Override
    public void configureUpperPanel(@NotNull AsSetting settings, @NotNull Row checkBoxRow, @NotNull Panel belowCheckBoxes) {
        As3DeviceChooseLinePannel myPanel = new As3DeviceChooseLinePannel();
        final Row[] deviceRowRef = new Row[1];
        final SegmentedButton<String>[] sbRef = new SegmentedButton[1];

        belowCheckBoxes.row("目标平台:", row -> {
            List<String> platforms = Arrays.asList("Android", "iOS", "Windows");

            SegmentedButton<String> sb = row.segmentedButton(platforms, (presentation, item) -> {
                if ("Android".equals(item)) presentation.setIcon(AScriptIcons.DEVICE_ANDROID);
                else if ("iOS".equals(item)) presentation.setIcon(AScriptIcons.DEVICE_IOS);
                else if ("Windows".equals(item)) presentation.setIcon(AScriptIcons.DEVICE_WINDOWS);

                presentation.setText("\u2004" + item + "\u2004");
                return Unit.INSTANCE;
            });
            sbRef[0] = sb;

            JComponent sbComponent = sb.getComponent();

            sb.whenItemSelected(null, (platform) -> {
                myPanel.updatePlatform(platform);
                settings.config = myPanel.getProjectConfiguration();

                if (deviceRowRef[0] != null) {
                    deviceRowRef[0].visible(!"Windows".equalsIgnoreCase(platform));
                }

                triggerWizardValidation(sbComponent);
                return Unit.INSTANCE;
            });

            sb.setSelectedItem("Android");
            return Unit.INSTANCE;
        });

        deviceRowRef[0] = belowCheckBoxes.row("调试设备:", row -> {
            row.cell(myPanel).align(AlignX.FILL);
            return Unit.INSTANCE;
        });

        // 核心修改：处理来自面板内部的平台切换请求
        myPanel.setPlatformRequestChangeListener((targetPlatform) -> {
            if (sbRef[0] != null) {
                // 这会触发 sb.whenItemSelected，进而调用 myPanel.updatePlatform
                sbRef[0].setSelectedItem(targetPlatform);
            }
        });

        myPanel.setSettingsChangeListener(() -> {
            settings.config = myPanel.getProjectConfiguration();
            triggerWizardValidation(myPanel);
        });
    }

    private void triggerWizardValidation(JComponent anchor) {
        SwingUtilities.invokeLater(() -> {
            Window window = SwingUtilities.getWindowAncestor(anchor);
            if (window == null) return;

            JTextField locationField = findLocationTextFieldByClass(window);

            if (locationField != null) {
                String currentText = locationField.getText();
                locationField.setText(currentText + " ");
                locationField.setText(currentText);
            }
            ActivityTracker.getInstance().inc();
        });
    }

    private JTextField findLocationTextFieldByClass(Container container) {
        for (Component c : container.getComponents()) {
            if (c instanceof TextFieldWithBrowseButton) {
                return ((TextFieldWithBrowseButton) c).getTextField();
            }
            if (c instanceof JTextField) {
                return (JTextField) c;
            }
            if (c instanceof Container) {
                JTextField res = findLocationTextFieldByClass((Container) c);
                if (res != null) return res;
            }
        }
        return null;
    }

    @Nullable
    @Override
    public Function3<Panel, AsSetting, ProjectPathProvider, Unit> getAdvancedSettings() {
        return null;
    }
}