package com.roamcity.ai.ui.mall;

import android.content.Intent;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.CartItem;
import com.roamcity.ai.data.model.Product;
import com.roamcity.ai.data.model.ReviewItem;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.databinding.ActivityProductDetailBinding;
import com.roamcity.ai.ui.discover.SpotDetailActivity;
import com.roamcity.ai.utils.ImageLoader;
import com.roamcity.ai.utils.ReviewDialogHelper;

import java.util.ArrayList;
import java.util.List;

public class ProductDetailActivity extends AppCompatActivity {
    private ActivityProductDetailBinding binding;
    private RoamRepository repo;
    private Product product;
    private String selectedSpec;
    private int qty = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityProductDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = RoamRepository.getInstance(this);

        String pid = getIntent().getStringExtra("product_id");
        product = repo.getProductById(pid);
        if (product == null && !repo.getAllProducts().isEmpty()) {
            product = repo.getAllProducts().get(0);
        }
        if (product == null) {
            finish();
            return;
        }
        selectedSpec = (product.specs != null && !product.specs.isEmpty()) ? product.specs.get(0) : "默认规格";

        ImageLoader.load(this, product.getAssetImageUri(), binding.ivProdCover);
        binding.tvPrice.setText("¥" + product.price);
        binding.tvOldPrice.setText("¥" + product.originalPrice);
        binding.tvOldPrice.setPaintFlags(binding.tvOldPrice.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        binding.tvSales.setText("月销 " + product.sales + "+ · ⭐" + product.rating);
        binding.tvTitle.setText(product.title);
        binding.tvSub.setText(product.subtitle + " · " + product.origin);
        binding.tvDesc.setText(product.desc);
        binding.tvSelectedSpec.setText(selectedSpec + " × " + qty);

        Spot linked = repo.getSpotById(product.spotId);
        if (linked != null) {
            binding.btnLinkedSpot.setText("🏔️ 关联景区：" + linked.name + "（点击查看实景）→");
            binding.btnLinkedSpot.setOnClickListener(v ->
                    startActivity(new Intent(this, SpotDetailActivity.class).putExtra("spot_id", linked.id)));
        } else {
            binding.btnLinkedSpot.setVisibility(View.GONE);
        }

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnOpenCartTop.setOnClickListener(v -> startActivity(new Intent(this, CartActivity.class)));
        binding.cardSelectSpec.setOnClickListener(v -> showSkuSheet(false));
        binding.btnAddCart.setOnClickListener(v -> showSkuSheet(false));
        binding.btnBuyNow.setOnClickListener(v -> showSkuSheet(true));
        binding.btnWriteProdReview.setOnClickListener(v -> ReviewDialogHelper.showReviewDialog(
                this, "PRODUCT", product.id, product.title, "", this::renderProductReviews));
        renderProductReviews();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (product != null) renderProductReviews();
    }

    private void renderProductReviews() {
        List<ReviewItem> reviews = repo.getReviews("PRODUCT", product.id);
        binding.tvReviewHeader.setText("旅行者真实口碑 (" + reviews.size() + " 条)");
        binding.llProductReviews.removeAllViews();
        if (reviews.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("暂无评价，购买或体验后点击右上角分享真实反馈");
            empty.setTextColor(getResources().getColor(R.color.text_tertiary));
            empty.setTextSize(12.5f);
            binding.llProductReviews.addView(empty);
            return;
        }
        for (int i = 0; i < reviews.size(); i++) {
            ReviewItem r = reviews.get(i);
            StringBuilder stars = new StringBuilder();
            for (int s = 0; s < r.rating; s++) stars.append("★");
            TextView tv = new TextView(this);
            String tagPart = (r.tags != null && !r.tags.isEmpty()) ? "  [" + r.tags + "]" : "";
            tv.setText(stars + " " + r.author + " · " + r.createdAt + tagPart + "\n" + r.content);
            tv.setTextColor(getResources().getColor(R.color.text_secondary));
            tv.setTextSize(13f);
            tv.setLineSpacing(4f, 1f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i < reviews.size() - 1) lp.bottomMargin = 18;
            tv.setLayoutParams(lp);
            binding.llProductReviews.addView(tv);
        }
    }

    private void showSkuSheet(boolean buyNow) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View v = getLayoutInflater().inflate(R.layout.sheet_sku_picker, null);
        dialog.setContentView(v);

        ImageView iv = v.findViewById(R.id.ivSheetImg);
        TextView tvPrice = v.findViewById(R.id.tvSheetPrice);
        TextView tvChosen = v.findViewById(R.id.tvSheetChosen);
        ChipGroup cg = v.findViewById(R.id.cgSheetSpecs);
        TextView tvQty = v.findViewById(R.id.tvQtyNum);

        ImageLoader.load(this, product.getAssetImageUri(), iv);
        tvPrice.setText("¥" + product.price);
        tvQty.setText(String.valueOf(qty));
        tvChosen.setText("已选：" + selectedSpec);

        if (product.specs != null) {
            for (String sp : product.specs) {
                Chip chip = (Chip) getLayoutInflater().inflate(R.layout.view_chip_choice, cg, false);
                chip.setId(View.generateViewId());
                chip.setText(sp);
                if (sp.equals(selectedSpec)) chip.setChecked(true);
                cg.addView(chip);
            }
        }
        cg.setOnCheckedChangeListener((g, id) -> {
            Chip c = v.findViewById(id);
            if (c != null) {
                selectedSpec = c.getText().toString();
                tvChosen.setText("已选：" + selectedSpec);
                binding.tvSelectedSpec.setText(selectedSpec + " × " + qty);
            }
        });

        v.findViewById(R.id.btnQtyMinus).setOnClickListener(btn -> {
            if (qty > 1) {
                qty--;
                tvQty.setText(String.valueOf(qty));
                binding.tvSelectedSpec.setText(selectedSpec + " × " + qty);
            }
        });
        v.findViewById(R.id.btnQtyPlus).setOnClickListener(btn -> {
            if (qty < 99) {
                qty++;
                tvQty.setText(String.valueOf(qty));
                binding.tvSelectedSpec.setText(selectedSpec + " × " + qty);
            }
        });

        TextView confirm = v.findViewById(R.id.btnSheetConfirm);
        confirm.setText(buyNow ? "立即结算 ¥" + (product.price * qty) : "加入购物车");
        confirm.setOnClickListener(btn -> {
            dialog.dismiss();
            if (buyNow) {
                CartItem item = new CartItem();
                item.productId = product.id;
                item.title = product.title;
                item.spec = selectedSpec;
                item.image = product.image;
                item.price = product.price;
                item.count = qty;
                item.selected = true;
                ArrayList<CartItem> single = new ArrayList<>();
                single.add(item);
                Intent i = new Intent(this, CheckoutActivity.class);
                i.putExtra("direct_items", single);
                startActivity(i);
            } else {
                repo.addToCart(product, selectedSpec, qty);
                Toast.makeText(this, "已加入购物车 (" + selectedSpec + " ×" + qty + ")", Toast.LENGTH_SHORT).show();
            }
        });
        dialog.show();
    }
}
