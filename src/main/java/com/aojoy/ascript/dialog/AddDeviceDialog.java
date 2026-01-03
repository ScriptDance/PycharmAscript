package com.aojoy.ascript.dialog;

import com.aojoy.ascript.devices.*;
import com.aojoy.ascript.http.ApiService;
import com.aojoy.ascript.http.Result;
import com.aojoy.ascript.stroge.DeviceManagerService;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.ui.ValidationInfo;
import com.intellij.util.ui.FormBuilder;
import com.intellij.util.ui.JBUI;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.awt.*;

public class AddDeviceDialog extends DialogWrapper {
    private final JTextField nameField = new JTextField();
//    private final ComboBox<AsDevice.PlatForm> platformCombo = new ComboBox<>(new AsDevice.PlatForm[]{AsDevice.PlatForm.Android, AsDevice.PlatForm.Ios});
    private final ComboBox<String> modeCombo = new ComboBox<>(new String[]{"局域网", "公网", "ADB"});
    private final JLabel addressLabel = new JLabel("局域网 IP:");
    private final JTextField ipField = new JTextField("192.168.0.0");
    private final JTextField portField = new JTextField("9096");
    private final JPasswordField passwordField = new JPasswordField();

    private JPanel portRow;
    private JPanel passwordRow;
    private final AsDevice existingDevice;

    public AddDeviceDialog(@Nullable AsDevice device) {
        super(true);
        this.existingDevice = device;
        setTitle(device == null ? "新增设备配置" : "修改设备配置");
        setOKButtonText("验证并保存"); // 明确告知用户会进行验证
        init();
        if (device != null) fillData(device);
    }

    private void fillData(AsDevice device) {
        nameField.setText(device.getName());
//        platformCombo.setSelectedItem(device.getPlatForm());
        ipField.setText(device.getIp());
        portField.setText(String.valueOf(device.getPort()));
        String mode = switch (device.getConnectionMode()) {
            case PublicIP -> "公网";
            case ADB -> "ADB";
            default -> "局域网";
        };
        modeCombo.setSelectedItem(mode);
        updateUiByMode(mode);
    }

    @Override
    protected JComponent createCenterPanel() {
        portRow = FormBuilder.createFormBuilder().addLabeledComponent("端口号:", portField).getPanel();
        passwordRow = FormBuilder.createFormBuilder().addLabeledComponent("连接密码:", passwordField).getPanel();
        passwordRow.setVisible(false);

        modeCombo.addActionListener(e -> updateUiByMode((String) modeCombo.getSelectedItem()));

        JPanel mainPanel = FormBuilder.createFormBuilder()
                .setVerticalGap(12)
                .addLabeledComponent("设备名称:", nameField)
//                .addLabeledComponent("目标平台:", platformCombo)
                .addLabeledComponent("连接方式:", modeCombo)
                .addSeparator(15)
                .addLabeledComponent(addressLabel, ipField)
                .addComponent(portRow)
                .addComponent(passwordRow)
                .addComponentFillVertically(new JPanel(), 0)
                .getPanel();

        mainPanel.setBorder(JBUI.Borders.empty(20, 30));
        mainPanel.setPreferredSize(new Dimension(500, 450));
        return mainPanel;
    }

    private void updateUiByMode(String selected) {
        boolean isPublic = "公网".equals(selected);
        boolean isAdb = "ADB".equals(selected);

        // 控制显示/隐藏
        portRow.setVisible(!isPublic && !isAdb);
        passwordRow.setVisible(isPublic);

        // 更新标签文本
        addressLabel.setText(isAdb ? "设备序列号:" : (isPublic ? "公网地址:" : "局域网 IP:"));

        // --- 新增逻辑：根据模式自动填充默认 IP ---
        if (isPublic) {
            // 如果当前是空的或者还是默认的局域网IP，则切换为公网默认模板
            if (ipField.getText().trim().isEmpty() || ipField.getText().equals("192.168.0.0")) {
                ipField.setText("http://ide.airscript.cn/1/?/9096/");
            }
        } else if (isAdb) {
            // ADB 模式通常为空或提示输入序列号
            if (ipField.getText().contains("http://") || ipField.getText().equals("192.168.0.0")) {
                ipField.setText("");
            }
        } else {
            // 切换回局域网
            if (ipField.getText().contains("http://") || ipField.getText().isEmpty()) {
                ipField.setText("192.168.0.0");
            }
        }
    }

    private AsDevice okDevice;

    @Override
    protected void doOKAction() {
        String ip = ipField.getText().trim();
        String modeStr = (String) modeCombo.getSelectedItem();
//        AsDevice.PlatForm selectedPlatform = (AsDevice.PlatForm) platformCombo.getSelectedItem();

        // 获取端口，如果是ADB则为0
        int port;
        try {
            port = "ADB".equals(modeStr) ? 0 : Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException e) {
            Messages.showErrorDialog("端口格式不正确", "校验失败");
            return;
        }

        final Result[] results = new Result[1];

        ProgressManager.getInstance().run(new Task.Modal(null, "正在验证设备身份及平台...", true) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                indicator.setIndeterminate(true);
                try {
                    okDevice = guessDevice();
                    results[0] = Result.withOK();
                } catch (Exception e) {
                    if(e.getMessage().contains("AScript公网访问")){
                        results[0] = Result.error("公网密码有误");
                    }else{
                        results[0] = Result.error(e.getMessage());
                    }

                }
            }

            @Override
            public void onFinished() {
                ApplicationManager.getApplication().invokeLater(() -> {
                    if(results[0].getCode()==Result.SUCCESS){
                        saveAndClose(okDevice);
                    }else{
                        Messages.showErrorDialog(results[0].getMessage(), "验证失败");
                    }
                });
            }
        });
    }

    private void saveAndClose(AsDevice newDevice) {
//        AsDevice newDevice = getCreatedDevice();
        // 这里建议使用你自己逻辑生成的 ID，例如 ip:port
        String targetId = newDevice.getIp() + ":" + newDevice.getPort();

        var service = DeviceManagerService.getInstance();
        boolean isConflict = service.getState().queryAllDevice().containsKey(targetId);

        if (isConflict && (existingDevice == null || !existingDevice.getIp().concat(":").concat(String.valueOf(existingDevice.getPort())).equals(targetId))) {
            int exitCode = Messages.showYesNoDialog("已存在相同地址的设备，是否覆盖？", "冲突提示", "覆盖", "取消", Messages.getQuestionIcon());
            if (exitCode == Messages.NO) return;
        }

        service.getState().addDevice(newDevice);
        // 调用 super 才能真正关闭对话框并返回 OK
        super.doOKAction();
    }

    public AsDevice guessDevice() throws Exception {
        String modeStr = (String) modeCombo.getSelectedItem();

        String ipOrSerial = ipField.getText().trim();

        // --- 逻辑分支 A: ADB 模式 ---
        if ("ADB".equals(modeStr)) {
            // 直接创建 AndroidAdbDevice，并将 ipField 的内容作为序列号传入
            // status 默认传 "device"，具体的验证由 AndroidAdbDevice 内部 lazy 逻辑处理
            AndroidAdbDevice adbDevice = new AndroidAdbDevice(ipOrSerial, "device");
            // 同样同步 UI 上的其他字段
            adbDevice.setName(nameField.getText().trim());
            // 注意：AndroidAdbDevice 构造函数里已经设置了 ConnectionMode.ADB

            if(!adbDevice.validateApiLink()){
                throw  new Exception(String.format("%s: ADB连接失败",ipOrSerial));
            }

            return adbDevice;
        }

        AsDevice device = null;
        AsDevice.ConnectionMode connectionMode =switch (modeStr){
            case "局域网"-> AsDevice.ConnectionMode.LocalIP;
            case "公网" -> AsDevice.ConnectionMode.PublicIP;
            case "ADB" -> AsDevice.ConnectionMode.ADB;
            default -> throw new IllegalStateException("Unexpected value: " + modeStr);
        };

        String ip = ipField.getText().trim();
        int port = Integer.parseInt(portField.getText().trim());

        if(connectionMode == AsDevice.ConnectionMode.LocalIP || connectionMode == AsDevice.ConnectionMode.PublicIP){
            String guessHost = ip;
            if(connectionMode == AsDevice.ConnectionMode.PublicIP){
                port = -1;
                // 设置token ，防止公网出错
                ApiService.Cookie = new String(passwordField.getPassword());
            }

            if(connectionMode == AsDevice.ConnectionMode.LocalIP){
                guessHost = "http://"+ip +":"+port;
            }

            if(!DeviceScanner.isPortOpen(ip,port,3000)){
                throw new Exception(String.format("%s:%s 连接失败",ip,port));
            }

//           AsDevice probeDevicePlatform = ;
           device = switch (DeviceScanner.probeDevicePlatform(guessHost)){
               case Ios -> new IosDevice();
               case Android -> new AndroidDevice();
               default -> throw new IllegalStateException("Unexpected value: " + guessHost);
           };

        }else{
            device = new AndroidDevice();
        }

        device.setPassWord(new String(passwordField.getPassword()));
        device.setConnectionMode(connectionMode);
        device.setName(nameField.getText().trim());
        device.setIp(ipField.getText().trim());
        device.setPort(port);
        return device;
    }

    @Nullable
    @Override
    protected ValidationInfo doValidate() {
        if (nameField.getText().trim().isEmpty()) return new ValidationInfo("名称不能为空", nameField);
        if (ipField.getText().trim().isEmpty()) return new ValidationInfo("地址不能为空", ipField);

        String modeStr = (String) modeCombo.getSelectedItem();

        // 1. 公网模式校验密码
        if ("公网".equals(modeStr)) {
            if (passwordField.getPassword().length == 0) {
                return new ValidationInfo("公网连接必须输入密码", passwordField);
            }
        }

        // 2. 只有在“局域网”模式下才校验端口号
        // 修改处：将 !"ADB".equals(modeStr) 改为 "局域网".equals(modeStr)
        if ("局域网".equals(modeStr)) {
            try {
                String portText = portField.getText().trim();
                if (portText.isEmpty()) return new ValidationInfo("端口号不能为空", portField);

                int p = Integer.parseInt(portText);
                if (p <= 0 || p > 65535) return new ValidationInfo("端口号无效", portField);
            } catch (NumberFormatException e) {
                return new ValidationInfo("端口号必须为数字", portField);
            }
        }

        return null;
    }
}