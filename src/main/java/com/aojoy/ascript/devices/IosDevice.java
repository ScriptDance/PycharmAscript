package com.aojoy.ascript.devices;

import com.aojoy.ascript.filesync.DeviceFile;
import com.aojoy.ascript.filesync.FileSyncManager;
import com.aojoy.ascript.filesync.SyncFile;
import com.aojoy.ascript.http.ApiService;
import com.aojoy.ascript.http.Result;
import com.aojoy.ascript.run.MyWebSocketProcessHandler;
import com.google.gson.Gson;
import com.intellij.execution.process.ProcessOutputTypes;
import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.application.WriteAction;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.util.io.HttpRequests;
import io.ktor.util.Platform;
import org.jetbrains.annotations.NotNull;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class IosDevice extends AsDevice{
    private static String api_create_project = "/api/model/create";
    private static String api_project_get = "/api/model/get";
    private static String api_project_run = "/api/model/run";
    private static String api_project_stop = "/api/model/stop";

    public IosDevice() {
        setPlatForm(PlatForm.Ios);
    }

    @Override
    public Result createProject(VirtualFile projectFile) throws Exception {
        Map<String,Object> params = new HashMap<String,Object>();
        params.put("name",projectFile.getName());
        Result<String> createRes= ApiService.postData(getApiUrl(api_create_project),params,String.class);
        return createRes;
    }

    @Override
    public Result syncProject(VirtualFile projectFile, MyWebSocketProcessHandler handler) throws Exception {
        Map<String,Object> params = new HashMap<String,Object>();
        params.put("name",projectFile.getName());
        Result<DeviceFile> res = ApiService.postData(getApiUrl(api_project_get),params,DeviceFile.class);
        DeviceFile deviceFile = null;
        if(res.getCode()==1){
            deviceFile = res.getData();
            deviceFile.convertLastModifiedToIosMs();
        }

        if(getPlatForm() == PlatForm.Ios && deviceFile == null){
            deviceFile = new DeviceFile();
            deviceFile.setFile(false);
            deviceFile.setName(projectFile.getName());
            deviceFile.setPath("~/"+projectFile.getName());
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
                    String ff = pushSyncFile(file, null);
                    if(ff.equals("a")){

                    }
                    break;
            }
        }

        return null;
    }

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

    public Result checkRunRule(VirtualFile baseDir){
        Result res = new Result();
        if (baseDir != null && baseDir.isDirectory()) {
            VirtualFile initFile = baseDir.findChild("__init__.py");
//            VirtualFile buildFile = baseDir.findChild("build.as");
            boolean hasInit = initFile != null && !initFile.isDirectory();
            if (hasInit) {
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

    @Override
    public Result stopProject(VirtualFile projectFile) throws Exception {
        Map<String,Object> params = new HashMap<String,Object>();
        params.put("name",projectFile.getName());
        Result<Object> res = ApiService.postData(getApiUrl(api_project_stop),params,Object.class);
        return res;
    }

    @Override
    public String getLogUrl() {
        return "ws://" + getIp() + ":10102/log/";
    }

    @Override
    public String getApiUrl(String childPath) {
        return "http://"+getIp()+":"+getPort()+childPath;
    }

    /**
     * 定义一个专属于上传进度的回调接口，避免冲突
     */
    @FunctionalInterface
    public interface UploadProgressCallback {
        void onProgress(int percent);
    }

    public String pushSyncFile(@NotNull SyncFile syncFile,
                               UploadProgressCallback callback) throws IOException {

        // --- 1. 构造带参数的 URL ---
        // iOS 端从 request.query 获取参数，所以必须拼接在 URL 后面
        String deviceFilePath = syncFile.getDeviceFile().getPath(); // 这已经是完整路径了

        String baseUrl = getApiUrl("/api/file/upload"); // 注意：你 iOS 写的路径是 /api/file/upload
        String urlWithParams = String.format("%s?path=%s&overwrite=true",
                baseUrl,
                URLEncoder.encode(deviceFilePath, StandardCharsets.UTF_8));

        String boundary = "AsBoundary-" + UUID.randomUUID().toString();
        String LINE_FEED = "\r\n";

        var localVirtualFile = syncFile.getLocalFile();
        // iOS 端从 MultiPart 中获取 fileName
        String fileName = localVirtualFile.getName();

        return HttpRequests.post(urlWithParams, "multipart/form-data; boundary=" + boundary)
                .connectTimeout(5000)
                .readTimeout(15000)
                .connect(request -> {
                    HttpURLConnection connection = (HttpURLConnection) request.getConnection();
                    connection.setDoOutput(true);

                    try (OutputStream outputStream = connection.getOutputStream();
                         PrintWriter writer = new PrintWriter(new OutputStreamWriter(outputStream, StandardCharsets.UTF_8), true)) {

                        // --- 2. 写入 files 字段 ---
                        // 注意：iOS 端的 GCDWebServerMultiPartFormRequest 依赖此处的 filename 属性
                        writer.append("--").append(boundary).append(LINE_FEED);
                        writer.append("Content-Disposition: form-data; name=\"files\"; filename=\"")
                                .append(URLEncoder.encode(fileName, StandardCharsets.UTF_8))
                                .append("\"").append(LINE_FEED);
                        writer.append("Content-Type: application/octet-stream").append(LINE_FEED);
                        writer.append(LINE_FEED);
                        writer.flush();

                        // --- 3. 流式写入文件内容 ---
                        try (InputStream inputStream = ReadAction.compute(localVirtualFile::getInputStream)) {
                            byte[] buffer = new byte[8192];
                            int bytesRead;
                            long totalBytesRead = 0;
                            long fileSize = localVirtualFile.getLength();

                            while ((bytesRead = inputStream.read(buffer)) != -1) {
                                outputStream.write(buffer, 0, bytesRead);
                                totalBytesRead += bytesRead;
                                if (callback != null && fileSize > 0) {
                                    callback.onProgress((int) ((totalBytesRead * 100L) / fileSize));
                                }
                            }
                            outputStream.flush();
                        }

                        // --- 4. 结束符 ---
                        // MultiPart 规范：文件内容后面要跟一个换行，再跟 boundary 结束符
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
        String remotePath = syncFile.getDeviceFile().getPath();
        String downloadUrl = getApiUrl("/api/file/get?path=")  + URLEncoder.encode(remotePath, StandardCharsets.UTF_8);

        HttpRequests.request(downloadUrl)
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
