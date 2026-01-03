package com.aojoy.ascript.adb;

import com.aojoy.ascript.devices.AndroidAdbDevice;
import com.aojoy.ascript.devices.AsDevice;
import com.intellij.openapi.application.PathManager;
import com.intellij.openapi.util.SystemInfo;
import org.jetbrains.annotations.NotNull;

import java.io.*;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;

public class AdbManager {
    // 插件的工作目录，存放解压后的 ADB
    private static final File WORK_DIR = new File(System.getProperty("user.home"), ".my_pycharm_adb_plugin");
    private static String adbPath = "";

    /**
     * 初始化 ADB 环境
     * @return 是否初始化成功
     */
    public static boolean init() {
        if (!WORK_DIR.exists()) {
            WORK_DIR.mkdirs();
        }

        String osDir = SystemInfo.isWindows ? "win" : "mac";
        String adbName = SystemInfo.isWindows ? "adb.exe" : "adb";
        File targetAdb = new File(WORK_DIR, adbName);

        try {
            // 需要提取的文件清单
            List<String> filesToExtract = new ArrayList<>();
            if (SystemInfo.isWindows) {
                filesToExtract.add("adb.exe");
                filesToExtract.add("AdbWinApi.dll");
                filesToExtract.add("AdbWinUsbApi.dll");
            } else {
                filesToExtract.add("adb");
            }

            for (String fileName : filesToExtract) {
                // 从 resources/bin/win/ 或 resources/bin/mac/ 读取
                String resourcePath = "/bin/" + osDir + "/" + fileName;
                try (InputStream is = AdbManager.class.getResourceAsStream(resourcePath)) {
                    if (is == null) return false;

                    File targetFile = new File(WORK_DIR, fileName);
                    Files.copy(is, targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            }

            // 关键：给 Mac 版 ADB 赋予可执行权限
            if (!SystemInfo.isWindows) {
                targetAdb.setExecutable(true);
            }

            adbPath = targetAdb.getAbsolutePath();

            // 验证是否能运行
            Process process = new ProcessBuilder(adbPath, "version").start();
            return process.waitFor() == 0;

        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * 获取连接的设备列表
     */
    @NotNull
    public static List<AsDevice> scanDevices() {
        List<AsDevice> deviceList = new ArrayList<>();
        if (adbPath.isEmpty() && !init()) return deviceList;

        try {
            Process process = new ProcessBuilder(adbPath, "devices").start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                reader.readLine(); // Skip "List of devices attached"
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (!line.isEmpty() && line.contains("\t")) {
                        String[] parts = line.split("\t");
                        String serial = parts[0];
                        String status = parts[1];

                        // 只添加在线状态的设备
                        if ("device".equalsIgnoreCase(status)) {
                            deviceList.add(new AndroidAdbDevice(serial, status));
                        }
                    }
                }
            }
            process.waitFor();
        } catch (Exception e) {
            e.printStackTrace();
        }
        return deviceList;
    }

    public static boolean executeForward(String serial, int localPort, int remotePort) {
        try {
            // adb -s [序列号] forward tcp:[本机端口] tcp:[手机端口]
            Process process = new ProcessBuilder(
                    adbPath, "-s", serial, "forward",
                    "tcp:" + localPort, "tcp:" + remotePort
            ).start();
            return process.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 验证某个本地端口是否还在映射列表中
     */
    public static boolean isForwardValid(String serial, int localPort) {
        if (adbPath.isEmpty()) return false;
        try {
            Process process = new ProcessBuilder(adbPath, "forward", "--list").start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                String target = "tcp:" + localPort;
                while ((line = reader.readLine()) != null) {
                    // 每一行的格式通常是: [serial] tcp:[localPort] tcp:[remotePort]
                    if (line.contains(serial) && line.contains(target)) {
                        return true;
                    }
                }
            }
        } catch (Exception e) {
            return false;
        }
        return false;
    }

    /**
     * 获取存放二进制工具（adb, scrcpy等）的本地目录
     * 路径示例: {IDE_SYSTEM_PATH}/ascript_bin
     */
    public static File getBinDir() {
        // PathManager.getSystemPath() 获取的是 IDE 的系统缓存目录
        // 这样可以确保在 Windows/Mac 上都有写入权限，且不会被 IDE 升级覆盖
        File binDir = new File(Paths.get(PathManager.getSystemPath(), "ascript_bin").toString());

        if (!binDir.exists()) {
            binDir.mkdirs();
        }
        return binDir;
    }

    /**
     * 获取 ADB 的绝对路径
     */
    public static String getAdbPath() {
        String exeName = com.intellij.openapi.util.SystemInfo.isWindows ? "adb.exe" : "adb";
        return new File(getBinDir(), exeName).getAbsolutePath();
    }

    /**
     * 获取 Scrcpy 的绝对路径
     */
    public static String getScrcpyPath() {
        String exeName = com.intellij.openapi.util.SystemInfo.isWindows ? "scrcpy.exe" : "scrcpy";
        return new File(getBinDir(), exeName).getAbsolutePath();
    }
}