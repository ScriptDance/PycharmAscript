package com.aojoy.ascript.action;

import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.fileChooser.FileChooserFactory;
import com.intellij.openapi.fileChooser.FileSaverDescriptor;
import com.intellij.openapi.fileChooser.FileSaverDialog;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileWrapper;
import com.intellij.util.io.HttpRequests;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

public class DownloadWebFileAction extends AnAction {

    private String url;

    public DownloadWebFileAction() {
    }

    public DownloadWebFileAction(@Nullable String text, String url) {
        super(text);
        this.url = url;
    }

    @Override
    public void actionPerformed(@NotNull AnActionEvent e) {
        Project project = e.getProject();
        if (project == null) return;

        final String downloadUrl = this.url;

        // 步骤 1: 异步获取文件名（探测阶段）
        new Task.Backgroundable(project, "正在获取文件信息...") {
            private String fileNameFromServer;

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try {
                    fileNameFromServer = HttpRequests.request(downloadUrl)
                            // 模拟浏览器头，防止后端拦截
                            .userAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                            .tuner(conn -> {
                                conn.setRequestProperty("Accept", "application/octet-stream, */*");
                            })
                            .connect(request -> {
                                HttpURLConnection connection = (HttpURLConnection) request.getConnection();
                                String disposition = connection.getHeaderField("Content-Disposition");

                                // 调试：如果文件名不对，请在 IDE 控制台查看此输出
                                System.out.println("DEBUG - URL: " + downloadUrl);
                                System.out.println("DEBUG - Content-Disposition: " + disposition);

                                return parseContentDisposition(disposition, downloadUrl);
                            });
                } catch (Exception ex) {
                    System.err.println("Failed to fetch header: " + ex.getMessage());
                    fileNameFromServer = guessFileNameFromUrl(downloadUrl);
                }
            }

            @Override
            public void onSuccess() {
                // 步骤 2: 弹出保存对话框
                FileSaverDescriptor descriptor = new FileSaverDescriptor("保存文件", "请选择文件保存路径");
                FileSaverDialog dialog = FileChooserFactory.getInstance().createSaveFileDialog(descriptor, project);

                String basePath = project.getBasePath();
                VirtualFile baseDir = (basePath != null) ? LocalFileSystem.getInstance().findFileByPath(basePath) : null;

                // 使用探测到的文件名
                VirtualFileWrapper fileWrapper = dialog.save(baseDir, fileNameFromServer);

                if (fileWrapper != null) {
                    // 步骤 3: 正式开始下载
                    startDownload(project, downloadUrl, fileWrapper.getFile());
                }
            }
        }.queue();
    }

    /**
     * 高级解析：支持多种标准的 Content-Disposition 格式
     */
    private String parseContentDisposition(String disposition, String url) {
        if (disposition == null || disposition.isEmpty()) {
            return guessFileNameFromUrl(url);
        }

        try {
            // 1. 优先处理 RFC 5987 标准 (filename*=UTF-8''...)
            if (disposition.contains("filename*=")) {
                int start = disposition.indexOf("filename*=") + 10;
                String endPart = disposition.substring(start).split(";")[0].trim();
                if (endPart.toLowerCase().startsWith("utf-8''")) {
                    return URLDecoder.decode(endPart.substring(7), StandardCharsets.UTF_8.name());
                }
            }

            // 2. 处理标准 filename="..." 或 filename=...
            if (disposition.contains("filename=")) {
                int start = disposition.indexOf("filename=") + 9;
                String value = disposition.substring(start).split(";")[0].trim();
                // 去掉引号
                if (value.startsWith("\"") && value.endsWith("\"") && value.length() > 1) {
                    value = value.substring(1, value.length() - 1);
                }
                // 有些后端会给 filename 进行 URL 编码
                return URLDecoder.decode(value, StandardCharsets.UTF_8.name());
            }
        } catch (Exception e) {
            // 解析失败则跳出，使用降级方案
        }

        return guessFileNameFromUrl(url);
    }

    /**
     * 降级方案：从 URL 路径截取
     */
    private String guessFileNameFromUrl(String url) {
        if (url == null) return "downloaded_file";
        String path = url.split("\\?")[0];
        String name = path.substring(path.lastIndexOf("/") + 1);
        return name.isEmpty() ? "downloaded_file" : name;
    }

    /**
     * 后台下载任务
     */
    private void startDownload(Project project, String url, File file) {
        new Task.Backgroundable(project, "下载中: " + file.getName()) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try {
                    indicator.setIndeterminate(false);
                    HttpRequests.request(url)
                            .userAgent("Mozilla/5.0")
                            .saveToFile(file, indicator);

                    showNotification(project, "下载完成", "文件已成功保存到: " + file.getPath(), NotificationType.INFORMATION);
                } catch (IOException e) {
                    showNotification(project, "下载出错", e.getMessage(), NotificationType.ERROR);
                }
            }
        }.queue();
    }

    private void showNotification(Project project, String title, String content, NotificationType type) {
        ApplicationManager.getApplication().invokeLater(() -> {
            NotificationGroupManager.getInstance()
                    .getNotificationGroup("As Notification Group")
                    .createNotification(title, content, type)
                    .notify(project);
        });
    }
}