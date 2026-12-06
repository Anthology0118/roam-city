package com.roamcity.ai.ui.mall;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.tabs.TabLayout;
import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.ShopOrder;
import com.roamcity.ai.databinding.ActivityShopOrdersBinding;
import com.roamcity.ai.databinding.DialogPickupVoucherBinding;
import com.roamcity.ai.utils.ImageLoader;
import com.roamcity.ai.utils.QrCodeUtil;
import com.roamcity.ai.utils.ReviewDialogHelper;
import com.roamcity.ai.utils.UiDialogs;

import java.util.ArrayList;
import java.util.List;

public class ShopOrdersActivity extends AppCompatActivity {
    private ActivityShopOrdersBinding binding;
    private RoamRepository repo;
    private final String[] tabs = {"全部", "待自提", "待发货", "待收货", "已完成"};
    private String currentTab = "全部";
    private final List<ShopOrder> visibleOrders = new ArrayList<>();
    private OrderAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityShopOrdersBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = RoamRepository.getInstance(this);

        binding.btnBack.setOnClickListener(v -> finish());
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

        adapter = new OrderAdapter();
        binding.rvOrders.setLayoutManager(new LinearLayoutManager(this));
        binding.rvOrders.setAdapter(adapter);
        reload();

        String openPickupOrder = getIntent().getStringExtra("open_pickup_order");
        if (openPickupOrder != null) {
            for (ShopOrder o : repo.getShopOrders()) {
                if (openPickupOrder.equals(o.orderNo)) {
                    showPickupVoucherDialog(o);
                    break;
                }
            }
        }
    }

    private void reload() {
        visibleOrders.clear();
        for (ShopOrder o : repo.getShopOrders()) {
            if ("全部".equals(currentTab) || currentTab.equals(o.status)) {
                visibleOrders.add(o);
            }
        }
        adapter.notifyDataSetChanged();
        binding.tvEmpty.setVisibility(visibleOrders.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showLogisticsDialog(ShopOrder o) {
        String track = o.trackingNo != null ? o.trackingNo : "SF1489203812";
        String body = "承运商：顺丰速运\n运单号：" + track + "\n收件人：" + o.receiver + " " + o.phone
                + "\n地址：" + o.address + "\n\n"
                + "• [已完成] 北京文创中心仓已打包出库\n"
                + "• [运输中] 快件到达华北顺丰分拨中心\n"
                + ("已完成".equals(o.status) ? "• [已签收] 门卫/驿站已安全签收，感谢信任" : "• [派送预期] 预计明日 14:00 前送达");
        new AlertDialog.Builder(this)
                .setTitle("物流详情")
                .setMessage(body)
                .setPositiveButton("知道了", null)
                .show();
    }

    private void showPickupVoucherDialog(ShopOrder o) {
        Dialog dialog = new Dialog(this);
        DialogPickupVoucherBinding vb = DialogPickupVoucherBinding.inflate(getLayoutInflater());
        dialog.setContentView(vb.getRoot());
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            int widthPx = Math.round(getResources().getDisplayMetrics().widthPixels * 0.90f);
            dialog.getWindow().setLayout(widthPx, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        String rawCode = o.pickupCode != null ? o.pickupCode : "000000";
        String prettyCode = rawCode.length() == 6
                ? rawCode.substring(0, 3) + " " + rawCode.substring(3)
                : rawCode;
        vb.tvPickupCodeBig.setText(prettyCode);

        boolean done = "已完成".equals(o.status);
        vb.tvPickupStatusBadge.setText(done ? "已完成核销" : ("已取消".equals(o.status) ? "已取消" : "待现场核验"));
        vb.tvPickupStatusBadge.setTextColor(getResources().getColor(done ? R.color.accent_emerald : R.color.brand_primary));

        String qrPayload = "SHX|PICKUP|" + o.orderNo + "|" + rawCode;
        Bitmap qr = QrCodeUtil.generateQr(qrPayload, 480);
        if (qr != null) vb.ivPickupQr.setImageBitmap(qr);

        vb.tvPickupDetail.setText("自提驿站：" + (o.pickupPointName != null ? o.pickupPointName : "景区驿站")
                + "\n驿站地址：" + (o.pickupAddress != null ? o.pickupAddress : o.address)
                + "\n预约时段：" + (o.pickupSlot != null && !o.pickupSlot.isEmpty() ? o.pickupSlot : "营业时间内随时取货")
                + "\n商品内容：" + o.itemsSummary
                + "\n取货人：" + o.receiver + " " + o.phone);

        if (done && o.verifiedAt != null && !o.verifiedAt.isEmpty()) {
            vb.tvPickupVerifiedAt.setVisibility(View.VISIBLE);
            vb.tvPickupVerifiedAt.setText("已于 " + o.verifiedAt + " 核验交接完成");
        } else {
            vb.tvPickupVerifiedAt.setVisibility(View.GONE);
        }

        vb.btnCopyPickupCode.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("山河行取货核验码", rawCode));
                Toast.makeText(this, "已复制核验码：" + rawCode, Toast.LENGTH_SHORT).show();
            }
        });
        vb.btnClosePickupVoucher.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private void showPickupVerifyDialog(ShopOrder o) {
        LinearLayout box = UiDialogs.createFormContainer(this);
        EditText etCode = UiDialogs.addField(
                this,
                box,
                "输入 6 位取货核验码完成交接",
                "核验码可在左侧「取货核验码」中查看（示例：" + o.pickupCode + "）",
                "",
                InputType.TYPE_CLASS_NUMBER
        );
        etCode.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});

        UiDialogs.showValidatedDialog(this, "见面取货核销 · " + o.orderNo, box, "确认核销取货", () -> {
            String code = etCode.getText().toString().trim();
            String err = repo.verifyPickupOrder(o.orderNo, code, "用户与驿站当面核验完成");
            if (err != null) {
                etCode.setError(err);
                etCode.requestFocus();
                return false;
            }
            Toast.makeText(this, "核销成功！祝旅途愉快，欢迎评价好物", Toast.LENGTH_LONG).show();
            reload();
            return true;
        });
    }

    class OrderAdapter extends RecyclerView.Adapter<OrderAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shop_order, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            ShopOrder o = visibleOrders.get(position);
            h.tvOrderNo.setText("订单号 " + o.orderNo);
            h.tvStatus.setText(o.status);
            h.tvSummary.setText(o.itemsSummary);
            if (o.isPickup()) {
                h.tvMeta.setText("见面自提 · " + (o.pickupPointName != null ? o.pickupPointName : "") + " · " + o.createdAt);
            } else {
                h.tvMeta.setText(o.payMethod + " · " + o.createdAt);
            }
            h.tvAmount.setText("实付 ¥" + o.totalAmount);
            ImageLoader.load(h.itemView.getContext(), o.getCoverUri(), h.ivCover);

            if (o.isPickup()) {
                h.btnLogistics.setText("待自提".equals(o.status) ? "取货核验码" : "核销凭证");
                h.btnLogistics.setOnClickListener(v -> showPickupVoucherDialog(o));
            } else {
                h.btnLogistics.setText("查看物流");
                h.btnLogistics.setOnClickListener(v -> showLogisticsDialog(o));
            }

            if ("待自提".equals(o.status)) {
                h.btnAction.setText("核验取货");
                h.btnAction.setOnClickListener(v -> showPickupVerifyDialog(o));
            } else if ("待发货".equals(o.status)) {
                h.btnAction.setText("提醒发货");
                h.btnAction.setOnClickListener(v -> new AlertDialog.Builder(ShopOrdersActivity.this)
                        .setTitle("订单操作")
                        .setMessage("订单 " + o.orderNo + " 当前待商家打包发货，你可以提醒加急处理或申请取消。")
                        .setPositiveButton("提醒加急发货", (d, w) ->
                                Toast.makeText(ShopOrdersActivity.this, "已通知商家优先为您安排发货", Toast.LENGTH_SHORT).show())
                        .setNegativeButton("取消订单", (d, w) -> {
                            repo.updateShopOrderStatus(o.orderNo, "已取消");
                            Toast.makeText(ShopOrdersActivity.this, "订单已取消", Toast.LENGTH_SHORT).show();
                            reload();
                        })
                        .setNeutralButton("返回", null)
                        .show());
            } else if ("待收货".equals(o.status)) {
                h.btnAction.setText("确认收货");
                h.btnAction.setOnClickListener(v -> new AlertDialog.Builder(ShopOrdersActivity.this)
                        .setTitle("确认收货")
                        .setMessage("确认已收到「" + o.itemsSummary + "」吗？")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("确认收货", (d, w) -> {
                            repo.updateShopOrderStatus(o.orderNo, "已完成");
                            Toast.makeText(ShopOrdersActivity.this, "已确认收货，感谢您的支持", Toast.LENGTH_SHORT).show();
                            reload();
                        }).show());
            } else if ("已完成".equals(o.status) && !repo.hasReviewedOrder(o.orderNo)
                    && o.items != null && !o.items.isEmpty() && !TextUtils.isEmpty(o.items.get(0).productId)) {
                h.btnAction.setText("去评价");
                h.btnAction.setOnClickListener(v -> ReviewDialogHelper.showReviewDialog(
                        ShopOrdersActivity.this,
                        "PRODUCT",
                        o.items.get(0).productId,
                        o.items.get(0).title,
                        o.orderNo,
                        ShopOrdersActivity.this::reload));
            } else {
                h.btnAction.setText("再次购买");
                h.btnAction.setOnClickListener(v -> {
                    String pid = (o.items != null && !o.items.isEmpty()) ? o.items.get(0).productId : null;
                    Intent i = new Intent(ShopOrdersActivity.this, ProductDetailActivity.class);
                    if (pid != null) i.putExtra("product_id", pid);
                    startActivity(i);
                });
            }
        }

        @Override
        public int getItemCount() {
            return visibleOrders.size();
        }

        class VH extends RecyclerView.ViewHolder {
            TextView tvOrderNo, tvStatus, tvSummary, tvMeta, tvAmount, btnLogistics, btnAction;
            ImageView ivCover;

            VH(@NonNull View v) {
                super(v);
                tvOrderNo = v.findViewById(R.id.tvOrderNo);
                tvStatus = v.findViewById(R.id.tvStatus);
                tvSummary = v.findViewById(R.id.tvSummary);
                tvMeta = v.findViewById(R.id.tvMeta);
                tvAmount = v.findViewById(R.id.tvAmount);
                btnLogistics = v.findViewById(R.id.btnLogistics);
                btnAction = v.findViewById(R.id.btnAction);
                ivCover = v.findViewById(R.id.ivCover);
            }
        }
    }
}
