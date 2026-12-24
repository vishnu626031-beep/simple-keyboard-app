package com.example.simplekeyboard;

import android.inputmethodservice.InputMethodService;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class KeyboardService extends InputMethodService {
    private static final String[] ROWS = {"1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm"};
    private final List<Button> letters = new ArrayList<>();
    private boolean shift = false;

    @Override
    public View onCreateInputView() {
        letters.clear();
        shift = false;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF202124);

        for (int i = 0; i < ROWS.length; i++) {
            LinearLayout row = newRow(root);
            if (i == 3) addKey(row, "\u21E7", 1.5f, v -> setShift(!shift));
            for (char c : ROWS[i].toCharArray()) {
                Button key = addKey(row, String.valueOf(c), 1f, v -> type(((Button) v).getText()));
                if (Character.isLetter(c)) letters.add(key);
            }
            if (i == 3) addKey(row, "\u232B", 1.5f, v -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL));
        }

        LinearLayout bottom = newRow(root);
        addKey(bottom, ",", 1f, v -> type(","));
        addKey(bottom, "?", 1f, v -> type("?"));
        addKey(bottom, "space", 5f, v -> type(" "));
        addKey(bottom, ".", 1f, v -> type("."));
        addKey(bottom, "\u23CE", 2f, v -> {
            if (!sendDefaultEditorAction(true)) sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
        });
        return root;
    }

    private LinearLayout newRow(LinearLayout root) {
        LinearLayout row = new LinearLayout(this);
        root.addView(row);
        return row;
    }

    private Button addKey(LinearLayout row, String label, float weight, View.OnClickListener action) {
        Button key = new Button(this);
        key.setText(label);
        key.setAllCaps(false);
        key.setTextSize(18);
        key.setPadding(0, 0, 0, 0);
        key.setMinWidth(0);
        key.setMinimumWidth(0);
        key.setOnClickListener(action);
        int height = (int) (52 * getResources().getDisplayMetrics().density);
        row.addView(key, new LinearLayout.LayoutParams(0, height, weight));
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
        }
    }
}
