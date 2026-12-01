package com.roamcity.ai.ui.mall;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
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
import com.roamcity.ai.utils.ImageLoader;

import java.util.ArrayList;
import java.util.List;

public class ShopOrdersActivity extends AppCompatActivity {
    private ActivityShopOrdersBinding binding;
    private RoamRepository repo;
    private final String[] tabs = {"全部", "待发货", "待收货", "已完成"};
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

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });

        adapter = new OrderAdapter();
        binding.rvOrders.setLayoutManager(new LinearLayoutManager(this));
        binding.rvOrders.setAdapter(adapter);
        reload();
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
            h.tvMeta.setText(o.payMethod + " · " + o.createdAt);
            h.tvAmount.setText("实付 ¥" + o.totalAmount);
            ImageLoader.load(h.itemView.getContext(), o.getCoverUri(), h.ivCover);

            h.btnLogistics.setOnClickListener(v -> showLogisticsDialog(o));
            if ("待发货".equals(o.status)) {
                h.btnAction.setText("模拟发货");
                h.btnAction.setOnClickListener(v -> {
                    repo.updateShopOrderStatus(o.orderNo, "待收货");
                    Toast.makeText(ShopOrdersActivity.this, "商家已发货，顺丰揽件中", Toast.LENGTH_SHORT).show();
                    reload();
                });
            } else if ("待收货".equals(o.status)) {
                h.btnAction.setText("确认收货");
                h.btnAction.setOnClickListener(v -> {
                    repo.updateShopOrderStatus(o.orderNo, "已完成");
                    Toast.makeText(ShopOrdersActivity.this, "已确认收货，赠送 +50 漫游积分", Toast.LENGTH_SHORT).show();
                    reload();
                });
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
