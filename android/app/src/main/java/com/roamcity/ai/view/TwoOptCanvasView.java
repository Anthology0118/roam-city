package com.roamcity.ai.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import com.roamcity.ai.algo.RoutePlanner2Opt;
import com.roamcity.ai.data.model.Spot;

import java.util.List;

/**
 * Interactive step-by-step Canvas visualizer for 2-opt TSP path uncrossing.
 */
public class TwoOptCanvasView extends View {
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint swapEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint nodePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint startNodePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private RoutePlanner2Opt.SolveStep step;
    private boolean isFinal = false;

    public TwoOptCanvasView(Context context) {
        super(context);
        init();
    }

    public TwoOptCanvasView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        gridPaint.setColor(0x2294A3B8);
        gridPaint.setStrokeWidth(1.5f);

        edgePaint.setStyle(Paint.Style.STROKE);
        edgePaint.setStrokeWidth(6f);
        edgePaint.setStrokeCap(Paint.Cap.ROUND);

        swapEdgePaint.setStyle(Paint.Style.STROKE);
        swapEdgePaint.setStrokeWidth(7f);
        swapEdgePaint.setColor(0xFFF97316);
        swapEdgePaint.setPathEffect(new DashPathEffect(new float[]{14f, 10f}, 0f));

        nodePaint.setColor(0xFF38BDF8);
        startNodePaint.setColor(0xFF10B981);
        labelPaint.setColor(0xFFF8FAFC);
        labelPaint.setTextSize(26f);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setFakeBoldText(true);
    }

    public void setStep(RoutePlanner2Opt.SolveStep step, boolean isFinal) {
        this.step = step;
        this.isFinal = isFinal;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        canvas.drawColor(0xFF0F172A);

        for (int i = 1; i < 6; i++) {
            canvas.drawLine(0, h * i / 6f, w, h * i / 6f, gridPaint);
            canvas.drawLine(w * i / 6f, 0, w * i / 6f, h, gridPaint);
        }

        if (step == null || step.order == null || step.order.isEmpty()) return;
        List<Spot> list = step.order;

        double minLat = 90, maxLat = -90, minLng = 180, maxLng = -180;
        for (Spot s : list) {
            minLat = Math.min(minLat, s.lat);
            maxLat = Math.max(maxLat, s.lat);
            minLng = Math.min(minLng, s.lng);
            maxLng = Math.max(maxLng, s.lng);
        }
        double latSpan = Math.max(2.0, maxLat - minLat);
        double lngSpan = Math.max(2.0, maxLng - minLng);

        float padX = w * 0.14f;
        float padY = h * 0.16f;
        float usableW = w - padX * 2;
        float usableH = h - padY * 2;

        float[] xs = new float[list.size()];
        float[] ys = new float[list.size()];
        for (int i = 0; i < list.size(); i++) {
            Spot s = list.get(i);
            xs[i] = padX + (float) ((s.lng - minLng) / lngSpan) * usableW;
            ys[i] = padY + (float) (1.0 - (s.lat - minLat) / latSpan) * usableH;
        }

        edgePaint.setColor(isFinal ? 0xFF10B981 : 0xFF6366F1);
        for (int i = 1; i < list.size(); i++) {
            boolean highlighted = !isFinal && step.swapI >= 0 && (i == step.swapI || i == step.swapJ + 1);
            canvas.drawLine(xs[i - 1], ys[i - 1], xs[i], ys[i], highlighted ? swapEdgePaint : edgePaint);
        }

        for (int i = 0; i < list.size(); i++) {
            canvas.drawCircle(xs[i], ys[i], i == 0 ? 18f : 14f, i == 0 ? startNodePaint : nodePaint);
            canvas.drawText((i + 1) + "." + list.get(i).getShortName(), xs[i], ys[i] - 22f, labelPaint);
        }
    }
}
