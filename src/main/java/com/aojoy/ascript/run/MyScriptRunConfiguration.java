package com.aojoy.ascript.run;

import com.aojoy.ascript.devices.AsDevice;
import com.aojoy.ascript.stroge.DeviceManagerService;
import com.aojoy.ascript.utils.AScriptIcons;
import com.aojoy.ascript.utils.AsR;
import com.intellij.execution.Executor;
import com.intellij.execution.configurations.*;
import com.intellij.execution.runners.ExecutionEnvironment;
import com.intellij.openapi.options.SettingsEditor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.InvalidDataException;
import org.jdom.Element;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;

// 3. 定义配置实体 (连接 State 和 Type)
public class MyScriptRunConfiguration extends RunConfigurationBase<MyScriptRunConfiguration> {
    private AsDevice selectedDevice;

    @Override
    public @Nullable Icon getIcon() {
        if(selectedDevice==null){
            return super.getIcon();
        }

        return switch (selectedDevice.getPlatForm()) {
            case Android -> AScriptIcons.DEVICE_ANDROID;
            case Ios -> AScriptIcons.DEVICE_IOS;
            case Windows -> AScriptIcons.DEVICE_WINDOWS;
            default -> super.getIcon();
        };


    }

    protected MyScriptRunConfiguration(@NotNull Project project, @NotNull ConfigurationFactory factory, @Nullable String name) {
        super(project, factory, name);
    }

    public AsDevice getSelectedDevice() { return selectedDevice; }
    public void setSelectedDevice(AsDevice device) { this.selectedDevice = device; }

    @Override
    public void writeExternal(@NotNull Element element) {
        super.writeExternal(element);
        if (selectedDevice != null) {
            element.setAttribute("deviceId", selectedDevice.getId());
            this.setName(AsR.RUN_PROJECT_PREWORD +selectedDevice.getName());
        }
    }

    @Override
    public void readExternal(@NotNull Element element) throws InvalidDataException {
        super.readExternal(element);
        String deviceId = element.getAttributeValue("deviceId");
        if (deviceId != null) {
            // 从你的全局服务中找回设备实例，确保多态性（如 AndroidDevice）
            this.selectedDevice = DeviceManagerService.getInstance().getState().queryAllDevice().get(deviceId);
        }
    }

    @Override
    public @NotNull SettingsEditor<? extends RunConfiguration> getConfigurationEditor() {
        // 这里返回你之前写的包含 MyProjectSettingsPanel 的 Editor
        return new MyScriptSettingsEditor();
    }

    @Override
    public void checkConfiguration() throws RuntimeConfigurationException {
        if (selectedDevice == null) {
            throw new RuntimeConfigurationError("请先在运行配置中选择一个调试设备");
        }
    }

    @Nullable
    @Override
    public RunProfileState getState(@NotNull Executor executor, @NotNull ExecutionEnvironment environment) {
        return new MyScriptRunState(environment);
    }
}
