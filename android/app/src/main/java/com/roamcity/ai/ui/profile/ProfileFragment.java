package com.roamcity.ai.ui.profile;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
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
import com.roamcity.ai.databinding.FragmentProfileBinding;
import com.roamcity.ai.net.ApiClient;
import com.roamcity.ai.security.AuthManager;
import com.roamcity.ai.ui.community.GuideRagActivity;
import com.roamcity.ai.ui.discover.RadarCompassActivity;
import com.roamcity.ai.ui.mall.AddressActivity;
import com.roamcity.ai.ui.mall.ShopOrdersActivity;
import com.roamcity.ai.ui.map.TwoOptStudioActivity;
import com.roamcity.ai.ui.start.LoginActivity;
import com.roamcity.ai.ui.theme.ScenicThemeManager;
import com.roamcity.ai.utils.ImageLoader;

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
        binding.rowRadarHud.setOnClickListener(v -> startActivity(new Intent(requireContext(), RadarCompassActivity.class)));
        binding.rowTwoOptStudio.setOnClickListener(v -> startActivity(new Intent(requireContext(), TwoOptStudioActivity.class)));
        binding.rowToolkit.setOnClickListener(v -> startActivity(new Intent(requireContext(), ToolkitActivity.class)));
        binding.rowAddresses.setOnClickListener(v -> startActivity(new Intent(requireContext(), AddressActivity.class)));
        binding.rowRagLibrary.setOnClickListener(v -> startActivity(new Intent(requireContext(), GuideRagActivity.class)));
        binding.rowSettings.setOnClickListener(v -> startActivity(new Intent(requireContext(), SettingsActivity.class)));

        binding.btnLogout.setOnClickListener(v -> {
            AuthManager.logout(requireContext());
            Intent i = new Intent(requireContext(), LoginActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(i);
        });

        ScenicThemeManager.getThemeLive(requireContext()).observe(getViewLifecycleOwner(), theme -> {
            if (theme == null) return;
            ImageLoader.load(requireContext(), "file:///android_asset/scenes/" + theme.sceneFile, binding.ivProfileCover);
            binding.vProfileScrim.setBackgroundColor(theme.headerScrim);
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
        String name = prefs.getString("user_name", "城市漫游者");
        String bio = prefs.getString("user_bio", "探索山河湖海 · 记录每一程风景");
        binding.tvUserName.setText(name);
        binding.tvUserBio.setText(bio);
        binding.tvAvatarLetter.setText(name.isEmpty() ? "漫" : name.substring(0, 1));

        Set<String> favs = repo.getFavoriteIdsLive().getValue();
        binding.tvStatFav.setText(String.valueOf(favs != null ? favs.size() : 0));
        binding.tvStatTrip.setText(String.valueOf(repo.getTrips().size()));
        binding.tvStatTicket.setText(String.valueOf(repo.getTicketOrders().size()));
        binding.tvStatShop.setText(String.valueOf(repo.getShopOrders().size()));

        TravelPersonaEngine.PersonaResult persona = TravelPersonaEngine.analyze(repo);
        binding.radarPersona.setData(TravelPersonaEngine.LABELS, persona.scores);
        binding.tvPersonaTitle.setText(persona.title);
        binding.tvPersonaBadge.setText(persona.badge);
        binding.tvPersonaSub.setText(persona.subtitle);
    }

    private void showEditDialog() {
        SharedPreferences prefs = repo.getPrefs();
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 24, 48, 12);

        EditText etName = new EditText(requireContext());
        etName.setHint("昵称");
        etName.setText(prefs.getString("user_name", "城市漫游者"));
        EditText etBio = new EditText(requireContext());
        etBio.setHint("个人签名");
        etBio.setText(prefs.getString("user_bio", "探索山河湖海 · 记录每一程风景"));
        box.addView(etName);
        box.addView(etBio);

        new AlertDialog.Builder(requireContext())
                .setTitle("编辑个人名片")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (d, w) -> {
                    String newName = etName.getText().toString().trim();
                    String newBio = etBio.getText().toString().trim();
                    if (newName.isEmpty()) {
                        Toast.makeText(requireContext(), "昵称不能为空", Toast.LENGTH_SHORT).show();
                        return;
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
                }).show();
    }
}
