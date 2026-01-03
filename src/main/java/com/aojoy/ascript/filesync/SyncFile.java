package com.aojoy.ascript.filesync;

import com.intellij.openapi.application.WriteAction;
import com.intellij.openapi.vfs.VirtualFile;
import java.io.IOException;

public class SyncFile {
    public enum SyncSign { Same, Pull, Push }

    private final SyncSign sign;
    private VirtualFile localFile;     // 本地文件对象
    private final DeviceFile deviceFile; // 远程文件对象
    private final String relativePath;   // 相对路径
    private final VirtualFile localRoot; // 项目根路径

    public SyncFile(SyncSign sign, VirtualFile localFile, DeviceFile deviceFile, String relativePath, VirtualFile localRoot) {
        this.sign = sign;
        this.localFile = localFile;
        this.deviceFile = deviceFile;
        this.relativePath = relativePath;
        this.localRoot = localRoot;
    }

    public VirtualFile getLocalFile() {
        return localFile;
    }

    public DeviceFile getDeviceFile() {
        return deviceFile;
    }

    public VirtualFile getLocalRoot() {
        return localRoot;
    }

    /**
     * 执行具体的同步操作
     */
    public void sync() throws IOException {
        if (sign == SyncSign.Same) return;

        if (sign == SyncSign.Pull) {
            // 1. 从远程获取字节流 (你需要实现这个网络请求)
            byte[] remoteContent = downloadFromDevice(deviceFile.getPath());

            // 2. 写入本地文件
            WriteAction.runAndWait(() -> {
                // 写入内容，并强制将本地时间戳设为与远程一致，防止下次比对失效
                localFile.setBinaryContent(remoteContent, -1, (long)deviceFile.getLastModified());
            });

        } else if (sign == SyncSign.Push) {
            // 将本地 localFile 上传到远程 deviceFile.getPath()
            uploadToDevice(localFile, relativePath);
        }
    }

    private byte[] downloadFromDevice(String remotePath) {
        // TODO: 调用你的 ApiService 获取文件二进制数据
        return new byte[0];
    }

    private void uploadToDevice(VirtualFile file, String relPath) {
        // TODO: 调用你的 ApiService 上传文件
    }

    public SyncSign getSign() { return sign; }
    public String getRelativePath() { return relativePath; }

    // 在 SyncFile 类中添加
    public boolean isDirectory() {
        if (localFile != null) {
            return localFile.isDirectory();
        }
        if (deviceFile != null) {
            return !deviceFile.isFile();
        }
        return false;
    }
}