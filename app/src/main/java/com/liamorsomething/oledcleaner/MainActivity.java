package com.liamorsomething.oledcleaner;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.DisplayCutout;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Locale;

public class MainActivity extends Activity {

    private static final String PREFS_NAME = "oled_cleaner_prefs";
    private static final String KEY_MODE = "mode";
    private static final String KEY_DURATION_INDEX = "duration_index";
    private static final String KEY_MAX_BRIGHTNESS = "max_brightness";

    private static final long[] DURATION_MINUTES = {5L, 10L, 15L, 30L, 45L};
    private static final int[] MODE_TITLES = {
            R.string.mode_cycle_title,
            R.string.mode_sweep_title,
            R.string.mode_mosaic_title
    };
    private static final int[] MODE_DESCRIPTIONS = {
            R.string.mode_cycle_desc,
            R.string.mode_sweep_desc,
            R.string.mode_mosaic_desc
    };

    private static final float COMFORT_BRIGHTNESS = 0.55f;
    private static final long AUTO_HIDE_MS = 4000L;
    // 0.2 s ticks keep the countdown accurate without redrawing text every frame.
    private static final long TICK_MS = 200L;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private SharedPreferences prefs;

    private View homeScroll;
    private View sessionContainer;
    private View sessionControls;
    private PatternView patternView;
    private TextView sessionPatternLabel;
    private TextView sessionTimer;
    private View[] modeOptionViews;
    private ImageView[] modeChecks;
    private TextView[] durationChips;
    private Switch brightnessSwitch;
    private int sessionControlsBaseLeft;
    private int sessionControlsBaseTop;
    private int sessionControlsBaseRight;
    private int sessionControlsBaseBottom;

    private int selectedMode = PatternView.MODE_CYCLE;
    private int selectedDurationIndex = 2;
    private boolean useMaxBrightness = true;

    private boolean sessionActive;
    private boolean sessionRunning;
    private boolean controlsVisible;
    private long remainingMs;
    private long endAtElapsedMs;
    private int lastShownSeconds = -1;

    private boolean hasBrightnessBackup;
    private float originalBrightness;

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            tickSession();
        }
    };

    private final Runnable hideControlsRunnable = new Runnable() {
        @Override
        public void run() {
            hideControls();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getWindow().setStatusBarContrastEnforced(false);
            getWindow().setNavigationBarContrastEnforced(false);
        }

        setContentView(R.layout.activity_main);
        bindViews();
        setupInsets();
        loadPreferences();
        renderSelections();
        setupListeners();
    }

    private void bindViews() {
        homeScroll = findViewById(R.id.homeScroll);
        sessionContainer = findViewById(R.id.sessionContainer);
        sessionControls = findViewById(R.id.sessionControls);
        patternView = findViewById(R.id.patternView);
        sessionPatternLabel = findViewById(R.id.sessionPatternLabel);
        sessionTimer = findViewById(R.id.sessionTimer);
        brightnessSwitch = findViewById(R.id.switchBrightness);

        modeOptionViews = new View[]{
                findViewById(R.id.modeCycle),
                findViewById(R.id.modeSweep),
                findViewById(R.id.modeMosaic)
        };
        modeChecks = new ImageView[]{
                findViewById(R.id.checkCycle),
                findViewById(R.id.checkSweep),
                findViewById(R.id.checkMosaic)
        };
        durationChips = new TextView[]{
                findViewById(R.id.chipDuration0),
                findViewById(R.id.chipDuration1),
                findViewById(R.id.chipDuration2),
                findViewById(R.id.chipDuration3),
                findViewById(R.id.chipDuration4)
        };
    }

    private void setupInsets() {
        sessionControlsBaseLeft = sessionControls.getPaddingLeft();
        sessionControlsBaseTop = sessionControls.getPaddingTop();
        sessionControlsBaseRight = sessionControls.getPaddingRight();
        sessionControlsBaseBottom = sessionControls.getPaddingBottom();

        // Home insets are handled here, not with fitsSystemWindows, so rotation cannot leave
        // a stale navigation-bar padding behind.
        homeScroll.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View view, WindowInsets insets) {
                int[] edge = readInsets(insets);
                view.setPadding(edge[0], edge[1], edge[2], edge[3]);
                return insets;
            }
        });

        sessionControls.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View view, WindowInsets insets) {
                int[] edge = readInsets(insets);
                view.setPadding(
                        sessionControlsBaseLeft + edge[0],
                        sessionControlsBaseTop + edge[1],
                        sessionControlsBaseRight + edge[2],
                        sessionControlsBaseBottom + edge[3]);
                return insets;
            }
        });
    }

    @SuppressWarnings("deprecation")
    private static int[] readInsets(WindowInsets insets) {
        int left;
        int top;
        int right;
        int bottom;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            left = bars.left;
            top = bars.top;
            right = bars.right;
            bottom = bars.bottom;
        } else {
            left = insets.getSystemWindowInsetLeft();
            top = insets.getSystemWindowInsetTop();
            right = insets.getSystemWindowInsetRight();
            bottom = insets.getSystemWindowInsetBottom();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                DisplayCutout cutout = insets.getDisplayCutout();
                if (cutout != null) {
                    left = Math.max(left, cutout.getSafeInsetLeft());
                    top = Math.max(top, cutout.getSafeInsetTop());
                    right = Math.max(right, cutout.getSafeInsetRight());
                    bottom = Math.max(bottom, cutout.getSafeInsetBottom());
                }
            }
        }

        return new int[]{left, top, right, bottom};
    }

    private void loadPreferences() {
        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        selectedMode = clamp(prefs.getInt(KEY_MODE, PatternView.MODE_CYCLE),
                PatternView.MODE_CYCLE, PatternView.MODE_MOSAIC);
        selectedDurationIndex = clamp(prefs.getInt(KEY_DURATION_INDEX, 2),
                0, DURATION_MINUTES.length - 1);
        useMaxBrightness = prefs.getBoolean(KEY_MAX_BRIGHTNESS, true);
        brightnessSwitch.setChecked(useMaxBrightness);
    }

    private void setupListeners() {
        for (int i = 0; i < modeOptionViews.length; i++) {
            final int index = i;
            modeOptionViews[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectedMode = index;
                    renderSelections();
                    prefs.edit().putInt(KEY_MODE, selectedMode).apply();
                }
            });
        }

        for (int i = 0; i < durationChips.length; i++) {
            final int index = i;
            durationChips[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectedDurationIndex = index;
                    renderSelections();
                    prefs.edit().putInt(KEY_DURATION_INDEX, selectedDurationIndex).apply();
                }
            });
        }

        brightnessSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                useMaxBrightness = isChecked;
                prefs.edit().putBoolean(KEY_MAX_BRIGHTNESS, useMaxBrightness).apply();
            }
        });

        findViewById(R.id.btnStart).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showConfirmDialog();
            }
        });

        patternView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleControls();
            }
        });

        findViewById(R.id.btnEndSession).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                endSession(false);
            }
        });
    }

    private void renderSelections() {
        for (int i = 0; i < modeOptionViews.length; i++) {
            boolean selected = i == selectedMode;
            modeOptionViews[i].setSelected(selected);
            modeOptionViews[i].setContentDescription(getString(R.string.mode_option_a11y,
                    getString(MODE_TITLES[i]), getString(MODE_DESCRIPTIONS[i])));
            modeChecks[i].setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
        }
        for (int i = 0; i < durationChips.length; i++) {
            boolean selected = i == selectedDurationIndex;
            durationChips[i].setSelected(selected);
            int minutes = (int) DURATION_MINUTES[i];
            durationChips[i].setContentDescription(getResources().getQuantityString(
                    R.plurals.duration_chip_a11y, minutes, minutes));
        }
    }

    private void showConfirmDialog() {
        if (isFinishing() || sessionActive) {
            return;
        }

        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_confirm);
        dialog.setCanceledOnTouchOutside(true);

        TextView body = dialog.findViewById(R.id.confirmBody);
        int minutes = (int) DURATION_MINUTES[selectedDurationIndex];
        String modeName = getString(MODE_TITLES[selectedMode]);
        String brightnessName = getString(useMaxBrightness
                ? R.string.brightness_max : R.string.brightness_comfort);
        body.setText(getResources().getQuantityString(
                R.plurals.confirm_body, minutes, modeName, minutes, brightnessName));

        dialog.findViewById(R.id.btnConfirmStart).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                startSession();
            }
        });
        dialog.findViewById(R.id.btnConfirmCancel).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        showDialogWindow(dialog);
    }

    private void showCompleteDialog() {
        if (isFinishing()) {
            return;
        }

        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_complete);
        dialog.setCanceledOnTouchOutside(true);

        TextView body = dialog.findViewById(R.id.completeBody);
        int minutes = (int) DURATION_MINUTES[selectedDurationIndex];
        body.setText(getResources().getQuantityString(R.plurals.complete_body, minutes,
                getString(MODE_TITLES[selectedMode]), minutes));

        dialog.findViewById(R.id.btnCompleteDone).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        showDialogWindow(dialog);
    }

    private void showDialogWindow(Dialog dialog) {
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            float density = getResources().getDisplayMetrics().density;
            int availableWidth = getResources().getDisplayMetrics().widthPixels;
            int width = Math.min(
                    Math.round(availableWidth - 32f * density),
                    Math.round(520f * density));
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(Math.max(width, 0), WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    private void startSession() {
        if (sessionActive) {
            return;
        }

        sessionActive = true;
        sessionRunning = true;
        controlsVisible = false;
        lastShownSeconds = -1;
        remainingMs = DURATION_MINUTES[selectedDurationIndex] * 60_000L;
        endAtElapsedMs = SystemClock.elapsedRealtime() + remainingMs;

        sessionPatternLabel.setText(getString(MODE_TITLES[selectedMode]));
        updateTimerText();

        homeScroll.setVisibility(View.GONE);
        sessionContainer.setVisibility(View.VISIBLE);
        sessionControls.setVisibility(View.INVISIBLE);
        sessionControls.setAlpha(0f);

        patternView.setMode(selectedMode);
        patternView.setActive(true);

        hasBrightnessBackup = false;
        applySessionWindow();
        sessionControls.requestApplyInsets();
        showControls();
        scheduleTick();
    }

    private void applySessionWindow() {
        Window window = getWindow();
        if (!hasBrightnessBackup) {
            originalBrightness = window.getAttributes().screenBrightness;
            hasBrightnessBackup = true;
        }

        WindowManager.LayoutParams lp = window.getAttributes();
        lp.screenBrightness = useMaxBrightness
                ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
                : COMFORT_BRIGHTNESS;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        window.setAttributes(lp);
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        applyImmersiveMode();
    }

    @SuppressWarnings("deprecation")
    private void applyImmersiveMode() {
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false);
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            }
        } else {
            View decor = window.getDecorView();
            decor.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN);
        }
    }

    @SuppressWarnings("deprecation")
    private void restoreWindow() {
        Window window = getWindow();
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        if (hasBrightnessBackup) {
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.screenBrightness = originalBrightness;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
            }
            window.setAttributes(lp);
            hasBrightnessBackup = false;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(true);
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                controller.show(WindowInsets.Type.systemBars());
            }
        } else {
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        }
    }

    private void scheduleTick() {
        handler.removeCallbacks(tickRunnable);
        handler.postDelayed(tickRunnable, TICK_MS);
    }

    private void tickSession() {
        if (!sessionActive || !sessionRunning) {
            return;
        }

        long remaining = endAtElapsedMs - SystemClock.elapsedRealtime();
        if (remaining <= 0L) {
            remainingMs = 0L;
            lastShownSeconds = -1;
            updateTimerText();
            endSession(true);
            return;
        }

        remainingMs = remaining;
        updateTimerText();
        handler.postDelayed(tickRunnable, TICK_MS);
    }

    private void updateTimerText() {
        int totalSeconds = (int) ((remainingMs + 999L) / 1000L);
        if (totalSeconds == lastShownSeconds) {
            return;
        }
        lastShownSeconds = totalSeconds;
        int minutes = totalSeconds / 60;
        int seconds = totalSeconds % 60;
        sessionTimer.setText(String.format(Locale.US, "%02d:%02d", minutes, seconds));
    }

    private void showControls() {
        if (!sessionActive) {
            return;
        }
        handler.removeCallbacks(hideControlsRunnable);
        controlsVisible = true;
        sessionControls.animate().cancel();
        sessionControls.setVisibility(View.VISIBLE);
        sessionControls.setAlpha(1f);
        handler.postDelayed(hideControlsRunnable, AUTO_HIDE_MS);
    }

    private void hideControls() {
        if (!sessionActive) {
            return;
        }
        handler.removeCallbacks(hideControlsRunnable);
        controlsVisible = false;
        sessionControls.animate().cancel();
        sessionControls.animate()
                .alpha(0f)
                .setDuration(200L)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (!controlsVisible && sessionActive) {
                            sessionControls.setVisibility(View.INVISIBLE);
                        }
                    }
                })
                .start();
    }

    private void toggleControls() {
        if (!sessionActive) {
            return;
        }
        if (controlsVisible) {
            hideControls();
        } else {
            showControls();
        }
    }

    private void endSession(boolean completed) {
        if (!sessionActive) {
            return;
        }

        sessionActive = false;
        sessionRunning = false;
        controlsVisible = false;
        handler.removeCallbacks(tickRunnable);
        handler.removeCallbacks(hideControlsRunnable);
        sessionControls.animate().cancel();
        sessionControls.setVisibility(View.INVISIBLE);
        patternView.setActive(false);

        sessionContainer.setVisibility(View.GONE);
        homeScroll.setVisibility(View.VISIBLE);
        restoreWindow();
        homeScroll.requestApplyInsets();

        if (completed) {
            showCompleteDialog();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (sessionActive && sessionRunning) {
            remainingMs = Math.max(0L, endAtElapsedMs - SystemClock.elapsedRealtime());
            sessionRunning = false;
            handler.removeCallbacks(tickRunnable);
            handler.removeCallbacks(hideControlsRunnable);
            patternView.setActive(false);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (sessionActive && !sessionRunning) {
            sessionRunning = true;
            endAtElapsedMs = SystemClock.elapsedRealtime() + remainingMs;
            applySessionWindow();
            sessionControls.requestApplyInsets();
            patternView.setActive(true);
            showControls();
            scheduleTick();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && sessionActive && sessionRunning) {
            applyImmersiveMode();
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (sessionActive) {
            endSession(false);
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        patternView.setActive(false);
        if (sessionActive) {
            sessionActive = false;
            sessionRunning = false;
            restoreWindow();
        }
        super.onDestroy();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
