package com.aojoy.ascript.template

import com.aojoy.ascript.run.MyPostStartupActivity
import com.aojoy.ascript.utils.AScriptIcons
import com.aojoy.ascript.utils.PythonEnvManager
//import com.aojoy.ascript.utils.PyEnvBridge
import com.intellij.facet.ui.ValidationResult
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.module.Module
import com.intellij.openapi.project.Project
import com.intellij.openapi.projectRoots.Sdk
import com.intellij.openapi.roots.ModuleRootManager
import com.intellij.openapi.vfs.VirtualFile
import com.jetbrains.python.newProjectWizard.PyV3BaseProjectSettings
import com.jetbrains.python.newProjectWizard.PyV3ProjectBaseGenerator
import javax.swing.Icon

/**
 * 使用 Kotlin 适配 2025.2/2025.3 版本的项目生成器
 * Kotlin 的默认参数特性可以完美解决 Java 中 super() 调用签名不一致的问题
 */
class AScriptProjectGenerator2(private val mySettings: AsSetting = AsSetting()) :
    PyV3ProjectBaseGenerator<AsSetting>(
        mySettings,
        ASPyV3ProjectTypeSpecificUI()
        // 注意：这里不需要传入 allowedInterpreterTypes, _newProjectName 等参数
        // Kotlin 编译器会自动根据父类的默认值处理，从而适配不同版本的 IDE
    ) {

    override fun validate(baseDirPath: String): ValidationResult {
        val baseValidation = super.validate(baseDirPath)
        if (!baseValidation.isOk) return baseValidation

        // 当 UI 中执行了 triggerWizardValidation，这里会被自动重新调用
        val config = mySettings.config
        val platform = config?.platform

        // 如果不是 Windows 平台，则强制要求选择设备
        if (!"Windows".equals(platform, ignoreCase = true)) {
            if (config?.device == null) {
                // 返回错误后，IDE 的“创建”按钮会自动变灰/禁用
                return ValidationResult("错误：必须选择一个调试设备才能创建项目")
            }
        }

        return ValidationResult.OK
    }

    override fun generateProject(
        project: Project,
        baseDir: VirtualFile,
        settings: PyV3BaseProjectSettings,
        module: Module
    ) {
        // 1. 执行父类标准生成流程
        super.generateProject(project, baseDir, settings, module)

        val device = mySettings.config?.device ?: return

        // 2. 同步基础项目文件
        try {
            device.createProject(baseDir)
        } catch (e: Exception) {
            throw RuntimeException(e)
        }
        baseDir.refresh(true, true)

        // 3. 异步安装依赖和注入运行配置
        ApplicationManager.getApplication().executeOnPooledThread {
            // 尝试查找 SDK，最多等待 30 秒 (15 * 2s)
            for (i in 0 until 15) {
                if (project.isDisposed) return@executeOnPooledThread

                val sdk: Sdk? = ModuleRootManager.getInstance(module).sdk
                if (sdk?.homePath != null) {
                    // 使用之前的桥接工具安装依赖
                    PythonEnvManager.checkAndInstall(project, sdk, "ascript-tip")

                    // 注入运行配置（必须在 EDT 线程）
                    ApplicationManager.getApplication().invokeLater({
                        MyPostStartupActivity.createRunConfiguration(project, device)
                    }, project.disposed)

                    return@executeOnPooledThread
                }

                try { Thread.sleep(2000) } catch (ignored: InterruptedException) {}
            }
        }
    }

    override fun getName(): String = "AScript"

    override fun getLogo(): Icon? = AScriptIcons.PROJECT_LOGO
}