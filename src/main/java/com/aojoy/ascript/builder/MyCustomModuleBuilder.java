package com.aojoy.ascript.builder;

// ... (导入的包保持不变)

import com.aojoy.ascript.panel.MyProjectSettingsPanel;
import com.intellij.openapi.module.EmptyModuleType;
import com.intellij.openapi.module.ModuleType;
import com.intellij.openapi.options.ConfigurationException;
import com.intellij.openapi.roots.ModifiableRootModel;
import com.intellij.openapi.project.Project; // 需要这个导入
import com.intellij.openapi.vfs.VirtualFile; // 需要这个导入
import com.intellij.openapi.roots.ModuleRootManager; // 需要这个导入
import com.intellij.openapi.module.Module; // 需要这个导入
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.JComponent;
import java.io.IOException;

public class MyCustomModuleBuilder extends com.intellij.ide.util.projectWizard.ModuleBuilder {

    // ... (字段和 modifySettingsStep, setTemplateSettings 保持不变)
    private MyProjectSettingsPanel settingsPanel;
    private String platformSelection = "android";

    @Override
    public ModuleType<?> getModuleType() {
        return EmptyModuleType.getInstance();
    }

    // 1. [核心修正] setupRootModel 负责所有配置和文件生成
    @Override
    public void setupRootModel(@NotNull ModifiableRootModel modifiableRootModel) throws ConfigurationException {
        // 第一步：配置 Module 结构（必须）
        doAddContentEntry(modifiableRootModel);
        if (myJdk != null) {
            modifiableRootModel.setSdk(myJdk);
        }

        // 关键：在配置 Module 结构之后，执行文件创建。
        // 我们通过 ModifiableRootModel 获取 Project 和 ContentRoot。

        Module module = modifiableRootModel.getModule();
        Project project = module.getProject();

        // 确保 Content Entry 已经创建，并获取根目录
        VirtualFile baseDir = null;
        if (getContentEntryPath() != null) {
            // 获取项目内容根目录的 VirtualFile
            baseDir = ModuleRootManager.getInstance(module).getContentRoots()[0];
        }

        if (baseDir == null) return;

        try {
            VirtualFile srcDir = baseDir.createChildDirectory(this, "src");
            String fileName;
            String content;

            // 根据 platformSelection 执行文件创建
            switch (platformSelection) {
                case "android":
                    fileName = "MainActivity.java";
                    content = "package com.aojoy.ascript;\n\nclass MainActivity { /* Android Code */ }";
                    break;
                case "ios":
                    fileName = "AppDelegate.swift";
                    content = "import Foundation\n\nclass AppDelegate { /* iOS Code */ }";
                    break;
                case "windows":
                    fileName = "App.cs";
                    content = "using System;\n\nclass App { /* Windows Code */ }";
                    break;
                default:
                    return;
            }
            VirtualFile mainFile = srcDir.createChildData(this, fileName);
            mainFile.setBinaryContent(content.getBytes(baseDir.getCharset()));

        } catch (IOException e) {
            // 应该使用 LOG.error(e) 记录错误
            e.printStackTrace();
        }

        // 注意：这里不需要调用 modifiableRootModel.commit()，它会在 ModuleBuilder 流程的后续步骤中自动执行。
    }

    // 2. [删除] 移除 setupProject 方法，因为它不能被 Override
    // public void setupProject(Project project, @NotNull String rootProjectPath) { ... }

    // ... (其他方法保持不变)
}