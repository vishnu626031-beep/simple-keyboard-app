package com.example.simplekeyboard;

import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.inputmethodservice.InputMethodService;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class KeyboardService extends InputMethodService {
    private static final String[] ROWS = {"1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm"};
    // {top colour, side colour}
    private static final int[] CREAM = {0xFFFFFDF5, 0xFFD9CBB0};
    private static final int[] ORANGE = {0xFFFFBE2E, 0xFFD98200};
    private static final int[] BLUE = {0xFF35C8F5, 0xFF0A8FC0};
    private static final int[] RED = {0xFFF4544E, 0xFFB82723};

    private final List<Button> letters = new ArrayList<>();
    private LinearLayout board;
    private boolean shift = false;
    private boolean sound = true;
    private AudioTrack pop, thud, ding;

    @Override
    public void onCreate() {
        super.onCreate();
        pop = tone(900, 500, 60);
        thud = tone(320, 160, 90);
        ding = tone(700, 1400, 120);
    }

    @Override
    public void onDestroy() {
        pop.release();
        thud.release();
        ding.release();
        super.onDestroy();
    }

    // Rows bounce up one after another each time the keyboard opens.
    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        if (restarting || board == null) return;
        for (int i = 0; i < board.getChildCount(); i++) {
            View row = board.getChildAt(i);
            row.setAlpha(0f);
            row.setTranslationY(dp(40));
            row.animate().alpha(1f).translationY(0).setStartDelay(i * 45L)
                    .setDuration(260).setInterpolator(new OvershootInterpolator()).start();
        }
    }

    private AudioTrack tone(double from, double to, int millis) {
        int rate = 22050;
        short[] data = new short[rate * millis / 1000];
        double phase = 0;
        for (int i = 0; i < data.length; i++) {
            double t = (double) i / data.length;
            phase += 2 * Math.PI * (from + (to - from) * t) / rate;
            double volume = Math.min(1, i / 40.0) * Math.exp(-4 * t) * (1 - t);
            data[i] = (short) (Math.sin(phase) * volume * 16000);
        }
        AudioTrack track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(data.length * 2)
                .build();
        track.write(data, 0, data.length);
        return track;
    }

    private void feedback(View v, AudioTrack track) {
        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        // Jelly bounce: squash, then spring back.
        v.animate().cancel();
        v.setScaleX(1.15f);
        v.setScaleY(0.82f);
        v.animate().scaleX(1f).scaleY(1f).setDuration(220)
                .setInterpolator(new OvershootInterpolator(4f)).start();
        if (!sound) return;
        track.stop();
        track.reloadStaticData();
        track.play();
    }

    @Override
    public View onCreateInputView() {
        letters.clear();
        shift = false;
        LinearLayout root = new LinearLayout(this);
        board = root;
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFFFFDB7A);
        root.setPadding(dp(3), dp(6), dp(3), dp(6));

        for (int i = 0; i < ROWS.length; i++) {
            LinearLayout row = newRow(root);
            if (i == 3) addKey(row, "\u21E7", 1.5f, ORANGE, thud, v -> setShift(!shift));
            for (char c : ROWS[i].toCharArray()) {
                int[] colour = i == 0 ? BLUE : CREAM;
                Button key = addKey(row, String.valueOf(c), 1f, colour, pop, v -> type(((Button) v).getText()));
                if (Character.isLetter(c)) letters.add(key);
            }
            if (i == 3) addKey(row, "\u232B", 1.5f, RED, thud, v -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL));
        }

        LinearLayout bottom = newRow(root);
        addKey(bottom, sound ? "\uD83D\uDD0A" : "\uD83D\uDD07", 1.3f, ORANGE, pop, v -> {
            sound = !sound;
            ((Button) v).setText(sound ? "\uD83D\uDD0A" : "\uD83D\uDD07");
        });
        addKey(bottom, ",", 1f, ORANGE, pop, v -> type(","));
        addKey(bottom, "Space", 4f, ORANGE, thud, v -> type(" "));
        addKey(bottom, ".", 1f, ORANGE, pop, v -> type("."));
        addKey(bottom, "?", 1f, ORANGE, pop, v -> type("?"));
        addKey(bottom, "Enter", 1.8f, BLUE, ding, v -> {
            if (!sendDefaultEditorAction(true)) sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
        });
        return root;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout newRow(LinearLayout root) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(android.view.Gravity.CENTER);
        row.setClipChildren(false);
        root.addView(row);
        return row;
    }

    private GradientDrawable box(int colour) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(colour);
        d.setCornerRadius(dp(9));
        return d;
    }

    private Drawable cap(int[] colour, int top, int depth) {
        LayerDrawable layers = new LayerDrawable(new Drawable[]{box(colour[1]), box(colour[0])});
        layers.setLayerInset(0, 0, top, 0, 0);
        layers.setLayerInset(1, 0, top, 0, depth);
        return layers;
    }

    private Button addKey(LinearLayout row, String label, float weight, int[] colour,
                          AudioTrack track, View.OnClickListener action) {
        Button key = new Button(this);
        key.setText(label);
        key.setAllCaps(false);
        key.setTextSize(label.length() > 2 ? 15 : 19);
        key.setTypeface(Typeface.DEFAULT_BOLD);
        key.setTextColor(colour == CREAM || colour == ORANGE ? 0xFF5A3410 : 0xFFFFFFFF);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, cap(colour, dp(4), dp(1)));
        states.addState(new int[]{}, cap(colour, 0, dp(5)));
        key.setBackground(states);
        key.setStateListAnimator(null);
        key.setPadding(0, 0, 0, dp(4));
        key.setMinWidth(0);
        key.setMinimumWidth(0);
        key.setOnClickListener(v -> {
            feedback(v, track);
            action.onClick(v);
        });
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, dp(50), weight);
        size.setMargins(dp(2), dp(3), dp(2), dp(3));
        row.addView(key, size);
        return key;
    }

    private void type(CharSequence text) {
        InputConnection input = getCurrentInputConnection();
        if (input == null) return;
        input.commitText(text, 1);
        if (shift) setShift(false);
    }

    private void setShift(boolean on) {
        shift = on;
        for (Button key : letters) {
            String s = key.getText().toString();
            key.setText(on ? s.toUpperCase(Locale.ROOT) : s.toLowerCase(Locale.ROOT));
            key.animate().rotationXBy(360).setDuration(300).start();
        }
    }
}
