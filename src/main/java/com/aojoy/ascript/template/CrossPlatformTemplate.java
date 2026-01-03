package com.aojoy.ascript.template;

import com.aojoy.ascript.http.Result;
import com.aojoy.ascript.panel.MyProjectSettingsPanel;
import com.aojoy.ascript.peer.CrossPlatformProjectGeneratorPeer;
import com.aojoy.ascript.run.MyPostStartupActivity;
import com.aojoy.ascript.utils.AScriptIcons;
import com.intellij.facet.ui.ValidationResult;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.WriteAction;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.NlsContexts.Label;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.platform.DirectoryProjectGenerator;
import com.intellij.platform.ProjectGeneratorPeer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;

public class CrossPlatformTemplate implements DirectoryProjectGenerator<MyProjectSettingsPanel.ProjectConfiguration> {

    // 1. 【重要修复】删除了 myPeer 字段，禁止缓存 Peer
    // private CrossPlatformProjectGeneratorPeer myPeer;

    @Override
    public @Label @NotNull String getName() {
        return "AScript";
    }

    @Override
    public @Nullable Icon getLogo() {
        return AScriptIcons.PROJECT_LOGO;
    }

    @Override
    public void generateProject(@NotNull Project project, @NotNull VirtualFile rootDir,
                                @NotNull MyProjectSettingsPanel.ProjectConfiguration projectData, @NotNull Module module) {
        ProgressManager.getInstance().runProcessWithProgressSynchronously(() -> {
            ProgressIndicator indicator = ProgressManager.getInstance().getProgressIndicator();
            indicator.setText("正在初始化项目环境...");
            indicator.setIndeterminate(true);

            try {
                if (projectData.device != null) {
                    Result createRes = projectData.device.createProject(rootDir);
                    if (createRes != null) {
                        projectData.device.syncProject(rootDir, null);
                        rootDir.refresh(false, true);

                        ApplicationManager.getApplication().invokeLater(() -> {
                            WriteAction.run(() -> {
                                MyPostStartupActivity.createRunConfiguration(project, projectData.device);
                            });
                        }, project.getDisposed());
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }, "创建工程", true, project);
    }

    @Override
    public @NotNull ProjectGeneratorPeer<MyProjectSettingsPanel.ProjectConfiguration> createPeer() {
        // 2. 【重要修复】每次必须返回全新的实例
        // 这样 IDE 打开向导时，才能把最新的 Validation 监听器注册进去
        return new CrossPlatformProjectGeneratorPeer();
    }

    @Override
    public @NotNull ValidationResult validate(@NotNull String s) {
        return ValidationResult.OK;
    }
}