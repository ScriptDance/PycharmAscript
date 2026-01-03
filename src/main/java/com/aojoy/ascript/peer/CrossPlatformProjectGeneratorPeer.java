package com.aojoy.ascript.peer;

import com.aojoy.ascript.panel.MyProjectSettingsPanel;
import com.intellij.ide.ActivityTracker;
import com.intellij.ide.util.projectWizard.SettingsStep;
import com.intellij.openapi.ui.ValidationInfo;
import com.intellij.platform.ProjectGeneratorPeer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.Document;
import java.awt.*;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class CrossPlatformProjectGeneratorPeer implements ProjectGeneratorPeer<MyProjectSettingsPanel.ProjectConfiguration> {

    private final MyProjectSettingsPanel settingsPanel = new MyProjectSettingsPanel();
    private final List<SettingsListener> myListeners = new CopyOnWriteArrayList<>();

    public CrossPlatformProjectGeneratorPeer() {
        // 【关键修改】在构造函数中就绑定监听器，确保无论 IDE 走哪种 UI 构建流程，回调都存在
        settingsPanel.setSettingsChangeListener(this::fireStateChanged);
    }

    @NotNull
    @Override
    @SuppressWarnings("deprecation")
    public JComponent getComponent() {
        // 某些 IDE 版本只有在返回组件时，如果该组件被包裹在特定的面板中，才会绑定监听器
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.add(settingsPanel, BorderLayout.CENTER);
        return wrapper;
    }

    @Override
    public void buildUI(@NotNull SettingsStep settingsStep) {
        // 现代 IDE 向导走这里
        settingsStep.addSettingsComponent(settingsPanel);

        // 也可以在这里再次确保绑定（虽然构造函数里写了就不需要了，但双重保险无害）
        // settingsPanel.setSettingsChangeListener(this::fireStateChanged);
    }

    @NotNull
    @Override
    public MyProjectSettingsPanel.ProjectConfiguration getSettings() {
        return settingsPanel.getProjectConfiguration();
    }

    @Override
    public void addSettingsListener(@NotNull SettingsListener listener) {
        // 这里的日志应该会被打印出来，证明 IDE 确实把监听器传进来了
//        System.out.println("AScript: IDE SettingsListener registered.");
        if (!myListeners.contains(listener)) {
            myListeners.add(listener);
        }
    }

    private void fireStateChanged() {
        // 当这个方法被调用，IDE 就会收到通知，随后 IDE 会自动调用 validate() 方法
//        System.out.println("AScript: fireStateChanged, notifying " + myListeners.size() + " listeners.");
        ActivityTracker.getInstance().inc();
        for (SettingsListener listener : myListeners) {
            // 参数 true/false 在某些版本含义模糊，通常传 true 触发重新验证即可
            listener.stateChanged(true);
        }

        // 执行“暴力”唤醒
//        forceIdeValidate();
        // 深度伪造触发
        SwingUtilities.invokeLater(this::fakeTriggerLocationChange);
    }

    @Override
    public @Nullable ValidationInfo validate() {
//        System.out.println("AScript: validate() called.");
        // 这里可以直接复用你在 Panel 里写的 doRealValidation 逻辑，或者保持原样
        // 建议使用 Panel 里的 doRealValidation，因为它可以把红框画在具体的组件上
        return settingsPanel.doRealValidation();
    }

    @Override
    public boolean isBackgroundJobRunning() {
        return false;
    }


    private void forceIdeValidate() {
        Window window = SwingUtilities.getWindowAncestor(settingsPanel);
        if (window == null) return;

        JTextField locationField = findTextFieldByLabel(window, "Location");
        if (locationField != null) {
            try {
                // 在末尾插入一个空格，然后立即删除
                // 这种方式触发的是 DocumentEvent，IDE 的校验通常挂载在这里
                javax.swing.text.Document doc = locationField.getDocument();
                doc.insertString(doc.getLength(), " ", null);
                doc.remove(doc.getLength() - 1, 1);

                System.out.println("AScript: Document 'shake' successful.");
            } catch (Exception e) {
                // 如果报错，降级回 ActivityTracker
                ActivityTracker.getInstance().inc();
            }
        }
    }

    /**
     * 递归查找带有特定 Label 的输入框
     */
    private JTextField findTextFieldByLabel(Container container, String labelText) {
        for (Component component : container.getComponents()) {
            if (component instanceof JLabel) {
                String text = ((JLabel) component).getText();
                if (text != null && text.contains(labelText)) {
                    // 通常 Label 后面或者旁边就是输入框
                    // 我们在同级容器中寻找 JTextField
                    return findTextFieldInContainer(container);
                }
            }
            if (component instanceof Container) {
                JTextField field = findTextFieldByLabel((Container) component, labelText);
                if (field != null) return field;
            }
        }
        return null;
    }

    private JTextField findTextFieldInContainer(Container container) {
        for (Component c : container.getComponents()) {
            if (c instanceof JTextField) return (JTextField) c;
            if (c instanceof Container) {
                JTextField f = findTextFieldInContainer((Container) c);
                if (f != null) return f;
            }
        }
        return null;
    }

    private void fakeTriggerLocationChange() {
        Window window = SwingUtilities.getWindowAncestor(settingsPanel);
        if (window == null) return;

        // 1. 依然需要先找到这个输入框
        JTextField locationField = findTextFieldByLabel(window, "Location");
        if (locationField == null) {
            ActivityTracker.getInstance().inc();
            return;
        }

        Document doc = locationField.getDocument();
        // 2. 获取该 Document 上所有的监听器
        // IDE 通常会将它的验证逻辑作为 DocumentListener 挂载
        DocumentListener[] listeners = ((javax.swing.text.AbstractDocument) doc).getDocumentListeners();

        if (listeners.length > 0) {
            // 3. 构造一个“伪造”的 DocumentEvent
            // 我们不需要真的改文字，只需要告诉监听器“这里变了”
            DocumentEvent fakeEvent = new DocumentEvent() {
                @Override public int getOffset() { return 0; }
                @Override public int getLength() { return 0; }
                @Override public Document getDocument() { return doc; }
                @Override public EventType getType() { return EventType.CHANGE; }
                @Override public ElementChange getChange(javax.swing.text.Element elem) { return null; }
            };

            // 4. 直接把这个假事件塞给 IDE 的监听器
            for (DocumentListener listener : listeners) {
                try {
                    // 触发“值变化”方法
                    listener.changedUpdate(fakeEvent);
                    // 有些 IDE 版本监听的是插入或删除，保险起见都触发一下
                    listener.insertUpdate(fakeEvent);
                } catch (Exception e) {
                    // 忽略可能的内部校验异常
                }
            }
            System.out.println("AScript: Successfully spoofed " + listeners.length + " IDE listeners.");
        }
    }
}