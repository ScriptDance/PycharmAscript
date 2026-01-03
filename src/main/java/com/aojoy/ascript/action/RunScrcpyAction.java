package com.aojoy.ascript.action;

import com.aojoy.ascript.adb.AdbManager;
import com.aojoy.ascript.devices.AndroidAdbDevice;
import com.aojoy.ascript.devices.AsDevice;
import com.aojoy.ascript.scrcpy.ScrcpyConfig;
import com.aojoy.ascript.utils.ZipUtils;
import com.intellij.execution.configurations.GeneralCommandLine;
import com.intellij.execution.process.OSProcessHandler;
import com.intellij.execution.process.ProcessAdapter;
import com.intellij.execution.process.ProcessEvent;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.util.Key;
import com.intellij.openapi.util.NlsActions;
import com.intellij.openapi.util.SystemInfo;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;

public class RunScrcpyAction extends AnAction {
    private static final Logger LOG = Logger.getInstance(RunScrcpyAction.class);
    private final AsDevice device;

    public RunScrcpyAction(@Nullable @NlsActions.ActionText String text, AsDevice device) {
        super(text);
        this.device = device;
    }

    @Override
    public void update(@NotNull AnActionEvent e) {
        // 判断是否为 ADB 模式
        boolean isAdb = device.getConnectionMode() == AsDevice.ConnectionMode.ADB;

        // 设置是否可用 (Enabled 会控制是否置灰)
        e.getPresentation().setEnabled(isAdb);

        // 可选：如果不满足条件，可以修改 Tooltip 提示用户原因
        if (!isAdb) {
            e.getPresentation().setDescription("仅在 ADB 连接模式下支持投屏");
        }
    }

    @Override
    public void actionPerformed(@NotNull AnActionEvent e) {
        String serial = device.getIp();
        File binDir = AdbManager.getBinDir();

        // 尝试寻找可执行文件
        File scrcpyExe = findExecutable(binDir, ScrcpyConfig.getExecutableName());

        if (scrcpyExe != null && scrcpyExe.exists()) {
            launchScrcpy(serial, scrcpyExe);
        } else {
            startDownloadTask(e, serial);
        }
    }

    private void startDownloadTask(AnActionEvent e, String serial) {
        String url = ScrcpyConfig.getDownloadUrl();
        if (url == null) {
            Messages.showErrorDialog("暂不支持该系统架构", "错误");
            return;
        }

        ProgressManager.getInstance().run(new Task.Backgroundable(e.getProject(), "准备投屏组件...", false) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try {
                    File binDir = AdbManager.getBinDir();
                    if (!binDir.exists()) binDir.mkdirs();

                    File zipFile = new File(binDir, "scrcpy_package.zip");

                    indicator.setText("正在下载组件...");
                    downloadFile(url, zipFile, indicator);

                    indicator.setText("正在解压...");
                    ZipUtils.unzip(zipFile, binDir);
                    zipFile.delete();

                    // Mac 核心修复：解压后立即强制刷新权限，否则 Java 引擎可能探测不到文件
                    if (SystemInfo.isMac) {
                        indicator.setText("配置执行权限...");
                        fixMacPermissions(binDir);
                    }

                    // 下载后再次递归寻找
                    File scrcpyExe = findExecutable(binDir, ScrcpyConfig.getExecutableName());

                    if (scrcpyExe == null) {
                        throw new IOException("解压成功但在目录下未找到执行文件: " + ScrcpyConfig.getExecutableName());
                    }

                    ApplicationManager.getApplication().invokeLater(() -> launchScrcpy(serial, scrcpyExe));
                } catch (Exception ex) {
                    LOG.error(ex);
                    ApplicationManager.getApplication().invokeLater(() ->
                            Messages.showErrorDialog("组件初始化失败: " + ex.getMessage(), "错误"));
                }
            }
        });
    }

    /**
     * 深度优先递归寻找可执行文件
     */
    private File findExecutable(File dir, String name) {
        if (!dir.exists() || !dir.isDirectory()) return null;

        // 1. 直接检查当前目录
        File file = new File(dir, name);
        if (file.exists() && !file.isDirectory()) {
            return file;
        }

        // 2. 遍历子目录
        File[] subs = dir.listFiles();
        if (subs != null) {
            for (File sub : subs) {
                if (sub.isDirectory()) {
                    // 过滤 Mac 系统生成的干扰目录
                    if (sub.getName().equals("__MACOSX") || sub.getName().equals(".DS_Store")) continue;

                    File found = findExecutable(sub, name);
                    if (found != null) return found;
                }
            }
        }
        return null;
    }

    private void downloadFile(String urlStr, File target, ProgressIndicator indicator) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(10000);
        int length = conn.getContentLength();
        try (InputStream in = new BufferedInputStream(conn.getInputStream());
             OutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[8192];
            int count;
            long total = 0;
            while ((count = in.read(buffer)) != -1) {
                total += count;
                if (length > 0) indicator.setFraction((double) total / length);
                out.write(buffer, 0, count);
            }
        }
    }

    private void fixMacPermissions(File dir) {
        try {
            // 给整个 binDir 递归赋权，并移除 Mac 的隔离属性
            String path = dir.getAbsolutePath();
            String[] cmds = {"/bin/sh", "-c", "chmod -R 755 " + path + " && xattr -rd com.apple.quarantine " + path + " 2>/dev/null"};
            Process p = Runtime.getRuntime().exec(cmds);
            p.waitFor();
        } catch (Exception e) {
            LOG.warn("Mac 权限修复失败: " + e.getMessage());
        }
    }

    private void launchScrcpy(String serial, File scrcpyExe) {
        try {
            File binDir = scrcpyExe.getParentFile();

            // 自动定位 ADB：优先找 scrcpy 同级目录，找不到则回退 AdbManager
            String adbName = SystemInfo.isWindows ? "adb.exe" : "adb";
            File localAdb = new File(binDir, adbName);
            String adbPath = localAdb.exists() ? localAdb.getAbsolutePath() : AdbManager.getAdbPath();

            GeneralCommandLine cmd = new GeneralCommandLine(scrcpyExe.getAbsolutePath());
            cmd.withWorkDirectory(binDir);
            cmd.withEnvironment("ADB", adbPath);

            cmd.addParameters("-s", serial);
            cmd.addParameters("--window-title", "AScript Mirror: " + serial);
            cmd.addParameters("--always-on-top");

            OSProcessHandler handler = new OSProcessHandler(cmd);
            handler.addProcessListener(new ProcessAdapter() {
                @Override
                public void onTextAvailable(@NotNull ProcessEvent event, @NotNull Key outputType) {
                    System.out.print("[Scrcpy] " + event.getText());
                }

                @Override
                public void processTerminated(@NotNull ProcessEvent event) {
                    LOG.info("Scrcpy 进程退出，退出码: " + event.getExitCode());
                }
            });

            handler.startNotify();
        } catch (Exception ex) {
            Messages.showErrorDialog("启动失败: " + ex.getMessage(), "错误");
        }
    }
}