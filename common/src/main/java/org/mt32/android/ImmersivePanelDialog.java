package org.mt32.android;

import android.app.Dialog;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

abstract class ImmersivePanelDialog extends Dialog {
    private final LcdView lcd;
    private final LinearLayout body;
    final LinearLayout controls;
    private final ScrollView controlsPane;
    private final Button toggle;
    private boolean showControls;

    ImmersivePanelDialog(ImmersivePanelActivity context, LcdView lcd, boolean showControls) {
        super(context, android.R.style.Theme_Material_NoActionBar_Fullscreen);
        this.lcd = lcd;
        this.showControls = showControls;

        LinearLayout root = column();
        root.setBackgroundColor(0xFF18191B);
        root.setPadding(dp(10), dp(4), dp(10), dp(8));
        LinearLayout toolbar = row();
        Button exit = button("Exit full screen");
        exit.setOnClickListener(view -> dismiss());
        toggle = button("");
        toggle.setOnClickListener(view -> {
            this.showControls = !this.showControls;
            if (!this.showControls) releaseKeys();
            reflow(getContext().getResources().getConfiguration());
        });
        toolbar.addView(exit);
        toolbar.addView(toggle);
        root.addView(toolbar, -1, -2);

        body = column();
        body.addView(lcd);
        controls = column();
        controlsPane = new ScrollView(getContext());
        controlsPane.setFillViewport(true);
        controlsPane.setMotionEventSplittingEnabled(true);
        controlsPane.addView(controls, -1, -2);
        body.addView(controlsPane);
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Window window = getWindow();
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        window.setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        hideSystemBars();
        reflow(getContext().getResources().getConfiguration());
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
        else releaseKeys();
    }

    @Override public void dismiss() {
        releaseKeys();
        super.dismiss();
    }

    private void hideSystemBars() {
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            }
        } else {
            window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
    }

    boolean controlsVisible() { return showControls; }

    void reflow(Configuration configuration) {
        toggle.setText(showControls ? "Hide controls" : "Show controls");
        controlsPane.setVisibility(showControls ? View.VISIBLE : View.GONE);
        boolean sideBySide = showControls && configuration.orientation == Configuration.ORIENTATION_LANDSCAPE;
        body.setOrientation(sideBySide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER);
        if (sideBySide) {
            lcd.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1));
            controlsPane.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1.15f));
        } else if (showControls) {
            lcd.setLayoutParams(new LinearLayout.LayoutParams(-1,
                    dp(lcd.heightForWidth(configuration.screenWidthDp - 20))));
            controlsPane.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        } else {
            lcd.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1));
            controlsPane.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        }
    }

    final LinearLayout row() {
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMotionEventSplittingEnabled(true);
        return row;
    }

    final LinearLayout column() {
        LinearLayout column = new LinearLayout(getContext());
        column.setOrientation(LinearLayout.VERTICAL);
        column.setMotionEventSplittingEnabled(true);
        return column;
    }

    final Button button(String text) {
        Button button = new Button(getContext());
        button.setText(text);
        button.setAllCaps(false);
        return button;
    }

    final TextView label(String name) {
        TextView label = new TextView(getContext());
        label.setText(name);
        label.setTextColor(Color.LTGRAY);
        label.setTextSize(11);
        label.setGravity(Gravity.CENTER);
        label.setPadding(dp(2), 0, dp(2), 0);
        return label;
    }

    static void addEqual(LinearLayout row, View view) {
        row.addView(view, new LinearLayout.LayoutParams(0, -2, 1));
    }

    void releaseKeys() {}

    final int dp(int size) {
        return Math.round(size * getContext().getResources().getDisplayMetrics().density);
    }
}
