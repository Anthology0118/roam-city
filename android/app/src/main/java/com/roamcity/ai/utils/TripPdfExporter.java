package com.roamcity.ai.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.pdf.PdfDocument;

import com.roamcity.ai.algo.RoutePlanner2Opt;
import com.roamcity.ai.data.model.ExpenseItem;
import com.roamcity.ai.data.model.ItineraryPlan;
import com.roamcity.ai.data.model.PackingItem;
import com.roamcity.ai.data.model.TripRecord;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import java.util.Locale;

/**
 * Generates an A4 vector-styled PDF travel roadbook using native android.graphics.pdf.PdfDocument.
 */
public class TripPdfExporter {

    public static File exportTripToPdf(Context ctx, TripRecord trip, List<PackingItem> packing, List<ExpenseItem> expenses) throws Exception {
        PdfDocument doc = new PdfDocument();
        int pageW = 595;
        int pageH = 842;

        PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(pageW, pageH, 1).create();
        PdfDocument.Page page = doc.startPage(info);
        Canvas c = page.getCanvas();

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint mutedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        // Background
        fill.setColor(0xFFF8FAFC);
        c.drawRect(0, 0, pageW, pageH, fill);

        // Midnight Indigo Header
        fill.setColor(0xFF1E1B4B);
        c.drawRect(0, 0, pageW, 118, fill);

        titlePaint.setColor(Color.WHITE);
        titlePaint.setTextSize(20f);
        titlePaint.setFakeBoldText(true);
        c.drawText("漫游城市 AI · 出行路书（2-opt 最优方案）", 28, 46, titlePaint);

        mutedPaint.setColor(0xFFC7D2FE);
        mutedPaint.setTextSize(11f);
        String tripTitle = trip != null && trip.title != null ? trip.title : "定制城市漫游计划";
        String created = trip != null && trip.createdAt != null ? trip.createdAt : "";
        c.drawText(tripTitle + "   |   生成日期：" + created, 28, 72, mutedPaint);
        c.drawText("ROAM CITY · OFFICIAL TRAVEL ROADBOOK", 28, 94, mutedPaint);

        // Embedded QR code on top-right of header
        String qrText = "ROAMCITY|TRIP|" + (trip != null ? trip.id : "DEMO");
        Bitmap qr = QrCodeUtil.generateQr(qrText, 120);
        if (qr != null) {
            fill.setColor(Color.WHITE);
            c.drawRoundRect(new RectF(pageW - 102, 18, pageW - 22, 98), 8, 8, fill);
            c.drawBitmap(qr, null, new RectF(pageW - 96, 24, pageW - 28, 92), null);
        }

        float y = 140f;
        ItineraryPlan plan = trip != null ? trip.plan : null;

        // KPI Summary Strip
        fill.setColor(0xFFEEF2FF);
        c.drawRoundRect(new RectF(28, y, pageW - 28, y + 54), 10, 10, fill);
        bodyPaint.setColor(0xFF312E81);
        bodyPaint.setTextSize(12f);
        bodyPaint.setFakeBoldText(true);
        if (plan != null) {
            c.drawText(String.format(Locale.CHINA,
                    "总天数：%d 天     门票合计：¥%d     2-opt 优化里程：%.1f km（比贪心节省 %.1f km）",
                    plan.days_requested, plan.total_ticket_cost, plan.optimized_distance_km, plan.distance_saved_km),
                    42, y + 32, bodyPaint);
        } else {
            c.drawText("行程概览已就绪", 42, y + 32, bodyPaint);
        }
        y += 74f;

        // Day-by-day section
        titlePaint.setColor(0xFF0F172A);
        titlePaint.setTextSize(14f);
        titlePaint.setFakeBoldText(true);
        c.drawText("一、逐日行程与跨城交通衔接", 28, y, titlePaint);
        y += 18f;

        bodyPaint.setFakeBoldText(false);
        bodyPaint.setTextSize(11f);
        mutedPaint.setColor(0xFF475569);
        mutedPaint.setTextSize(10f);

        if (plan != null && plan.days != null) {
            for (ItineraryPlan.DayPlan dp : plan.days) {
                if (y > pageH - 120) {
                    doc.finishPage(page);
                    info = new PdfDocument.PageInfo.Builder(pageW, pageH, doc.getPages().size() + 1).create();
                    page = doc.startPage(info);
                    c = page.getCanvas();
                    fill.setColor(0xFFF8FAFC);
                    c.drawRect(0, 0, pageW, pageH, fill);
                    y = 44f;
                }
                fill.setColor(0xFF4F46E5);
                c.drawRoundRect(new RectF(28, y, 72, y + 20), 6, 6, fill);
                titlePaint.setColor(Color.WHITE);
                titlePaint.setTextSize(11f);
                c.drawText(dp.day, 40, y + 14, titlePaint);

                bodyPaint.setColor(0xFF0F172A);
                bodyPaint.setFakeBoldText(true);
                c.drawText(String.format(Locale.CHINA, "当日游览耗时约 %.1f 小时 · 共 %d 站", dp.total_hours, dp.stops.size()),
                        84, y + 14, bodyPaint);
                y += 28f;

                bodyPaint.setFakeBoldText(false);
                for (int i = 0; i < dp.stops.size(); i++) {
                    ItineraryPlan.PlanStop st = dp.stops.get(i);
                    String transit = i == 0 ? "当日首站" : ("距上站 " + RoutePlanner2Opt.estimateTransit(st.distance_from_prev_km));
                    String line = String.format(Locale.CHINA, "%d. %s (%s · %s)  |  门票 %s  |  建议 %.1fh  [%s]",
                            i + 1, st.name, st.city, st.category,
                            st.price == 0 ? "免费" : "¥" + st.price, st.duration_hours, transit);
                    c.drawText(line, 40, y, bodyPaint);
                    y += 18f;
                }
                y += 8f;
            }
        }

        // Packing & Expense snapshot at bottom
        if (y < pageH - 150) {
            y += 6f;
            titlePaint.setColor(0xFF0F172A);
            titlePaint.setTextSize(14f);
            titlePaint.setFakeBoldText(true);
            c.drawText("二、行前必备清单 & 账本快照", 28, y, titlePaint);
            y += 20f;

            StringBuilder pkLine = new StringBuilder("打包清单：");
            if (packing != null && !packing.isEmpty()) {
                int lim = Math.min(6, packing.size());
                for (int i = 0; i < lim; i++) {
                    PackingItem pk = packing.get(i);
                    pkLine.append(pk.checked ? "[✓] " : "[ ] ").append(pk.name).append("  ");
                }
            } else {
                pkLine.append("身份证、充电宝、防风外套、常用药品");
            }
            c.drawText(pkLine.toString(), 28, y, bodyPaint);
            y += 20f;

            double expSum = 0;
            if (expenses != null) {
                for (ExpenseItem e : expenses) expSum += e.amount;
            }
            c.drawText(String.format(Locale.CHINA, "当前旅行账本已记 %d 笔，累计支出 ¥%.0f",
                    expenses != null ? expenses.size() : 0, expSum), 28, y, bodyPaint);
        }

        // Footer
        mutedPaint.setColor(0xFF94A3B8);
        mutedPaint.setTextSize(10f);
        c.drawText("由 漫游城市 AI (RoamCity Android) 本地离线排版引擎生成 · 祝旅途平安顺遂", 28, pageH - 26, mutedPaint);

        doc.finishPage(page);

        String safeId = trip != null && trip.id != null ? trip.id.replaceAll("[^a-zA-Z0-9_-]", "") : "roadbook";
        File out = new File(ctx.getCacheDir(), "RoamCity_Roadbook_" + safeId + ".pdf");
        try (FileOutputStream fos = new FileOutputStream(out)) {
            doc.writeTo(fos);
        } finally {
            doc.close();
        }
        return out;
    }
}
