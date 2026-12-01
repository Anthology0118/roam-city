package com.roamcity.ai.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Custom Canvas Donut Chart for the Trip Expense Ledger.
 */
public class DonutChartView extends View {
    private static final int[] PALETTE = {
            0xFF4F46E5, // Indigo
            0xFFF97316, // Coral
            0xFF06B6D4, // Cyan
            0xFF10B981, // Emerald
            0xFFF59E0B, // Amber
            0xFF8B5CF6  // Violet
    };

    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private Map<String, Double> data = new LinkedHashMap<>();
    private double total = 0;

    public DonutChartView(Context context) {
        super(context);
        init();
    }

    public DonutChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.BUTT);
        textPaint.setColor(0xFF0F172A);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
        subPaint.setColor(0xFF64748B);
        subPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(Map<String, Double> slices) {
        this.data = new LinkedHashMap<>(slices);
        this.total = 0;
        for (Double v : slices.values()) {
            if (v != null && v > 0) this.total += v;
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        float size = Math.min(w, h);
        float stroke = size * 0.16f;
        float pad = stroke / 2f + 8f;
        float cx = w / 2f, cy = h / 2f;
        float r = size / 2f - pad;
        oval.set(cx - r, cy - r, cx + r, cy + r);
        arcPaint.setStrokeWidth(stroke);

        if (total <= 0) {
            arcPaint.setColor(0xFFE2E8F0);
            canvas.drawArc(oval, 0, 360, false, arcPaint);
        } else {
            float startAngle = -90f;
            int idx = 0;
            for (Double val : data.values()) {
                if (val == null || val <= 0) continue;
                float sweep = (float) (val / total * 360.0);
                arcPaint.setColor(PALETTE[idx % PALETTE.length]);
                canvas.drawArc(oval, startAngle, Math.max(2f, sweep - 2f), false, arcPaint);
                startAngle += sweep;
                idx++;
            }
        }

        subPaint.setTextSize(size * 0.085f);
        textPaint.setTextSize(size * 0.135f);
        canvas.drawText("总支出", cx, cy - size * 0.03f, subPaint);
        canvas.drawText("¥" + Math.round(total), cx, cy + size * 0.11f, textPaint);
    }
}
