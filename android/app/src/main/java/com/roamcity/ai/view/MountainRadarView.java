package com.roamcity.ai.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Compass + Sensor-driven Mountain Radar HUD displaying landmark bearings and distances.
 */
public class MountainRadarView extends View {
    public static class RadarBlip {
        public String id;
        public String name;
        public float bearingDeg; // 0..360 true bearing
        public double distanceKm;
        public int elevationMeters;
        public boolean locked;
    }

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sweepPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lockPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF sweepRect = new RectF();

    private float headingDeg = 0f;
    private List<RadarBlip> blips = new ArrayList<>();

    public MountainRadarView(Context context) {
        super(context);
        init();
    }

    public MountainRadarView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        bgPaint.setColor(0xFFEFF6F4);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setColor(0x380F766E);
        ringPaint.setStrokeWidth(2f);

        textPaint.setColor(0xFF132A2E);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);

        blipPaint.setColor(0xFF0284C7);
        lockPaint.setColor(0xFFD97706);
    }

    public void setHeadingAndBlips(float headingDeg, List<RadarBlip> blips) {
        this.headingDeg = headingDeg;
        this.blips = blips != null ? blips : new ArrayList<>();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float cx = w / 2f;
        float cy = h / 2f;
        float r = Math.min(w, h) * 0.43f;

        // Dark radar disc
        canvas.drawCircle(cx, cy, r, bgPaint);

        // Sweep FOV cone (-25..+25 deg straight ahead)
        sweepRect.set(cx - r, cy - r, cx + r, cy + r);
        sweepPaint.setShader(new SweepGradient(cx, cy, new int[]{0x000F766E, 0x4414B8A6, 0x000F766E}, new float[]{0f, 0.5f, 1f}));
        canvas.drawArc(sweepRect, -112f, 44f, true, sweepPaint);

        // Concentric distance rings
        canvas.drawCircle(cx, cy, r, ringPaint);
        canvas.drawCircle(cx, cy, r * 0.66f, ringPaint);
        canvas.drawCircle(cx, cy, r * 0.33f, ringPaint);

        // Crosshair
        canvas.drawLine(cx - r, cy, cx + r, cy, ringPaint);
        canvas.drawLine(cx, cy - r, cx, cy + r, ringPaint);

        // Forward aiming cone borders
        Paint aimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        aimPaint.setColor(0x990F766E);
        aimPaint.setStrokeWidth(3f);
        canvas.drawLine(cx, cy, cx, cy - r, aimPaint);

        // Cardinal directions rotating relative to heading
        String[] dirs = {"北 N", "东 E", "南 S", "西 W"};
        float[] dirAngles = {0f, 90f, 180f, 270f};
        textPaint.setColor(0xFF132A2E);
        textPaint.setTextSize(28f);
        for (int i = 0; i < 4; i++) {
            double rad = Math.toRadians(dirAngles[i] - headingDeg - 90f);
            float tx = cx + (float) (Math.cos(rad) * (r + 24f));
            float ty = cy + (float) (Math.sin(rad) * (r + 24f)) + 10f;
            canvas.drawText(dirs[i], tx, ty, textPaint);
        }

        // Plot spots
        textPaint.setTextSize(24f);
        for (RadarBlip b : blips) {
            float rel = b.bearingDeg - headingDeg;
            double rad = Math.toRadians(rel - 90f);
            float normDist = (float) Math.min(0.92, Math.max(0.22, Math.log10(Math.max(20.0, b.distanceKm)) / 3.6));
            float bx = cx + (float) (Math.cos(rad) * (r * normDist));
            float by = cy + (float) (Math.sin(rad) * (r * normDist));

            if (b.locked) {
                canvas.drawCircle(bx, by, 18f, lockPaint);
                textPaint.setColor(0xFFB45309);
                canvas.drawText(b.name, bx, by - 24f, textPaint);
            } else {
                canvas.drawCircle(bx, by, 10f, blipPaint);
                textPaint.setColor(0xFF4A5D61);
                canvas.drawText(b.name, bx, by - 14f, textPaint);
            }
        }
        textPaint.setColor(0xFF132A2E);

        // Center dot
        Paint centerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        centerPaint.setColor(0xFF0F766E);
        canvas.drawCircle(cx, cy, 9f, centerPaint);
    }
}
