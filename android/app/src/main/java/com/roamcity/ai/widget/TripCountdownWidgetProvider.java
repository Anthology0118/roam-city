package com.roamcity.ai.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.RemoteViews;

import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.TicketOrder;
import com.roamcity.ai.data.model.TripRecord;
import com.roamcity.ai.ui.profile.TicketOrdersActivity;
import com.roamcity.ai.ui.profile.TripHubActivity;

import java.util.List;

/**
 * Desktop widget surfacing the latest active e-ticket voucher or saved 2-opt trip countdown.
 */
public class TripCountdownWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        RoamRepository repo = RoamRepository.getInstance(context);
        List<TicketOrder> tickets = repo.getTicketOrders();
        TicketOrder active = null;
        for (TicketOrder t : tickets) {
            if ("CONFIRMED".equals(t.status)) {
                active = t;
                break;
            }
        }
        List<TripRecord> trips = repo.getTrips();

        int flags = Build.VERSION.SDK_INT >= 23
                ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                : PendingIntent.FLAG_UPDATE_CURRENT;

        for (int id : appWidgetIds) {
            RemoteViews rv = new RemoteViews(context.getPackageName(), R.layout.widget_trip_countdown);
            Intent clickIntent;
            if (active != null) {
                rv.setTextViewText(R.id.tvCountdownTag, "🎫 待核销电子入园凭证 · " + active.visitDate);
                rv.setTextViewText(R.id.tvCountdownTitle, active.spotName + " (" + active.count + "人)");
                rv.setTextViewText(R.id.tvCountdownSub, active.sessionSlot + " · 点击亮码入园 ›");
                clickIntent = new Intent(context, TicketOrdersActivity.class);
                clickIntent.putExtra("open_voucher_id", active.id);
            } else if (!trips.isEmpty()) {
                TripRecord tr = trips.get(0);
                int days = tr.plan != null ? tr.plan.days_requested : 3;
                rv.setTextViewText(R.id.tvCountdownTag, "🧭 最近漫游方案 · " + tr.createdAt);
                rv.setTextViewText(R.id.tvCountdownTitle, tr.title);
                rv.setTextViewText(R.id.tvCountdownSub, days + "天 2-opt 路线 · 点击导出 PDF 路书 ›");
                clickIntent = new Intent(context, TripHubActivity.class);
            } else {
                rv.setTextViewText(R.id.tvCountdownTag, "🧭 ROAM CITY 行程管家");
                rv.setTextViewText(R.id.tvCountdownTitle, "开启下一段山河旅程");
                rv.setTextViewText(R.id.tvCountdownSub, "点击进入行程账本与门票预约中心 ›");
                clickIntent = new Intent(context, TripHubActivity.class);
            }
            PendingIntent pi = PendingIntent.getActivity(context, id + 2000, clickIntent, flags);
            rv.setOnClickPendingIntent(R.id.widgetCountdownRoot, pi);
            appWidgetManager.updateAppWidget(id, rv);
        }
    }
}
