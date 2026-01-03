package com.aojoy.ascript.devices;

import com.aojoy.ascript.filesync.DeviceFile;
import com.aojoy.ascript.filesync.FileSyncManager;
import com.aojoy.ascript.filesync.SyncFile;
import com.aojoy.ascript.http.ApiService;
import com.aojoy.ascript.http.Result;
import com.aojoy.ascript.run.MyWebSocketProcessHandler;
import com.aojoy.ascript.utils.NetUtils;
import com.aojoy.ascript.adb.AdbManager;
import com.intellij.execution.process.ProcessOutputTypes;
import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.application.WriteAction;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class AndroidAdbDevice extends AsDevice {
    private static String api_create_project = "/api/model/create";
    private static String api_project_get = "/api/model/get";
    private static String api_project_run = "/api/model/run";
    private static String api_project_stop = "/api/model/stop";
    private static final Logger LOG = Logger.getInstance(AndroidAdbDevice.class);

    private int localAdbApiForwardPort = -1;
    private int localAdbWsForwardPort = -1;

    private final Object apiLock = new Object();
    private final Object wsLock = new Object();

    public AndroidAdbDevice(String serial, String name) {
        super();
        this.setName("ADB " + serial);
        this.setIp(serial); // 存放序列号
        this.setPort(9096);
        this.setPlatForm(PlatForm.Android);
        this.setConnectionMode(ConnectionMode.ADB); // 明确为 ADB 模式
    }

    /**
     * 验证并确保 API 转发链路
     */
    public boolean validateApiLink() {
        synchronized (apiLock) {
            // 1. 如果端口无效，或在 ADB 映射表中丢失
            if (localAdbApiForwardPort <= 0 || !AdbManager.isForwardValid(getIp(), localAdbApiForwardPort)) {
                int freePort = NetUtils.findFreePort();
                if (freePort != -1 && AdbManager.executeForward(getIp(), freePort, 9096)) {
                    this.localAdbApiForwardPort = freePort;
                    LOG.info("API 转发已重建: " + getIp() + " -> " + freePort);
                } else {
                    return false;
                }
            }
            return true;
        }
    }

    /**
     * 验证并确保 WS 转发链路
     */
    private boolean validateWsLink() {
        synchronized (wsLock) {
            if (localAdbWsForwardPort <= 0 || !AdbManager.isForwardValid(getIp(), localAdbWsForwardPort)) {
                int freePort = NetUtils.findFreePort();
                if (freePort != -1 && AdbManager.executeForward(getIp(), freePort, 10102)) {
                    this.localAdbWsForwardPort = freePort;
                    LOG.info("WS 转发已重建: " + getIp() + " -> " + freePort);
                } else {
                    return false;
                }
            }
            return true;
        }
    }

    @Override
    public String getApiUrl(String childPath) {
        if (validateApiLink()) {
            return "http://127.0.0.1:" + localAdbApiForwardPort + childPath;
        }
        return null;
    }

    @Override
    public String getLogUrl() {
        if (validateWsLink()) {
            // 注意这里使用的是 localAdbWsForwardPort
            return "ws://127.0.0.1:" + localAdbWsForwardPort + "/log/";
        }
        return null;
    }

    /**
     * 终极验证：不仅看 ADB 映射，还看手机端服务是否有响应 (可选的心跳逻辑)
     */
    public boolean isServiceAlive() {
        String urlStr = getApiUrl("/ping"); // 假设手机端有 ping 接口
        if (urlStr == null) return false;
        try {
            HttpURLConnection connection = (HttpURLConnection) new URL(urlStr).openConnection();
            connection.setConnectTimeout(1000);
            connection.connect();
            return connection.getResponseCode() == 200;
        } catch (IOException e) {
            // 如果物理映射还在但请求不通，重置端口触发下次重建
            this.localAdbApiForwardPort = -1;
            return false;
        }
    }

    @Override
    public Result createProject(VirtualFile projectFile) throws Exception {
//        String url = getApiUrl("/createProject");
        Map<String,Object> params = new HashMap<String,Object>();
        params.put("name",projectFile.getName());
        Result<String> createRes= ApiService.postData(getApiUrl(api_create_project),params,String.class);
        if(createRes!=null && createRes.getCode()==500){
            localAdbApiForwardPort = -1;
        }
        return createRes;

    }

    // 其他抽象方法实现...
    @Override public Result syncProject(VirtualFile projectFile, MyWebSocketProcessHandler handler) throws Exception {
        Map<String,Object> params = new HashMap<String,Object>();
        params.put("name",projectFile.getName());
        Result<DeviceFile> res = ApiService.postData(getApiUrl(api_project_get),params,DeviceFile.class);
        DeviceFile deviceFile = null;
        if(res.getCode()==1){
            deviceFile = res.getData();
        }

        if(res.getCode()==500){
            localAdbApiForwardPort = -1;
            throw new Exception(res.getMessage());
        }

        if(deviceFile==null){
            deviceFile = new DeviceFile();
            deviceFile.setFile(false);
            deviceFile.setName(projectFile.getName());
            deviceFile.setPath("/storage/emulated/0/airscript/model/"+projectFile.getName());
        }

        List<SyncFile> syncFiles = FileSyncManager.compare(projectFile,deviceFile);


        for(SyncFile file:syncFiles){
            if(file.isDirectory()){
                continue;
            }

            switch (file.getSign()) {
                case Pull:
                    if (handler != null) {
                        // 专业点：使用项目路径或文件名，增加操作动词
                        handler.notifyTextAvailable(
                                String.format("⬇️ [Pull] Synchronizing: %s\n", file.getLocalFile().getName()),
                                ProcessOutputTypes.STDERR
                        );
                    }
                    pullSyncFile(file);
                    break;

                case Push:
                    // 专业点：打印结果时包含前缀，方便过滤日志
                    if (handler != null) {
                        // 专业点：使用项目路径或文件名，增加操作动词
                        handler.notifyTextAvailable(
                                String.format("⬇️ [Push] Synchronizing: %s %s %s\n", file.getLocalFile().getName(),file.getLocalFile().getTimeStamp(),file.getDeviceFile().getLastModified()),
                                ProcessOutputTypes.STDERR
                        );
                    }
                    pushSyncFile(file, null);
                    break;
            }
        }

        System.out.println("?");
        return null;    }
    @Override
    public Result runProject(VirtualFile projectFile) throws Exception {
        Result preCheck = checkRunRule(projectFile);
        if(preCheck.getCode()!=1){
            return preCheck;
        }
        Map<String,Object> params = new HashMap<String,Object>();
        params.put("name",projectFile.getName());
        Result<Object> res = ApiService.postData(getApiUrl(api_project_run),params,Object.class);
        return res;
    }

    @Override
    public Result stopProject(VirtualFile projectFile) throws Exception {
        Map<String,Object> params = new HashMap<String,Object>();
        params.put("name",projectFile.getName());
        Result<Object> res = ApiService.postData(getApiUrl(api_project_stop),params,Object.class);
        return res;
    }

    public Result checkRunRule(VirtualFile baseDir){
        Result res = new Result();
        if (baseDir != null && baseDir.isDirectory()) {
            VirtualFile initFile = baseDir.findChild("__init__.py");
            VirtualFile buildFile = baseDir.findChild("build.as");

            boolean hasInit = initFile != null && !initFile.isDirectory();
            boolean hasBuild = buildFile != null && !buildFile.isDirectory();

            if (hasInit && hasBuild) {
                // 两个文件都存在
                res.setCode(1);
                return res;
            }else{
                res.setMessage("当前工程不是AS工程，无法运行。\n 可通过File-New Project-Other-Ascript 创建一个新的AS工程");
            }
        }
        res.setCode(0);
        return res;
    }

    /**
     * 定义一个专属于上传进度的回调接口，避免冲突
     */
    @FunctionalInterface
    public interface UploadProgressCallback {
        void onProgress(int percent);
    }

    public String pushSyncFile(@NotNull SyncFile syncFile,
                               AndroidDevice.UploadProgressCallback callback) throws IOException {
//        setPublicModeCookie();

        String url = getApiUrl("/api/file/upload2");
        String boundary = "AsBoundary-" + UUID.randomUUID().toString();
        String LINE_FEED = "\r\n";

        var localVirtualFile = syncFile.getLocalFile();
        String fullPath = syncFile.getRelativePath();
        String deviceFilePath = syncFile.getDeviceFile().getPath();

        // --- 1. 计算 targetPath 并确保它是 effectively final ---
        // 计算项目根目录：全路径去掉相对路径部分
        String baseDir = deviceFilePath.replace(fullPath, "");

        // 提前处理斜杠逻辑，确保赋值后不再修改
        final String finalTargetPath = baseDir.endsWith("/") ? baseDir : baseDir + "/";
        // 现在 finalTargetPath 是真正的 final，可以在 Lambda 中安全使用

        return ApiService.basePostBuilder(url, "multipart/form-data; boundary=" + boundary)
                .connectTimeout(5000)
                .readTimeout(15000)
                .connect(request -> {
                    HttpURLConnection connection = (HttpURLConnection) request.getConnection();
                    connection.setDoOutput(true);

                    try (OutputStream outputStream = connection.getOutputStream();
                         PrintWriter writer = new PrintWriter(new OutputStreamWriter(outputStream, StandardCharsets.UTF_8), true)) {

                        // --- 写入 targetPath (使用 final 变量) ---
                        writer.append("--").append(boundary).append(LINE_FEED);
                        writer.append("Content-Disposition: form-data; name=\"targetPath\"").append(LINE_FEED);
                        writer.append(LINE_FEED);
                        // 模拟 JS 的 encodeURIComponent
                        writer.append(URLEncoder.encode(finalTargetPath, StandardCharsets.UTF_8)).append(LINE_FEED);
                        writer.flush();

                        // --- 写入 files 字段 (filename 设为相对路径) ---
                        writer.append("--").append(boundary).append(LINE_FEED);
                        writer.append("Content-Disposition: form-data; name=\"files\"; filename=\"")
                                .append(URLEncoder.encode(fullPath, StandardCharsets.UTF_8))
                                .append("\"").append(LINE_FEED);
                        writer.append("Content-Type: application/octet-stream").append(LINE_FEED);
                        writer.append(LINE_FEED);
                        writer.flush();

                        // --- 流式写入文件内容 ---
                        try (InputStream inputStream = ReadAction.compute(localVirtualFile::getInputStream)) {
                            byte[] buffer = new byte[8192];
                            int bytesRead;
                            long totalBytesRead = 0;
                            long fileSize = localVirtualFile.getLength();

                            while ((bytesRead = inputStream.read(buffer)) != -1) {
                                outputStream.write(buffer, 0, bytesRead);
                                totalBytesRead += bytesRead;
                                if (callback != null && fileSize > 0) {
                                    callback.onProgress((int) ((totalBytesRead * 100) / fileSize));
                                }
                            }
                            outputStream.flush();
                        }

                        // --- 结束符 ---
                        writer.append(LINE_FEED).flush();
                        writer.append("--").append(boundary).append("--").append(LINE_FEED).flush();
                    }
                    return request.readString();
                });
    }

    /**
     * 从设备拉取文件并流式写入本地 VirtualFile
     */
    public void pullSyncFile( @NotNull SyncFile syncFile) throws IOException {
//        setPublicModeCookie();
        String remotePath = syncFile.getDeviceFile().getPath();
        String downloadUrl = getApiUrl("/api/file/download?path=")  + URLEncoder.encode(remotePath, StandardCharsets.UTF_8);

        ApiService.baseGetBuilder(downloadUrl)
                .connectTimeout(5000)
                .readTimeout(30000)
                .connect(request -> {
                    // 获取响应输入流
                    try (InputStream inputStream = request.getInputStream()) {

                        // 在 WriteAction 中执行文件写入
                        WriteAction.runAndWait(() -> {
                            VirtualFile localFile = syncFile.getLocalFile();
                            if (localFile != null && localFile.isValid()) {
                                // 使用 getOutputStream 可以避免 readAllBytes 导致的大文件内存溢出
                                try (OutputStream outputStream = localFile.getOutputStream(AndroidDevice.class)) {
                                    byte[] buffer = new byte[8192];
                                    int len;
                                    while ((len = inputStream.read(buffer)) != -1) {
                                        outputStream.write(buffer, 0, len);
                                    }
                                }

                                // 核心：同步时间戳，防止对比逻辑失效
                                // 注意：一定要在流关闭后再设置时间戳
                                localFile.setBinaryContent(
                                        localFile.contentsToByteArray(),
                                        -1,
                                        (long)syncFile.getDeviceFile().getLastModified()
                                );
                            }
                        });
                    } catch (Exception e) {
                        throw new IOException("写入本地文件失败: " + e.getMessage());
                    }
                    return null;
                });
    }
}