package com.liamorsomething.oledcleaner;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

/**
 * Draws the full-screen cleaning patterns. Every pattern is designed so red, green and blue
 * subpixels each receive roughly equal "on" time at full drive.
 */
public class PatternView extends View {

    public static final int MODE_CYCLE = 0;
    public static final int MODE_SWEEP = 1;
    public static final int MODE_MOSAIC = 2;

    private static final int[] CYCLE_COLORS = {
            0xFFFF0000, // red
            0xFF00FF00, // green
            0xFF0000FF, // blue
            0xFFFFFF00, // yellow (red + green)
            0xFF00FFFF, // cyan (green + blue)
            0xFFFF00FF  // magenta (red + blue)
    };

    private static final int[] SWEEP_COLORS = {
            0xFFFF0000, // red
            0xFF00FF00, // green
            0xFF0000FF, // blue
            0xFFFFFF00, // yellow
            0xFF00FFFF, // cyan
            0xFFFF00FF, // magenta
            0xFFFFFFFF  // white
    };

    // 1.5 s per color = about 0.67 changes per second, well below the 3 Hz photosensitivity range.
    private static final long CYCLE_STEP_MS = 1500L;
    // 1.8 s per color across seven colors. Each subpixel is driven for 4/7 of the cycle.
    private static final long SWEEP_PERIOD_MS = 12600L;
    private static final float MOSAIC_CELL_DP = 16f;
    private static final float MOSAIC_SPEED_X_DP_PER_SEC = 12f;
    private static final float MOSAIC_SPEED_Y_DP_PER_SEC = 8f;

    private final Paint rectPaint = new Paint();
    private final Paint shaderPaint = new Paint();
    private final Matrix shaderMatrix = new Matrix();
    private final float density;

    private int mode = MODE_CYCLE;
    private boolean active;
    private long animEpochMs;

    private Bitmap mosaicTile;
    private BitmapShader mosaicShader;
    private float mosaicTileSizePx;

    public PatternView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;

        rectPaint.setStyle(Paint.Style.FILL);
        rectPaint.setAntiAlias(false);

        shaderPaint.setStyle(Paint.Style.FILL);
        shaderPaint.setAntiAlias(false);
        shaderPaint.setFilterBitmap(false);

        buildMosaicTile();
        setClickable(true);
    }

    private void buildMosaicTile() {
        int cell = Math.max(8, Math.round(MOSAIC_CELL_DP * density));
        int tileSize = cell * 2;
        mosaicTile = Bitmap.createBitmap(tileSize, tileSize, Bitmap.Config.ARGB_8888);
        Canvas tileCanvas = new Canvas(mosaicTile);
        Paint tilePaint = new Paint();
        tilePaint.setStyle(Paint.Style.FILL);

        // Each channel is on for two of the four tiles: its own color plus white.
        tilePaint.setColor(0xFFFF0000);
        tileCanvas.drawRect(0, 0, cell, cell, tilePaint);
        tilePaint.setColor(0xFF00FF00);
        tileCanvas.drawRect(cell, 0, tileSize, cell, tilePaint);
        tilePaint.setColor(0xFF0000FF);
        tileCanvas.drawRect(0, cell, cell, tileSize, tilePaint);
        tilePaint.setColor(0xFFFFFFFF);
        tileCanvas.drawRect(cell, cell, tileSize, tileSize, tilePaint);

        mosaicShader = new BitmapShader(mosaicTile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        shaderPaint.setShader(mosaicShader);
        mosaicTileSizePx = tileSize;
    }

    public void setMode(int mode) {
        if (mode < MODE_CYCLE || mode > MODE_MOSAIC || this.mode == mode) {
            return;
        }
        this.mode = mode;
        invalidate();
    }

    public void setActive(boolean active) {
        if (this.active == active) {
            return;
        }
        this.active = active;
        if (active) {
            animEpochMs = SystemClock.uptimeMillis();
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        long t = active ? Math.max(0L, SystemClock.uptimeMillis() - animEpochMs) : 0L;

        switch (mode) {
            case MODE_SWEEP:
                drawSweep(canvas, t);
                break;
            case MODE_MOSAIC:
                drawMosaic(canvas, t);
                break;
            case MODE_CYCLE:
            default:
                drawCycle(canvas, t);
                break;
        }

        if (active) {
            postInvalidateOnAnimation();
        }
    }

    private void drawCycle(Canvas canvas, long t) {
        int index = (int) ((t / CYCLE_STEP_MS) % CYCLE_COLORS.length);
        canvas.drawColor(CYCLE_COLORS[index]);
    }

    private void drawSweep(Canvas canvas, long t) {
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }

        int colorCount = SWEEP_COLORS.length;
        float stripeWidth = width / (float) colorCount;
        float shift = ((t % SWEEP_PERIOD_MS) / (float) SWEEP_PERIOD_MS) * width;

        // The pattern repeats every screen width, so drawing two periods covers the view.
        for (int i = -colorCount; i < colorCount * 2; i++) {
            float left = shift + i * stripeWidth;
            if (left + stripeWidth <= 0f || left >= width) {
                continue;
            }
            int colorIndex = ((i % colorCount) + colorCount) % colorCount;
            rectPaint.setColor(SWEEP_COLORS[colorIndex]);
            canvas.drawRect(left, 0f, left + stripeWidth, height, rectPaint);
        }
    }

    private void drawMosaic(Canvas canvas, long t) {
        if (mosaicShader == null || mosaicTileSizePx <= 0f) {
            return;
        }
        float speedX = MOSAIC_SPEED_X_DP_PER_SEC * density / 1000f;
        float speedY = MOSAIC_SPEED_Y_DP_PER_SEC * density / 1000f;
        float dx = (t * speedX) % mosaicTileSizePx;
        float dy = (t * speedY) % mosaicTileSizePx;

        shaderMatrix.setTranslate(-dx, -dy);
        mosaicShader.setLocalMatrix(shaderMatrix);
        canvas.drawPaint(shaderPaint);
    }

    @Override
    protected void onDetachedFromWindow() {
        active = false;
        super.onDetachedFromWindow();
    }
}
