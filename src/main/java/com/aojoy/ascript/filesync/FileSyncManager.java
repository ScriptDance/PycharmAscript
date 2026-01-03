package com.aojoy.ascript.filesync;

import com.aojoy.ascript.devices.AsDevice;
import com.aojoy.ascript.utils.VfsRefreshUtil;
import com.intellij.openapi.application.WriteAction;
import com.intellij.openapi.vfs.VfsUtil;
import com.intellij.openapi.vfs.VfsUtilCore;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileVisitor;
import com.intellij.util.PathUtil;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.*;

public class FileSyncManager {

    public static List<SyncFile> compare(VirtualFile localRoot, DeviceFile deviceRoot) {
        // 1. 同步物理磁盘和 IDEA VFS 缓存，确保对比的是最新文件
        VfsRefreshUtil.refreshSynchronously(localRoot);

        List<SyncFile> result = new ArrayList<>();
        Map<String, DeviceFile> remoteMap = new HashMap<>();
        flattenRemoteFiles("", deviceRoot, remoteMap);

        String remoteRootPath = deviceRoot.getPath();
        String normalizedRemoteRoot = (remoteRootPath.endsWith("/") || remoteRootPath.endsWith("\\"))
                ? remoteRootPath : remoteRootPath + "/";

        Set<String> processedRemotePaths = new HashSet<>(remoteMap.size());

        // 2. 遍历本地文件（处理 Push 和 Same）
        VfsUtilCore.visitChildrenRecursively(localRoot, new VirtualFileVisitor<Void>() {
            @Override
            public boolean visitFile(@NotNull VirtualFile localFile) {
                if (localFile.equals(localRoot)) return true;

                String relPath = VfsUtilCore.getRelativePath(localFile, localRoot);

                // --- 修复点：忽略本地环境文件 ---
                if (isIgnored(relPath)) {
                    // 如果是目录被忽略，直接返回 false，不再深入遍历其子目录
                    return false;
                }

                DeviceFile remoteMatch = remoteMap.get(relPath);
                if (remoteMatch != null) {
                    processedRemotePaths.add(relPath);
                    if (!localFile.isDirectory()) {
                        long diff = localFile.getTimeStamp() - (long) remoteMatch.getLastModified();
                        // 2秒误差内视为相同文件
                        SyncFile.SyncSign sign = Math.abs(diff) < 2000 ? SyncFile.SyncSign.Same :
                                (diff > 0 ? SyncFile.SyncSign.Push : SyncFile.SyncSign.Pull);
                        result.add(new SyncFile(sign, localFile, remoteMatch, relPath, localRoot));
                    }
                } else {
                    // 远端不存在：标记为 Push
                    DeviceFile placeholder = new DeviceFile();
                    placeholder.setName(localFile.getName());
                    placeholder.setFile(!localFile.isDirectory());
                    placeholder.setPath(normalizedRemoteRoot + relPath.replace('\\', '/'));

                    result.add(new SyncFile(SyncFile.SyncSign.Push, localFile, placeholder, relPath, localRoot));
                }
                return true;
            }
        });

        // 3. 处理远端存在但本地缺失的文件（处理 Pull）
        Set<String> remoteOnlyPaths = new HashSet<>(remoteMap.keySet());
        remoteOnlyPaths.removeAll(processedRemotePaths);

        if (!remoteOnlyPaths.isEmpty()) {
            WriteAction.runAndWait(() -> {
                for (String relPath : remoteOnlyPaths) {
                    // --- 修复点：远端仅有的环境文件也不要同步到本地 ---
                    if (isIgnored(relPath)) continue;

                    DeviceFile remoteOnly = remoteMap.get(relPath);
                    try {
                        String parentPath = PathUtil.getParentPath(relPath);
                        VirtualFile parentDir = VfsUtil.createDirectoryIfMissing(localRoot, parentPath);

                        VirtualFile placeholder = null;
                        if (remoteOnly.isFile && parentDir != null) {
                            placeholder = parentDir.findChild(remoteOnly.getName());
                            if (placeholder == null) {
                                placeholder = parentDir.createChildData(FileSyncManager.class, remoteOnly.getName());
                            }
                        }

                        if (placeholder != null || !remoteOnly.isFile) {
                            result.add(new SyncFile(SyncFile.SyncSign.Pull, placeholder, remoteOnly, relPath, localRoot));
                        }
                    } catch (IOException e) {
                        e.printStackTrace();
                    }
                }
            });
        }

        return result;
    }

    /**
     * 将远端文件树扁平化为 Map，方便对比
     */
    private static void flattenRemoteFiles(String currentPath, DeviceFile node, Map<String, DeviceFile> map) {
        if (!currentPath.isEmpty()) {
            map.put(currentPath, node);
        }
        if (node.getChilds() != null) {
            for (DeviceFile child : node.getChilds()) {
                String nextPath = currentPath.isEmpty() ? child.getName() : currentPath + "/" + child.getName();
                flattenRemoteFiles(nextPath, child, map);
            }
        }
    }

    /**
     * 核心修复：判断路径是否属于应被忽略的环境或系统文件
     */
    private static boolean isIgnored(String relPath) {
        if (relPath == null || relPath.isEmpty()) return false;

        // 统一分隔符为斜杠，增强跨平台兼容性
        String path = relPath.replace('\\', '/');

        // 1. 文件夹名称精确匹配（及其子项）
        // 增加：venv, .venv, __pycache__, .idea, .git 等
        String[] ignoreFolders = {
                ".idea", ".git", ".venv", "venv", "__pycache__",
                "node_modules", "build", "dist", ".gradle", ".scripts"
        };

        for (String folder : ignoreFolders) {
            // 匹配根目录下的该文件夹 (例如 "venv") 或 任意深度的该文件夹 (例如 "src/venv")
            if (path.equals(folder) || path.startsWith(folder + "/") || path.contains("/" + folder + "/")) {
                return true;
            }
        }

        // 2. 文件后缀名匹配
        return path.endsWith(".iml") ||
                path.endsWith(".pyc") ||
                path.endsWith(".pyo") ||
                path.endsWith(".DS_Store");
    }
}