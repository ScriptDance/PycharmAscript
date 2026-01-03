package com.aojoy.ascript.stroge;

import com.aojoy.ascript.devices.DeviceManager;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

// 1. 修改为 Level.APP
@Service(Service.Level.APP)
@State(
        name = "com.aojoy.ascript.settings.devices",
        // 2. 全局配置通常存储在 options 目录下
        storages = @Storage("AScriptGlobalSettings.xml")
)
public final class DeviceManagerService implements PersistentStateComponent<DeviceManager> {

    private DeviceManager myState = new DeviceManager();

    @Override
    public @Nullable DeviceManager getState() {
        return myState;
    }

    @Override
    public void loadState(@NotNull DeviceManager state) {
        this.myState = state;
    }

    // 3. 全局获取方法，不再需要 Project 参数
    public static DeviceManagerService getInstance() {
        return ApplicationManager.getApplication().getService(DeviceManagerService.class);
    }
}