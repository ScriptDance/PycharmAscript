package com.aojoy.ascript.run;

import com.aojoy.ascript.action.ToolAction;
import com.aojoy.ascript.devices.AsDevice;
import com.aojoy.ascript.http.Result;
import com.intellij.execution.ExecutionException;
import com.intellij.execution.configurations.CommandLineState;
import com.intellij.execution.process.ProcessHandler;
import com.intellij.execution.process.ProcessOutputTypes;
import com.intellij.execution.runners.ExecutionEnvironment;
import com.intellij.notification.*;
import com.intellij.openapi.actionSystem.*;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;

public class MyScriptRunState extends CommandLineState {

    protected MyScriptRunState(ExecutionEnvironment environment) {
        super(environment);
    }

    @NotNull
    @Override
    protected ProcessHandler startProcess() throws ExecutionException {
        MyScriptRunConfiguration config = (MyScriptRunConfiguration) getEnvironment().getRunProfile();
        Project project =  getEnvironment().getProject();
        AsDevice device = config.getSelectedDevice();
        if (device == null) throw new ExecutionException("未找到选定的设备");

        MyWebSocketProcessHandler handler = new MyWebSocketProcessHandler(project,device);

        com.intellij.openapi.application.ApplicationManager.getApplication().executeOnPooledThread(() -> {
            try {
                VirtualFile baseDir = com.intellij.openapi.project.ProjectUtil.guessProjectDir(getEnvironment().getProject());
                if (baseDir != null) {
                    device.syncProject(baseDir,handler);
                }

                Result res = device.runProject(baseDir);
                if(res.getCode()!=1){
                    NotificationGroup group = NotificationGroupManager.getInstance()
                            .getNotificationGroup("As Notification Group");

                    // 2. 创建通知内容
                    Notification notification = group.createNotification(
                            "启动失败",
                            res.getMessage(),
                            NotificationType.ERROR
                    );

                    // 4. 显示通知
                    notification.notify(project);

                    handler.notifyTextAvailable("启动失败: " + res.getMessage() + "\n", ProcessOutputTypes.STDERR);
                    handler.destroyProcess(); // 触发停止
                }
            } catch (Exception e) {
                handler.notifyTextAvailable("启动失败: " + e.getMessage() + "\n", ProcessOutputTypes.STDERR);
                handler.destroyProcess(); // 触发停止
            }
        });

        return handler;
    }
}