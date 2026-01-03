package com.aojoy.ascript.template;

import com.aojoy.ascript.panel.As3ProjectSettingsPanel;
import com.aojoy.ascript.run.MyPostStartupActivity;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.WriteAction;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.projectRoots.Sdk;
import com.intellij.openapi.vfs.VirtualFile;
import com.jetbrains.python.Result;
import com.jetbrains.python.errorProcessing.PyError;
import com.jetbrains.python.newProjectWizard.PyV3ProjectTypeSpecificSettings;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class AsSetting implements PyV3ProjectTypeSpecificSettings {

    public As3ProjectSettingsPanel.ProjectConfiguration config;

    @Override
    public @Nullable Object generateProject(
            @NotNull Module module,
            @NotNull VirtualFile virtualFile,
            @NotNull Sdk sdk,
            @NotNull Continuation<? super Result<Unit, ? extends PyError>> continuation) {

        Project project = module.getProject();

        // 使用同步进度条执行耗时操作
        ProgressManager.getInstance().runProcessWithProgressSynchronously(() -> {
            ProgressIndicator indicator = ProgressManager.getInstance().getProgressIndicator();
            indicator.setText("正在初始化项目环境...");
            indicator.setIndeterminate(true);

            try {
                if (config != null && config.device != null) {
                    Thread.sleep(2000);
                    // 1. 调用远程或本地接口创建项目文件
                    com.aojoy.ascript.http.Result createRes = config.device.createProject(virtualFile);

                    if (createRes != null) {
                        // 2. 同步项目状态
                        config.device.syncProject(virtualFile, null);

                        // 3. 刷新文件系统，确保 IDE 看到新文件
                        virtualFile.refresh(false, true);

                        // 4. 在 UI 线程创建运行配置
                        ApplicationManager.getApplication().invokeLater(() -> {
                            WriteAction.run(() -> {
                                MyPostStartupActivity.createRunConfiguration(project, config.device);
                            });
                        }, project.getDisposed());
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
                // 注意：由于是在 runProcessWithProgressSynchronously 内部，
                // 如果需要把错误传出去，可以抛出 RuntimeException 或记录日志
            }
        }, "创建工程", true, project);

        // 返回成功状态给 IDE 协程框架
        // 在 Java 中，这是 Result<Unit, PyError> 的正确返回方式
        return Result.Companion.success(Unit.INSTANCE);
    }
}