package com.aojoy.ascript.utils;

import com.intellij.openapi.util.SystemInfo;
import com.intellij.util.system.CpuArch;

public class ArchUtils {

    public static String getArchTag() {
        if (SystemInfo.isWindows) {
            // CpuArch 是目前 IntelliJ 推荐的判断方式
            return CpuArch.isIntel64() || CpuArch.isArm64() ? "win64" : "win32";
        } else if (SystemInfo.isMac) {
            // Mac 平台区分 Intel 芯片和 Apple Silicon (M1/M2/M3)
            return CpuArch.isArm64() ? "mac_arm" : "mac_x64";
        }
        return "unknown";
    }
}