package com.aojoy.ascript.http;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.intellij.util.io.HttpRequests;
import com.intellij.util.io.RequestBuilder;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

public class ApiService {
    private static final Gson gson = new Gson();

    public static String Cookie = null;

    /**
     * GET 请求
     */
    public static <T> Result<T> fetchData(String url, Type dataType) {
        try {
            return baseGetBuilder(url)
                    .connectTimeout(5000)
                    .readTimeout(5000)
                    .connect(request -> {
                        String json = request.readString();
                        Type fullType = new ParameterizedTypeImpl(Result.class, new Type[]{dataType});
                        return gson.fromJson(json, fullType);
                    });
        } catch (Exception e) {
            return createErrorResult(e);
        }
    }

    public static RequestBuilder baseGetBuilder(String url){
        return HttpRequests.request(url)
                .tuner(connection -> {
                    // 在这里设置 Header，效果等同于 JS 的 document.cookie
                    connection.setRequestProperty("Cookie", "airscript=" + Cookie);
                });
    }

    public static RequestBuilder basePostBuilder(@NotNull String url, @Nullable String contentType){
        return HttpRequests.post(url, contentType)
                .tuner(connection -> {
                    // 在这里设置 Header，效果等同于 JS 的 document.cookie
                    connection.setRequestProperty("Cookie", "airscript=" + Cookie);
                });
    }

    public static <T> Result<T> postData(String url, Map<String, Object> params, Type dataType) {
        if (url == null) {
            return createErrorResult(new Exception("地址错误"));
        }

        try {
            // ... (参数编码逻辑保持不变)
            String formBody = params.entrySet().stream()
                    .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "=" +
                            URLEncoder.encode(String.valueOf(e.getValue()), StandardCharsets.UTF_8))
                    .collect(Collectors.joining("&"));

            HttpRequests.RequestProcessor<Result<T>> processor = request -> {
                try {
                    request.write(formBody);

                    HttpURLConnection conn = (HttpURLConnection) request.getConnection();
                    int statusCode = conn.getResponseCode();
                    String responseContent = request.readString();

                    // 处理 HTTP 错误
                    if (statusCode >= 400) {
                        // 这里可以根据 statusCode 进一步细分：404 找不到, 500 服务器崩了
                        return createErrorResult(new Exception("服务器响应异常 (HTTP " + statusCode + ")"));
                    }

                    Type fullType = new ParameterizedTypeImpl(Result.class, new Type[]{dataType});
                    return gson.fromJson(responseContent, fullType);

                } catch (IOException e) {
                    // 在处理器内部捕获 IO 异常，通常是读取流或响应时断开
                    return createErrorResult(new Exception("数据读取中断: " + e.getMessage()));
                }
            };

            return basePostBuilder(url, "application/x-www-form-urlencoded")
                    .connectTimeout(5000)
                    .readTimeout(5000)
                    .connect(processor);

        } catch (java.net.ConnectException | java.net.UnknownHostException e) {
            // 【关键】捕获网络完全不通的情况
            return createErrorResult(new Exception("无法连接到服务器，请确保 手机端AScript App处于运行状态。"));
        } catch (java.net.SocketTimeoutException e) {
            // 【关键】捕获连接或读取超时
            return createErrorResult(new Exception("网络连接超时，请重试"));
        }catch (IOException e) {
            String message = e.getMessage();
            if (message != null && message.contains("Unexpected end of file from server")) {
                return createErrorResult(new Exception("通信链路中断：请确保 手机端AScript App 处于运行状态。"));
            }
            // 其他 IO 异常处理
            return createErrorResult(e);
        } catch (Exception e) {
            // 其他未知错误
            return createErrorResult(e);
        }
    }

    /**
     * 辅助方法：截取响应内容的前一小段，防止错误信息撑爆 UI
     */
    private static String getSnippet(String content) {
        if (content == null) return "";
        String clean = content.replace("\n", " ").replace("\r", " ").trim();
        return clean.length() > 150 ? clean.substring(0, 150) + "..." : clean;
    }

    private static <T> Result<T> createErrorResult(Exception e) {
        Result<T> errorResult = new Result<>();
        errorResult.setCode(500);
        errorResult.setMessage("请求失败: " + e.getMessage());
        return errorResult;
    }

    private static class ParameterizedTypeImpl implements ParameterizedType {
        private final Class<?> raw;
        private final Type[] args;
        public ParameterizedTypeImpl(Class<?> raw, Type[] args) { this.raw = raw; this.args = args; }
        @Override public Type[] getActualTypeArguments() { return args; }
        @Override public Type getRawType() { return raw; }
        @Override public Type getOwnerType() { return null; }
    }
}