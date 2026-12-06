package com.roamcity.ai.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.widget.RemoteViews;

import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.ui.discover.SpotDetailActivity;

import java.io.InputStream;
import java.util.Calendar;
import java.util.List;

/**
 * Desktop 4x2 AppWidget showcasing a rotating scenic landmark from the 766-spot catalog.
 */
public class DailySpotWidgetProvider extends AppWidgetProvider {
    private static final String ACTION_SHUFFLE = "com.roamcity.ai.widget.ACTION_SHUFFLE_SPOT";
    private static final String PREF_KEY_OFFSET = "widget_daily_spot_offset";

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            updateWidget(context, appWidgetManager, id);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (ACTION_SHUFFLE.equals(intent.getAction())) {
            RoamRepository repo = RoamRepository.getInstance(context);
            int cur = repo.getPrefs().getInt(PREF_KEY_OFFSET, 0);
            repo.getPrefs().edit().putInt(PREF_KEY_OFFSET, cur + 1).apply();

            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(context, DailySpotWidgetProvider.class));
            for (int id : ids) updateWidget(context, mgr, id);
        }
    }

    public static void updateWidget(Context ctx, AppWidgetManager mgr, int widgetId) {
        RoamRepository repo = RoamRepository.getInstance(ctx);
        List<Spot> spots = repo.getAllSpots();
        if (spots.isEmpty()) return;

        int dayOfYear = Calendar.getInstance().get(Calendar.DAY_OF_YEAR);
        int offset = repo.getPrefs().getInt(PREF_KEY_OFFSET, 0);
        Spot s = spots.get(Math.abs(dayOfYear + offset) % spots.size());

        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_daily_spot);
        rv.setTextViewText(R.id.tvWidgetBadge, "每日华夏一景 · ⭐ " + s.rating + " · " + s.category);
        rv.setTextViewText(R.id.tvWidgetTitle, s.name + " · " + s.city);
        rv.setTextViewText(R.id.tvWidgetDesc, s.description != null ? s.description : "");

        String fname = (s.scene_webp != null && !s.scene_webp.isEmpty()) ? s.scene_webp
                : (s.scene != null ? s.scene.replace(".jpg", ".webp") : "gugong.webp");
        try (InputStream is = ctx.getAssets().open("scenes/" + fname)) {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = 2;
            Bitmap bmp = BitmapFactory.decodeStream(is, null, opts);
            if (bmp != null) rv.setImageViewBitmap(R.id.ivWidgetSpot, bmp);
        } catch (Exception ignored) {}

        Intent openDetail = new Intent(ctx, SpotDetailActivity.class);
        openDetail.putExtra("spot_id", s.id);
        int flags = Build.VERSION.SDK_INT >= 23
                ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                : PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent piDetail = PendingIntent.getActivity(ctx, widgetId, openDetail, flags);
        rv.setOnClickPendingIntent(R.id.widgetRoot, piDetail);

        Intent shuffleIntent = new Intent(ctx, DailySpotWidgetProvider.class);
        shuffleIntent.setAction(ACTION_SHUFFLE);
        PendingIntent piShuffle = PendingIntent.getBroadcast(ctx, widgetId + 1000, shuffleIntent, flags);
        rv.setOnClickPendingIntent(R.id.btnWidgetNext, piShuffle);

        mgr.updateAppWidget(widgetId, rv);
    }
}
