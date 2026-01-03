//package com.aojoy.ascript.utils
//
//import com.intellij.notification.NotificationGroupManager
//import com.intellij.notification.NotificationType
//import com.intellij.openapi.components.Service
//import com.intellij.openapi.components.service
//import com.intellij.openapi.project.Project
//import com.intellij.openapi.projectRoots.Sdk
//import com.jetbrains.python.packaging.management.PythonPackageManager
//import com.jetbrains.python.packaging.management.PythonPackageInstallRequest
//import com.jetbrains.python.packaging.common.PythonRepositoryPackageSpecification
//import kotlinx.coroutines.CoroutineScope
//import kotlinx.coroutines.DelicateCoroutinesApi
//import kotlinx.coroutines.Dispatchers
//import kotlinx.coroutines.launch
//import kotlinx.coroutines.runBlocking
//import kotlinx.coroutines.withContext
//
///**
// * 这个类在 Kotlin 中编译，可以轻松处理 PythonPackageManager 的协程和复杂参数
// */
//object PyEnvBridge {
//
//    @Suppress("UnstableApiUsage")
//    @JvmStatic
//    fun installLibrary(project: Project, sdk: Sdk, libraryName: String) {
//        val manager = PythonPackageManager.forSdk(project, sdk)
//        val repository = manager.repositoryManager.repositories.firstOrNull() ?: return
//
//        // 1. 在 Kotlin 中构造 Specification
//        val spec = PythonRepositoryPackageSpecification(repository, libraryName, null)
//
//        // 2. 构造 Request (在 Java 中这步最难写且容易报 Internal)
//        val request = PythonPackageInstallRequest.ByRepositoryPythonPackageSpecifications(listOf(spec))
//
//        // 3. 执行安装。虽然 installPackage 是挂起函数，但因为 manager.installPackage
//        // 内部通常已经启动了后台进度条，我们在协程作用域里触发它即可。
//        // 使用 runBlocking 在这里是安全的，因为调用者已经是在 Backgroundable 线程中了。
//        runBlocking {
//            manager.installPackage(request, emptyList())
//        }
//    }
//    @Service(Service.Level.PROJECT)
//    class AScriptCoroutineScope(val scope: CoroutineScope)
//
//    @OptIn(DelicateCoroutinesApi::class)
//    @Suppress("UnstableApiUsage")
//    @JvmStatic
//    fun installLibraryAsync(project: Project, sdk: Sdk, libraryName: String) {
//        val manager = PythonPackageManager.forSdk(project, sdk)
//        val repository = manager.repositoryManager.repositories.firstOrNull() ?: return
//        val spec = PythonRepositoryPackageSpecification(repository, libraryName, null)
//        val request = PythonPackageInstallRequest.ByRepositoryPythonPackageSpecifications(listOf(spec))
//
//        // 获取我们定义的 Service 里的作用域
//        // 如果你不想注册 Service，也可以临时用 GlobalScope (但不推荐用于生产)
//        // 这里我们优先建议使用 Service 注入的作用域
//        val coroutineScope = project.service<AScriptCoroutineScope>().scope
//
//        coroutineScope.launch {
//            try {
//                // 执行异步安装
//                manager.installPackage(request, emptyList())
//
//                // 成功后切回主线程弹窗
//                withContext(Dispatchers.Main) {
//                    NotificationGroupManager.getInstance()
//                        .getNotificationGroup("As Notification Group")
//                        .createNotification("依赖库 $libraryName 安装成功", NotificationType.INFORMATION)
//                        .notify(project)
//                }
//            } catch (e: Exception) {
//                e.printStackTrace()
//            }
//        }
//    }
//
//
//
//    @Suppress("UnstableApiUsage")
//    @JvmStatic
//    fun isInstalled(project: Project, sdk: Sdk, libraryName: String): Boolean {
//        val manager = PythonPackageManager.forSdk(project, sdk)
//
//        return runBlocking {
//            try {
//                // 【关键】强制刷新管理器缓存，让它去扫描物理硬盘上的 site-packages
//                manager.reloadPackages()
//            } catch (e: Exception) {
//                // 刷新失败则记录日志，继续尝试从现有快照读取
//                e.printStackTrace()
//            }
//
//            // 重新获取刷新后的快照
//            val packages = manager.listInstalledPackagesSnapshot()
//
//            // 打印调试日志，看看 IDE 到底扫描到了哪些库
//            println("AScript Debug: 已扫描到 ${packages.size} 个库")
//
//            packages.any {
//                it.name.equals(libraryName, ignoreCase = true) ||
//                        it.name.replace("_", "-").equals(libraryName, ignoreCase = true) ||
//                        it.name.replace("-", "_").equals(libraryName, ignoreCase = true)
//            }
//        }
//    }
//
//    @Suppress("UnstableApiUsage")
//    @JvmStatic
//    fun installLibrarySync(project: Project, sdk: Sdk, libraryName: String) {
//        val manager = PythonPackageManager.forSdk(project, sdk)
//
//        // 使用 runBlocking 包装协程调用
//        // 这里的 runBlocking 是 Kotlin 标准库提供的，不是 internal
//        runBlocking {
//            // 1. 刷新包列表
//            manager.reloadPackages()
//
//            // 2. 检查是否已安装
//            val packages = manager.listInstalledPackagesSnapshot()
//            val isInstalled = packages.any {
//                it.name.replace("_", "-").equals(libraryName, ignoreCase = true)
//            }
//
//            if (!isInstalled) {
//                // 3. 执行安装逻辑
//                val repos = manager.repositoryManager.repositories
//                if (repos.isNotEmpty()) {
//                    val spec = PythonRepositoryPackageSpecification(repos[0], libraryName, null)
//                    val request = PythonPackageInstallRequest.ByRepositoryPythonPackageSpecifications(listOf(spec))
//
//                    manager.installPackage(request, emptyList())
//                }
//            }
//        }
//    }
//
//
//}