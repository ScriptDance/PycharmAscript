package com.aojoy.ascript.filesync;

import com.google.gson.annotations.SerializedName;
import java.util.ArrayList;
import java.util.List;

public class DeviceFile {
    public String name;
    public double lastModified;
    public String lastModified_format;
    public long length;
    public String length_format;
    public String path;
    public boolean isFile;

    public String ico;
    public List<DeviceFile> childs = new ArrayList<>();

    // 辅助方法：判断是否是文件夹（更直观）
    public boolean isDirectory() {
        return !isFile;
    }

    // --- Getter 和 Setter 保持不变 ---
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public double getLastModified() { return lastModified; }
    public void setLastModified(long lastModified) { this.lastModified = lastModified; }
    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }
    public boolean isFile() { return isFile; }
    public void setFile(boolean file) { isFile = file; }
    public List<DeviceFile> getChilds() { return childs; }
    public void setChilds(List<DeviceFile> childs) { this.childs = childs; }

    /**
     * for ios time
     */
    public void convertLastModifiedToIosMs() {
        // 1. 修改当前节点的 lastModified
        this.lastModified *= 1000;

        // 2. 如果有子文件/文件夹，递归处理
        if (this.childs != null && !this.childs.isEmpty()) {
            for (DeviceFile child : this.childs) {
                child.convertLastModifiedToIosMs();
            }
        }
    }

}