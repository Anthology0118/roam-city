package com.roamcity.ai.ui.profile;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;
import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.data.model.TicketOrder;
import com.roamcity.ai.databinding.ActivityFootprintBinding;
import com.roamcity.ai.ui.discover.SpotDetailActivity;
import com.roamcity.ai.utils.PosterGenerator;
import com.roamcity.ai.utils.SpotPickerDialog;
import com.roamcity.ai.view.StampSealView;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class FootprintActivity extends AppCompatActivity {
    private ActivityFootprintBinding binding;
    private RoamRepository repo;
    private final List<String> unlockedBadges = new ArrayList<>();

    private final ActivityResultLauncher<String> qrImagePicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri == null) return;
                decodeQrFromUri(uri);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityFootprintBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = RoamRepository.getInstance(this);

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnMarkSpot.setOnClickListener(v -> showCheckinDialog());
        binding.btnGenPoster.setOnClickListener(v -> generateAndShowPoster());
        binding.btnScanQrStamp.setOnClickListener(v -> showQrVerifyMenu());
        refresh();
    }

    private void refresh() {
        Set<String> visitedIds = repo.getFootprintSpotIds();
        int provCount = repo.getVisitedProvincesCount();
        int totalSpots = repo.getAllSpots().size();

        binding.tvProvProgress.setText("已点亮 " + provCount + " / 34 个省级行政区");
        binding.tvSpotProgress.setText("累计打卡 " + visitedIds.size() + " / " + totalSpots + " 处精选地标");
        binding.pbProvinces.setProgress(Math.min(34, provCount));

        unlockedBadges.clear();
        unlockedBadges.add("启程行者 (完成首次探索)");
        if (visitedIds.size() >= 3) unlockedBadges.add("山河初探 (打卡 ≥ 3 处)");
        if (visitedIds.size() >= 10) unlockedBadges.add("华夏拾光 (打卡 ≥ 10 处)");
        if (visitedIds.size() >= 30) unlockedBadges.add("山河行万里 (打卡 ≥ 30 处)");
        if (visitedIds.size() >= 50) unlockedBadges.add("巅峰百景大师 (打卡 ≥ 50 处)");
        if (provCount >= 3) unlockedBadges.add("跨省漫游家 (点亮 ≥ 3 省)");
        if (provCount >= 8) unlockedBadges.add("九州风物官 (点亮 ≥ 8 省)");
        if (provCount >= 15) unlockedBadges.add("华夏行省通 (点亮 ≥ 15 省)");
        java.util.Set<String> visitedCats = new java.util.HashSet<>();
        for (String vid : visitedIds) {
            Spot sp = repo.getSpotById(vid);
            if (sp != null && sp.category != null) visitedCats.add(sp.category);
        }
        if (visitedCats.size() >= 4) unlockedBadges.add("四境全能旅人 (集齐四类景区)");
        if (!repo.getShopOrders().isEmpty()) unlockedBadges.add("非遗文创鉴赏家 (完成文创订单)");
        boolean hasPickup = false;
        for (com.roamcity.ai.data.model.ShopOrder so : repo.getShopOrders()) {
            if ("PICKUP".equals(so.deliveryMode)) { hasPickup = true; break; }
        }
        if (hasPickup) unlockedBadges.add("驿站交接达人 (体验景区自提)");
        if (!repo.getTicketOrders().isEmpty()) unlockedBadges.add("先声预约达人 (完成门票预约)");

        StringBuilder badgeStr = new StringBuilder();
        for (String b : unlockedBadges) badgeStr.append("✦ ").append(b).append("\n");
        binding.tvBadgesList.setText(badgeStr.toString().trim());

        binding.llVisitedSpots.removeAllViews();
        for (String id : visitedIds) {
            Spot sp = repo.getSpotById(id);
            if (sp == null) continue;
            TextView tv = new TextView(this);
            tv.setText("✓ " + sp.name + "  ·  " + sp.city + " (" + sp.category + ")");
            tv.setTextColor(getResources().getColor(R.color.text_primary));
            tv.setTextSize(14f);
            tv.setPadding(0, 14, 0, 14);
            tv.setOnClickListener(v -> {
                Intent i = new Intent(this, SpotDetailActivity.class);
                i.putExtra("spot_id", sp.id);
                startActivity(i);
            });
            binding.llVisitedSpots.addView(tv);
        }

        renderPassportStamps(visitedIds);
    }

    private void renderPassportStamps(Set<String> visitedIds) {
        binding.llPassportStamps.removeAllViews();
        int idx = 0;
        for (String id : visitedIds) {
            Spot sp = repo.getSpotById(id);
            if (sp == null) continue;
            StampSealView seal = new StampSealView(this);
            seal.setLayoutParams(new LinearLayout.LayoutParams(250, 250));
            seal.setStamp(sp.getShortName() + "印", sp.city + " · 游历", "ROAM · 2026", idx % 2 == 1);
            binding.llPassportStamps.addView(seal);
            idx++;
        }
        for (TicketOrder t : repo.getTicketOrders()) {
            if ("CONFIRMED".equals(t.status)) {
                StampSealView seal = new StampSealView(this);
                seal.setLayoutParams(new LinearLayout.LayoutParams(250, 250));
                seal.setStamp(t.spotName, "电子门票已核", t.visitDate != null ? t.visitDate : "2026", true);
                binding.llPassportStamps.addView(seal);
            }
        }
    }

    private void showQrVerifyMenu() {
        String[] options = {"从相册识别门票二维码图片", "手动输入门票凭证号核销集章"};
        new AlertDialog.Builder(this)
                .setTitle("核销凭证并盖章")
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        qrImagePicker.launch("image/*");
                    } else {
                        EditText et = new EditText(this);
                        et.setHint("输入或粘贴电子门票凭证号（如 TK...）");
                        new AlertDialog.Builder(this)
                                .setTitle("输入门票凭证号")
                                .setView(et)
                                .setNegativeButton("取消", null)
                                .setPositiveButton("核销盖章", (dlg, w) -> verifyVoucherPayload(et.getText().toString().trim()))
                                .show();
                    }
                }).show();
    }

    private void decodeQrFromUri(android.net.Uri uri) {
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            Bitmap bmp = BitmapFactory.decodeStream(is);
            if (bmp == null) {
                Toast.makeText(this, "无法读取该图片", Toast.LENGTH_SHORT).show();
                return;
            }
            int w = bmp.getWidth(), h = bmp.getHeight();
            int[] pixels = new int[w * h];
            bmp.getPixels(pixels, 0, w, 0, 0, w, h);
            RGBLuminanceSource source = new RGBLuminanceSource(w, h, pixels);
            BinaryBitmap bb = new BinaryBitmap(new HybridBinarizer(source));
            Result res = new MultiFormatReader().decode(bb);
            verifyVoucherPayload(res.getText());
        } catch (Exception e) {
            Toast.makeText(this, "未检测到有效门票二维码，可改用凭证号核销", Toast.LENGTH_LONG).show();
        }
    }

    private void verifyVoucherPayload(String payload) {
        if (TextUtils.isEmpty(payload)) return;
        for (TicketOrder o : repo.getTicketOrders()) {
            if (payload.contains(o.id) || payload.contains(o.spotName)) {
                repo.markFootprint(o.spotId);
                refresh();
                Toast.makeText(this, "核销成功！已为「" + o.spotName + "」加盖护照朱红印", Toast.LENGTH_LONG).show();
                return;
            }
        }
        for (Spot s : repo.getAllSpots()) {
            if (payload.contains(s.name) || payload.contains(s.id)) {
                repo.markFootprint(s.id);
                refresh();
                Toast.makeText(this, "识别成功！已点亮「" + s.name + "」并加盖护照印章", Toast.LENGTH_LONG).show();
                return;
            }
        }
        Toast.makeText(this, "已识别内容：" + payload + "（未匹配到待核销门票）", Toast.LENGTH_SHORT).show();
    }

    private void showCheckinDialog() {
        SpotPickerDialog.showSingle(this, "搜索打卡点亮地标", repo.getAllSpots(), sp -> {
            repo.markFootprint(sp.id);
            Toast.makeText(this, "已点亮足迹：" + sp.name, Toast.LENGTH_SHORT).show();
            refresh();
        });
    }

    private void generateAndShowPoster() {
        String userName = repo.getPrefs().getString("user_name", "城市漫游者");
        int provs = repo.getVisitedProvincesCount();
        int visited = repo.getFootprintSpotIds().size();
        int total = repo.getAllSpots().size();

        Bitmap bmp = PosterGenerator.renderFootprintPoster(userName, provs, visited, total, unlockedBadges);

        Dialog dialog = new Dialog(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(24, 24, 24, 24);
        box.setBackgroundColor(getResources().getColor(R.color.bg_surface));

        ImageView iv = new ImageView(this);
        iv.setImageBitmap(bmp);
        iv.setAdjustViewBounds(true);
        iv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 980));
        box.addView(iv);

        TextView btnSave = new TextView(this);
        btnSave.setText("💾 保存超清海报到手机相册");
        btnSave.setBackgroundResource(R.drawable.bg_btn_coral);
        btnSave.setTextColor(0xFFFFFFFF);
        btnSave.setGravity(android.view.Gravity.CENTER);
        btnSave.setPadding(24, 26, 24, 26);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = 20;
        btnSave.setLayoutParams(lp);
        btnSave.setOnClickListener(v -> {
            String msg = PosterGenerator.savePosterToGallery(this, bmp);
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        });
        box.addView(btnSave);

        dialog.setContentView(box);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialog.show();
    }
}
