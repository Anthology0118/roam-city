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
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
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

        ScenicThemeManager.getThemeLive(requireContext()).observe(getViewLifecycleOwner(), theme -> {
            if (theme == null) return;
            ImageLoader.load(requireContext(), "file:///android_asset/scenes/" + theme.sceneFile, binding.ivMallHeaderBg);
            binding.vMallHeaderScrim.setBackgroundColor(theme.headerScrim);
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

        filterProducts();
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
        binding.tvMallGridTitle.setText("精选文旅好物 · " + visible.size() + " 件");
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
