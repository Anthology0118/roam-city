package com.roamcity.ai.ui.mall;

import android.content.Intent;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
import com.roamcity.ai.data.model.PickupPoint;
import com.roamcity.ai.data.model.Product;
import com.roamcity.ai.databinding.FragmentMallBinding;
import com.roamcity.ai.databinding.HeaderMallBinding;
import com.roamcity.ai.ui.theme.ScenicThemeManager;
import com.roamcity.ai.utils.ImageLoader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MallFragment extends Fragment {
    private static final int TYPE_HEADER = 0;
    private static final int TYPE_PROD = 1;

    private FragmentMallBinding binding;
    private HeaderMallBinding headerBinding;
    private RoamRepository repo;
    private String activeCat = "全部";
    private String keyword = "";
    private int sortMode = 0; // 0: default, 1: sales desc, 2: price asc, 3: price desc
    private List<Product> visible = new ArrayList<>();
    private RecyclerView.Adapter<RecyclerView.ViewHolder> gridAdapter;
    private final Handler flashHandler = new Handler(Looper.getMainLooper());
    private long flashEndMs = 0L;
    private final Runnable flashTicker = new Runnable() {
        @Override
        public void run() {
            if (headerBinding == null || !isAdded() || isHidden()) return;
            long remainSec = Math.max(0L, (flashEndMs - System.currentTimeMillis()) / 1000L);
            if (remainSec <= 0L) {
                flashEndMs = System.currentTimeMillis() + 3 * 3600L * 1000L;
                remainSec = 3 * 3600L;
            }
            long h = remainSec / 3600L;
            long m = (remainSec % 3600L) / 60L;
            long s = remainSec % 60L;
            headerBinding.tvFlashCountdown.setText(String.format(Locale.CHINA, "距结束 %02d:%02d:%02d", h, m, s));
            flashHandler.postDelayed(this, 1000L);
        }
    };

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

        headerBinding = HeaderMallBinding.inflate(getLayoutInflater(), binding.rvMallProducts, false);
        setupFlashSale();
        updateCategoryCounts();
        flashEndMs = System.currentTimeMillis() + (2 * 3600L + 48 * 60L + 30L) * 1000L;
        flashHandler.post(flashTicker);

        repo.getCartCountLive().observe(getViewLifecycleOwner(), count -> {
            if (binding == null) return;
            int n = count != null ? count : 0;
            binding.tvCartBadge.setVisibility(n > 0 ? View.VISIBLE : View.GONE);
            binding.tvCartBadge.setText(n > 99 ? "99+" : String.valueOf(n));
        });
        GridLayoutManager glm = new GridLayoutManager(requireContext(), 2);
        glm.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                return position == 0 ? 2 : 1;
            }
        });
        binding.rvMallProducts.setLayoutManager(glm);
        binding.rvMallProducts.setHasFixedSize(true);
        binding.rvMallProducts.setItemViewCacheSize(8);

        gridAdapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @Override
            public int getItemViewType(int position) {
                return position == 0 ? TYPE_HEADER : TYPE_PROD;
            }

            @Override
            public long getItemId(int position) {
                if (position == 0) return 0L;
                Product p = visible.get(position - 1);
                return p.id != null ? (long) p.id.hashCode() & 0xffffffffL : position;
            }

            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                if (viewType == TYPE_HEADER) {
                    return new HeaderHolder(headerBinding.getRoot());
                }
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_product_card, parent, false);
                return new ProdHolder(v);
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int pos) {
                if (getItemViewType(pos) == TYPE_HEADER) return;
                ProdHolder h = (ProdHolder) holder;
                Product p = visible.get(pos - 1);
                ImageLoader.loadThumb(requireContext(), p.getAssetImageUri(), h.iv, 420, 320);
                h.tag.setText(p.category);
                h.flash.setVisibility(p.isFlashSale ? View.VISIBLE : View.GONE);
                h.rating.setText(String.format(Locale.CHINA, "⭐ %.1f", p.rating));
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
                return visible.size() + 1;
            }
        };
        gridAdapter.setHasStableIds(true);
        binding.rvMallProducts.setAdapter(gridAdapter);

        binding.chipGroupMall.setOnCheckedChangeListener((g, id) -> {
            if (id == R.id.chipMallCulture) activeCat = "博物馆文创";
            else if (id == R.id.chipMallFood) activeCat = "地方特产";
            else if (id == R.id.chipMallIntangible) activeCat = "非遗手作";
            else if (id == R.id.chipMallGear) activeCat = "户外装备";
            else if (id == R.id.chipMallFlash) activeCat = "FLASH";
            else activeCat = "全部";
            filterProducts();
        });

        headerBinding.btnPavilionCulture.setOnClickListener(v -> binding.chipMallCulture.setChecked(true));
        headerBinding.btnPavilionFood.setOnClickListener(v -> binding.chipMallFood.setChecked(true));
        headerBinding.btnPavilionIntangible.setOnClickListener(v -> binding.chipMallIntangible.setChecked(true));
        headerBinding.btnPavilionGear.setOnClickListener(v -> binding.chipMallGear.setChecked(true));

        headerBinding.tvMallSort.setOnClickListener(v -> {
            sortMode = (sortMode + 1) % 4;
            headerBinding.tvMallSort.setText(sortMode == 0 ? "默认排序 ▾"
                    : sortMode == 1 ? "销量优先 ▾"
                    : sortMode == 2 ? "价格从低到高 ▾"
                    : "价格从高到低 ▾");
            filterProducts();
        });

        headerBinding.btnResetMallFilter.setOnClickListener(v -> {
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
            headerBinding.tvMallSort.setTextColor(theme.primary);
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
        headerBinding.btnCouponCenter.setOnClickListener(v -> showCouponCenter());
        headerBinding.btnPickupStations.setOnClickListener(v -> showPickupStationsDialog());

        filterProducts();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        flashHandler.removeCallbacks(flashTicker);
        if (!hidden) flashHandler.post(flashTicker);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!isHidden()) {
            flashHandler.removeCallbacks(flashTicker);
            flashHandler.post(flashTicker);
        }
    }

    @Override
    public void onPause() {
        flashHandler.removeCallbacks(flashTicker);
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        flashHandler.removeCallbacks(flashTicker);
        super.onDestroyView();
        headerBinding = null;
        binding = null;
    }

    private void updateCategoryCounts() {
        int cAll = 0, cCulture = 0, cFood = 0, cIntangible = 0, cGear = 0, cFlash = 0;
        for (Product p : repo.getAllProducts()) {
            cAll++;
            if ("博物馆文创".equals(p.category)) cCulture++;
            else if ("地方特产".equals(p.category)) cFood++;
            else if ("非遗手作".equals(p.category)) cIntangible++;
            else if ("户外装备".equals(p.category)) cGear++;
            if (p.isFlashSale) cFlash++;
        }
        binding.chipMallAll.setText("全部好物 (" + cAll + ")");
        binding.chipMallCulture.setText("博物馆文创 (" + cCulture + ")");
        binding.chipMallFood.setText("地方特产 (" + cFood + ")");
        binding.chipMallIntangible.setText("非遗手作 (" + cIntangible + ")");
        binding.chipMallGear.setText("户外装备 (" + cGear + ")");
        binding.chipMallFlash.setText("🔥 限时秒杀 (" + cFlash + ")");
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
                .setTitle("山河行 · 领券中心（" + templates.size() + " 张专享券）")
                .setItems(labels, (d, which) -> {
                    CouponItem picked = templates.get(which);
                    boolean ok = repo.claimCoupon(picked);
                    Toast.makeText(requireContext(),
                            ok ? "领取成功！「" + picked.title + "」已放入卡券包" : "该优惠券已在您的卡券包中",
                            Toast.LENGTH_SHORT).show();
                })
                .setPositiveButton("一键全部领取", (d, w) -> {
                    int n = repo.claimAllCoupons();
                    Toast.makeText(requireContext(),
                            n > 0 ? "已为您一键领取 " + n + " 张优惠券至卡券包！" : "全部优惠券已在您的卡券包中",
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void showPickupStationsDialog() {
        List<PickupPoint> pts = repo.getPickupPoints();
        String[] rows = new String[pts.size()];
        for (int i = 0; i < pts.size(); i++) {
            PickupPoint pt = pts.get(i);
            rows[i] = "📍 " + pt.city + " · " + pt.name + "\n营业：" + pt.businessHours + " | 电话：" + pt.contactPhone + "\n地址：" + pt.address;
        }
        new AlertDialog.Builder(requireContext())
                .setTitle("全国 " + pts.size() + " 城景区自提驿站")
                .setItems(rows, null)
                .setPositiveButton("下单支持自提", null)
                .show();
    }

    private void setupFlashSale() {
        List<Product> flash = new ArrayList<>();
        for (Product p : repo.getAllProducts()) {
            if (p.isFlashSale) flash.add(p);
        }
        headerBinding.rvFlashSale.setLayoutManager(new LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false));
        headerBinding.rvFlashSale.setHasFixedSize(true);
        headerBinding.rvFlashSale.setAdapter(new RecyclerView.Adapter<FlashHolder>() {
            @NonNull
            @Override
            public FlashHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_product_mini, parent, false);
                return new FlashHolder(v);
            }

            @Override
            public void onBindViewHolder(@NonNull FlashHolder h, int pos) {
                Product p = flash.get(pos);
                ImageLoader.loadThumb(requireContext(), p.getAssetImageUri(), h.iv, 260, 220);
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
            if ("FLASH".equals(activeCat)) {
                if (!p.isFlashSale) continue;
            } else if (!"全部".equals(activeCat) && !activeCat.equals(p.category)) {
                continue;
            }
            if (!keyword.isEmpty() && !(p.title + " " + p.origin + " " + p.category + " " + p.desc + " " + (p.tags != null ? p.tags : "")).toLowerCase(Locale.ROOT).contains(keyword)) continue;
            visible.add(p);
        }
        if (sortMode == 1) {
            visible.sort((a, b) -> Integer.compare(b.sales, a.sales));
        } else if (sortMode == 2) {
            visible.sort((a, b) -> Integer.compare(a.price, b.price));
        } else if (sortMode == 3) {
            visible.sort((a, b) -> Integer.compare(b.price, a.price));
        }
        headerBinding.tvMallGridTitle.setText("精选文旅好物 · " + visible.size() + " 件");
        boolean empty = visible.isEmpty();
        headerBinding.emptyMallProducts.setVisibility(empty ? View.VISIBLE : View.GONE);
        gridAdapter.notifyDataSetChanged();
    }

    static class HeaderHolder extends RecyclerView.ViewHolder {
        HeaderHolder(@NonNull View v) {
            super(v);
        }
    }

    static class ProdHolder extends RecyclerView.ViewHolder {
        ImageView iv;
        TextView tag, flash, rating, title, origin, price, oldPrice, btnAdd;

        ProdHolder(@NonNull View v) {
            super(v);
            iv = v.findViewById(R.id.ivProdCover);
            tag = v.findViewById(R.id.tvProdTag);
            flash = v.findViewById(R.id.tvProdFlash);
            rating = v.findViewById(R.id.tvProdRating);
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
