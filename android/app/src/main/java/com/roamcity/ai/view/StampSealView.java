package com.roamcity.ai.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * Traditional cinnabar-red carved seal Canvas view for the Travel Passport.
 */
public class StampSealView extends View {
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private String title = "故宫印";
    private String subtitle = "北京 · 已核销";
    private String dateStr = "2026";
    private boolean round = false;

    public StampSealView(Context context) {
        super(context);
        init();
    }

    public StampSealView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setColor(0xFFDC2626);

        titlePaint.setColor(0xFFDC2626);
        titlePaint.setTextAlign(Paint.Align.CENTER);
        titlePaint.setFakeBoldText(true);

        subPaint.setColor(0xFFB91C1C);
        subPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setStamp(String title, String subtitle, String dateStr, boolean round) {
        this.title = title;
        this.subtitle = subtitle;
        this.dateStr = dateStr;
        this.round = round;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float size = Math.min(w, h) - 16f;
        float cx = w / 2f;
        float cy = h / 2f;

        canvas.save();
        canvas.rotate(-7f, cx, cy);

        borderPaint.setStrokeWidth(7f);
        if (round) {
            canvas.drawCircle(cx, cy, size * 0.45f, borderPaint);
            borderPaint.setStrokeWidth(2.5f);
            canvas.drawCircle(cx, cy, size * 0.39f, borderPaint);
        } else {
            RectF outer = new RectF(cx - size * 0.44f, cy - size * 0.44f, cx + size * 0.44f, cy + size * 0.44f);
            RectF inner = new RectF(cx - size * 0.38f, cy - size * 0.38f, cx + size * 0.38f, cy + size * 0.38f);
            canvas.drawRoundRect(outer, 14f, 14f, borderPaint);
            borderPaint.setStrokeWidth(2.5f);
            canvas.drawRoundRect(inner, 10f, 10f, borderPaint);
        }

        subPaint.setTextSize(size * 0.105f);
        canvas.drawText(subtitle, cx, cy - size * 0.16f, subPaint);

        titlePaint.setTextSize(size * 0.16f);
        String disp = title.length() > 5 ? title.substring(0, 5) : title;
        canvas.drawText(disp, cx, cy + size * 0.07f, titlePaint);

        subPaint.setTextSize(size * 0.095f);
        canvas.drawText(dateStr, cx, cy + size * 0.25f, subPaint);
        canvas.restore();
    }
}
