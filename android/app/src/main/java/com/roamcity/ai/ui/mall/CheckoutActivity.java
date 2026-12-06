package com.roamcity.ai.ui.mall;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.AddressItem;
import com.roamcity.ai.data.model.CartItem;
import com.roamcity.ai.data.model.CouponItem;
import com.roamcity.ai.data.model.PickupPoint;
import com.roamcity.ai.data.model.ShopOrder;
import com.roamcity.ai.databinding.ActivityCheckoutBinding;
import com.roamcity.ai.utils.ImageLoader;

import java.util.ArrayList;
import java.util.List;

public class CheckoutActivity extends AppCompatActivity {
    private ActivityCheckoutBinding binding;
    private RoamRepository repo;
    private final List<CartItem> items = new ArrayList<>();
    private AddressItem selectedAddress;
    private CouponItem selectedCoupon;
    private String deliveryMode = "EXPRESS";
    private PickupPoint selectedPickupPoint;
    private String selectedPickupSlot = "今日 10:00-18:00";
    private final String[] pickupSlots = {"今日 10:00-18:00", "明日 09:00-18:00", "后日 09:00-18:00"};
    private boolean fromCart;
    private int rawSubtotal = 0;

    @SuppressWarnings("unchecked")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCheckoutBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = RoamRepository.getInstance(this);

        binding.btnBack.setOnClickListener(v -> finish());

        fromCart = getIntent().getBooleanExtra("from_cart", false);
        ArrayList<CartItem> direct = (ArrayList<CartItem>) getIntent().getSerializableExtra("direct_items");
        if (direct != null && !direct.isEmpty()) {
            items.addAll(direct);
        } else {
            for (CartItem ci : repo.getCartItems()) {
                if (ci.selected) items.add(ci);
            }
        }
        if (items.isEmpty()) {
            Toast.makeText(this, "暂无待结算商品", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        renderOrderItems();

        List<PickupPoint> points = repo.getPickupPoints();
        if (!points.isEmpty()) {
            selectedPickupPoint = points.get(0);
            String targetSpot = items.get(0).productId;
            for (PickupPoint pt : points) {
                if (targetSpot != null && pt.spotId != null && targetSpot.contains(pt.spotId)) {
                    selectedPickupPoint = pt;
                    break;
                }
            }
        }
        renderPickupPoint();
        updateDeliveryModeUi();

        binding.btnModeExpress.setOnClickListener(v -> {
            deliveryMode = "EXPRESS";
            updateDeliveryModeUi();
        });
        binding.btnModePickup.setOnClickListener(v -> {
            deliveryMode = "PICKUP";
            updateDeliveryModeUi();
        });
        binding.rowPickStation.setOnClickListener(v -> showPickupPointPicker());
        binding.rowPickupSlot.setOnClickListener(v -> showPickupSlotPicker());

        binding.cardAddress.setOnClickListener(v -> {
            Intent i = new Intent(this, AddressActivity.class);
            i.putExtra("pick_mode", true);
            startActivityForResult(i, 1001);
        });
        binding.rowCoupon.setOnClickListener(v -> showCouponPicker());
        binding.btnSubmitOrder.setOnClickListener(v -> {
            if ("EXPRESS".equals(deliveryMode) && selectedAddress == null) {
                Toast.makeText(this, "请先添加收货地址", Toast.LENGTH_SHORT).show();
                startActivity(new Intent(this, AddressActivity.class));
                return;
            }
            if ("PICKUP".equals(deliveryMode) && selectedPickupPoint == null) {
                Toast.makeText(this, "请选择自提驿站", Toast.LENGTH_SHORT).show();
                return;
            }
            showPaymentSheet();
        });
    }

    private void updateDeliveryModeUi() {
        boolean pickup = "PICKUP".equals(deliveryMode);
        binding.cardAddress.setVisibility(pickup ? View.GONE : View.VISIBLE);
        binding.cardPickup.setVisibility(pickup ? View.VISIBLE : View.GONE);
        binding.tvDeliverySummary.setText(pickup ? "景区驿站自提 · 免运费" : "顺丰直发 · 免运费");

        binding.btnModeExpress.setBackgroundResource(pickup ? R.drawable.bg_tag_indigo : R.drawable.bg_btn_primary);
        binding.btnModeExpress.setTextColor(getResources().getColor(pickup ? R.color.brand_primary : android.R.color.white));

        binding.btnModePickup.setBackgroundResource(pickup ? R.drawable.bg_btn_primary : R.drawable.bg_tag_indigo);
        binding.btnModePickup.setTextColor(getResources().getColor(pickup ? android.R.color.white : R.color.brand_primary));
    }

    private void renderPickupPoint() {
        if (selectedPickupPoint != null) {
            binding.tvPickupName.setText(selectedPickupPoint.name + "（" + selectedPickupPoint.city + "）");
            binding.tvPickupAddress.setText(selectedPickupPoint.address);
            binding.tvPickupHours.setText("营业时间：" + selectedPickupPoint.businessHours + " · " + selectedPickupPoint.contactPhone);
        }
        binding.tvPickupSlot.setText(selectedPickupSlot + " ▾");
    }

    private void showPickupPointPicker() {
        List<PickupPoint> list = repo.getPickupPoints();
        if (list.isEmpty()) return;
        String[] labels = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            PickupPoint p = list.get(i);
            labels[i] = p.city + " · " + p.name + "\n" + p.address;
        }
        new AlertDialog.Builder(this)
                .setTitle("选择见面取货驿站")
                .setItems(labels, (d, which) -> {
                    selectedPickupPoint = list.get(which);
                    renderPickupPoint();
                }).show();
    }

    private void showPickupSlotPicker() {
        new AlertDialog.Builder(this)
                .setTitle("选择预约取货时段")
                .setItems(pickupSlots, (d, which) -> {
                    selectedPickupSlot = pickupSlots[which];
                    renderPickupPoint();
                }).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (selectedAddress == null) {
            List<AddressItem> list = repo.getAddresses();
            for (AddressItem a : list) {
                if (a.isDefault) {
                    selectedAddress = a;
                    break;
                }
            }
            if (selectedAddress == null && !list.isEmpty()) selectedAddress = list.get(0);
        }
        renderAddress();
        autoPickBestCoupon();
        updateTotals();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 1001 && resultCode == RESULT_OK && data != null) {
            AddressItem picked = (AddressItem) data.getSerializableExtra("picked_address");
            if (picked != null) {
                selectedAddress = picked;
                renderAddress();
            }
        }
    }

    private void renderAddress() {
        if (selectedAddress == null) {
            binding.tvAddrNamePhone.setText("暂无收货地址");
            binding.tvAddrDetail.setText("点击新增默认收货地址");
        } else {
            String tag = selectedAddress.tag != null && !selectedAddress.tag.isEmpty() ? "[" + selectedAddress.tag + "] " : "";
            binding.tvAddrNamePhone.setText(tag + selectedAddress.receiver + "  " + selectedAddress.phone);
            binding.tvAddrDetail.setText(selectedAddress.getFullAddress());
        }
    }

    private void renderOrderItems() {
        binding.llOrderItems.removeAllViews();
        rawSubtotal = 0;
        LayoutInflater inf = LayoutInflater.from(this);
        for (CartItem ci : items) {
            rawSubtotal += ci.price * ci.count;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, 10, 0, 10);

            ImageView iv = new ImageView(this);
            LinearLayout.LayoutParams lpIv = new LinearLayout.LayoutParams(150, 150);
            iv.setLayoutParams(lpIv);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            ImageLoader.load(this, ci.getImageUri(), iv);
            row.addView(iv);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams lpCol = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lpCol.setMarginStart(24);
            col.setLayoutParams(lpCol);

            TextView t1 = new TextView(this);
            t1.setText(ci.title);
            t1.setTextColor(getResources().getColor(R.color.text_primary));
            t1.setTextSize(14f);
            t1.setMaxLines(2);
            col.addView(t1);

            TextView t2 = new TextView(this);
            t2.setText("规格：" + ci.spec);
            t2.setTextColor(getResources().getColor(R.color.text_tertiary));
            t2.setTextSize(12f);
            t2.setPadding(0, 6, 0, 6);
            col.addView(t2);

            TextView t3 = new TextView(this);
            t3.setText("¥" + ci.price + " × " + ci.count);
            t3.setTextColor(getResources().getColor(R.color.accent_coral));
            t3.setTextSize(14f);
            col.addView(t3);

            row.addView(col);
            binding.llOrderItems.addView(row);
        }
    }

    private void autoPickBestCoupon() {
        if (selectedCoupon != null) return;
        for (CouponItem c : repo.getCoupons()) {
            if (rawSubtotal >= c.threshold) {
                if (selectedCoupon == null || c.discount > selectedCoupon.discount) {
                    selectedCoupon = c;
                }
            }
        }
    }

    private void showCouponPicker() {
        List<CouponItem> all = repo.getCoupons();
        String[] labels = new String[all.size() + 1];
        labels[0] = "不使用优惠券";
        for (int i = 0; i < all.size(); i++) {
            CouponItem c = all.get(i);
            boolean ok = rawSubtotal >= c.threshold;
            labels[i + 1] = c.title + " (-¥" + c.discount + ") " + (ok ? "可用" : "[差¥" + (c.threshold - rawSubtotal) + "]");
        }
        new AlertDialog.Builder(this)
                .setTitle("选择山河行文创优惠券")
                .setItems(labels, (d, which) -> {
                    if (which == 0) {
                        selectedCoupon = null;
                    } else {
                        CouponItem picked = all.get(which - 1);
                        if (rawSubtotal < picked.threshold) {
                            Toast.makeText(this, "未达到满 ¥" + picked.threshold + " 使用门槛", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        selectedCoupon = picked;
                    }
                    updateTotals();
                }).show();
    }

    private int calcTotalDiscount() {
        int auto = rawSubtotal >= 199 ? 25 : 0;
        int coupon = (selectedCoupon != null && rawSubtotal >= selectedCoupon.threshold) ? selectedCoupon.discount : 0;
        return Math.min(rawSubtotal, auto + coupon);
    }

    private void updateTotals() {
        int discount = calcTotalDiscount();
        int finalPay = Math.max(1, rawSubtotal - discount);
        binding.tvRawSubtotal.setText("¥" + rawSubtotal);
        binding.tvDiscountAmount.setText("-¥" + discount);
        binding.tvFinalTotal.setText("实付 ¥" + finalPay);
        if (selectedCoupon != null && rawSubtotal >= selectedCoupon.threshold) {
            binding.tvSelectedCoupon.setText(selectedCoupon.title + " (-¥" + selectedCoupon.discount + ") ›");
        } else {
            binding.tvSelectedCoupon.setText("不使用 / 暂无匹配券 ›");
        }
    }

    private void showPaymentSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View v = getLayoutInflater().inflate(R.layout.sheet_payment, null);
        dialog.setContentView(v);

        int discount = calcTotalDiscount();
        int finalPay = Math.max(1, rawSubtotal - discount);
        TextView tvAmt = v.findViewById(R.id.tvPayAmount);
        tvAmt.setText("¥" + finalPay);

        RadioGroup rg = v.findViewById(R.id.rgPayMethods);
        v.findViewById(R.id.btnConfirmPay).setOnClickListener(btn -> {
            int checkedId = rg.getCheckedRadioButtonId();
            String method = "微信支付";
            if (checkedId == R.id.rbAlipay) method = "支付宝";
            else if (checkedId == R.id.rbWallet) method = "山河钱包";

            String couponId = (selectedCoupon != null && rawSubtotal >= selectedCoupon.threshold) ? selectedCoupon.id : null;
            ShopOrder order = repo.createShopOrder(
                    selectedAddress, items, discount, method, fromCart,
                    deliveryMode, selectedPickupPoint, selectedPickupSlot, couponId);
            dialog.dismiss();
            if (order.isPickup()) {
                Toast.makeText(this, "下单成功！取货核验码：" + order.pickupCode, Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, "支付成功！订单号 " + order.orderNo, Toast.LENGTH_LONG).show();
            }
            Intent intent = new Intent(this, ShopOrdersActivity.class);
            intent.putExtra("highlight_order", order.orderNo);
            if (order.isPickup()) {
                intent.putExtra("open_pickup_order", order.orderNo);
            }
            startActivity(intent);
            finish();
        });
        dialog.show();
    }
}
