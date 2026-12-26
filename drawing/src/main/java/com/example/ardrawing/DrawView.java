package com.example.ardrawing;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

// A minimalist drawing surface: strokes are kept as a list so undo/redo can
// simply move strokes between two stacks and redraw everything each frame.
public class DrawView extends View {
    private static class Stroke {
        final Path path;
        final Paint paint;
        Stroke(Path p, Paint pa) { path = p; paint = pa; }
    }

    private final List<Stroke> strokes = new ArrayList<>();
    private final List<Stroke> redoStack = new ArrayList<>();
    private Path current;
    private Paint currentPaint;
    private int color = Color.RED;
    private float width = 16f;
    private boolean eraser = false;

    public DrawView(Context c) {
        super(c);
    }

    public void setColor(int c) { color = c; eraser = false; }
    public void setWidth(float w) { width = w; }
    public void setEraser(boolean e) { eraser = e; }

    public boolean undo() {
        if (strokes.isEmpty()) return false;
        redoStack.add(strokes.remove(strokes.size() - 1));
        invalidate();
        return true;
    }

    public boolean redo() {
        if (redoStack.isEmpty()) return false;
        strokes.add(redoStack.remove(redoStack.size() - 1));
        invalidate();
        return true;
    }

    public void clear() {
        strokes.clear();
        redoStack.clear();
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX(), y = event.getY();
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                current = new Path();
                current.moveTo(x, y);
                currentPaint = newPaint();
                redoStack.clear();
                break;
            case MotionEvent.ACTION_MOVE:
                if (current != null) current.lineTo(x, y);
                break;
            case MotionEvent.ACTION_UP:
                if (current != null) {
                    strokes.add(new Stroke(current, currentPaint));
                    current = null;
                }
                break;
            default:
                return false;
        }
        invalidate();
        return true;
    }

    private Paint newPaint() {
        Paint p = new Paint();
        p.setAntiAlias(true);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(width);
        if (eraser) {
            p.setColor(Color.TRANSPARENT);
            p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        } else {
            p.setColor(color);
            p.setXfermode(null);
        }
        return p;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        // A layer is needed so the eraser's CLEAR mode only erases this
        // view's own strokes, not the camera preview drawn behind it.
        int save = canvas.saveLayer(0, 0, getWidth(), getHeight(), null);
        for (Stroke s : strokes) canvas.drawPath(s.path, s.paint);
        if (current != null) canvas.drawPath(current, currentPaint);
        canvas.restoreToCount(save);
    }
}
