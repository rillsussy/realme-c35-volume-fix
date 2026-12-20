package com.realmefix.volumefix;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Locale;

public class MainActivity extends Activity implements VolumeFixService.StatusListener {
    private static final int REQ_NOTIFICATIONS = 101;

    private static final int COLOR_BG = Color.parseColor("#F4F7F9");
    private static final int COLOR_CARD = Color.parseColor("#FFFFFF");
    private static final int COLOR_BORDER = Color.parseColor("#DCE4EA");
    private static final int COLOR_TEXT = Color.parseColor("#0F172A");
    private static final int COLOR_MUTED = Color.parseColor("#64748B");
    private static final int COLOR_TEAL = Color.parseColor("#0E7490");
    private static final int COLOR_TEAL_DARK = Color.parseColor("#0E4A5C");
    private static final int COLOR_RED = Color.parseColor("#DC2626");
    private static final int COLOR_GREEN_BG = Color.parseColor("#DCFCE7");
    private static final int COLOR_GREEN_TEXT = Color.parseColor("#166534");
    private static final int COLOR_GRAY_BG = Color.parseColor("#E2E8F0");

    private AudioManager audioManager;
    private TextView statusBadge;
    private TextView volumeValue;
    private TextView boostValue;
    private TextView engineStatusText;
    private Button toggleButton;
    private TextView sliderLabel;
    private SeekBar boostSeekBar;
    private Switch adaptiveSwitch;
    private Switch bootSwitch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);

        ScrollView scrollView = new ScrollView(this);
        scrollView.setBackgroundColor(COLOR_BG);
        scrollView.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(20), dp(16), dp(24));
        scrollView.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        // Header card
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(0, 0, 0, dp(14));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f
        );
        titleCol.setLayoutParams(titleParams);

        TextView title = new TextView(this);
        title.setText("Realme Volume Fix");
        title.setTextColor(COLOR_TEAL_DARK);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Global volume boost for all apps (TikTok, YouTube & more)");
        subtitle.setTextColor(COLOR_MUTED);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitle.setPadding(0, dp(2), 0, 0);
        titleCol.addView(subtitle);

        statusBadge = new TextView(this);
        statusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        statusBadge.setTypeface(Typeface.DEFAULT_BOLD);
        statusBadge.setPadding(dp(10), dp(5), dp(10), dp(5));

        headerRow.addView(titleCol);
        headerRow.addView(statusBadge);
        root.addView(headerRow);

        // Live metrics card
        LinearLayout metricsCard = createCard();
        LinearLayout metricsRow = new LinearLayout(this);
        metricsRow.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout volBox = new LinearLayout(this);
        volBox.setOrientation(LinearLayout.VERTICAL);
        volBox.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f
        ));
        TextView volLabel = new TextView(this);
        volLabel.setText("MEDIA VOLUME");
        volLabel.setTextColor(COLOR_MUTED);
        volLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        volLabel.setTypeface(Typeface.DEFAULT_BOLD);
        volumeValue = new TextView(this);
        volumeValue.setTextColor(COLOR_TEXT);
        volumeValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        volumeValue.setTypeface(Typeface.DEFAULT_BOLD);
        volumeValue.setPadding(0, dp(4), 0, 0);
        volBox.addView(volLabel);
        volBox.addView(volumeValue);

        LinearLayout boostBox = new LinearLayout(this);
        boostBox.setOrientation(LinearLayout.VERTICAL);
        boostBox.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f
        ));
        TextView boostLabel = new TextView(this);
        boostLabel.setText("APPLIED BOOST");
        boostLabel.setTextColor(COLOR_MUTED);
        boostLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        boostLabel.setTypeface(Typeface.DEFAULT_BOLD);
        boostValue = new TextView(this);
        boostValue.setTextColor(COLOR_TEAL);
        boostValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        boostValue.setTypeface(Typeface.DEFAULT_BOLD);
        boostValue.setPadding(0, dp(4), 0, 0);
        boostBox.addView(boostLabel);
        boostBox.addView(boostValue);

        metricsRow.addView(volBox);
        metricsRow.addView(boostBox);
        metricsCard.addView(metricsRow);

        engineStatusText = new TextView(this);
        engineStatusText.setTextColor(COLOR_MUTED);
        engineStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        engineStatusText.setPadding(0, dp(10), 0, 0);
        metricsCard.addView(engineStatusText);

        toggleButton = new Button(this);
        toggleButton.setAllCaps(false);
        toggleButton.setTextColor(Color.WHITE);
        toggleButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        toggleButton.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)
        );
        btnParams.topMargin = dp(14);
        toggleButton.setLayoutParams(btnParams);
        toggleButton.setOnClickListener(v -> toggleService());
        metricsCard.addView(toggleButton);

        root.addView(metricsCard, cardParams());

        // Boost controls card
        LinearLayout controlCard = createCard();
        TextView ctrlTitle = new TextView(this);
        ctrlTitle.setText("Boost Strength");
        ctrlTitle.setTextColor(COLOR_TEXT);
        ctrlTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        ctrlTitle.setTypeface(Typeface.DEFAULT_BOLD);
        controlCard.addView(ctrlTitle);

        sliderLabel = new TextView(this);
        sliderLabel.setTextColor(COLOR_TEAL);
        sliderLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        sliderLabel.setTypeface(Typeface.DEFAULT_BOLD);
        sliderLabel.setPadding(0, dp(6), 0, dp(4));
        controlCard.addView(sliderLabel);

        boostSeekBar = new SeekBar(this);
        boostSeekBar.setMax(Prefs.MAX_BOOST_DB);
        boostSeekBar.setProgress(Prefs.getBoostDb(this));
        boostSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                Prefs.setBoostDb(MainActivity.this, progress);
                sliderLabel.setText(String.format(Locale.US, "Max Boost: +%d dB", progress));
                if (fromUser && VolumeFixService.isRunning) {
                    notifyServiceUpdate();
                } else {
                    updateUi();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                if (VolumeFixService.isRunning) {
                    notifyServiceUpdate();
                }
            }
        });
        controlCard.addView(boostSeekBar);

        TextView hint = new TextView(this);
        hint.setText("Recommended: 12-16 dB. Higher values may distort loud apps.");
        hint.setTextColor(COLOR_MUTED);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hint.setPadding(0, dp(6), 0, dp(10));
        controlCard.addView(hint);

        adaptiveSwitch = new Switch(this);
        adaptiveSwitch.setText("Adaptive curve (taper at 90-100%; off = boost all volumes)");
        adaptiveSwitch.setTextColor(COLOR_TEXT);
        adaptiveSwitch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        adaptiveSwitch.setChecked(Prefs.isAdaptiveMode(this));
        adaptiveSwitch.setPadding(0, dp(8), 0, dp(8));
        adaptiveSwitch.setOnCheckedChangeListener((button, checked) -> {
            Prefs.setAdaptiveMode(this, checked);
            if (VolumeFixService.isRunning) {
                notifyServiceUpdate();
            } else {
                updateUi();
            }
        });
        controlCard.addView(adaptiveSwitch);

        bootSwitch = new Switch(this);
        bootSwitch.setText("Start automatically on boot");
        bootSwitch.setTextColor(COLOR_TEXT);
        bootSwitch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        bootSwitch.setChecked(Prefs.isStartOnBoot(this));
        bootSwitch.setPadding(0, dp(8), 0, dp(4));
        bootSwitch.setOnCheckedChangeListener((button, checked) ->
                Prefs.setStartOnBoot(this, checked));
        controlCard.addView(bootSwitch);

        root.addView(controlCard, cardParams());

        // Reliability card
        LinearLayout batteryCard = createCard();
        TextView batTitle = new TextView(this);
        batTitle.setText("Keep Running in Background");
        batTitle.setTextColor(COLOR_TEXT);
        batTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        batTitle.setTypeface(Typeface.DEFAULT_BOLD);
        batteryCard.addView(batTitle);

        TextView batDesc = new TextView(this);
        batDesc.setText("Disable battery optimization so Realme UI does not kill the volume boost service.");
        batDesc.setTextColor(COLOR_MUTED);
        batDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        batDesc.setPadding(0, dp(4), 0, dp(12));
        batteryCard.addView(batDesc);

        Button batteryBtn = new Button(this);
        batteryBtn.setText("Disable Battery Optimization");
        batteryBtn.setAllCaps(false);
        batteryBtn.setTextColor(COLOR_TEAL_DARK);
        batteryBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        batteryBtn.setTypeface(Typeface.DEFAULT_BOLD);
        batteryBtn.setBackground(roundRect(Color.parseColor("#E0F2FE"), COLOR_TEAL, 1, 10));
        batteryBtn.setOnClickListener(v -> openBatterySettings());
        batteryCard.addView(batteryBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)
        ));

        root.addView(batteryCard, cardParams());

        setContentView(scrollView);
        updateUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        VolumeFixService.setStatusListener(this);
        updateUi();
    }

    @Override
    protected void onPause() {
        VolumeFixService.setStatusListener(null);
        super.onPause();
    }

    @Override
    public void onStatusChanged() {
        runOnUiThread(this::updateUi);
    }

    private void toggleService() {
        Intent intent = new Intent(this, VolumeFixService.class);
        if (VolumeFixService.isRunning) {
            intent.setAction(VolumeFixService.ACTION_STOP);
            startService(intent);
        } else {
            requestNotificationPermissionIfNeeded();
            Prefs.setEnabled(this, true);
            intent.setAction(VolumeFixService.ACTION_START);
            startForegroundService(intent);
        }
        updateUi();
    }

    private void notifyServiceUpdate() {
        Intent intent = new Intent(this, VolumeFixService.class);
        intent.setAction(VolumeFixService.ACTION_UPDATE);
        startService(intent);
    }

    private void openBatterySettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
            startActivity(intent);
        } catch (Throwable ignored) {
            try {
                Intent fallback = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                fallback.setData(Uri.parse("package:" + getPackageName()));
                startActivity(fallback);
            } catch (Throwable ignored2) {
            }
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(
                        new String[]{Manifest.permission.POST_NOTIFICATIONS},
                        REQ_NOTIFICATIONS
                );
            }
        }
    }

    private void updateUi() {
        boolean running = VolumeFixService.isRunning;
        int vol = VolumeFixService.currentVolume;
        int maxVol = VolumeFixService.maxVolume;
        if (audioManager != null) {
            try {
                vol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
                maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            } catch (Throwable ignored) {
            }
        }

        int boostDb = Prefs.getBoostDb(this);
        boolean adaptive = Prefs.isAdaptiveMode(this);
        int gainMb = running
                ? VolumeFixService.appliedGainMb
                : VolumeFixService.computeGainMb(vol, maxVol, boostDb, adaptive);

        volumeValue.setText(String.format(Locale.US, "%d / %d", vol, maxVol));
        boostValue.setText(VolumeFixService.formatDb(gainMb));
        boostValue.setTextColor(running ? COLOR_TEAL : COLOR_MUTED);
        sliderLabel.setText(String.format(Locale.US, "Max Boost: +%d dB", boostDb));
        engineStatusText.setText(VolumeFixService.lastStatus);

        if (running) {
            statusBadge.setText("ACTIVE");
            statusBadge.setTextColor(COLOR_GREEN_TEXT);
            statusBadge.setBackground(roundRect(COLOR_GREEN_BG, COLOR_GREEN_BG, 0, 12));
            toggleButton.setText("Stop Volume Boost");
            toggleButton.setBackground(roundRect(COLOR_RED, COLOR_RED, 0, 10));
        } else {
            statusBadge.setText("STOPPED");
            statusBadge.setTextColor(COLOR_MUTED);
            statusBadge.setBackground(roundRect(COLOR_GRAY_BG, COLOR_GRAY_BG, 0, 12));
            toggleButton.setText("Start Volume Boost");
            toggleButton.setBackground(roundRect(COLOR_TEAL, COLOR_TEAL, 0, 10));
        }
    }

    private LinearLayout createCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(roundRect(COLOR_CARD, COLOR_BORDER, 1, 14));
        return card;
    }

    private LinearLayout.LayoutParams cardParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.bottomMargin = dp(14);
        return params;
    }

    private GradientDrawable roundRect(int fillColor, int strokeColor, int strokeWidthDp, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(dp(radiusDp));
        if (strokeWidthDp > 0) {
            gd.setStroke(dp(strokeWidthDp), strokeColor);
        }
        return gd;
    }

    private int dp(int value) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(value * density);
    }
}
