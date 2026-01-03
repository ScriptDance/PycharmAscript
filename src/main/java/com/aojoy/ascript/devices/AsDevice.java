package com.aojoy.ascript.devices;

import com.aojoy.ascript.http.Result;
import com.aojoy.ascript.run.MyWebSocketProcessHandler;
import com.intellij.openapi.vfs.VirtualFile;

import java.util.Objects;

public abstract class AsDevice {

    public enum PlatForm {
        Android, Ios, Windows
    }

    public enum ConnectionMode {
        LocalIP, PublicIP, ADB
    }

    private String name;
    private String ip;
    private int port;
    private PlatForm platForm;
    private ConnectionMode connectionMode;
    private String passWord;

    // 核心修改：增加 transient 标记位，仅用于 UI 变绿效果，不会保存到 XML
    private transient boolean recentlyAdded = false;

    public AsDevice() {
    }

    /**
     * 生成唯一标识。ADB 模式使用序列号，网络模式使用 IP:Port
     */
    public String getId() {
        if (connectionMode == ConnectionMode.ADB) {
            return "usb_" + ip;
        }
        return ip + ":" + port;
    }

    // --- Getter & Setter ---
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getIp() { return ip; }
    public void setIp(String ip) { this.ip = ip; }

    public int getPort() { return port; }
    public void setPort(int port) { this.port = port; }

    public PlatForm getPlatForm() { return platForm; }
    public void setPlatForm(PlatForm platForm) { this.platForm = platForm; }

    public ConnectionMode getConnectionMode() { return connectionMode; }
    public void setConnectionMode(ConnectionMode connectionMode) { this.connectionMode = connectionMode; }

    public boolean isRecentlyAdded() { return recentlyAdded; }
    public void setRecentlyAdded(boolean recentlyAdded) { this.recentlyAdded = recentlyAdded; }

    public abstract Result createProject(VirtualFile projectFile) throws Exception;

    public abstract Result syncProject(VirtualFile projectFile, MyWebSocketProcessHandler handler) throws Exception;

    public abstract Result runProject(VirtualFile projectFile) throws Exception;

    public abstract Result stopProject(VirtualFile projectFile) throws Exception;

    public abstract String getLogUrl();

    public abstract String getApiUrl(String childPath);

    public String getPassWord() {
        return passWord;
    }

    public void setPassWord(String passWord) {
        this.passWord = passWord;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        AsDevice asDevice = (AsDevice) o;
        return Objects.equals(getId(), asDevice.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hash(getId());
    }

//    public String getUrl(String path){
//        return "http://"+getIp()+":"+getPort()+path;
//    }
}