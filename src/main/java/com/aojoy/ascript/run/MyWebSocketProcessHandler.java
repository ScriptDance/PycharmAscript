package com.aojoy.ascript.run;

import com.aojoy.ascript.dao.WsMsg;
import com.aojoy.ascript.devices.AsDevice;
import com.google.gson.Gson;
import com.intellij.execution.process.AnsiEscapeDecoder;
import com.intellij.execution.process.ProcessHandler;
import com.intellij.execution.process.ProcessOutputTypes;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Key;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.CompletionStage;

/**
 * 核心思路：
 * 1. 继承基础 ProcessHandler，完全避开 OS 进程相关的报错。
 * 2. 实现 AnsiEscapeDecoder.ColoredTextAcceptor，手动支持 ANSI 变色。
 */
public class MyWebSocketProcessHandler extends ProcessHandler implements AnsiEscapeDecoder.ColoredTextAcceptor {
    private final AsDevice device;
    private final Project project;
    private WebSocket webSocket;
    private final Gson gson = new Gson();

    // 手动集成 ANSI 解码器
    private final AnsiEscapeDecoder myAnsiDecoder = new AnsiEscapeDecoder();

    private static final String COLOR_GRAY = "\u001B[90m";
    private static final String COLOR_RESET = "\u001B[0m";


    public MyWebSocketProcessHandler(@NotNull Project project,@NotNull AsDevice device) {
        this.project = project;
        this.device = device;
    }

    @Override
    public void startNotify() {
        super.startNotify();
        connect();
    }

    private void connect() {
        String url = device.getLogUrl();
        notifyColoredText("正在连接设备日志端口: " + url+"\n",ProcessOutputTypes.SYSTEM);
//        notifyColoredText(COLOR_GRAY + "正在连接设备日志: " + url + "..." + COLOR_RESET + "\n", ProcessOutputTypes.SYSTEM);
//        String prefix = String.format("%s%s%s [%s] ", COLOR_GRAY, "正在连接设备日志:", COLOR_RESET, url);
//        notifyColoredText(prefix,ProcessOutputTypes.SYSTEM);
        HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build()
                .newWebSocketBuilder()
                .buildAsync(URI.create(url), new WebSocketListener())
                .exceptionally(t -> {
                    notifyColoredText("连接失败: " + t.getMessage() + "\n", ProcessOutputTypes.STDERR);
                    if (!isProcessTerminated()) notifyProcessTerminated(1);
                    return null;
                });
    }

    // --- 实现变色逻辑 ---

    private void notifyColoredText(String text, Key outputType) {
        // 解码 ANSI 码并回调下面的 coloredTextAvailable
        myAnsiDecoder.escapeText(text, outputType, this);
    }

    @Override
    public void coloredTextAvailable(@NotNull String text, @NotNull Key attributes) {
        // 真正把解码后的颜色字符发给控制台
        super.notifyTextAvailable(text, attributes);
    }

    // --- 停止按钮逻辑 ---

    @Override
    protected void destroyProcessImpl() {
        // 发送停止
        // ⚡️ 修复点：使用 guessProjectDir 代替 getProjectFile
        try {
            VirtualFile projectDir = com.intellij.openapi.project.ProjectUtil.guessProjectDir(project);
            if (projectDir != null) {
                device.stopProject(projectDir);
            } else {
                // 如果实在找不到目录，可以尝试传入 null 或者处理异常
                // device.stopProject(null);
            }
        } catch (Exception e) {
            // 停止脚本时的异常通常不应崩溃，建议打印到控制台
            notifyColoredText("停止设备任务失败: " + e.getMessage() + "\n", ProcessOutputTypes.STDERR);
        }

        // 关闭 WebSocket
        if (webSocket != null) {
            webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "stop");
        }
        notifyProcessTerminated(0);
    }

    @Override
    protected void detachProcessImpl() {
        notifyProcessTerminated(0);
    }

    @Override
    public boolean detachIsDefault() { return false; }

    @Nullable
    @Override
    public OutputStream getProcessInput() { return null; }

    // --- WebSocket 监听 ---

    private class WebSocketListener implements WebSocket.Listener {
        private final StringBuilder buffer = new StringBuilder();

        @Override
        public void onOpen(WebSocket webSocket) {
            MyWebSocketProcessHandler.this.webSocket = webSocket;
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            buffer.append(data);
            if (last) {
                processJson(buffer.toString());
                buffer.setLength(0);
            }
            webSocket.request(1);
            return null;
        }

        private void processJson(String json) {
            try {
                WsMsg wsMsg = gson.fromJson(json, WsMsg.class);
                if (wsMsg == null || wsMsg.getMsg() == null) return;

                String rawMsg = wsMsg.getMsg();
                Key contentKey = "e".equalsIgnoreCase(wsMsg.getType()) ? ProcessOutputTypes.STDERR : ProcessOutputTypes.STDOUT;

                // 1. 处理纯换行
                if (rawMsg.equals("\n") || rawMsg.equals("\r\n")) {
                    notifyColoredText(rawMsg, contentKey);
                    return;
                }

                // 2. 构造前缀：将时间戳和项目名都包裹在 GRAY 和 RESET 之间
                String time = wsMsg.getTime();
                String shortTime = (time != null && time.length() > 19) ? time.substring(11, 19) : (time != null ? time : "--:--:--");

                // 核心修改：让 [项目名] 也在 COLOR_RESET 之前
                String prefix = String.format("%s%s [%s] %s", COLOR_GRAY, shortTime, project.getName(), COLOR_RESET);

                // 3. 换行拆分处理
                String[] lines = rawMsg.split("\n", -1);
                for (int i = 0; i < lines.length; i++) {
                    String line = lines[i];
                    if (!line.isEmpty()) {
                        // 打印灰色前缀 + 原始颜色的正文
                        notifyColoredText(prefix + line, contentKey);
                    }
                    // 处理行尾换行
                    if (i < lines.length - 1) {
                        notifyColoredText("\n", contentKey);
                    }
                }
            } catch (Exception e) {
                // 如果解析 JSON 失败，直接输出原字符串
                notifyColoredText(json, ProcessOutputTypes.STDOUT);
            }
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            if (!isProcessTerminated()) notifyProcessTerminated(0);
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            notifyColoredText("WebSocket 错误: " + error.getMessage() + "\n", ProcessOutputTypes.STDERR);
            if (!isProcessTerminated()) notifyProcessTerminated(1);
        }
    }
}