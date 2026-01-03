package com.aojoy.ascript.utils;

import java.net.ServerSocket;

public class NetUtils {
    public static int findFreePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (Exception e) {
            return -1;
        }
    }
}