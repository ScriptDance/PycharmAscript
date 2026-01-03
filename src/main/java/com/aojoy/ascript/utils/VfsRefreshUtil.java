package com.aojoy.ascript.utils;

import com.intellij.openapi.vfs.VfsUtil;
import com.intellij.openapi.vfs.VirtualFile;

public class VfsRefreshUtil {

    /**
     * 强制刷新文件系统，确保 getTimeStamp() 获取到的是物理磁盘上的最新值
     * @param root 需要刷新的根目录或文件
     */
    public static void refreshSynchronously(VirtualFile root) {
        if (root == null) return;

        // 参数说明：
        // 1. asynchronous: false (同步刷新，确保下一行代码拿到最新结果)
        // 2. recursive: true (递归刷新子目录)
        // 3. postRunnable: 刷新完成后的回调
        VfsUtil.markDirtyAndRefresh(false, true, true, root);
    }
}