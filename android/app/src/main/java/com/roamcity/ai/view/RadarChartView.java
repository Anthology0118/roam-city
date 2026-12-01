package com.roamcity.ai.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

/**
 * Six-axis Canvas radar chart visualizing the user's AI Travel Persona.
 */
public class RadarChartView extends View {
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    private String[] labels = {"自然山川", "历史文博", "美食探店", "高原探险", "摄影美学", "性价比控"};
    private float[] values = {60f, 60f, 55f, 45f, 65f, 55f};

    public RadarChartView(Context context) {
        super(context);
        init();
    }

    public RadarChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setColor(0x440F766E);
        gridPaint.setStrokeWidth(2f);

        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(0x440F766E);

        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setColor(0xFF0F766E);
        strokePaint.setStrokeWidth(4.5f);

        dotPaint.setColor(0xFFD97706);

        labelPaint.setColor(0xFF334155);
        labelPaint.setTextSize(21f);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setFakeBoldText(true);
    }

    public void setThemeColors(int primary, int accent) {
        int rgb = primary & 0x00FFFFFF;
        gridPaint.setColor(0x44000000 | rgb);
        fillPaint.setColor(0x44000000 | rgb);
        strokePaint.setColor(0xFF000000 | rgb);
        dotPaint.setColor(0xFF000000 | (accent & 0x00FFFFFF));
        invalidate();
    }

    public void setData(String[] labels, float[] values) {
        if (labels != null && labels.length == 6) this.labels = labels;
        if (values != null && values.length == 6) this.values = values;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float cx = w / 2f;
        float cy = h / 2f;
        float radius = Math.min(w, h) * 0.28f;

        // 3 concentric hex rings
        for (int ring = 1; ring <= 3; ring++) {
            float rr = radius * ring / 3f;
            path.reset();
            for (int i = 0; i < 6; i++) {
                double rad = Math.toRadians(i * 60 - 90);
                float x = cx + (float) (Math.cos(rad) * rr);
                float y = cy + (float) (Math.sin(rad) * rr);
                if (i == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            path.close();
            canvas.drawPath(path, gridPaint);
        }

        // Axis spokes & labels
        for (int i = 0; i < 6; i++) {
            double rad = Math.toRadians(i * 60 - 90);
            float x = cx + (float) (Math.cos(rad) * radius);
            float y = cy + (float) (Math.sin(rad) * radius);
            canvas.drawLine(cx, cy, x, y, gridPaint);

            float lx = cx + (float) (Math.cos(rad) * (radius + 32f));
            float ly = cy + (float) (Math.sin(rad) * (radius + 32f)) + 7f;
            canvas.drawText(labels[i], lx, ly, labelPaint);
        }

        // Data polygon
        path.reset();
        float[] px = new float[6];
        float[] py = new float[6];
        for (int i = 0; i < 6; i++) {
            float pct = Math.max(0.15f, Math.min(1f, values[i] / 100f));
            double rad = Math.toRadians(i * 60 - 90);
            px[i] = cx + (float) (Math.cos(rad) * radius * pct);
            py[i] = cy + (float) (Math.sin(rad) * radius * pct);
            if (i == 0) path.moveTo(px[i], py[i]);
            else path.lineTo(px[i], py[i]);
        }
        path.close();
        canvas.drawPath(path, fillPaint);
        canvas.drawPath(path, strokePaint);
        for (int i = 0; i < 6; i++) {
            canvas.drawCircle(px[i], py[i], 8f, dotPaint);
        }
    }
}
