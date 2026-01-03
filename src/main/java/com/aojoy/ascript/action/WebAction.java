package com.aojoy.ascript.action;

import com.aojoy.ascript.dialog.AsWebDialog;
import com.aojoy.ascript.http.ApiService;
import com.intellij.ide.BrowserUtil;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.util.NlsActions;
import com.intellij.ui.jcef.JBCefApp;
import com.intellij.ui.jcef.JBCefBrowser;
import com.intellij.ui.jcef.JBCefCookieManager;
import org.cef.CefApp;
import org.cef.network.CefCookie;
import org.cef.network.CefCookieManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class WebAction extends AnAction {
    private String url;
    private final JBCefBrowser browser = new JBCefBrowser();

    public WebAction(@Nullable @NlsActions.ActionText String text,String url) {
        super(text);
        this.url = url;

    }
    @Override
    public void actionPerformed(@NotNull AnActionEvent anActionEvent) {
        BrowserUtil.browse(url);

//        new AsWebDialog("https://ide.airscript.cn").show();


// 4. 加载 URL
//        browser.loadURL("https://ide.airscript.cn");
    }
}
