package com.aojoy.ascript.run;

import com.aojoy.ascript.devices.AsDevice;
import com.aojoy.ascript.panel.MyProjectSettingsPanel;
import com.intellij.ide.ActivityTracker;
import com.intellij.openapi.options.SettingsEditor;
import com.intellij.openapi.ui.Messages;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
// ⚡️ 强行加上这一行导入，即使它们在同一个包
import com.aojoy.ascript.run.MyScriptRunConfiguration;

public class MyScriptSettingsEditor extends SettingsEditor<MyScriptRunConfiguration> {
    private MyProjectSettingsPanel myPanel;

    @Override
    protected void resetEditorFrom(@NotNull MyScriptRunConfiguration s) {
        // 当用户打开配置界面时，根据保存的数据设置 UI 状态
        AsDevice device = s.getSelectedDevice();
        if (device != null) {
            // 这里你可能需要给 MyProjectSettingsPanel 增加一个 selectDevice(AsDevice) 方法
            // 逻辑：判断 platform，切换 tab，设置 combobox 选中项
            myPanel.selectDeviceInUI(device);


        }
    }

    @Override
    protected void applyEditorTo(@NotNull MyScriptRunConfiguration s) {
        // 当用户点击 OK 或 Apply 时，将 UI 上的选择保存回对象
        MyProjectSettingsPanel.ProjectConfiguration config = myPanel.getProjectConfiguration();
        s.setSelectedDevice(config.device);
    }

    @NotNull
    @Override
    protected JComponent createEditor() {
        myPanel = new MyProjectSettingsPanel();
        return myPanel;
    }
}
