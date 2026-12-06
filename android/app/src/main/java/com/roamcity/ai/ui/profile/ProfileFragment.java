package com.roamcity.ai.ui.profile;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.roamcity.ai.algo.TravelPersonaEngine;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.CouponItem;
import com.roamcity.ai.databinding.FragmentProfileBinding;
import com.roamcity.ai.net.ApiClient;
import com.roamcity.ai.security.AuthManager;
import com.roamcity.ai.ui.community.GuideRagActivity;
import com.roamcity.ai.ui.mall.AddressActivity;
import com.roamcity.ai.ui.mall.ShopOrdersActivity;
import com.roamcity.ai.ui.map.TwoOptStudioActivity;
import com.roamcity.ai.ui.start.LoginActivity;
import com.roamcity.ai.ui.theme.ScenicThemeManager;
import com.roamcity.ai.utils.ImageLoader;
import com.roamcity.ai.utils.UiDialogs;

import java.util.Set;

public class ProfileFragment extends Fragment {
    private FragmentProfileBinding binding;
    private RoamRepository repo;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentProfileBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        repo = RoamRepository.getInstance(requireContext());

        binding.btnEditProfile.setOnClickListener(v -> showEditDialog());
        binding.btnTileTripHub.setOnClickListener(v -> startActivity(new Intent(requireContext(), TripHubActivity.class)));
        binding.statTrips.setOnClickListener(v -> startActivity(new Intent(requireContext(), TripHubActivity.class)));
        binding.btnTileTicketOrders.setOnClickListener(v -> startActivity(new Intent(requireContext(), TicketOrdersActivity.class)));
        binding.statTickets.setOnClickListener(v -> startActivity(new Intent(requireContext(), TicketOrdersActivity.class)));
        binding.btnTileShopOrders.setOnClickListener(v -> startActivity(new Intent(requireContext(), ShopOrdersActivity.class)));
        binding.statShop.setOnClickListener(v -> startActivity(new Intent(requireContext(), ShopOrdersActivity.class)));
        binding.btnTileBookNow.setOnClickListener(v -> startActivity(new Intent(requireContext(), BookingActivity.class)));
        binding.statFavs.setOnClickListener(v -> startActivity(new Intent(requireContext(), FootprintActivity.class)));

        binding.rowFootprint.setOnClickListener(v -> startActivity(new Intent(requireContext(), FootprintActivity.class)));
        binding.rowTwoOptStudio.setOnClickListener(v -> startActivity(new Intent(requireContext(), TwoOptStudioActivity.class)));
        binding.rowCoupons.setOnClickListener(v -> showCouponsWallet());
        binding.rowAddresses.setOnClickListener(v -> startActivity(new Intent(requireContext(), AddressActivity.class)));
        binding.rowRagLibrary.setOnClickListener(v -> startActivity(new Intent(requireContext(), GuideRagActivity.class)));
        binding.rowSettings.setOnClickListener(v -> startActivity(new Intent(requireContext(), SettingsActivity.class)));

        binding.btnLogout.setOnClickListener(v -> new AlertDialog.Builder(requireContext())
                .setTitle("切换账号 / 退出登录")
                .setMessage("确定退出当前账号吗？本地收藏、行程与账本数据将会保留。")
                .setNegativeButton("取消", null)
                .setPositiveButton("确定退出", (d, w) -> {
                    AuthManager.logout(requireContext());
                    Intent i = new Intent(requireContext(), LoginActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(i);
                }).show());

        ScenicThemeManager.getThemeLive(requireContext()).observe(getViewLifecycleOwner(), theme -> {
            if (theme == null) return;
            if (theme.isNativeStyle) {
                binding.ivProfileCover.setVisibility(View.GONE);
                binding.vProfileScrim.setBackgroundColor(theme.primary);
            } else {
                binding.ivProfileCover.setVisibility(View.VISIBLE);
                ImageLoader.load(requireContext(), "file:///android_asset/scenes/" + theme.sceneFile, binding.ivProfileCover);
                binding.vProfileScrim.setBackgroundColor(theme.headerScrim);
            }
            binding.getRoot().setBackgroundColor(ScenicThemeManager.resolvePageBg(requireContext(), theme));
            binding.profileThemeStrip.refreshSelection(theme.id);
            binding.radarPersona.setThemeColors(theme.primary, theme.accent);
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshProfile();
    }

    private void refreshProfile() {
        SharedPreferences prefs = repo.getPrefs();
        String name = prefs.getString("user_name", "山河旅人");
        String bio = prefs.getString("user_bio", "探索山河湖海 · 记录每一程风景");
        binding.tvUserName.setText(name);
        binding.tvUserBio.setText(bio);
        binding.tvAvatarLetter.setText(name.isEmpty() ? "山" : name.substring(0, 1));

        Set<String> favs = repo.getFavoriteIdsLive().getValue();
        binding.tvStatFav.setText(String.valueOf(favs != null ? favs.size() : 0));
        binding.tvStatTrip.setText(String.valueOf(repo.getTrips().size()));
        binding.tvStatTicket.setText(String.valueOf(repo.getTicketOrders().size()));
        binding.tvStatShop.setText(String.valueOf(repo.getShopOrders().size()));
        binding.tvCouponCount.setText(repo.getAvailableCoupons().size() + " 张可用 ›");

        TravelPersonaEngine.PersonaResult persona = TravelPersonaEngine.analyze(repo);
        binding.radarPersona.setData(TravelPersonaEngine.LABELS, persona.scores);
        binding.tvPersonaTitle.setText(persona.title);
        binding.tvPersonaBadge.setText(persona.badge);
        binding.tvPersonaSub.setText(persona.subtitle);
    }

    private void showCouponsWallet() {
        java.util.List<CouponItem> all = repo.getAllUserCoupons();
        if (all.isEmpty()) {
            new AlertDialog.Builder(requireContext())
                    .setTitle("我的卡券包")
                    .setMessage("暂无优惠券，前往文旅商城「领券中心」可免费领取。")
                    .setPositiveButton("知道了", null)
                    .show();
            return;
        }
        String[] items = new String[all.size()];
        for (int i = 0; i < all.size(); i++) {
            CouponItem c = all.get(i);
            String st = "AVAILABLE".equals(c.status) ? "[可用]" : "[已使用 · " + (c.usedOrderNo != null ? c.usedOrderNo : "") + "]";
            items[i] = st + "  " + c.title + " · 满" + c.threshold + "减" + c.discount + "\n" + c.desc + "（有效期至 " + c.expireDate + "）";
        }
        new AlertDialog.Builder(requireContext())
                .setTitle("我的卡券包（" + repo.getAvailableCoupons().size() + " 张可用）")
                .setItems(items, null)
                .setPositiveButton("关闭", null)
                .show();
    }

    private void showEditDialog() {
        SharedPreferences prefs = repo.getPrefs();
        LinearLayout box = UiDialogs.createFormContainer(requireContext());

        EditText etName = UiDialogs.addField(requireContext(), box, "旅行昵称", "请输入昵称",
                prefs.getString("user_name", "山河漫游者"), InputType.TYPE_CLASS_TEXT);
        EditText etBio = UiDialogs.addField(requireContext(), box, "个性签名", "探索山河湖海 · 记录每一程风景",
                prefs.getString("user_bio", "探索山河湖海 · 记录每一程风景"), InputType.TYPE_CLASS_TEXT);

        UiDialogs.showValidatedDialog(requireContext(), "编辑个人名片", box, "保存", () -> {
            String newName = etName.getText().toString().trim();
            String newBio = etBio.getText().toString().trim();
            if (TextUtils.isEmpty(newName)) {
                etName.setError("昵称不能为空");
                etName.requestFocus();
                return false;
            }
            String phone = prefs.getString("user_phone", "");
            prefs.edit()
                    .putString("user_name", newName)
                    .putString("user_bio", newBio)
                    .apply();
            repo.updateLocalUserProfile(phone, newName, newBio);
            refreshProfile();
            ApiClient.updateProfile(requireContext(), newName, newBio,
                    (ok, msg) -> Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show());
            return true;
        });
    }
}
