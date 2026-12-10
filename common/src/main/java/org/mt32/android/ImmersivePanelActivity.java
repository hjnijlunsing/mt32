package org.mt32.android;

import android.content.res.Configuration;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;

abstract class ImmersivePanelActivity extends MainActivity {
    private ImmersivePanelDialog frontPanel;
    private static final String FULL_SCREEN = "full-screen";
    private static final String SHOW_CONTROLS = "front-panel-controls";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);

        LcdView lcd = frontDisplay();
        LinearLayout panel = (LinearLayout) lcd.getParent();
        Button fullscreen = new Button(this);
        fullscreen.setText("Full screen");
        fullscreen.setAllCaps(false);
        fullscreen.setOnClickListener(view -> showFrontPanel(true));
        lcd.setOnClickListener(view -> showFrontPanel(true));
        panel.addView(fullscreen, panel.indexOfChild(lcd) + 1,
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (state != null && state.getBoolean(FULL_SCREEN)) {
            showFrontPanel(state.getBoolean(SHOW_CONTROLS, true));
        }
    }

    private void showFrontPanel(boolean controlsVisible) {
        if (frontPanel != null) return;
        LcdView lcd = frontDisplay();
        LinearLayout panel = (LinearLayout) lcd.getParent();
        int index = panel.indexOfChild(lcd);
        ViewGroup.LayoutParams originalLayout = lcd.getLayoutParams();
        panel.removeView(lcd);

        immersiveDisplayChanged(true);
        frontPanel = createFrontPanel(lcd, controlsVisible);
        frontPanel.setOnDismissListener(dialog -> {
            if (lcd.getParent() instanceof ViewGroup) ((ViewGroup) lcd.getParent()).removeView(lcd);
            immersiveDisplayChanged(false);
            panel.addView(lcd, index, originalLayout);
            frontPanel = null;
        });
        frontPanel.show();
    }

    abstract ImmersivePanelDialog createFrontPanel(LcdView lcd, boolean controlsVisible);

    void immersiveDisplayChanged(boolean fullscreen) {}

    @Override public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (frontPanel != null) frontPanel.reflow(configuration);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (frontPanel != null) {
            state.putBoolean(FULL_SCREEN, true);
            state.putBoolean(SHOW_CONTROLS, frontPanel.controlsVisible());
        }
    }

    @Override protected void onDestroy() {
        if (frontPanel != null) frontPanel.dismiss();
        super.onDestroy();
    }
}
