package com.aojoy.ascript.run;

import com.aojoy.ascript.devices.AsDevice;
import com.aojoy.ascript.panel.MyProjectSettingsPanel;
import com.aojoy.ascript.stroge.DeviceManagerService;
import com.aojoy.ascript.utils.AScriptIcons;
import com.intellij.execution.Executor;
import com.intellij.execution.configurations.*;
import com.intellij.execution.runners.ExecutionEnvironment;
import com.intellij.icons.AllIcons; // 也可以用你自己的图标
import com.intellij.openapi.options.SettingsEditor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.InvalidDataException;
import org.jdom.Element;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.io.IOException;

// 1. 定义类型 (在 Run Configuration 列表中显示的那个分类)
public class MyScriptConfigurationType implements ConfigurationType {
    public static final String ID = "ascript_project_config";

    @Override
    public @NotNull String getDisplayName() { return "AScript Project"; }

    @Override
    public String getConfigurationTypeDescription() { return "运行AScript项目"; }

    @Override
    public Icon getIcon() { return AScriptIcons.PROJECT_LOGO; } // 建议换成你的插件图标

    @Override
    public @NotNull String getId() { return ID; }

    @Override
    public ConfigurationFactory[] getConfigurationFactories() {
        return new ConfigurationFactory[]{new MyScriptConfigurationFactory(this)};
    }
}

// 2. 定义工厂 (用于生产 Configuration 实例)
class MyScriptConfigurationFactory extends ConfigurationFactory {
    protected MyScriptConfigurationFactory(@NotNull ConfigurationType type) {
        super(type);
    }

    @Override
    public Icon getIcon(@NotNull RunConfiguration configuration) {
        return configuration.getIcon();
    }

    @Override
    public @NotNull String getId() { return "AScriptFactory"; }

    @Override
    public @NotNull RunConfiguration createTemplateConfiguration(@NotNull Project project) {
        return new MyScriptRunConfiguration(project, this, "AScript");
    }
}

