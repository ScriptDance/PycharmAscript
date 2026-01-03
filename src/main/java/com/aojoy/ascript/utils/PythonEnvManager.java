package com.aojoy.ascript.utils;

import com.intellij.notification.*;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.options.ShowSettingsUtil;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.projectRoots.Sdk;
import com.intellij.openapi.roots.ProjectRootManager;
import com.jetbrains.python.packaging.PyPackage;
import com.jetbrains.python.packaging.PyPackageManager;
import com.jetbrains.python.packaging.PyRequirement;
import com.jetbrains.python.packaging.PyRequirementParser;
import com.jetbrains.python.sdk.PythonSdkType;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.List;

public class PythonEnvManager {
    private static final Logger LOG = Logger.getInstance(PythonEnvManager.class);

    private static NotificationGroup getNotificationGroup() {
        return NotificationGroupManager.getInstance().getNotificationGroup("As Notification Group");
    }

    private static void showNotification(Project project, String title, String content,
                                         NotificationType type, AnAction action) {
        Notification notification = getNotificationGroup().createNotification(title, content, type);
        if (action != null) {
            notification.addAction(action);
        }
        notification.notify(project);
    }

    /**
     * 检查并安装（带进度条的任务）
     */
    public static void checkAndInstall(@NotNull Project project, @NotNull Sdk sdk, @NotNull String libraryName) {
        ProgressManager.getInstance().run(new Task.Backgroundable(project, "正在检查 Python 环境") {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                if (!isPackageInstalled(sdk, libraryName)) {
                    indicator.setText("正在安装依赖: " + libraryName);
                    installPackageSync(sdk, libraryName);
                }
            }
        });
    }

    /**
     * 核心逻辑：判断包是否已安装 (使用 Public API)
     */
    private static boolean isPackageInstalled(@NotNull Sdk sdk, String libraryName) {
        PyPackageManager manager = PyPackageManager.getInstance(sdk);
        List<PyPackage> packages = manager.getPackages();
        if (packages == null) {
            try {
                packages = manager.refreshAndGetPackages(false);
            } catch (Exception e) {
                return false;
            }
        }

        String target = libraryName.replace("_", "-").toLowerCase();
        for (PyPackage pkg : packages) {
            if (pkg.getName().replace("_", "-").toLowerCase().equals(target)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 核心逻辑：同步安装包 (使用 Public API)
     */
    /**
     * 核心逻辑：同步安装包 (修正版)
     */
    /**
     * 核心逻辑：使用静态方法解析并安装
     */
    private static void installPackageSync(@NotNull Sdk sdk, String libraryName) {
        PyPackageManager manager = PyPackageManager.getInstance(sdk);
        try {
            // 1. 直接调用静态方法 fromLine (根据你贴出的源码第 67 行)
            PyRequirement requirement = PyRequirementParser.fromLine(libraryName);

            if (requirement != null) {
                // 2. 构造 List 并安装
                List<PyRequirement> requirements = Collections.singletonList(requirement);
                manager.install(requirements, Collections.emptyList());

                // 3. 刷新包列表，让 IDE 能够检测到新安装的库
                manager.refreshAndGetPackages(true);
            } else {
                LOG.error("无法解析包名: " + libraryName);
            }
        } catch (Exception e) {
            LOG.error("安装依赖失败: " + libraryName, e);
        }
    }

    public static void checkAndInstallLibrary(@NotNull Project project, @NotNull String libraryName) {
        Sdk sdk = ProjectRootManager.getInstance(project).getProjectSdk();

        if (sdk == null || !(sdk.getSdkType() instanceof PythonSdkType)) {
            showNotification(project, "Python 环境缺失",
                    "未检测到有效的 Python 解释器，请先配置。",
                    NotificationType.WARNING,
                    new AnAction("立即配置") {
                        @Override
                        public void actionPerformed(@NotNull AnActionEvent e) {
                            ShowSettingsUtil.getInstance().showSettingsDialog(project,
                                    "com.jetbrains.python.configuration.PyActiveSdkModuleConfigurable");
                        }
                    });
            return;
        }

        // 异步检查逻辑
        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            if (!isPackageInstalled(sdk, libraryName)) {
                showNotification(project, "缺失依赖库",
                        "检测到所需的库 [" + libraryName + "] 未安装。",
                        NotificationType.INFORMATION,
                        new AnAction("立即安装") {
                            @Override
                            public void actionPerformed(@NotNull AnActionEvent e) {
                                Notification.get(e).expire();
                                ProgressManager.getInstance().run(new Task.Backgroundable(project, "正在安装 " + libraryName) {
                                    @Override
                                    public void run(@NotNull ProgressIndicator indicator) {
                                        indicator.setIndeterminate(true);
                                        installPackageSync(sdk, libraryName);
                                        showNotification(project, "安装成功", libraryName + " 已就绪", NotificationType.INFORMATION, null);
                                    }
                                });
                            }
                        });
            }
        });
    }
}