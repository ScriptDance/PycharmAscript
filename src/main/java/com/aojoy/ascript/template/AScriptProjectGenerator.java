package com.aojoy.ascript.template;
//
//import com.aojoy.ascript.utils.AScriptIcons;
//import com.aojoy.ascript.utils.PyEnvBridge;
//import com.intellij.facet.ui.ValidationResult;
//import com.intellij.openapi.application.ApplicationManager;
//import com.intellij.openapi.module.Module;
//import com.intellij.openapi.project.Project;
//import com.intellij.openapi.projectRoots.Sdk;
//import com.intellij.openapi.roots.ModuleRootManager;
//import com.intellij.openapi.util.NlsContexts;
//import com.intellij.openapi.vfs.VirtualFile;
//import com.jetbrains.python.newProjectWizard.PyV3BaseProjectSettings;
//import com.jetbrains.python.newProjectWizard.PyV3ProjectBaseGenerator;
//import com.jetbrains.python.sdk.add.v2.PythonInterpreterSelectionMode;
//import org.jetbrains.annotations.NotNull;
//import org.jetbrains.annotations.Nullable;
//
//import javax.swing.*;
//import java.util.EnumSet;
//
///**
// * 适配 2025.2/2025.3 版本的项目生成器
// */
//public class AScriptProjectGenerator extends PyV3ProjectBaseGenerator<AsSetting> {
//
//    // 必须手动持有引用，因为父类的 typeSpecificSettings 是 private
//    private final AsSetting mySettings;
//
//    public AScriptProjectGenerator() {
//        this(new AsSetting());
//    }
//
//    private AScriptProjectGenerator(AsSetting initialSettings) {
//        // 【关键修复】显式补全 4 个参数，确保编译后的字节码能匹配到 2025 版基类的构造器
//        super(
//                initialSettings,                   // TYPE_SPECIFIC_SETTINGS
//                new ASPyV3ProjectTypeSpecificUI(),  // typeSpecificUI
//                EnumSet.of(
//                        PythonInterpreterSelectionMode.PROJECT_VENV,
//                        PythonInterpreterSelectionMode.BASE_CONDA,
//                        PythonInterpreterSelectionMode.CUSTOM
//                ),
//                "AScriptProject",                  // _newProjectName (String)
//                false                              // supportsNotEmptyModuleStructure (boolean)
//        );
//        this.mySettings = initialSettings;
//    }
//
//    @Override
//    public @NotNull ValidationResult validate(@NotNull String baseDirPath) {
//        // 先调用父类基础校验
//        ValidationResult baseValidation = super.validate(baseDirPath);
//        if (!baseValidation.isOk()) return baseValidation;
//
//        // 使用本地持有的 mySettings 避免权限问题
//        if (mySettings.config == null || mySettings.config.device == null) {
//            return new ValidationResult("错误：必须选择一个调试设备才能创建项目");
//        }
//        return ValidationResult.OK;
//    }
//
//    @Override
//    public void generateProject(@NotNull Project project,
//                                @NotNull VirtualFile baseDir,
//                                @NotNull PyV3BaseProjectSettings settings,
//                                @NotNull Module module) {
//        // 1. 执行父类标准生成流程
//        super.generateProject(project, baseDir, settings, module);
//
//        if (mySettings.config != null && mySettings.config.device != null) {
//            // 2. 同步基础项目文件（同步操作，因为这是在项目创建的写动作内）
//            try {
//                mySettings.config.device.createProject(baseDir);
//            } catch (Exception e) {
//                throw new RuntimeException(e);
//            }
//            baseDir.refresh(true, true);
//
//            // 3. 【核心优化】不再使用阻塞式 Task.Backgroundable
//            // 改用线程池轮询 SDK，避免卡死向导界面，并解决 SDK 锁定问题
//            ApplicationManager.getApplication().executeOnPooledThread(() -> {
//                // 尝试查找 SDK，最多等待 30 秒
//                for (int i = 0; i < 15; i++) {
//                    if (project.isDisposed()) return;
//
//                    Sdk sdk = ModuleRootManager.getInstance(module).getSdk();
//                    if (sdk != null && sdk.getHomePath() != null) {
//                        // 发现 SDK 后，通过我们之前的 Kotlin 异步桥接安装依赖
//                        // 这将处理 reloadPackages、检查和安装，且不会报 Experimental 警告
//                        PyEnvBridge.installLibrary(project, sdk, "ascript-tip");
//
//                        // 注入运行配置
//                        ApplicationManager.getApplication().invokeLater(() -> {
//                            com.aojoy.ascript.run.MyPostStartupActivity.createRunConfiguration(project, mySettings.config.device);
//                        }, project.getDisposed());
//
//                        return; // 成功后退出轮询
//                    }
//
//                    try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
//                }
//            });
//        }
//    }
//
//    @Override
//    public @NlsContexts.Label @NotNull String getName() {
//        return "AScript";
//    }
//
//    @Override
//    public @Nullable Icon getLogo() {
//        return AScriptIcons.PROJECT_LOGO;
//    }
//
//    // --- 彻底删除了 extractSdkFromResult 方法 ---
//    // 该方法使用反射读取 Result.data，在 2025.2 中会导致运行时崩溃。
//    // 现在直接通过 ModuleRootManager 获取 SDK。
//}