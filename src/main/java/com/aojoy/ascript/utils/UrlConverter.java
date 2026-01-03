package com.aojoy.ascript.utils;

import java.net.URI;
import java.net.URISyntaxException;

public class UrlConverter {

    /**
     * 将 ide 控制地址转换为 websocket 日志地址
     * 转换规则：
     * 1. http -> ws
     * 2. ide.airscript.cn -> ws.airscript.cn
     * 3. 端口 9096 -> 10102
     * 4. 结尾追加 /log/
     */
    public static String convertToWsLogUrl(String sourceUrl) {
        if (sourceUrl == null || !sourceUrl.startsWith("http")) {
            return sourceUrl;
        }

        try {
            URI uri = new URI(sourceUrl);

            // 1. 协议转换: http -> ws, https -> wss
            String newScheme = uri.getScheme().replace("http", "ws");

            // 2. 域名转换: ide.airscript.cn -> ws.airscript.cn
            String newHost = uri.getHost();
            if (newHost != null && newHost.startsWith("ide.")) {
                newHost = newHost.replaceFirst("ide\\.", "ws.");
            }

            // 3. 路径转换 (核心逻辑)
            String path = uri.getPath();
            if (path == null) path = "/";

            // 将路径中的 9096 替换为 10102
            if (path.contains("9096")) {
                path = path.replace("9096", "10102");
            }

            // 确保路径以 /log/ 结尾 (且处理重复斜杠)
            if (!path.endsWith("/log/")) {
                path = path.replaceAll("/+$", "") + "/log/";
            }

            // 4. 端口处理
            // 根据你的预期输出 ws://ws.airscript.cn/1/43/10102/log/
            // 这里端口应该是 -1 (不显示端口)，因为 10102 已经进到 path 里了
            int newPort = -1;

            // 重新构建
            return new URI(newScheme, null, newHost, newPort, path, uri.getQuery(), null).toString();

        } catch (URISyntaxException e) {
            // 兜底逻辑
            return sourceUrl.replace("http", "ws")
                    .replace("ide.", "ws.")
                    .replace("9096", "10102")
                    .replaceAll("/+$", "") + "/log/";
        }
    }

    public static String combineUrl(String base, String subPath) {
        if (base == null) return subPath;
        if (subPath == null) return base;

        // 1. 去掉 base 末尾的所有斜杠
        String cleanBase = base.replaceAll("/+$", "");

        // 2. 去掉 subPath 开头的所有斜杠
        String cleanSubPath = subPath.replaceAll("^/+", "");

        // 3. 使用单个斜杠连接
        return cleanBase + "/" + cleanSubPath;
    }

//    public static void main(String[] args) {
//        String input = "http://ide.airscript.cn/1/3/9096/";
//        String output = convertToWsLogUrl(input);
//        System.out.println("转换前: " + input);
//        System.out.println("转换后: " + output);
//    }
}