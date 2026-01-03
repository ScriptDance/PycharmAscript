package com.aojoy.ascript.scrcpy;

import com.aojoy.ascript.utils.ArchUtils;
import com.intellij.openapi.util.SystemInfo;
import java.util.HashMap;
import java.util.Map;

public class ScrcpyConfig {
    private static final Map<String, String> URLS = new HashMap<>() {{
        put("win64", "https://airscript.oss-cn-hangzhou.aliyuncs.com/res/%E8%B5%84%E6%BA%90/scrcpy/scrcpy-win64-v3.3.4.zip");
        put("win32", "https://airscript.oss-cn-hangzhou.aliyuncs.com/res/%E8%B5%84%E6%BA%90/scrcpy/scrcpy-win32-v3.3.4.zip");
        put("mac_x64", "https://airscript.oss-cn-hangzhou.aliyuncs.com/res/%E8%B5%84%E6%BA%90/scrcpy/scrcpy-macos-x86_64-v3.3.4.zip");
        put("mac_arm", "https://airscript.oss-cn-hangzhou.aliyuncs.com/res/%E8%B5%84%E6%BA%90/scrcpy/scrcpy-macos-aarch64-v3.3.4.zip");
    }};

    public static String getDownloadUrl() {
        String tag = ArchUtils.getArchTag();
        return URLS.get(tag);
    }

    public static String getExecutableName() {
        return SystemInfo.isWindows ? "scrcpy.exe" : "scrcpy";
    }
}