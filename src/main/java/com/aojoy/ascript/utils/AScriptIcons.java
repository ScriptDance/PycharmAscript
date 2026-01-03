package com.aojoy.ascript.utils;

import com.intellij.openapi.util.IconLoader;
import javax.swing.*;

public interface AScriptIcons {
    // 路径是从 resources 根目录开始的
    Icon PROJECT_LOGO = IconLoader.getIcon("/icons/logo.svg", AScriptIcons.class);
    Icon DEVICE_ANDROID = IconLoader.getIcon("/icons/android.svg", AScriptIcons.class);
    Icon DEVICE_IOS = IconLoader.getIcon("/icons/ios.svg", AScriptIcons.class);
    Icon DEVICE_WINDOWS = IconLoader.getIcon("/icons/windows.svg", AScriptIcons.class);
}