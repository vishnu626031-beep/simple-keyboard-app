package com.example.ardrawing;

import android.Manifest;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;

import java.io.OutputStream;

// Minimalist AR-style drawing: an optional live camera feed behind a
// transparent canvas, so the user can trace over the real world or just
// draw freehand with the camera off.
public class MainActivity extends ComponentActivity {
    private static final int REQ_CAMERA = 11;
    private static final int[] PALETTE = {
            0xFF1A1A1A, 0xFFFFFFFF, 0xFFFF3B30, 0xFFFF9500,
            0xFFFFD60A, 0xFF34C759, 0xFF0A84FF, 0xFFBF5AF2
    };
    private static final float[] SIZES = {8f, 16f, 28f};

    private FrameLayout root;
    private PreviewView previewView;
    private DrawView drawView;
    private ProcessCameraProvider cameraProvider;
    private boolean cameraOn = false;
    private int sizeIndex = 1;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF121212);

        previewView = new PreviewView(this);
        previewView.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        previewView.setVisibility(View.INVISIBLE);
        root.addView(previewView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        drawView = new DrawView(this);
        drawView.setColor(PALETTE[2]);
        drawView.setWidth(SIZES[sizeIndex]);
        root.addView(drawView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        root.addView(buildTopBar());
        root.addView(buildBottomBar());

        setContentView(root);
    }

    private LinearLayout pill() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xCC1C1C1E);
        bg.setCornerRadius(dp(28));
        row.setBackground(bg);
        row.setPadding(dp(10), dp(8), dp(10), dp(8));
        return row;
    }

    private View buildTopBar() {
        LinearLayout row = pill();
        for (int c : PALETTE) row.addView(swatch(c));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.topMargin = dp(36);
        row.setLayoutParams(lp);
        return row;
    }

    private View swatch(int color) {
        View dot = new View(this);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        d.setStroke(dp(1), 0x55FFFFFF);
        dot.setBackground(d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(30), dp(30));
        lp.setMargins(dp(5), 0, dp(5), 0);
        dot.setLayoutParams(lp);
        dot.setOnClickListener(v -> drawView.setColor(color));
        return dot;
    }

    private View buildBottomBar() {
        LinearLayout row = pill();
        row.addView(icon("\u21A9", v -> { if (!drawView.undo()) toast("Nothing to undo"); }));
        row.addView(icon("\u21AA", v -> { if (!drawView.redo()) toast("Nothing to redo"); }));
        row.addView(icon("\u25CF", v -> cycleSize()));
        row.addView(icon("Eraser", v -> { drawView.setEraser(true); toast("Eraser on"); }));
        row.addView(icon("Clear", v -> drawView.clear()));
        row.addView(icon("Cam", v -> toggleCamera()));
        row.addView(icon("Save", v -> saveImage()));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.bottomMargin = dp(28);
        row.setLayoutParams(lp);
        return row;
    }

    private Button icon(String label, View.OnClickListener action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setStateListAnimator(null);
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        b.setOnClickListener(action);
        return b;
    }

    private void cycleSize() {
        sizeIndex = (sizeIndex + 1) % SIZES.length;
        drawView.setWidth(SIZES[sizeIndex]);
        drawView.setEraser(false);
        toast("Brush: " + (sizeIndex == 0 ? "Small" : sizeIndex == 1 ? "Medium" : "Large"));
    }

    private void toggleCamera() {
        if (!cameraOn) {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
                return;
            }
            startCamera();
        } else {
            if (cameraProvider != null) cameraProvider.unbindAll();
            previewView.setVisibility(View.INVISIBLE);
            cameraOn = false;
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == REQ_CAMERA && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else if (code == REQ_CAMERA) {
            toast("Camera permission denied");
        }
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                cameraProvider = future.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview);
                previewView.setVisibility(View.VISIBLE);
                cameraOn = true;
            } catch (Exception e) {
                toast("Camera unavailable");
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void saveImage() {
        Bitmap bmp = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        root.draw(canvas);
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, "ar_drawing_" + System.currentTimeMillis() + ".png");
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ARDrawing");
        Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) { toast("Save failed"); return; }
        try (OutputStream out = getContentResolver().openOutputStream(uri)) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
            toast("Saved to gallery");
        } catch (Exception e) {
            toast("Save failed");
        }
    }

    private void toast(String msg) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
