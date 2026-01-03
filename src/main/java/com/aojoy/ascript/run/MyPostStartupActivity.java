package com.aojoy.ascript.run;

import com.aojoy.ascript.devices.AsDevice;
import com.aojoy.ascript.utils.AsR;
import com.aojoy.ascript.utils.PythonEnvManager;
import com.intellij.execution.RunManager;
import com.intellij.execution.RunnerAndConfigurationSettings;
import com.intellij.execution.configurations.ConfigurationFactory;
import com.intellij.execution.configurations.ConfigurationType;
import com.intellij.execution.configurations.ConfigurationTypeUtil;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.application.WriteAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.project.ProjectUtil;
import com.intellij.openapi.startup.ProjectActivity;
import com.intellij.openapi.vfs.VirtualFile;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class MyPostStartupActivity implements ProjectActivity {

    @Nullable
    @Override
    public Object execute(@NotNull Project project, @NotNull Continuation<? super Unit> continuation) {
        if (isMyPluginProject(project)) {
            // ⚡️ 1. 从项目属性中读取暂存的设备 ID
            String deviceId = com.intellij.ide.util.PropertiesComponent.getInstance(project)
                    .getValue("ASCRIPT_SELECTED_DEVICE_ID");

            // ⚡️ 2. 从你的 Service 中找回对应的 AsDevice 对象
            AsDevice device = null;
            if (deviceId != null) {
                device = com.aojoy.ascript.stroge.DeviceManagerService.getInstance()
                        .getState().queryAllDevice().get(deviceId);
            }

            // 为了闭包引用，需要 final
            final AsDevice initialDevice = device;

            ApplicationManager.getApplication().invokeLater(() -> {
                WriteAction.run(() -> {
                    // ⚡️ 3. 传入找到的设备（如果没有找到，initialDevice 为 null，create 逻辑里要处理）
                    createRunConfiguration(project, initialDevice);
                });
            }, project.getDisposed());
        }

        ApplicationManager.getApplication().invokeLater(() -> {
            PythonEnvManager.checkAndInstallLibrary(project,"ascript-tip");
        }, ModalityState.nonModal());

        return Unit.INSTANCE;
    }

    private boolean isMyPluginProject(Project project) {
        VirtualFile baseDir = ProjectUtil.guessProjectDir(project);
        return baseDir != null && baseDir.findChild("build.as") != null;
    }

    public static void createRunConfiguration(Project project, AsDevice initialDevice) {
        RunManager runManager = RunManager.getInstance(project);

        // 检查是否已经存在该类型的配置，避免重复创建
        ConfigurationType type = ConfigurationTypeUtil.findConfigurationType(MyScriptConfigurationType.ID);
        if (type == null || !runManager.getConfigurationSettingsList(type).isEmpty()) return;

        ConfigurationFactory factory = type.getConfigurationFactories()[0];
        RunnerAndConfigurationSettings settings = runManager.createConfiguration(AsR.RUN_PROJECT_PREWORD+initialDevice.getName(), factory);

        // 注入参数
        MyScriptRunConfiguration config = (MyScriptRunConfiguration) settings.getConfiguration();
        config.setSelectedDevice(initialDevice);

        settings.setTemporary(false);
        runManager.addConfiguration(settings);
        runManager.setSelectedConfiguration(settings);
    }
}