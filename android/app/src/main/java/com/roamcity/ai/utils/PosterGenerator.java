package com.roamcity.ai.utils;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.List;

public class PosterGenerator {
    public static Bitmap renderFootprintPoster(String userName, int visitedProvs, int visitedSpots, int totalSpots, List<String> badges) {
        int w = 900, h = 1280;
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);

        // Midnight Indigo Gradient background
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xFF0F172A, 0xFF1E1B4B, 0xFF312E81}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, bgPaint);

        // Decorative glowing orb
        Paint orb = new Paint(Paint.ANTI_ALIAS_FLAG);
        orb.setColor(0x286366F1);
        c.drawCircle(760, 180, 260, orb);
        orb.setColor(0x1E06B6D4);
        c.drawCircle(140, 1080, 220, orb);

        Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(Color.WHITE);
        titlePaint.setTextSize(54);
        titlePaint.setFakeBoldText(true);
        c.drawText("漫游城市 AI · 华夏足迹认证", 72, 130, titlePaint);

        Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        subPaint.setColor(0xFFA5B4FC);
        subPaint.setTextSize(30);
        c.drawText("ROAM CITY · ANNUAL EXPLORER REPORT", 72, 185, subPaint);

        // White stats card
        Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardPaint.setColor(0x19FFFFFF);
        c.drawRoundRect(new RectF(72, 240, w - 72, 620), 32, 32, cardPaint);

        Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelPaint.setColor(0xFFCBD5E1);
        labelPaint.setTextSize(32);
        c.drawText("旅行家：" + userName, 118, 315, labelPaint);

        Paint numPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        numPaint.setColor(0xFFFBBF24);
        numPaint.setTextSize(96);
        numPaint.setFakeBoldText(true);
        c.drawText(visitedProvs + " / 34", 118, 450, numPaint);

        c.drawText(visitedSpots + " 处", 500, 450, numPaint);

        c.drawText("已点亮省级行政区", 118, 515, labelPaint);
        c.drawText("打卡实景地标 (共" + totalSpots + ")", 500, 515, labelPaint);

        int pct = Math.min(99, 42 + visitedProvs * 2 + visitedSpots * 2);
        Paint beatPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        beatPaint.setColor(0xFF34D399);
        beatPaint.setTextSize(32);
        beatPaint.setFakeBoldText(true);
        c.drawText("超越全国 " + pct + "% 的城市漫游者", 118, 580, beatPaint);

        // Badges list
        c.drawText("已解锁成就勋章", 72, 710, titlePaint);
        float by = 780;
        Paint badgeBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        badgeBg.setColor(0xFF4F46E5);
        for (int i = 0; i < Math.min(6, badges.size()); i++) {
            float bx = (i % 2 == 0) ? 72 : 470;
            float rowY = by + (i / 2) * 110;
            c.drawRoundRect(new RectF(bx, rowY, bx + 360, rowY + 80), 22, 22, badgeBg);
            Paint bt = new Paint(Paint.ANTI_ALIAS_FLAG);
            bt.setColor(Color.WHITE);
            bt.setTextSize(30);
            bt.setFakeBoldText(true);
            c.drawText("✦ " + badges.get(i), bx + 28, rowY + 51, bt);
        }

        Paint footPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        footPaint.setColor(0xFF94A3B8);
        footPaint.setTextSize(26);
        c.drawText("由 漫游城市 AI (RoamCity Android) 生成 · 山河远阔，向美而行", 72, h - 76, footPaint);
        return bmp;
    }

    public static String savePosterToGallery(Context ctx, Bitmap bmp) {
        String filename = "RoamCity_Footprint_" + System.currentTimeMillis() + ".png";
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Images.Media.DISPLAY_NAME, filename);
                cv.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/RoamCity");
                Uri uri = ctx.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                if (uri != null) {
                    try (OutputStream os = ctx.getContentResolver().openOutputStream(uri)) {
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
                    }
                    return "已保存到相册 Pictures/RoamCity/" + filename;
                }
            } else {
                File dir = new File(ctx.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "RoamCity");
                if (!dir.exists()) dir.mkdirs();
                File f = new File(dir, filename);
                try (FileOutputStream fos = new FileOutputStream(f)) {
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
                }
                return "已保存到 " + f.getAbsolutePath();
            }
        } catch (Exception e) {
            return "保存失败：" + e.getMessage();
        }
        return "保存失败";
    }
}
