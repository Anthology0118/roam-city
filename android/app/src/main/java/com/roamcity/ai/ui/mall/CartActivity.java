package com.roamcity.ai.ui.mall;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.CartItem;
import com.roamcity.ai.databinding.ActivityCartBinding;
import com.roamcity.ai.utils.ImageLoader;

import java.util.ArrayList;
import java.util.List;

public class CartActivity extends AppCompatActivity {
    private ActivityCartBinding binding;
    private RoamRepository repo;
    private final List<CartItem> items = new ArrayList<>();
    private CartAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCartBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = RoamRepository.getInstance(this);

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnGoMall.setOnClickListener(v -> finish());

        adapter = new CartAdapter();
        binding.rvCart.setLayoutManager(new LinearLayoutManager(this));
        binding.rvCart.setAdapter(adapter);

        binding.cbSelectAll.setOnClickListener(v -> {
            boolean target = binding.cbSelectAll.isChecked();
            for (CartItem item : items) {
                item.selected = target;
                repo.updateCartItem(item.rowId, item.count, target);
            }
            adapter.notifyDataSetChanged();
            updateTotals();
        });

        binding.btnClearSelected.setOnClickListener(v -> {
            repo.removeCartSelected();
            reload();
            Toast.makeText(this, "已移除选中商品", Toast.LENGTH_SHORT).show();
        });

        binding.btnCheckout.setOnClickListener(v -> {
            ArrayList<CartItem> selected = new ArrayList<>();
            for (CartItem item : items) {
                if (item.selected) selected.add(item);
            }
            if (selected.isEmpty()) {
                Toast.makeText(this, "请至少勾选一件商品", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent intent = new Intent(this, CheckoutActivity.class);
            intent.putExtra("from_cart", true);
            startActivity(intent);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        items.clear();
        items.addAll(repo.getCartItems());
        adapter.notifyDataSetChanged();
        boolean empty = items.isEmpty();
        binding.emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.rvCart.setVisibility(empty ? View.GONE : View.VISIBLE);
        binding.tvHeaderTitle.setText("购物车 (" + items.size() + ")");
        updateTotals();
    }

    private void updateTotals() {
        int rawTotal = 0;
        int selectedCount = 0;
        boolean allSelected = !items.isEmpty();
        for (CartItem item : items) {
            if (item.selected) {
                rawTotal += item.price * item.count;
                selectedCount += item.count;
            } else {
                allSelected = false;
            }
        }
        binding.cbSelectAll.setChecked(allSelected);

        int autoDiscount = rawTotal >= 199 ? 25 : 0;
        int finalPay = Math.max(0, rawTotal - autoDiscount);
        binding.tvTotalPrice.setText("合计 ¥" + finalPay);
        binding.btnCheckout.setText("去结算 (" + selectedCount + ")");

        binding.progressDiscount.setProgress(Math.min(199, rawTotal));
        if (rawTotal >= 199) {
            binding.tvPromoTip.setText("已享满 ¥199 立减 ¥25 优惠，结账时可叠加通用券");
            binding.tvDiscountDetail.setText("原价 ¥" + rawTotal + " · 满减 -¥25 · 顺丰包邮");
        } else {
            int gap = 199 - rawTotal;
            binding.tvPromoTip.setText("满 ¥199 立减 ¥25（再购 ¥" + gap + " 即可立减）");
            binding.tvDiscountDetail.setText("顺丰冷链/文创专线包邮");
        }
    }

    class CartAdapter extends RecyclerView.Adapter<CartAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_cart, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            CartItem item = items.get(position);
            ImageLoader.load(h.itemView.getContext(), item.getImageUri(), h.ivThumb);
            h.tvTitle.setText(item.title);
            h.tvSpec.setText(item.spec);
            h.tvPrice.setText("¥" + item.price);
            h.tvCount.setText(String.valueOf(item.count));
            h.cbItem.setOnCheckedChangeListener(null);
            h.cbItem.setChecked(item.selected);
            h.cbItem.setOnCheckedChangeListener((btn, checked) -> {
                item.selected = checked;
                repo.updateCartItem(item.rowId, item.count, checked);
                updateTotals();
            });
            h.btnDeleteItem.setOnClickListener(v -> confirmRemoveItem(item));
            h.btnMinus.setOnClickListener(v -> {
                if (item.count > 1) {
                    item.count--;
                    repo.updateCartItem(item.rowId, item.count, item.selected);
                    notifyItemChanged(h.getBindingAdapterPosition());
                    updateTotals();
                } else {
                    confirmRemoveItem(item);
                }
            });
            h.btnPlus.setOnClickListener(v -> {
                if (item.count < 99) {
                    item.count++;
                    repo.updateCartItem(item.rowId, item.count, item.selected);
                    notifyItemChanged(h.getBindingAdapterPosition());
                    updateTotals();
                }
            });
            h.itemView.setOnClickListener(v -> {
                Intent i = new Intent(CartActivity.this, ProductDetailActivity.class);
                i.putExtra("product_id", item.productId);
                startActivity(i);
            });
        }

        private void confirmRemoveItem(CartItem item) {
            new AlertDialog.Builder(CartActivity.this)
                    .setTitle("移出购物车")
                    .setMessage("确定将「" + item.title + "」移出购物车吗？")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("确定移出", (d, w) -> {
                        repo.updateCartItem(item.rowId, 0, false);
                        reload();
                        Toast.makeText(CartActivity.this, "已移出购物车", Toast.LENGTH_SHORT).show();
                    }).show();
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class VH extends RecyclerView.ViewHolder {
            CheckBox cbItem;
            ImageView ivThumb;
            TextView tvTitle, tvSpec, tvPrice, tvCount, btnMinus, btnPlus, btnDeleteItem;

            VH(@NonNull View v) {
                super(v);
                cbItem = v.findViewById(R.id.cbItem);
                ivThumb = v.findViewById(R.id.ivThumb);
                tvTitle = v.findViewById(R.id.tvTitle);
                tvSpec = v.findViewById(R.id.tvSpec);
                tvPrice = v.findViewById(R.id.tvPrice);
                tvCount = v.findViewById(R.id.tvCount);
                btnMinus = v.findViewById(R.id.btnMinus);
                btnPlus = v.findViewById(R.id.btnPlus);
                btnDeleteItem = v.findViewById(R.id.btnDeleteItem);
            }
        }
    }
}
