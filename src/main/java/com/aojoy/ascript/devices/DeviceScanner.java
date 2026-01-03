package com.aojoy.ascript.devices;

import com.aojoy.ascript.http.ApiService;
import com.aojoy.ascript.http.Result;
import com.aojoy.ascript.utils.UrlConverter;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressIndicator;
import java.io.IOException;
import java.net.*;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.*;

public class DeviceScanner {

    // 使用单例 HttpClient 以复用连接池
    private static final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(500))
            .build();

    /**
     * 扫描局域网内开启了指定端口的设备，并识别 Android/iOS
     */
    public static List<AsDevice> scanLocalDevices(int port, ProgressIndicator indicator) {
        List<AsDevice> foundDevices = new CopyOnWriteArrayList<>();
        String prefix = getLocalIpPrefix();

        if (prefix == null) return new ArrayList<>();

        // 并行扫描：50个线程同时探测 254 个 IP
        ExecutorService executor = Executors.newFixedThreadPool(50);
        CountDownLatch latch = new CountDownLatch(254);

        // 在 DeviceScanner.java 的 scanLocalDevices 方法中修改
        for (int i = 1; i <= 254; i++) {
            final int current = i;
            final String targetIp = prefix + i;

            executor.submit(() -> {
                try {
                    if (indicator != null) {
                        // 更新进度条文字
                        indicator.setText2("正在检测: " + targetIp);
                        // 更新进度条百分比 (254步)
                        indicator.setFraction((double) current / 254.0);

                        // 检查用户是否点击了取消按钮
                        indicator.checkCanceled();
                    }

                    if (isPortOpen(targetIp, port, 500)) {
                        AsDevice.PlatForm probeDevicePlatform = null;
                        try {
                            probeDevicePlatform = probeDevicePlatform(String.format("http://%s:%d", targetIp, port));
                            AsDevice device = switch (probeDevicePlatform){
                                case Android -> new AndroidDevice();
                                case Ios -> new IosDevice();
                                default -> throw new IllegalStateException("Unexpected value: " + probeDevicePlatform);
                            };
                            final String lastOctet = targetIp.substring(targetIp.lastIndexOf('.') + 1);
                            device.setIp(targetIp);
                            device.setName((probeDevicePlatform == AsDevice.PlatForm.Android ? "Android-" : "iOS-") + lastOctet);
                            device.setPort(port);
                            device.setPlatForm(probeDevicePlatform);
                            device.setConnectionMode(AsDevice.ConnectionMode.LocalIP);

                            if (device != null) {
                                foundDevices.add(device);
                            }
                        } catch (Exception e) {
                            e.printStackTrace();
                        }

                    }
                } catch (ProcessCanceledException e) {
                    // 用户取消了扫描，可以在这里提前结束任务
                    throw e;
                } finally {
                    latch.countDown();
                }
            });
        }

        try {
            latch.await(20, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {}

        executor.shutdownNow();
        return new ArrayList<>(foundDevices);
    }

    public static AsDevice.PlatForm probeDevicePlatform(String url) throws Exception {
        url = UrlConverter.combineUrl(url,"/api/model/pip");
        Result res = ApiService.postData(url,new HashMap<>(),Result.class);
        if(res!=null){
            if(res.getCode()==1){
                return AsDevice.PlatForm.Android;
            }else{
                throw new Exception(res.getMessage());
            }
        }else{
            return AsDevice.PlatForm.Ios;
        }

        // 先用局部变量判断，解决内部类访问 final 变量限制


//        try {
//            // Android 识别路径
////            String url = String.format("http://%s:%d/test.html", ip, port);
//            HttpRequest request = HttpRequest.newBuilder()
//                    .uri(URI.create(url))
//                    .timeout(Duration.ofMillis(800))
//                    .GET()
//                    .build();
//
//            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
//
//            // 路径存在即为 Android
//            if (response.statusCode() == 200) {
//                detectedType = AsDevice.PlatForm.Android;
//            }
//        } catch (Exception e) {
//            // 访问不到 test.html 保持默认 iOS
//        }
//
//        return detectedType;

//        // 定义 final 副本供内部类使用
//        final AsDevice.PlatForm finalType = detectedType;
//        final String deviceId = ip + ":" + port;
//        final String lastOctet = ip.substring(ip.lastIndexOf('.') + 1);
//
//        AsDevice device = null;
//
//        if(finalType == AsDevice.PlatForm.Android){
//            device = new AndroidDevice();
//        }
//
//        if(finalType == AsDevice.PlatForm.Ios){
//            device = new IosDevice();
//        }
//
//        device.setIp(ip);
//        device.setName((finalType == AsDevice.PlatForm.Android ? "Android-" : "iOS-") + lastOctet);
//        device.setIp(ip);
//        device.setPort(port);
//        device.setPlatForm(finalType);
//        device.setConnectionMode(AsDevice.ConnectionMode.LocalIP);
//
//        return device;
    }

    public static boolean isPortOpen(String address, int defaultPort, int timeout) {
        String host = address;
        int port = defaultPort;

        // 1. 尝试将地址解析为 URI（处理 http:// 等情况）
        if (address.contains("://")) {
            try {
                URI uri = new URI(address);
                host = uri.getHost(); // 提取域名或 IP
                port = uri.getPort(); // 提取 URL 中的端口

                // 2. 如果 URL 中没有显式端口 (port == -1)，根据协议分配默认值
                if (port == -1) {
                    if ("https".equalsIgnoreCase(uri.getScheme())) {
                        port = 443;
                    } else if ("http".equalsIgnoreCase(uri.getScheme())) {
                        port = 80;
                    } else {
                        port = defaultPort; // 其他协议使用传入的默认端口
                    }
                }
            } catch (URISyntaxException e) {
                // 如果解析失败，回退到原始字符串逻辑
                host = address;
            }
        }

        // 3. 执行 Socket 连接测试
        try (Socket socket = new Socket()) {
            if (host == null) return false;
            socket.connect(new InetSocketAddress(host, port), timeout);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static String getLocalIpPrefix() {
        try {
            String host = InetAddress.getLocalHost().getHostAddress();
            if (host.contains(".")) {
                return host.substring(0, host.lastIndexOf('.') + 1);
            }
        } catch (UnknownHostException ignored) {}
        return null;
    }

//    public static Result<String> preCheckDevice(AsDevice asDevice){
//        switch (asDevice.getConnectionMode()){
//            case LocalIP:
//                if(!isPortOpen(asDevice.getIp(),asDevice.getPort(),1000)){
//                    return Result.withFailed(String.format("%s:%s 连接失败",asDevice.getIp(),asDevice.getPort()));
//                }
//
//                AsDevice tempDevice = probeDevicePlatform(asDevice.getIp(),asDevice.getPort());
//                asDevice.setPlatForm(tempDevice.getPlatForm());
//
//                break;
//            case PublicIP:
//                if(!isPortOpen(asDevice.getIp(),8080,3000)){
//                    return Result.withFailed(String.format("%s 连接失败",asDevice.getIp()));
//                }
//
//                asDevice.setPlatForm(AsDevice.PlatForm.Android);
//                break;
//            case ADB:
//                break;
//        }
//
//        return Result.withOK();
//    }

}