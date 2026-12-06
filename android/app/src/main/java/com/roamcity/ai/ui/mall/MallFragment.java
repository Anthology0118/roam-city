package com.roamcity.ai.ui.mall;

import android.content.Intent;
import android.graphics.Paint;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.CouponItem;
import com.roamcity.ai.data.model.Product;
import com.roamcity.ai.databinding.FragmentMallBinding;
import com.roamcity.ai.ui.theme.ScenicThemeManager;
import com.roamcity.ai.utils.ImageLoader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MallFragment extends Fragment {
    private FragmentMallBinding binding;
    private RoamRepository repo;
    private String activeCat = "全部";
    private String keyword = "";
    private int sortMode = 0; // 0: default, 1: sales desc, 2: price asc, 3: price desc
    private List<Product> visible = new ArrayList<>();
    private RecyclerView.Adapter<ProdHolder> gridAdapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentMallBinding.inflate(inflater, container, false);
        repo = RoamRepository.getInstance(requireContext());
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        setupFlashSale();
        binding.rvMallProducts.setLayoutManager(new GridLayoutManager(requireContext(), 2));
        gridAdapter = new RecyclerView.Adapter<ProdHolder>() {
            @NonNull
            @Override
            public ProdHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_product_card, parent, false);
                return new ProdHolder(v);
            }

            @Override
            public void onBindViewHolder(@NonNull ProdHolder h, int pos) {
                Product p = visible.get(pos);
                ImageLoader.load(requireContext(), p.getAssetImageUri(), h.iv);
                h.tag.setText(p.category);
                h.flash.setVisibility(p.isFlashSale ? View.VISIBLE : View.GONE);
                h.title.setText(p.title);
                h.origin.setText(p.origin + " · 月销 " + p.sales);
                h.price.setText("¥" + p.price);
                h.oldPrice.setText("¥" + p.originalPrice);
                h.oldPrice.setPaintFlags(h.oldPrice.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);

                h.itemView.setOnClickListener(v -> {
                    Intent i = new Intent(requireContext(), ProductDetailActivity.class);
                    i.putExtra("product_id", p.id);
                    startActivity(i);
                });
                h.btnAdd.setOnClickListener(v -> {
                    String spec = (p.specs != null && !p.specs.isEmpty()) ? p.specs.get(0) : "标准规格";
                    repo.addToCart(p, spec, 1);
                    Toast.makeText(requireContext(), "已加入购物车：" + p.title, Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public int getItemCount() {
                return visible.size();
            }
        };
        binding.rvMallProducts.setAdapter(gridAdapter);

        binding.chipGroupMall.setOnCheckedChangeListener((g, id) -> {
            if (id == R.id.chipMallCulture) activeCat = "博物馆文创";
            else if (id == R.id.chipMallFood) activeCat = "地方特产";
            else if (id == R.id.chipMallGear) activeCat = "户外装备";
            else activeCat = "全部";
            filterProducts();
        });

        binding.btnPavilionCulture.setOnClickListener(v -> binding.chipMallCulture.setChecked(true));
        binding.btnPavilionFood.setOnClickListener(v -> binding.chipMallFood.setChecked(true));
        binding.btnPavilionGear.setOnClickListener(v -> binding.chipMallGear.setChecked(true));

        binding.tvMallSort.setOnClickListener(v -> {
            sortMode = (sortMode + 1) % 4;
            binding.tvMallSort.setText(sortMode == 0 ? "默认排序 ▾"
                    : sortMode == 1 ? "销量优先 ▾"
                    : sortMode == 2 ? "价格从低到高 ▾"
                    : "价格从高到低 ▾");
            filterProducts();
        });

        binding.btnResetMallFilter.setOnClickListener(v -> {
            binding.etMallSearch.setText("");
            binding.chipMallAll.setChecked(true);
        });

        ScenicThemeManager.getThemeLive(requireContext()).observe(getViewLifecycleOwner(), theme -> {
            if (theme == null) return;
            if (theme.isNativeStyle) {
                binding.ivMallHeaderBg.setVisibility(View.GONE);
                binding.vMallHeaderScrim.setBackgroundColor(theme.primary);
            } else {
                binding.ivMallHeaderBg.setVisibility(View.VISIBLE);
                ImageLoader.load(requireContext(), "file:///android_asset/scenes/" + theme.sceneFile, binding.ivMallHeaderBg);
                binding.vMallHeaderScrim.setBackgroundColor(theme.headerScrim);
            }
            binding.tvMallSort.setTextColor(theme.primary);
            binding.getRoot().setBackgroundColor(ScenicThemeManager.resolvePageBg(requireContext(), theme));
        });

        binding.etMallSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                keyword = s.toString().trim().toLowerCase(Locale.ROOT);
                filterProducts();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        binding.btnMallCart.setOnClickListener(v -> startActivity(new Intent(requireContext(), CartActivity.class)));
        binding.btnMallOrders.setOnClickListener(v -> startActivity(new Intent(requireContext(), ShopOrdersActivity.class)));
        binding.btnCouponCenter.setOnClickListener(v -> showCouponCenter());

        filterProducts();
    }

    private void showCouponCenter() {
        List<CouponItem> templates = repo.getClaimableCouponTemplates();
        java.util.Set<String> ownedIds = new java.util.HashSet<>();
        for (CouponItem c : repo.getAllUserCoupons()) ownedIds.add(c.id);

        String[] labels = new String[templates.size()];
        for (int i = 0; i < templates.size(); i++) {
            CouponItem c = templates.get(i);
            String state = ownedIds.contains(c.id) ? "[已领取]" : "[点击领取]";
            labels[i] = state + "  " + c.title + "（满" + c.threshold + "减" + c.discount + "）\n" + c.desc;
        }
        new AlertDialog.Builder(requireContext())
                .setTitle("山河行 · 领券中心")
                .setItems(labels, (d, which) -> {
                    CouponItem picked = templates.get(which);
                    boolean ok = repo.claimCoupon(picked);
                    Toast.makeText(requireContext(),
                            ok ? "领取成功！「" + picked.title + "」已放入卡券包" : "该优惠券已在您的卡券包中",
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void setupFlashSale() {
        List<Product> flash = new ArrayList<>();
        for (Product p : repo.getAllProducts()) {
            if (p.isFlashSale) flash.add(p);
        }
        binding.rvFlashSale.setLayoutManager(new LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false));
        binding.rvFlashSale.setAdapter(new RecyclerView.Adapter<FlashHolder>() {
            @NonNull
            @Override
            public FlashHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_product_mini, parent, false);
                return new FlashHolder(v);
            }

            @Override
            public void onBindViewHolder(@NonNull FlashHolder h, int pos) {
                Product p = flash.get(pos);
                ImageLoader.load(requireContext(), p.getAssetImageUri(), h.iv);
                h.title.setText(p.title);
                h.price.setText("秒杀 ¥" + p.price);
                h.itemView.setOnClickListener(v -> {
                    Intent i = new Intent(requireContext(), ProductDetailActivity.class);
                    i.putExtra("product_id", p.id);
                    startActivity(i);
                });
            }

            @Override
            public int getItemCount() {
                return flash.size();
            }
        });
    }

    private void filterProducts() {
        visible.clear();
        for (Product p : repo.getAllProducts()) {
            if (!"全部".equals(activeCat) && !activeCat.equals(p.category)) continue;
            if (!keyword.isEmpty() && !(p.title + " " + p.origin + " " + p.desc).toLowerCase(Locale.ROOT).contains(keyword)) continue;
            visible.add(p);
        }
        if (sortMode == 1) {
            visible.sort((a, b) -> Integer.compare(b.sales, a.sales));
        } else if (sortMode == 2) {
            visible.sort((a, b) -> Integer.compare(a.price, b.price));
        } else if (sortMode == 3) {
            visible.sort((a, b) -> Integer.compare(b.price, a.price));
        }
        binding.tvMallGridTitle.setText("精选文旅好物 · " + visible.size() + " 件");
        boolean empty = visible.isEmpty();
        binding.emptyMallProducts.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.rvMallProducts.setVisibility(empty ? View.GONE : View.VISIBLE);
        gridAdapter.notifyDataSetChanged();
    }

    static class ProdHolder extends RecyclerView.ViewHolder {
        ImageView iv;
        TextView tag, flash, title, origin, price, oldPrice, btnAdd;

        ProdHolder(@NonNull View v) {
            super(v);
            iv = v.findViewById(R.id.ivProdCover);
            tag = v.findViewById(R.id.tvProdTag);
            flash = v.findViewById(R.id.tvProdFlash);
            title = v.findViewById(R.id.tvProdTitle);
            origin = v.findViewById(R.id.tvProdOrigin);
            price = v.findViewById(R.id.tvProdPrice);
            oldPrice = v.findViewById(R.id.tvProdOldPrice);
            btnAdd = v.findViewById(R.id.btnQuickAddCart);
        }
    }

    static class FlashHolder extends RecyclerView.ViewHolder {
        ImageView iv;
        TextView title, price;

        FlashHolder(@NonNull View v) {
            super(v);
            iv = v.findViewById(R.id.ivMiniProd);
            title = v.findViewById(R.id.tvMiniTitle);
            price = v.findViewById(R.id.tvMiniPrice);
        }
    }
}
