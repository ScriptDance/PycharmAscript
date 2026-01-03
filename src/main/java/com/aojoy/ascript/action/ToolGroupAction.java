package com.aojoy.ascript.action;

import com.aojoy.ascript.devices.AndroidAdbDevice;
import com.aojoy.ascript.devices.AsDevice;
import com.aojoy.ascript.run.MyScriptRunConfiguration;
import com.intellij.execution.RunManager;
import com.intellij.execution.RunnerAndConfigurationSettings;
import com.intellij.openapi.actionSystem.*;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class ToolGroupAction extends ActionGroup {

    public ToolGroupAction() {
        // 设置默认文案，防止在没有触发 update 前显示空白
        super("AScript 工具箱", true);
    }

    @Override
    public @NotNull ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.BGT;
    }

    // 关键点 1：显式声明这是一个弹出菜单
//    @Override
//    public boolean isPopup() {
//        return true;
//    }

    @Override
    public void update(@NotNull AnActionEvent e) {
        // 关键点 2：必须保证可见和启用
        e.getPresentation().setEnabledAndVisible(true);
        // 确保它在 UI 上以文件夹/下拉形式展现
        e.getPresentation().setPopupGroup(true);
    }

//    @Override
//    public AnAction @NotNull [] getChildren(@Nullable AnActionEvent e) {
//        List<AnAction> actions = new ArrayList<>();
//
//        // 关键点 3：创建一个绝对可见的子项
//        // 如果你的 ToolAction 还是不行，请先用这里的匿名类测试
//        actions.add(new AnAction("测试子菜单项") {
//            @Override
//            public void actionPerformed(@NotNull AnActionEvent e) {
//                System.out.println("Clicked!");
//            }
//
//            @Override
//            public void update(@NotNull AnActionEvent e) {
//                e.getPresentation().setEnabledAndVisible(true);
//            }
//        });
//
//        return actions.toArray(new AnAction[0]);
//    }


    @Override
    public AnAction @NotNull [] getChildren(@Nullable AnActionEvent e) {
        if (e == null) return AnAction.EMPTY_ARRAY;
        Project project = e.getProject();
        if (project == null) return AnAction.EMPTY_ARRAY;

        // 获取当前运行配置
        MyScriptRunConfiguration myConfig = getConfig(project);
        if (myConfig == null) return AnAction.EMPTY_ARRAY;

        // 获取选中的设备
        AsDevice device = myConfig.getSelectedDevice();
        if (device == null) return AnAction.EMPTY_ARRAY;

        List<AnAction> actions = new ArrayList<>();

//         核心逻辑：根据设备类型动态生成菜单
        if (device.getPlatForm() == AsDevice.PlatForm.Android) {
            // 确保 ToolAction 构造函数中设置了文本，否则会显示为空行

//            if(device.getConnectionMode() == AsDevice.ConnectionMode.ADB){
//
//            }
            actions.add(new RunScrcpyAction("投屏", device));


            DefaultActionGroup viewGroup = new DefaultActionGroup("控件检索", true);
            viewGroup.add(new WebAction("App控件检索",device.getApiUrl("/website/src/vtree.html")));
            viewGroup.add(new WebAction("网页控件检索",device.getApiUrl("/website/src/webvtree.html")));
            actions.add(viewGroup);
            actions.add(new Separator());
            actions.add(new WebAction("图色助手",device.getApiUrl("/website/src/screen.html?plug=FindColors")));
            actions.add(new Separator());
            DefaultActionGroup yoloGroup = new DefaultActionGroup("Yolo目标检测", true);
            yoloGroup.add(new WebAction("Yolo标注训练",device.getApiUrl("/website/src/label.html")));
            yoloGroup.add(new WebAction("模型库","https://card.nspirit.cn/mlist.html"));
            actions.add(yoloGroup);
            actions.add(new Separator());
            actions.add(new WebAction("UI生成器","http://ui.ascript.cn/"));
            actions.add(new WebAction("插件中心","http://ascript.cn/docs/android/api/plug/pluglist"));
            actions.add(new Separator());
            DefaultActionGroup exportGroup = new DefaultActionGroup("导出与上传分发", true);
            exportGroup.add(new DownloadWebFileAction("导出小程序包",device.getApiUrl("/api/model/export?name="+project.getName())));
            exportGroup.add(new WebAction("上传分发小程序","http://py.airscript.cn/admin/apply/list/create"));
            exportGroup.add(new Separator());
            exportGroup.add(new DownloadWebFileAction("导出为插件",device.getApiUrl("/api/model/exportplug?name="+project.getName())));
            exportGroup.add(new WebAction("上传分发小程序","https://py.airscript.cn/admin/plug/list/create"));
            exportGroup.add(new Separator());
            actions.add(exportGroup);

        } else if (device.getPlatForm() == AsDevice.PlatForm.Ios) {
            actions.add(new WebAction("App控件检索",device.getApiUrl("/vtree.html")));
            actions.add(new WebAction("图色检索",device.getApiUrl("/screen.html")));
            actions.add(new WebAction("Yolo标注工具",device.getApiUrl("/label.html")));
            actions.add(new Separator());
            DefaultActionGroup exportGroup = new DefaultActionGroup("导出与上传分发", true);
            exportGroup.add(new DownloadWebFileAction("导出小程序包",device.getApiUrl("/api/module/export?name="+project.getName())));
            exportGroup.add(new WebAction("上传分发小程序","http://py.airscript.cn/admin/apply/list/create"));
            exportGroup.add(new Separator());
            actions.add(exportGroup);
        }

//         如果需要，可以在此处添加通用工具项
        actions.add(new Separator());
        DefaultActionGroup serviceGroup = new DefaultActionGroup("云服务", true);
        serviceGroup.add(new WebAction("云群控","http://control.ascript.cn:8088/"));
        serviceGroup.add(new WebAction("云数据库","http://mysql.nspirit.cn/"));
        actions.add(serviceGroup);
         actions.add(new Separator());
         actions.add(new WebAction("开发者后台","http://as.airscript.cn/"));

        return actions.toArray(new AnAction[0]);
    }

    /**
     * 获取当前的运行配置
     */
    private MyScriptRunConfiguration getConfig(Project project) {
        RunnerAndConfigurationSettings settings = RunManager.getInstance(project).getSelectedConfiguration();
        if (settings != null && settings.getConfiguration() instanceof MyScriptRunConfiguration) {
            return (MyScriptRunConfiguration) settings.getConfiguration();
        }
        return null;
    }
}