package com.roamcity.ai.ui.profile;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.tabs.TabLayout;
import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.TicketOrder;
import com.roamcity.ai.databinding.ActivityTicketOrdersBinding;
import com.roamcity.ai.utils.QrCodeUtil;
import com.roamcity.ai.utils.ReviewDialogHelper;

import java.util.ArrayList;
import java.util.List;

public class TicketOrdersActivity extends AppCompatActivity {
    private ActivityTicketOrdersBinding binding;
    private RoamRepository repo;
    private final String[] tabs = {"全部", "已出票", "已退票"};
    private String currentTab = "全部";
    private final List<TicketOrder> visible = new ArrayList<>();
    private TicketAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityTicketOrdersBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = RoamRepository.getInstance(this);

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnNewBooking.setOnClickListener(v -> startActivity(new Intent(this, BookingActivity.class)));

        for (String t : tabs) {
            binding.tabStatus.addTab(binding.tabStatus.newTab().setText(t));
        }
        binding.tabStatus.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                currentTab = tabs[tab.getPosition()];
                reload();
            }

            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });

        adapter = new TicketAdapter();
        binding.rvTickets.setLayoutManager(new LinearLayoutManager(this));
        binding.rvTickets.setAdapter(adapter);
        reload();

        String openId = getIntent().getStringExtra("open_voucher_id");
        if (openId != null) {
            for (TicketOrder o : repo.getTicketOrders()) {
                if (openId.equals(o.id)) {
                    showVoucherDialog(o);
                    break;
                }
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        visible.clear();
        for (TicketOrder o : repo.getTicketOrders()) {
            if ("全部".equals(currentTab)
                    || ("已出票".equals(currentTab) && "CONFIRMED".equals(o.status))
                    || ("已退票".equals(currentTab) && "CANCELLED".equals(o.status))) {
                visible.add(o);
            }
        }
        adapter.notifyDataSetChanged();
        boolean empty = visible.isEmpty();
        binding.tvEmptyTickets.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.rvTickets.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void showVoucherDialog(TicketOrder o) {
        Dialog dialog = new Dialog(this);
        View v = getLayoutInflater().inflate(R.layout.dialog_voucher, null);
        dialog.setContentView(v);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        ((TextView) v.findViewById(R.id.tvVoucherSpot)).setText(o.spotName);
        ((TextView) v.findViewById(R.id.tvVoucherSub)).setText(o.visitDate + " · " + o.sessionSlot + " · " + o.ticketType + " ×" + o.count);
        ((TextView) v.findViewById(R.id.tvVoucherVisitor)).setText("持票人：" + o.visitorName
                + "\n证件：" + o.idCardMasked + "\n凭证编号：" + o.id + "\n状态：" + ("CONFIRMED".equals(o.status) ? "✅ 有效可入园" : "❌ 已作废退票"));

        Bitmap qr = QrCodeUtil.generateQr("ROAMCITY|" + o.id + "|" + o.spotName + "|" + o.visitDate, 480);
        if (qr != null) ((ImageView) v.findViewById(R.id.ivQr)).setImageBitmap(qr);

        v.findViewById(R.id.btnCloseVoucher).setOnClickListener(btn -> dialog.dismiss());
        dialog.show();
    }

    class TicketAdapter extends RecyclerView.Adapter<TicketAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            MaterialCardView card = new MaterialCardView(parent.getContext());
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = 20;
            card.setLayoutParams(lp);
            card.setRadius(32f);
            card.setCardElevation(0f);
            card.setCardBackgroundColor(getResources().getColor(R.color.bg_surface));

            LinearLayout body = new LinearLayout(parent.getContext());
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(36, 28, 36, 28);
            card.addView(body);
            return new VH(card, body);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            TicketOrder o = visible.get(position);
            h.body.removeAllViews();

            TextView head = new TextView(TicketOrdersActivity.this);
            boolean confirmed = "CONFIRMED".equals(o.status);
            head.setText(o.spotName + "  [" + (confirmed ? "已出票" : "已退票") + "]");
            head.setTextColor(getResources().getColor(confirmed ? R.color.text_primary : R.color.text_tertiary));
            head.setTextSize(16f);
            head.getPaint().setFakeBoldText(true);
            h.body.addView(head);

            TextView meta = new TextView(TicketOrdersActivity.this);
            meta.setText("游览日期：" + o.visitDate + " (" + o.sessionSlot + ")\n票种：" + o.ticketType + " × " + o.count + "   实付：¥" + o.totalPrice + "\n凭证号：" + o.id);
            meta.setTextColor(getResources().getColor(R.color.text_secondary));
            meta.setTextSize(12f);
            meta.setPadding(0, 12, 0, 14);
            h.body.addView(meta);

            LinearLayout row = new LinearLayout(TicketOrdersActivity.this);
            TextView btnQr = new TextView(TicketOrdersActivity.this);
            btnQr.setText("展示入园二维码");
            btnQr.setBackgroundResource(R.drawable.bg_btn_primary);
            btnQr.setTextColor(0xFFFFFFFF);
            btnQr.setPadding(28, 12, 28, 12);
            btnQr.setTextSize(12f);
            btnQr.setOnClickListener(v -> showVoucherDialog(o));
            row.addView(btnQr);

            if (confirmed) {
                boolean reviewed = repo.hasReviewedOrder(o.id);
                TextView btnReview = new TextView(TicketOrdersActivity.this);
                btnReview.setText(reviewed ? "已点评" : "写游后评");
                btnReview.setTextColor(getResources().getColor(reviewed ? R.color.text_tertiary : R.color.brand_primary));
                btnReview.setPadding(24, 12, 8, 12);
                btnReview.setTextSize(12f);
                btnReview.getPaint().setFakeBoldText(!reviewed);
                if (!reviewed) {
                    btnReview.setOnClickListener(v -> ReviewDialogHelper.showReviewDialog(
                            TicketOrdersActivity.this, "SPOT", o.spotId, o.spotName, o.id, TicketOrdersActivity.this::reload));
                }
                row.addView(btnReview);

                TextView btnCancel = new TextView(TicketOrdersActivity.this);
                btnCancel.setText("申请退票");
                btnCancel.setTextColor(getResources().getColor(R.color.accent_rose));
                btnCancel.setPadding(20, 12, 16, 12);
                btnCancel.setTextSize(12f);
                btnCancel.setOnClickListener(v -> new AlertDialog.Builder(TicketOrdersActivity.this)
                        .setTitle("确认退票？")
                        .setMessage("退票后电子凭证 " + o.id + " 将立即作废，票款 ¥" + o.totalPrice + " 原路退回。")
                        .setNegativeButton("再想想", null)
                        .setPositiveButton("确认退票", (d, w) -> {
                            repo.cancelTicketOrder(o.id);
                            Toast.makeText(TicketOrdersActivity.this, "已退票", Toast.LENGTH_SHORT).show();
                            reload();
                        }).show());
                row.addView(btnCancel);
            }
            h.body.addView(row);
        }

        @Override
        public int getItemCount() {
            return visible.size();
        }

        class VH extends RecyclerView.ViewHolder {
            LinearLayout body;
            VH(@NonNull View itemView, LinearLayout body) {
                super(itemView);
                this.body = body;
            }
        }
    }
}
