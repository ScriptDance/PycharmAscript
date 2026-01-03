package com.aojoy.ascript.dialog;

import com.aojoy.ascript.http.ApiService;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.ui.jcef.JBCefBrowser;
import org.cef.network.CefCookie;
import org.cef.network.CefCookieManager;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;

public class AsWebDialog extends DialogWrapper {
    private final JBCefBrowser browser;

    public AsWebDialog(String url) {
        super(true);
        this.browser = new JBCefBrowser();
        setTitle("内嵌浏览器");

        // 先设置 Cookie（参考之前的代码）
        // ...
//
//        if(ApiService.Cookie!=null){
//            CefCookieManager cookieManager = CefCookieManager.getGlobalManager();
//
//            // 2. 创建 Cookie 对象
//            CefCookie cookie = new CefCookie(
//                    "airscript",      // name
//                    ApiService.Cookie,     // value
//                    "airscript.cn", // domain (确保匹配你的域名)
//                    "/",             // path
//                    false,           // secure
//                    false,           // httponly
//                    null,            // creation
//                    null,            // lastAccess
//                    false,           // hasExpires
//                    null             // expires
//            );
//
//            // 3. 将 Cookie 注入管理器
//            // 注意：第一个参数是 URL，用于关联该 Cookie 的作用域
//            cookieManager.setCookie(url, cookie);
//        }

//        browser.loadURL(url);
//        init(); // 初始化窗口
    }

    @Override
    protected @Nullable JComponent createCenterPanel() {
        // 必须返回这个组件，否则 IDE 不会渲染浏览器
        return browser.getComponent();
    }
}