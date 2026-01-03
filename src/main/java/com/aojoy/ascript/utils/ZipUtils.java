package com.aojoy.ascript.utils;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.util.io.FileUtil;
import org.jetbrains.annotations.NotNull;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class ZipUtils {
    private static final Logger LOG = Logger.getInstance(ZipUtils.class);

    /**
     * 解压文件到指定目录
     * @param zipFile 源压缩包
     * @param destDir 目标目录
     * @throws IOException 异常处理
     */
    public static void unzip(@NotNull File zipFile, @NotNull File destDir) throws IOException {
        if (!destDir.exists()) {
            destDir.mkdirs();
        }

        // 使用 StandardCharsets.UTF_8 兼容大多数现代压缩包
        // 如果是老旧的 Windows 环境压缩包，可能需要 GBK
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(zipFile), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                File newFile = new File(destDir, entry.getName());

                // 预防 Zip Slip 漏洞：确保解压后的路径在目标目录内
                if (!newFile.getCanonicalPath().startsWith(destDir.getCanonicalPath() + File.separator)) {
                    throw new IOException("发现非法压缩项: " + entry.getName());
                }

                if (entry.isDirectory()) {
                    if (!newFile.isDirectory() && !newFile.mkdirs()) {
                        throw new IOException("创建目录失败: " + newFile);
                    }
                } else {
                    // 确保父目录存在
                    File parent = newFile.getParentFile();
                    if (!parent.isDirectory() && !parent.mkdirs()) {
                        throw new IOException("创建父目录失败: " + parent);
                    }

                    // 写入文件内容
                    try (FileOutputStream fos = new FileOutputStream(newFile)) {
                        FileUtil.copy(zis, fos); // 使用 IntelliJ 的 FileUtil 简化复制逻辑
                    }
                }
                zis.closeEntry();
            }
        } catch (IllegalArgumentException e) {
            // 如果 UTF-8 报错，尝试用 GBK 重新解压（兼容老版本 Windows）
            LOG.warn("UTF-8 解压失败，尝试使用 GBK...");
            unzipWithCharset(zipFile, destDir, Charset.forName("GBK"));
        }
    }

    private static void unzipWithCharset(File zipFile, File destDir, Charset charset) throws IOException {
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(zipFile), charset)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                File newFile = new File(destDir, entry.getName());
                if (entry.isDirectory()) {
                    newFile.mkdirs();
                } else {
                    newFile.getParentFile().mkdirs();
                    try (FileOutputStream fos = new FileOutputStream(newFile)) {
                        FileUtil.copy(zis, fos);
                    }
                }
                zis.closeEntry();
            }
        }
    }
}